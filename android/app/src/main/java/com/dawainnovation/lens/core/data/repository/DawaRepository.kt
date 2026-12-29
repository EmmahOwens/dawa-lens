package com.dawainnovation.lens.core.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.util.Log
import com.dawainnovation.lens.adherence.CloudSyncWorker
import com.dawainnovation.lens.adherence.NativeAlarmManager
import com.dawainnovation.lens.adherence.NativeRecurrenceStore
import com.dawainnovation.lens.core.data.cache.ScreenDataCache
import com.dawainnovation.lens.core.data.db.CapacitorUpgradeMigrator
import com.dawainnovation.lens.core.data.db.DoseLogDao
import com.dawainnovation.lens.core.data.db.DoseLogEntity
import com.dawainnovation.lens.core.data.db.MedicineDao
import com.dawainnovation.lens.core.data.db.MedicineEntity
import com.dawainnovation.lens.core.data.db.OfflineOpDao
import com.dawainnovation.lens.core.data.db.OfflineOpEntity
import com.dawainnovation.lens.core.data.db.PatientDao
import com.dawainnovation.lens.core.data.db.PatientEntity
import com.dawainnovation.lens.core.data.db.ReminderDao
import com.dawainnovation.lens.core.data.db.ReminderEntity
import com.dawainnovation.lens.core.data.db.ScheduleAuditLogDao
import com.dawainnovation.lens.core.data.db.ScheduleAuditLogEntity
import com.dawainnovation.lens.core.data.db.ChatMessageDao
import com.dawainnovation.lens.core.data.db.UserProfileDao
import com.dawainnovation.lens.core.data.db.UserProfileEntity
import com.dawainnovation.lens.core.data.db.WellnessLogDao
import com.dawainnovation.lens.core.data.db.WellnessLogEntity
import com.dawainnovation.lens.core.util.EncryptedBackupManager
import com.dawainnovation.lens.core.data.model.DoseLog
import com.dawainnovation.lens.core.data.model.Medicine
import com.dawainnovation.lens.core.data.model.Patient
import com.dawainnovation.lens.core.data.model.Reminder
import com.dawainnovation.lens.core.data.model.ScheduleAuditLog
import com.dawainnovation.lens.core.data.model.SmartScheduleSuggestion
import com.dawainnovation.lens.core.data.model.StreakCelebration
import com.dawainnovation.lens.core.data.model.UserProfile
import com.dawainnovation.lens.core.data.model.WellnessLog
import com.dawainnovation.lens.core.data.prefs.AppPreferences
import com.dawainnovation.lens.core.data.prefs.StorageMode
import com.dawainnovation.lens.core.data.prefs.UserPrefsSnapshot
import com.dawainnovation.lens.core.di.FirebaseClients
import com.dawainnovation.lens.core.network.DawaApiService
import com.dawainnovation.lens.core.telemetry.DawaTelemetry
import com.dawainnovation.lens.ui.components.DawaToastKind
import com.dawainnovation.lens.ui.components.DawaToastNotice
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.google.firebase.messaging.FirebaseMessaging
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import retrofit2.HttpException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "DawaSync"

fun resolveLatestTodayMood(
    wellnessLogs: List<WellnessLog>,
    referenceDate: Date = Date(),
): Int? {
    val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val todayKey = dayFmt.format(referenceDate)
    return wellnessLogs
        .asSequence()
        .filter { log ->
            (log.type == "symptom" || log.type == "mood") &&
                log.mood != null && log.mood in 1..5 &&
                ScheduleLogic.parseIsoToDate(log.timestamp)?.let { dayFmt.format(it) } == todayKey
        }
        .maxByOrNull { ScheduleLogic.parseIsoToDate(it.timestamp)?.time ?: 0L }
        ?.mood
}

internal fun normalizeClinicalTags(raw: Collection<*>?): List<String> {
    if (raw == null) return emptyList()
    val seen = LinkedHashSet<String>()
    val result = mutableListOf<String>()
    for (item in raw) {
        val clean = item?.toString()?.trim().orEmpty()
        if (clean.isEmpty()) continue
        val key = clean.lowercase(Locale.ROOT)
        if (seen.add(key)) result += clean
    }
    return result
}

internal fun mergeUserProfileUpdates(current: UserProfile, updates: Map<String, Any?>): UserProfile {
    val nextName = if (updates.containsKey("name")) {
        (updates["name"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: current.name
    } else current.name

    val nextDob = if (updates.containsKey("dateOfBirth")) {
        (updates["dateOfBirth"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
    } else current.dateOfBirth

    val nextGender = if (updates.containsKey("gender")) {
        (updates["gender"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
    } else current.gender

    val nextLang = if (updates.containsKey("language")) {
        (updates["language"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: current.language
    } else current.language

    val nextPhoto = if (updates.containsKey("photoURL")) {
        (updates["photoURL"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
    } else current.photoURL

    val nextConditions = if (updates.containsKey("conditions")) {
        normalizeClinicalTags(updates["conditions"] as? Collection<*>)
    } else current.conditions

    val nextAllergies = if (updates.containsKey("allergies")) {
        normalizeClinicalTags(updates["allergies"] as? Collection<*>)
    } else current.allergies

    return current.copy(
        name = nextName,
        dateOfBirth = nextDob,
        gender = nextGender,
        language = nextLang,
        photoURL = nextPhoto,
        conditions = nextConditions,
        allergies = nextAllergies,
    )
}

@Singleton
class DawaRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json,
    private val firebaseClients: FirebaseClients,
    private val apiService: DawaApiService,
    private val prefs: AppPreferences,
    private val alarmManager: NativeAlarmManager,
    private val medicineDao: MedicineDao,
    private val reminderDao: ReminderDao,
    private val doseLogDao: DoseLogDao,
    private val wellnessLogDao: WellnessLogDao,
    private val patientDao: PatientDao,
    private val auditLogDao: ScheduleAuditLogDao,
    private val offlineOpDao: OfflineOpDao,
    private val userProfileDao: UserProfileDao,
    val chatMessageDao: ChatMessageDao,
    private val capacitorMigrator: CapacitorUpgradeMigrator,
    val screenCache: ScreenDataCache,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()
    private val migrationReady = CompletableDeferred<Unit>()
    private var activeListenerUid: String? = null

    private val _isOnline = MutableStateFlow(checkCurrentConnectivity())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _lastSyncError = MutableStateFlow<String?>(null)
    val lastSyncError: StateFlow<String?> = _lastSyncError.asStateFlow()

    private val auth: FirebaseAuth?
        get() = firebaseClients.auth

    private val firestore: FirebaseFirestore?
        get() = firebaseClients.firestore

    private val _currentUserId = MutableStateFlow(auth?.currentUser?.takeIf { it.isEmailVerified }?.uid)
    val currentUserId: StateFlow<String?> = _currentUserId.asStateFlow()

    private val _isEmailVerified = MutableStateFlow(auth?.currentUser?.isEmailVerified ?: false)
    val isEmailVerified: StateFlow<Boolean> = _isEmailVerified.asStateFlow()

    val rawPrefsFlow: Flow<UserPrefsSnapshot> = prefs.prefsFlow

    val prefsFlow: StateFlow<UserPrefsSnapshot> = prefs.prefsFlow
        .stateIn(scope, SharingStarted.Eagerly, UserPrefsSnapshot())

    val medicines: StateFlow<List<Medicine>> = medicineDao.observeAll()
        .map { list -> list.map { it.toModel() } }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val reminders: StateFlow<List<Reminder>> = reminderDao.observeAll()
        .map { list -> list.map { it.toModel(json) } }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val doseLogs: StateFlow<List<DoseLog>> = doseLogDao.observeAll()
        .map { list -> list.map { it.toModel() } }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val wellnessLogs: StateFlow<List<WellnessLog>> = wellnessLogDao.observeAll()
        .map { list -> list.map { it.toModel(json) } }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val patients: StateFlow<List<Patient>> = patientDao.observeAll()
        .map { list -> list.map { it.toModel(json) } }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val scheduleAuditLogs: StateFlow<List<ScheduleAuditLog>> = auditLogDao.observeAll()
        .map { list -> list.map { it.toModel() } }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val pendingOfflineOpsCount: StateFlow<Int> = offlineOpDao.observeCount()
        .stateIn(scope, SharingStarted.Eagerly, 0)

    private val _userProfile = MutableStateFlow<UserProfile?>(null)
    val userProfile: StateFlow<UserProfile?> = _userProfile.asStateFlow()

    private val _smartScheduleSuggestion = MutableStateFlow<SmartScheduleSuggestion?>(null)
    val smartScheduleSuggestion: StateFlow<SmartScheduleSuggestion?> = _smartScheduleSuggestion.asStateFlow()

    private val _streakCelebration = MutableStateFlow<StreakCelebration?>(null)
    val streakCelebration: StateFlow<StreakCelebration?> = _streakCelebration.asStateFlow()

    private val _statusToast = MutableStateFlow<DawaToastNotice?>(null)
    val statusToast: StateFlow<DawaToastNotice?> = _statusToast.asStateFlow()

    fun showStatusToast(notice: DawaToastNotice) {
        _statusToast.value = notice
    }

    fun dismissStatusToast() {
        _statusToast.value = null
    }

    fun dismissSmartSuggestion() {
        _smartScheduleSuggestion.value = null
    }

    suspend fun snoozeReminder(reminder: Reminder, minutes: Int? = null) {
        val resolved = minutes ?: reminder.snoozeMinutes ?: prefsFlow.value.defaultSnoozeMinutes
        val safeMins = resolved.coerceIn(1, 240)
        alarmManager.scheduleSnoozeReminder(reminder, safeMins)
        val nowIso = ScheduleLogic.nowIso()
        val snoozeUntilIso = utcIsoFormat().format(Date(System.currentTimeMillis() + safeMins * 60_000L))
        val uid = activeCloudUid() ?: "local"
        val logId = "nlog-snz-${reminder.id.hashCode()}-${System.currentTimeMillis()}"
        doseLogDao.upsert(
            DoseLogEntity(
                id = logId,
                reminderId = reminder.id,
                medicineId = reminder.medicineId,
                medicineName = reminder.medicineName,
                dose = reminder.dose,
                scheduledTime = nowIso,
                actionTime = nowIso,
                action = "snoozed",
                isSnoozed = true,
                snoozeUntil = snoozeUntilIso,
                patientId = reminder.patientId,
                userId = uid,
                idempotencyKey = logId,
            )
        )
        com.dawainnovation.lens.widget.NextDoseGlanceWidget.requestRefresh(context)
    }

    fun dismissStreakCelebration() {
        _streakCelebration.value = null
    }

    fun activeCloudUid(): String? =
        if (prefsFlow.value.storageMode == StorageMode.CLOUD) {
            _currentUserId.value ?: auth?.currentUser?.takeIf { it.isEmailVerified }?.uid
        } else {
            null
        }

    suspend fun hasPendingOfflineOps(): Boolean = offlineOpDao.getAll().isNotEmpty()

    private fun normalizePatientId(raw: String?): String? =
        raw?.trim()?.takeIf { it.isNotBlank() && it != "null" && it != "undefined" && it != "host" }

    private fun matchesPatientScope(recordPatientId: String?, activePatientId: String?): Boolean {
        val active = normalizePatientId(activePatientId)
        val record = normalizePatientId(recordPatientId)
        return if (active == null) {
            record == null || record == activeCloudUid()
        } else {
            record == active
        }
    }

    private val selectedPatientIdFlow: Flow<String?> = prefsFlow
        .map { it.selectedPatientId }
        .distinctUntilChanged()

    // Scoped selectors matching active patient scope (null = Self)
    val scopedMedicines: StateFlow<List<Medicine>> =
        combine(medicines, selectedPatientIdFlow) { meds, selectedPatientId ->
            meds.filter { matchesPatientScope(it.patientId, selectedPatientId) }
        }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    val scopedReminders: StateFlow<List<Reminder>> =
        combine(reminders, selectedPatientIdFlow) { rems, selectedPatientId ->
            rems.filter { matchesPatientScope(it.patientId, selectedPatientId) }
        }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    val scopedDoseLogs: StateFlow<List<DoseLog>> =
        combine(doseLogs, selectedPatientIdFlow) { logs, selectedPatientId ->
            logs.filter { matchesPatientScope(it.patientId, selectedPatientId) }
        }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    val scopedWellnessLogs: StateFlow<List<WellnessLog>> =
        combine(wellnessLogs, selectedPatientIdFlow) { logs, selectedPatientId ->
            logs.filter { matchesPatientScope(it.patientId, selectedPatientId) }
        }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    private val _currentDayKey = MutableStateFlow(
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    )

    fun refreshCurrentDay() {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        if (_currentDayKey.value != today) {
            _currentDayKey.value = today
        }
    }

    val todayMoodLevel: StateFlow<Int?> =
        combine(scopedWellnessLogs, _currentDayKey) { logs, _ ->
            resolveLatestTodayMood(logs)
        }.stateIn(scope, SharingStarted.Eagerly, null)

    private val snapshotListeners = mutableListOf<ListenerRegistration>()

    init {
        scope.launch {
            try {
                capacitorMigrator.migrateIfNeeded()
            } finally {
                migrationReady.complete(Unit)
            }
        }
        observeNetwork()
        val firebaseAuth = auth
        if (firebaseAuth != null) {
            firebaseAuth.addAuthStateListener { currentAuth ->
                val user = currentAuth.currentUser
                val verified = user?.isEmailVerified == true
                _currentUserId.value = if (verified) user?.uid else null
                _isEmailVerified.value = verified
                scope.launch {
                    migrationReady.await()
                    if (user != null && verified) {
                        startCloudSyncSession(user.uid)
                    } else {
                        DawaTelemetry.updateUserSession(null, "local")
                        detachFirestoreListeners()
                        if (user == null) {
                            _userProfile.value = userProfileDao.getById("local")?.toModel(json)
                        }
                    }
                }
            }
        } else {
            scope.launch {
                migrationReady.await()
                DawaTelemetry.updateUserSession(null, "local")
                _userProfile.value = userProfileDao.getById("local")?.toModel(json)
            }
        }
        scope.launch {
            if (_isOnline.value) {
                runCatching { apiService.warmHealth() }
            }
        }
        scope.launch {
            combine(reminders, doseLogs) { rems, logs -> rems to logs }.collect { (rems, logs) ->
                if (rems.isEmpty() || logs.isEmpty()) return@collect
                val invalidIds = ScheduleLogic.findInvalidMissedLogIds(logs, rems)
                for (id in invalidIds) {
                    runCatching { deleteDoseLog(id) }
                }
            }
        }
        scope.launch {
            userProfile.collect { prof ->
                com.dawainnovation.lens.core.data.prefs.SpecialDayPrefsMirror.saveUserProfile(
                    context = context,
                    firstName = prof?.name?.trim()?.split(" ")?.firstOrNull(),
                    dateOfBirth = prof?.dateOfBirth,
                )
            }
        }
        scope.launch {
            patients.collect { list ->
                com.dawainnovation.lens.core.data.prefs.SpecialDayPrefsMirror.saveFamilyDobs(
                    context = context,
                    members = list.map {
                        com.dawainnovation.lens.core.util.FamilyBirthdayInput(it.id, it.name, it.dateOfBirth)
                    },
                )
            }
        }
    }

    private suspend fun startCloudSyncSession(uid: String) {
        prefs.setStorageMode(StorageMode.CLOUD)
        DawaTelemetry.updateUserSession(uid, "cloud")
        loadUserProfile(uid)
        registerFcmToken(uid)
        syncLocalToCloud()
        flushOfflineQueue()
        attachFirestoreListeners(uid)
        pullFreshCloudSnapshot()
    }

    private fun checkCurrentConnectivity(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        // Do not require NET_CAPABILITY_VALIDATED: emulators, VPNs, and captive networks
        // can have working Firestore/HTTPS traffic while remaining unvalidated.
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun observeNetwork() {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val req = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        cm.registerNetworkCallback(req, object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val nowOnline = checkCurrentConnectivity()
                if (nowOnline) {
                    _isOnline.value = true
                    scope.launch {
                        syncLocalToCloud()
                        flushOfflineQueue()
                        pullFreshCloudSnapshot()
                    }
                }
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                val becameOnline = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                val wasOnline = _isOnline.value
                _isOnline.value = becameOnline
                if (becameOnline && !wasOnline) {
                    scope.launch {
                        syncLocalToCloud()
                        flushOfflineQueue()
                        pullFreshCloudSnapshot()
                    }
                }
            }

            override fun onLost(network: Network) {
                _isOnline.value = checkCurrentConnectivity()
            }
        })
    }

    fun refreshAuthUser() {
        val firebaseAuth = auth ?: return
        scope.launch {
            runCatching { firebaseAuth.currentUser?.reload()?.await() }
            val u = firebaseAuth.currentUser
            val verified = u?.isEmailVerified == true
            _currentUserId.value = if (verified) u?.uid else null
            _isEmailVerified.value = verified
            if (u != null && verified) {
                migrationReady.await()
                startCloudSyncSession(u.uid)
            }
        }
    }

    suspend fun refreshOnForeground() {
        val online = checkCurrentConnectivity()
        _isOnline.value = online
        val uid = activeCloudUid() ?: return
        if (snapshotListeners.isEmpty() || activeListenerUid != uid) {
            attachFirestoreListeners(uid)
        }
        if (online) {
            syncLocalToCloud()
            flushOfflineQueue()
            pullFreshCloudSnapshot()
        }
    }

    suspend fun manualSyncNow(): Boolean {
        val online = checkCurrentConnectivity()
        _isOnline.value = online
        if (!online) {
            _lastSyncError.value = "No internet connection detected."
            return false
        }
        val uid = activeCloudUid() ?: run {
            _lastSyncError.value = "Sign in to sync with the cloud."
            return false
        }
        _isSyncing.value = true
        return try {
            if (snapshotListeners.isEmpty() || activeListenerUid != uid) {
                attachFirestoreListeners(uid)
            }
            syncLocalToCloud()
            flushOfflineQueue()
            val ok = pullFreshCloudSnapshot()
            if (ok) {
                _statusToast.value = DawaToastNotice(
                    title = "Cloud Sync Complete",
                    subtitle = "Your records match the web app and backend.",
                    kind = DawaToastKind.OFFLINE_SYNCED,
                )
            }
            ok
        } finally {
            _isSyncing.value = false
        }
    }

    private suspend fun loadUserProfile(uid: String) {
        userProfileDao.getById(uid)?.let { _userProfile.value = it.toModel(json) }
        val fs = firestore ?: return
        if (!_isOnline.value) return
        runCatching {
            val snap = withTimeout(10_000L) {
                fs.collection("users").document(uid).get().await()
            }
            if (snap.exists()) {
                val prof = snap.toUserProfile(uid)
                _userProfile.value = prof
                userProfileDao.upsert(UserProfileEntity.fromModel(prof, json))
            }
        }.onFailure { Log.w(TAG, "loadUserProfile failed: ${it.message}") }
    }

    private suspend fun registerFcmToken(uid: String) {
        if (!firebaseClients.isAvailable) return
        val fs = firestore ?: return
        runCatching {
            val token = FirebaseMessaging.getInstance().token.await()
            prefs.setFcmToken(token)
            fs.collection("users").document(uid)
                .set(
                    mapOf("fcmToken" to token, "fcmUpdatedAt" to ScheduleLogic.nowIso()),
                    SetOptions.merge(),
                )
                .await()
        }.onFailure { Log.w(TAG, "registerFcmToken failed: ${it.message}") }
    }

    private fun detachFirestoreListeners() {
        snapshotListeners.forEach { runCatching { it.remove() } }
        snapshotListeners.clear()
        activeListenerUid = null
    }

    private fun attachFirestoreListeners(uid: String) {
        val fs = firestore ?: return
        if (activeListenerUid == uid && snapshotListeners.isNotEmpty()) return
        detachFirestoreListeners()
        activeListenerUid = uid

        snapshotListeners += fs.collection("users").document(uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "users listener error: ${err.message}")
                    _lastSyncError.value = "Sync warning: ${err.message}"
                    return@addSnapshotListener
                }
                if (snap == null || !snap.exists()) return@addSnapshotListener
                scope.launch {
                    val prof = snap.toUserProfile(uid)
                    _userProfile.value = prof
                    userProfileDao.upsert(UserProfileEntity.fromModel(prof, json))
                }
            }

        snapshotListeners += fs.collection("medicines")
            .whereEqualTo("userId", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "medicines listener error: ${err.message}")
                    _lastSyncError.value = "Sync warning: ${err.message}"
                    return@addSnapshotListener
                }
                if (snap == null) return@addSnapshotListener
                if (snap.isEmpty && snap.metadata.isFromCache) return@addSnapshotListener
                scope.launch {
                    val items = snap.documents.mapNotNull { it.toMedicine(uid) }
                    reconcileMedicines(uid, items)
                }
            }

        snapshotListeners += fs.collection("reminders")
            .whereEqualTo("userId", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "reminders listener error: ${err.message}")
                    _lastSyncError.value = "Sync warning: ${err.message}"
                    return@addSnapshotListener
                }
                if (snap == null) return@addSnapshotListener
                if (snap.isEmpty && snap.metadata.isFromCache) return@addSnapshotListener
                scope.launch {
                    val items = snap.documents.mapNotNull { it.toReminder(uid) }
                    reconcileReminders(uid, items)
                }
            }

        snapshotListeners += fs.collection("doseLogs")
            .whereEqualTo("userId", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "doseLogs listener error: ${err.message}")
                    _lastSyncError.value = "Sync warning: ${err.message}"
                    return@addSnapshotListener
                }
                if (snap == null) return@addSnapshotListener
                if (snap.isEmpty && snap.metadata.isFromCache) return@addSnapshotListener
                scope.launch {
                    val items = snap.documents.mapNotNull { it.toDoseLog(uid) }
                    reconcileDoseLogs(uid, items)
                }
            }

        snapshotListeners += fs.collection("patients")
            .whereEqualTo("managedBy", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "patients listener error: ${err.message}")
                    _lastSyncError.value = "Sync warning: ${err.message}"
                    return@addSnapshotListener
                }
                if (snap == null) return@addSnapshotListener
                if (snap.isEmpty && snap.metadata.isFromCache) return@addSnapshotListener
                scope.launch {
                    val items = snap.documents.mapNotNull { it.toPatient(uid) }
                    reconcilePatients(uid, items)
                }
            }

        snapshotListeners += fs.collection("wellnessLogs")
            .whereEqualTo("userId", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "wellnessLogs listener error: ${err.message}")
                    _lastSyncError.value = "Sync warning: ${err.message}"
                    return@addSnapshotListener
                }
                if (snap == null) return@addSnapshotListener
                if (snap.isEmpty && snap.metadata.isFromCache) return@addSnapshotListener
                scope.launch {
                    val items = snap.documents.mapNotNull { it.toWellnessLog(uid) }
                    reconcileWellnessLogs(uid, items)
                }
            }

        snapshotListeners += fs.collection("scheduleAuditLogs")
            .whereEqualTo("userId", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "scheduleAuditLogs listener error: ${err.message}")
                    _lastSyncError.value = "Sync warning: ${err.message}"
                    return@addSnapshotListener
                }
                if (snap == null) return@addSnapshotListener
                if (snap.isEmpty && snap.metadata.isFromCache) return@addSnapshotListener
                scope.launch {
                    val items = snap.documents.mapNotNull { it.toScheduleAuditLog(uid) }
                    reconcileScheduleAuditLogs(uid, items)
                }
            }
    }

    // --- Collection Reconciliation (Protects Pending Offline Ops & Applies Remote Deletes) ---

    private suspend fun reconcileMedicines(uid: String, cloudItems: List<Medicine>) {
        val ops = offlineOpDao.getAll().filter { it.collection == "medicines" }
        val pendingDeleteIds = ops.filter { it.type.startsWith("delete-") }.map { it.docId }.toSet()
        val pendingWriteIds = ops.filter { !it.type.startsWith("delete-") }.map { it.docId }.toSet()
        val cloudIds = cloudItems.map { it.id }.toSet()

        medicineDao.getAll()
            .filter { it.userId != "local" && it.id !in cloudIds && it.id !in pendingWriteIds }
            .forEach { medicineDao.deleteById(it.id) }

        val toUpsert = cloudItems.filter { it.id !in pendingDeleteIds && it.id !in pendingWriteIds }
        if (toUpsert.isNotEmpty()) {
            medicineDao.upsertAll(toUpsert.map { MedicineEntity.fromModel(it) })
        }
        rescheduleAlarmsFromDb()
    }

    private suspend fun reconcileReminders(uid: String, cloudItems: List<Reminder>) {
        val ops = offlineOpDao.getAll().filter { it.collection == "reminders" }
        val pendingDeleteIds = ops.filter { it.type.startsWith("delete-") }.map { it.docId }.toSet()
        val pendingWriteIds = ops.filter { !it.type.startsWith("delete-") }.map { it.docId }.toSet()
        val cloudIds = cloudItems.map { it.id }.toSet()

        val deletedIds = reminderDao.getAll()
            .filter { it.userId != "local" && it.id !in cloudIds && it.id !in pendingWriteIds }
            .map { it.id }
        for (delId in deletedIds) {
            reminderDao.deleteById(delId)
            NativeRecurrenceStore.removeReminder(context, delId)
            alarmManager.cancelReminderAlarm(delId)
        }

        val toUpsert = cloudItems.filter { it.id !in pendingDeleteIds && it.id !in pendingWriteIds }
        if (toUpsert.isNotEmpty()) {
            reminderDao.upsertAll(toUpsert.map { ReminderEntity.fromModel(it, json) })
        }

        rescheduleAlarmsFromDb()
    }

    private suspend fun reconcileDoseLogs(uid: String, cloudItems: List<DoseLog>) {
        val ops = offlineOpDao.getAll().filter { it.collection == "doseLogs" }
        val pendingDeleteIds = ops.filter { it.type.startsWith("delete-") }.map { it.docId }.toSet()
        val pendingWriteIds = ops.filter { !it.type.startsWith("delete-") }.map { it.docId }.toSet()
        val cloudIds = cloudItems.map { it.id }.toSet()

        doseLogDao.getAll()
            .filter { it.userId != "local" && it.id !in cloudIds && it.id !in pendingWriteIds }
            .forEach { doseLogDao.deleteById(it.id) }

        val toUpsert = cloudItems.filter { it.id !in pendingDeleteIds && it.id !in pendingWriteIds }
        if (toUpsert.isNotEmpty()) {
            doseLogDao.upsertAll(toUpsert.map { DoseLogEntity.fromModel(it) })
        }
        rescheduleAlarmsFromDb()
    }

    private suspend fun reconcilePatients(uid: String, cloudItems: List<Patient>) {
        val ops = offlineOpDao.getAll().filter { it.collection == "patients" }
        val pendingDeleteIds = ops.filter { it.type.startsWith("delete-") }.map { it.docId }.toSet()
        val pendingWriteIds = ops.filter { !it.type.startsWith("delete-") }.map { it.docId }.toSet()
        val cloudIds = cloudItems.map { it.id }.toSet()

        patientDao.getAll()
            .filter { it.managedBy != "local" && it.id !in cloudIds && it.id !in pendingWriteIds }
            .forEach {
                patientDao.deleteById(it.id)
                if (prefsFlow.value.selectedPatientId == it.id) {
                    prefs.setSelectedPatientId(null)
                }
            }

        val toUpsert = cloudItems.filter { it.id !in pendingDeleteIds && it.id !in pendingWriteIds }
        if (toUpsert.isNotEmpty()) {
            patientDao.upsertAll(toUpsert.map { PatientEntity.fromModel(it, json) })
        }
    }

    private suspend fun reconcileWellnessLogs(uid: String, cloudItems: List<WellnessLog>) {
        val ops = offlineOpDao.getAll().filter { it.collection == "wellnessLogs" }
        val pendingDeleteIds = ops.filter { it.type.startsWith("delete-") }.map { it.docId }.toSet()
        val pendingWriteIds = ops.filter { !it.type.startsWith("delete-") }.map { it.docId }.toSet()
        val cloudIds = cloudItems.map { it.id }.toSet()

        wellnessLogDao.getAll()
            .filter { it.userId != "local" && it.id !in cloudIds && it.id !in pendingWriteIds }
            .forEach { wellnessLogDao.deleteById(it.id) }

        val toUpsert = cloudItems.filter { it.id !in pendingDeleteIds && it.id !in pendingWriteIds }
        if (toUpsert.isNotEmpty()) {
            wellnessLogDao.upsertAll(toUpsert.map { WellnessLogEntity.fromModel(it, json) })
        }
    }

    private suspend fun reconcileScheduleAuditLogs(uid: String, cloudItems: List<ScheduleAuditLog>) {
        val ops = offlineOpDao.getAll().filter { it.collection == "scheduleAuditLogs" }
        val pendingDeleteIds = ops.filter { it.type.startsWith("delete-") }.map { it.docId }.toSet()
        val pendingWriteIds = ops.filter { !it.type.startsWith("delete-") }.map { it.docId }.toSet()
        val cloudIds = cloudItems.map { it.id }.toSet()

        auditLogDao.getAll()
            .filter { it.userId != "local" && it.id !in cloudIds && it.id !in pendingWriteIds }
            .forEach { auditLogDao.deleteById(it.id) }

        val toUpsert = cloudItems.filter { it.id !in pendingDeleteIds && it.id !in pendingWriteIds }
        if (toUpsert.isNotEmpty()) {
            auditLogDao.upsertAll(toUpsert.map { ScheduleAuditLogEntity.fromModel(it) })
        }
    }

    suspend fun pullFreshCloudSnapshot(): Boolean {
        val uid = activeCloudUid() ?: return false
        if (!checkCurrentConnectivity()) {
            _isOnline.value = false
            return false
        }
        _isOnline.value = true

        // Primary: Firestore Source.SERVER (bypasses stale local cache)
        val fs = firestore
        val firestoreOk = if (fs == null) false else runCatching {
            withTimeout(15_000L) {
                val userSnap = fs.collection("users").document(uid).get(Source.SERVER).await()
                if (userSnap.exists()) {
                    val prof = userSnap.toUserProfile(uid)
                    _userProfile.value = prof
                    userProfileDao.upsert(UserProfileEntity.fromModel(prof, json))
                }

                val medsSnap = fs.collection("medicines").whereEqualTo("userId", uid).get(Source.SERVER).await()
                val remsSnap = fs.collection("reminders").whereEqualTo("userId", uid).get(Source.SERVER).await()
                val logsSnap = fs.collection("doseLogs").whereEqualTo("userId", uid).get(Source.SERVER).await()
                val patsSnap = fs.collection("patients").whereEqualTo("managedBy", uid).get(Source.SERVER).await()
                val wellSnap = fs.collection("wellnessLogs").whereEqualTo("userId", uid).get(Source.SERVER).await()
                val auditSnap = fs.collection("scheduleAuditLogs").whereEqualTo("userId", uid).get(Source.SERVER).await()

                reconcilePatients(uid, patsSnap.documents.mapNotNull { it.toPatient(uid) })
                reconcileMedicines(uid, medsSnap.documents.mapNotNull { it.toMedicine(uid) })
                reconcileReminders(uid, remsSnap.documents.mapNotNull { it.toReminder(uid) })
                reconcileDoseLogs(uid, logsSnap.documents.mapNotNull { it.toDoseLog(uid) })
                reconcileWellnessLogs(uid, wellSnap.documents.mapNotNull { it.toWellnessLog(uid) })
                reconcileScheduleAuditLogs(uid, auditSnap.documents.mapNotNull { it.toScheduleAuditLog(uid) })
                prefs.setLastSyncTimestamp(ScheduleLogic.nowIso())
                _lastSyncError.value = null
            }
            true
        }.onFailure {
            Log.w(TAG, "pullFreshCloudSnapshot Firestore SERVER failed, trying backend /sync/snapshot: ${it.message}")
        }.getOrDefault(false)

        if (firestoreOk) return true

        // Secondary: Shared Express backend `/api/v1/sync/snapshot`
        val backendOk = runCatching {
            withTimeout(25_000L) {
                val snap = apiService.getSyncSnapshot()
                (snap["userProfile"] as? JsonObject)?.let { obj ->
                    val prof = obj.toUserProfileFromJson(uid)
                    _userProfile.value = prof
                    userProfileDao.upsert(UserProfileEntity.fromModel(prof, json))
                }
                val pats = (snap["patients"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.toPatientFromJson(uid) }.orEmpty()
                val meds = (snap["medicines"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.toMedicineFromJson(uid) }.orEmpty()
                val rems = (snap["reminders"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.toReminderFromJson(uid) }.orEmpty()
                val logs = (snap["doseLogs"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.toDoseLogFromJson(uid) }.orEmpty()
                val wells = (snap["wellnessLogs"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.toWellnessLogFromJson(uid) }.orEmpty()
                val audits = (snap["scheduleAuditLogs"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.toScheduleAuditLogFromJson(uid) }.orEmpty()

                reconcilePatients(uid, pats)
                reconcileMedicines(uid, meds)
                reconcileReminders(uid, rems)
                reconcileDoseLogs(uid, logs)
                reconcileWellnessLogs(uid, wells)
                reconcileScheduleAuditLogs(uid, audits)
                prefs.setLastSyncTimestamp(ScheduleLogic.nowIso())
                _lastSyncError.value = null
            }
            true
        }.onFailure {
            Log.w(TAG, "pullFreshCloudSnapshot backend fallback failed: ${it.message}")
            _lastSyncError.value = "Sync failed: ${it.message ?: "Unable to reach server"}"
        }.getOrDefault(false)

        return backendOk
    }

    // --- Profile & Settings ---

    suspend fun completeOnboarding(name: String, dateOfBirth: String, gender: String) {
        val cloudUid = activeCloudUid()
        val uid = cloudUid ?: "local"
        val email = auth?.currentUser?.email
        val existing = _userProfile.value ?: userProfileDao.getById(uid)?.toModel(json)
        val prof = UserProfile(
            id = uid,
            name = name.trim(),
            email = email,
            dateOfBirth = dateOfBirth.trim().takeIf { it.isNotEmpty() },
            gender = gender.trim().takeIf { it.isNotEmpty() },
            isProfessional = existing?.isProfessional ?: false,
            language = existing?.language ?: "en",
            photoURL = existing?.photoURL ?: auth?.currentUser?.photoUrl?.toString(),
            allergies = existing?.allergies.orEmpty(),
            conditions = existing?.conditions.orEmpty(),
        )
        _userProfile.value = prof
        userProfileDao.upsert(UserProfileEntity.fromModel(prof, json))
        if (cloudUid != null) {
            val map = buildMap<String, Any?> {
                put("id", cloudUid)
                put("name", prof.name)
                put("email", email)
                put("dateOfBirth", prof.dateOfBirth)
                put("gender", prof.gender)
                put("language", prof.language)
                put("allergies", prof.allergies)
                put("conditions", prof.conditions)
                put("updatedAt", ScheduleLogic.nowIso())
            }.filterValues { it != null }
            syncWriteOrQueue("update-profile", "users", cloudUid, map, cloudUid)
        }
    }

    suspend fun updateUserProfile(updates: Map<String, Any?>) {
        val cloudUid = activeCloudUid()
        val profileId = cloudUid ?: "local"
        val cur = _userProfile.value
            ?: userProfileDao.getById(profileId)?.toModel(json)
            ?: UserProfile(id = profileId, email = auth?.currentUser?.email)
        val merged = mergeUserProfileUpdates(cur, updates).copy(id = profileId)
        _userProfile.value = merged
        userProfileDao.upsert(UserProfileEntity.fromModel(merged, json))

        if (cloudUid != null) {
            val payload = linkedMapOf<String, Any?>(
                "id" to cloudUid,
                "updatedAt" to ScheduleLogic.nowIso(),
            )
            if (updates.containsKey("name")) payload["name"] = merged.name
            if (updates.containsKey("email")) payload["email"] = merged.email
            if (updates.containsKey("dateOfBirth")) payload["dateOfBirth"] = merged.dateOfBirth
            if (updates.containsKey("gender")) payload["gender"] = merged.gender
            if (updates.containsKey("language")) payload["language"] = merged.language
            if (updates.containsKey("photoURL")) payload["photoURL"] = merged.photoURL
            if (updates.containsKey("conditions")) payload["conditions"] = merged.conditions
            if (updates.containsKey("allergies")) payload["allergies"] = merged.allergies
            syncWriteOrQueue("update-profile", "users", cloudUid, payload, cloudUid)
        }
    }

    suspend fun setSelectedPatient(patientId: String?) = prefs.setSelectedPatientId(patientId)
    suspend fun setHasSeenWelcome(seen: Boolean) = prefs.setHasSeenWelcome(seen)
    suspend fun setThemeMode(mode: com.dawainnovation.lens.ui.theme.ThemeMode) = prefs.setThemeMode(mode)
    suspend fun setAdaptiveMoodEnabled(enabled: Boolean) = prefs.setAdaptiveMoodEnabled(enabled)
    suspend fun setIsProfessionalMode(enabled: Boolean) = prefs.setIsProfessionalMode(enabled)
    suspend fun setSoundId(soundId: String) = prefs.setSelectedSoundId(soundId)
    suspend fun setSpecialDayGreetingsEnabled(enabled: Boolean) {
        prefs.setSpecialDayGreetingsEnabled(enabled)
        alarmManager.scheduleEngagementNotifications(reminders.value.any { it.enabled })
    }
    suspend fun setSpecialDayCalendarSyncEnabled(enabled: Boolean) {
        prefs.setSpecialDayCalendarSyncEnabled(enabled)
        alarmManager.scheduleEngagementNotifications(reminders.value.any { it.enabled })
    }
    suspend fun setSpecialDayRegion(regionCode: String) {
        prefs.setSpecialDayRegion(regionCode)
        alarmManager.scheduleEngagementNotifications(reminders.value.any { it.enabled })
    }

    suspend fun switchStorageMode(mode: StorageMode) {
        prefs.setStorageMode(mode)
        if (mode == StorageMode.LOCAL) {
            detachFirestoreListeners()
            _userProfile.value = userProfileDao.getById("local")?.toModel(json)
        } else {
            activeCloudUid()?.let {
                syncLocalToCloud()
                flushOfflineQueue()
                attachFirestoreListeners(it)
                pullFreshCloudSnapshot()
            }
        }
    }

    // --- Medicines ---

    suspend fun addMedicine(med: Medicine, emitToast: Boolean = true): Medicine {
        val cloudUid = activeCloudUid()
        val uid = cloudUid ?: "local"
        val id = med.id.ifBlank { "lmed-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(6)}" }
        val patientId = normalizePatientId(med.patientId ?: prefsFlow.value.selectedPatientId)
        val item = med.copy(
            id = id,
            userId = uid,
            patientId = patientId,
            addedAt = med.addedAt.ifBlank { ScheduleLogic.nowIso() },
        )
        medicineDao.upsert(MedicineEntity.fromModel(item))
        if (emitToast) {
            _statusToast.value = DawaToastNotice(
                title = "Saved to Cabinet",
                subtitle = "${item.name} added to your prescription cabinet.",
                kind = DawaToastKind.CABINET_SAVED,
            )
        }

        if (cloudUid != null) {
            val map = medicineToFirestoreMap(item, cloudUid)
            syncWriteOrQueue("add-medicine", "medicines", id, map, cloudUid)
        }
        return item
    }

    suspend fun updateMedicine(medicine: Medicine) {
        val cloudUid = activeCloudUid()
        val effPatientId = normalizePatientId(medicine.patientId)
        val updated = medicine.copy(
            userId = cloudUid ?: medicine.userId ?: "local",
            patientId = effPatientId,
            updatedAt = ScheduleLogic.nowIso(),
        )
        medicineDao.upsert(MedicineEntity.fromModel(updated))
        rescheduleAlarmsFromDb()
        if (cloudUid != null) {
            val map = medicineToFirestoreMap(updated, cloudUid)
            syncWriteOrQueue("update-medicine", "medicines", updated.id, map, cloudUid)
        }
    }

    suspend fun deleteMedicine(id: String) {
        // Cascade-delete associated reminders (matches Web AppContext.tsx)
        val linkedReminders = reminderDao.getAll().filter { it.medicineId == id }
        for (rem in linkedReminders) {
            deleteReminder(rem.id)
        }
        medicineDao.deleteById(id)
        val cloudUid = activeCloudUid() ?: return
        syncDeleteOrQueue("delete-medicine", "medicines", id, cloudUid)
    }

    private fun medicineToFirestoreMap(item: Medicine, uid: String): Map<String, Any?> = linkedMapOf(
        "id" to item.id,
        "userId" to uid,
        "name" to item.name,
        "genericName" to item.genericName,
        "dosage" to item.dosage,
        "form" to item.form,
        "totalQuantity" to item.totalQuantity,
        "currentQuantity" to item.currentQuantity,
        "dosagePerDose" to item.dosagePerDose,
        "frequencyPerDay" to item.frequencyPerDay,
        "unit" to item.unit,
        "notes" to item.notes,
        "rxcui" to item.rxcui,
        "expiryDate" to item.expiryDate,
        "batchNumber" to item.batchNumber,
        "imageUrl" to item.imageUrl,
        "color" to item.color,
        "icon" to item.icon,
        "patientId" to normalizePatientId(item.patientId),
        "addedAt" to item.addedAt.ifBlank { ScheduleLogic.nowIso() },
        "updatedAt" to (item.updatedAt ?: ScheduleLogic.nowIso()),
        "isConflict" to item.isConflict,
    )

    // --- Reminders ---

    suspend fun addReminder(rem: Reminder): Reminder {
        val cloudUid = activeCloudUid()
        val uid = cloudUid ?: "local"
        val id = rem.id.ifBlank { "lrem-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(6)}" }
        val effPatientId = normalizePatientId(rem.patientId ?: prefsFlow.value.selectedPatientId)
        val effPatientName = rem.patientName ?: patients.value.find { it.id == effPatientId }?.name
        val item = rem.copy(
            id = id,
            patientId = effPatientId,
            patientName = effPatientName,
            userId = uid,
            createdAt = rem.createdAt.ifBlank { ScheduleLogic.nowIso() },
        )
        reminderDao.upsert(ReminderEntity.fromModel(item, json))
        rescheduleAlarmsFromDb()

        if (cloudUid != null) {
            val map = reminderToFirestoreMap(item, cloudUid)
            syncWriteOrQueue("add-reminder", "reminders", id, map, cloudUid)
        }
        return item
    }

    suspend fun updateReminder(rem: Reminder) {
        val cloudUid = activeCloudUid()
        val effPatientId = normalizePatientId(rem.patientId)
        val updated = rem.copy(
            userId = cloudUid ?: rem.userId ?: "local",
            patientId = effPatientId,
            updatedAt = ScheduleLogic.nowIso(),
        )
        reminderDao.upsert(ReminderEntity.fromModel(updated, json))
        rescheduleAlarmsFromDb()

        if (cloudUid != null) {
            val map = reminderToFirestoreMap(updated, cloudUid)
            syncWriteOrQueue("update-reminder", "reminders", updated.id, map, cloudUid)
        }
    }

    suspend fun deleteReminder(id: String) {
        reminderDao.deleteById(id)
        NativeRecurrenceStore.removeReminder(context, id)
        alarmManager.cancelReminderAlarm(id)
        rescheduleAlarmsFromDb()

        val cloudUid = activeCloudUid() ?: return
        syncDeleteOrQueue("delete-reminder", "reminders", id, cloudUid)
    }

    private fun reminderToFirestoreMap(item: Reminder, uid: String): Map<String, Any?> = linkedMapOf(
        "id" to item.id,
        "userId" to uid,
        "medicineId" to item.medicineId,
        "medicineName" to item.medicineName,
        "dose" to item.dose,
        "time" to item.time,
        "repeatSchedule" to item.repeatSchedule,
        "repeatDays" to item.repeatDays,
        "startDate" to item.startDate,
        "endDate" to item.endDate,
        "intervalDays" to item.intervalDays,
        "cycleOnDays" to item.cycleOnDays,
        "cycleOffDays" to item.cycleOffDays,
        "cycleStartDate" to item.cycleStartDate,
        "prnMaxDailyDoses" to item.prnMaxDailyDoses,
        "prnMinIntervalHours" to item.prnMinIntervalHours,
        "mealTiming" to item.mealTiming,
        "customChimeId" to item.customChimeId,
        "snoozeMinutes" to item.snoozeMinutes,
        "notes" to item.notes,
        "enabled" to item.enabled,
        "color" to item.color,
        "icon" to item.icon,
        "patientId" to normalizePatientId(item.patientId),
        "patientName" to item.patientName,
        "createdAt" to item.createdAt.ifBlank { ScheduleLogic.nowIso() },
        "updatedAt" to (item.updatedAt ?: ScheduleLogic.nowIso()),
    )

    private suspend fun rescheduleAlarmsFromDb(): List<Reminder> {
        val allRems = reminderDao.getAll().map { it.toModel(json) }
        val allMeds = medicineDao.getAll().map { it.toModel() }
        val allLogs = doseLogDao.getAll().map { it.toModel() }
        alarmManager.scheduleAllReminders(allRems, allMeds, allLogs)
        com.dawainnovation.lens.widget.NextDoseGlanceWidget.requestRefresh(context)
        return allRems
    }

    suspend fun rescheduleAllPersistedAlarms(): Boolean {
        com.dawainnovation.lens.adherence.AlarmReceiver.ensureChannels(context)
        rescheduleAlarmsFromDb()
        return NativeRecurrenceStore.getReminders(context).any { it.enabled }
    }

    // --- Dose Logging + Dynamic Schedule Shifting + Stock Decrement ---

    suspend fun logDose(
        reminderId: String,
        medicineName: String,
        dose: String,
        scheduledTime: String,
        action: String,
        patientId: String? = null,
    ): DoseLog {
        val cloudUid = activeCloudUid()
        val uid = cloudUid ?: "local"
        val reminder = reminders.value.find { it.id == reminderId }
        val effPatientId = normalizePatientId(patientId ?: reminder?.patientId ?: prefsFlow.value.selectedPatientId)
        val nowIso = ScheduleLogic.nowIso()
        val logId = "llog-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(6)}"

        val matchedMed = reminder?.medicineId?.takeIf { it.isNotBlank() }?.let { medId ->
            medicines.value.find { it.id == medId }
        } ?: medicines.value.find {
            normalizePatientId(it.patientId) == effPatientId &&
                it.name.equals(medicineName, ignoreCase = true)
        } ?: medicines.value.find {
            it.name.equals(medicineName, ignoreCase = true)
        }
        var updatedMedForRefillCheck: Medicine? = null
        var entry = DoseLog(
            id = logId,
            reminderId = reminderId,
            medicineId = reminder?.medicineId ?: matchedMed?.id,
            medicineName = medicineName,
            dose = dose,
            scheduledTime = scheduledTime,
            actionTime = nowIso,
            action = action,
            isSnoozed = action == "snoozed",
            patientId = effPatientId,
            userId = uid,
            idempotencyKey = logId,
        )
        doseLogDao.upsert(DoseLogEntity.fromModel(entry))

        if (action == "taken") {
            _statusToast.value = DawaToastNotice(
                title = "Dose Logged",
                subtitle = "$medicineName${if (dose.isNotBlank()) " · $dose" else ""} marked as taken.",
                kind = DawaToastKind.DOSE_LOGGED,
            )
        }

        // Unified authoritative backend command when online (matches Web AppContext.tsx)
        var syncedViaServer = false
        if (cloudUid != null && checkCurrentConnectivity()) {
            val payload = buildJsonObject {
                put("id", entry.id)
                put("userId", cloudUid)
                put("medicineName", entry.medicineName)
                put("action", entry.action)
                put("actionTime", entry.actionTime)
                put("dose", entry.dose)
                entry.medicineId?.let { put("medicineId", it) }
                if (entry.reminderId.isNotBlank()) put("reminderId", entry.reminderId)
                if (entry.scheduledTime.isNotBlank()) put("scheduledTime", entry.scheduledTime)
                if (entry.patientId != null) put("patientId", entry.patientId) else put("patientId", JsonNull)
                put("idempotencyKey", entry.id)
                put("isSnoozed", entry.isSnoozed ?: false)
            }
            val serverRes = runCatching {
                withTimeout(12_000L) { apiService.createDoseLog(payload) }
            }.onFailure { err ->
                Log.w(TAG, "apiService.createDoseLog failed, using Firestore fallback: ${err.message}")
            }.getOrNull()

            if (serverRes != null) {
                syncedViaServer = true
                val serverSched = serverRes["scheduledTime"]?.let {
                    if (it is JsonPrimitive && it.isString) it.content else null
                }
                if (!serverSched.isNullOrBlank() && serverSched != entry.scheduledTime) {
                    entry = entry.copy(scheduledTime = serverSched)
                    doseLogDao.upsert(DoseLogEntity.fromModel(entry))
                }
                val newQty = serverRes["newQuantity"]?.let {
                    if (it is JsonPrimitive) it.doubleOrNull else null
                }
                if (newQty != null && matchedMed != null) {
                    val updatedMed = matchedMed.copy(currentQuantity = newQty, updatedAt = ScheduleLogic.nowIso())
                    medicineDao.upsert(MedicineEntity.fromModel(updatedMed))
                    updatedMedForRefillCheck = updatedMed
                }
                val adjObj = serverRes["adjustedSchedule"] as? JsonObject
                if (adjObj != null && reminder != null) {
                    val adjTime = adjObj["adjustedTime"]?.let {
                        if (it is JsonPrimitive && it.isString) it.content else null
                    }
                    val offsetMins = adjObj["timeOffsetMinutes"]?.let {
                        if (it is JsonPrimitive) it.intOrNull else null
                    } ?: 0
                    if (!adjTime.isNullOrBlank()) {
                        reminderDao.upsert(
                            ReminderEntity.fromModel(
                                reminder.copy(time = adjTime, updatedAt = ScheduleLogic.nowIso()),
                                json,
                            )
                        )
                        val newSlots = ScheduleLogic.parseReminderTimes(adjTime)
                        val origTime = adjObj["originalTime"]?.let {
                            if (it is JsonPrimitive && it.isString) it.content else reminder.time
                        } ?: reminder.time
                        val schedDate = ScheduleLogic.parseIsoToDate(scheduledTime)
                        val slotIdx = if (schedDate != null) {
                            ScheduleLogic.findSlotIndexForTime(ScheduleLogic.parseReminderTimes(origTime), schedDate).coerceAtLeast(0)
                        } else 0
                        val nextSlot = newSlots.getOrElse((slotIdx + 1) % newSlots.size) { newSlots.firstOrNull() ?: adjTime }
                        alarmManager.scheduleAdjustmentNotification(
                            medicineName = reminder.medicineName,
                            nextDoseTime = nextSlot,
                            absDiffMinutes = kotlin.math.abs(offsetMins),
                            direction = if (offsetMins < 0) "earlier" else "later",
                            hasSubsequentSlots = newSlots.size > 1,
                        )
                    }
                }
                prefs.setLastSyncTimestamp(ScheduleLogic.nowIso())
            }
        }

        if (!syncedViaServer && action == "taken") {
            // 1. Offline / fallback stock decrement
            if (matchedMed != null && matchedMed.currentQuantity != null) {
                val nextQty = (matchedMed.currentQuantity - (matchedMed.dosagePerDose ?: 1.0)).coerceAtLeast(0.0)
                val updatedMed = matchedMed.copy(currentQuantity = nextQty)
                updateMedicine(updatedMed)
                updatedMedForRefillCheck = updatedMed
            }

            // 2. Offline / fallback dynamic schedule shifting
            if (reminder != null && reminder.repeatSchedule != "once") {
                val schedDate = ScheduleLogic.parseIsoToDate(scheduledTime)
                val actualDate = Date()
                if (schedDate != null) {
                    val diffMins = kotlin.math.round((actualDate.time - schedDate.time) / 60_000.0).toInt()
                    if (kotlin.math.abs(diffMins) >= 1) {
                        val slots = ScheduleLogic.parseReminderTimes(reminder.time)
                        val slotIdx = ScheduleLogic.findSlotIndexForTime(slots, schedDate)
                        if (slotIdx >= 0) {
                            val shift = ScheduleLogic.calculateDynamicSchedule(slots, slotIdx, actualDate)
                            if (shift.hasChanges) {
                                val originalTime = reminder.time
                                updateReminder(reminder.copy(time = shift.newTimeStr))

                                val shiftedCal = java.util.Calendar.getInstance().apply {
                                    time = actualDate
                                    set(java.util.Calendar.SECOND, 0)
                                    set(java.util.Calendar.MILLISECOND, 0)
                                }
                                val newSchedIso = utcIsoFormat().format(shiftedCal.time)
                                entry = entry.copy(scheduledTime = newSchedIso)
                                doseLogDao.upsert(DoseLogEntity.fromModel(entry))

                                val nextSlot = shift.newTimes[(slotIdx + 1) % shift.newTimes.size]
                                alarmManager.scheduleAdjustmentNotification(
                                    medicineName = reminder.medicineName,
                                    nextDoseTime = nextSlot,
                                    absDiffMinutes = kotlin.math.abs(diffMins),
                                    direction = if (diffMins < 0) "earlier" else "later",
                                    hasSubsequentSlots = shift.newTimes.size > 1,
                                )
                                val audit = ScheduleAuditLog(
                                    id = "audit-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(5)}",
                                    reminderId = reminder.id,
                                    medicineName = reminder.medicineName,
                                    originalTime = originalTime,
                                    adjustedTime = shift.newTimeStr,
                                    actionTime = nowIso,
                                    triggerEvent = if (diffMins < 0) "early-dose" else "late-dose",
                                    timeOffsetMinutes = diffMins,
                                    userId = uid,
                                    patientId = effPatientId,
                                )
                                auditLogDao.upsert(ScheduleAuditLogEntity.fromModel(audit))
                                if (cloudUid != null) {
                                    val auditMap = linkedMapOf<String, Any?>(
                                        "id" to audit.id,
                                        "reminderId" to audit.reminderId,
                                        "medicineName" to audit.medicineName,
                                        "originalTime" to audit.originalTime,
                                        "adjustedTime" to audit.adjustedTime,
                                        "actionTime" to audit.actionTime,
                                        "triggerEvent" to audit.triggerEvent,
                                        "timeOffsetMinutes" to audit.timeOffsetMinutes,
                                        "userId" to cloudUid,
                                        "patientId" to effPatientId,
                                        "createdAt" to nowIso,
                                    )
                                    syncWriteOrQueue("add-schedule-audit", "scheduleAuditLogs", audit.id, auditMap, cloudUid)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Check refill status strictly from dosage-based days remaining (matches Web AppContext.tsx)
        if (action == "taken" && updatedMedForRefillCheck != null) {
            val medForCheck = updatedMedForRefillCheck!!
            val allRemsNow = reminderDao.getAll().map { it.toModel(json) }
            val refillStatus = ScheduleLogic.calculateRefillStatus(medForCheck, allRemsNow)
            val unitLabel = medForCheck.unit?.takeIf { it.isNotBlank() } ?: "units"
            val qtyStr = medForCheck.currentQuantity?.let { q ->
                if (q % 1.0 == 0.0) q.toInt().toString() else q.toString()
            } ?: "0"
            if (refillStatus != null) {
                when {
                    refillStatus.isOutOfStock -> {
                        _statusToast.value = DawaToastNotice(
                            title = "⛔ Out of Stock — ${medForCheck.name}",
                            subtitle = "0 $unitLabel remaining. Open Med Vault to refill now.",
                            kind = DawaToastKind.REFILL_ALERT,
                            durationMillis = 4_500L,
                        )
                    }
                    refillStatus.isLow -> {
                        _statusToast.value = DawaToastNotice(
                            title = "🚨 Refill Immediately — ${medForCheck.name}",
                            subtitle = "Only ~${refillStatus.daysRemaining} day${if (refillStatus.daysRemaining != 1) "s" else ""} left ($qtyStr $unitLabel). Open Med Vault to refill.",
                            kind = DawaToastKind.REFILL_ALERT,
                            durationMillis = 4_500L,
                        )
                    }
                    refillStatus.isWarning -> {
                        _statusToast.value = DawaToastNotice(
                            title = "⚠️ Refill Soon — ${medForCheck.name}",
                            subtitle = "Only ~${refillStatus.daysRemaining} day${if (refillStatus.daysRemaining != 1) "s" else ""} left ($qtyStr $unitLabel). Open Med Vault to refill.",
                            kind = DawaToastKind.REFILL_ALERT,
                            durationMillis = 4_000L,
                        )
                    }
                }
            }
        }

        if (action in listOf("taken", "skipped")) {
            rescheduleAlarmsFromDb()
        }

        if (reminder != null && reminder.repeatSchedule == "once" && action in listOf("taken", "skipped", "missed")) {
            deleteReminder(reminder.id)
        }
        if (action == "taken") {
            alarmManager.firePostDoseEncouragement(medicineName)
            if (reminder != null && reminder.repeatSchedule != "once") {
                evaluateSmartScheduleSuggestion(reminder)
            }
            evaluateStreakMilestone(effPatientId)
        } else if (action == "skipped") {
            alarmManager.fireSkipDoseMotivation(medicineName)
        }

        if (cloudUid != null && !syncedViaServer) {
            val map = linkedMapOf<String, Any?>(
                "id" to entry.id,
                "reminderId" to entry.reminderId,
                "medicineId" to entry.medicineId,
                "medicineName" to entry.medicineName,
                "dose" to entry.dose,
                "scheduledTime" to entry.scheduledTime,
                "actionTime" to entry.actionTime,
                "action" to entry.action,
                "isSnoozed" to entry.isSnoozed,
                "snoozeUntil" to entry.snoozeUntil,
                "patientId" to entry.patientId,
                "userId" to cloudUid,
                "idempotencyKey" to entry.idempotencyKey,
            )
            syncWriteOrQueue("add-dose-log", "doseLogs", logId, map, cloudUid)
        }
        return entry
    }

    suspend fun deleteDoseLog(id: String) {
        val existing = doseLogDao.getAll().find { it.id == id }
        doseLogDao.deleteById(id)
        // Restore deducted cabinet stock when undoing a "taken" dose
        if (existing != null && existing.action == "taken") {
            val med = existing.medicineId?.takeIf { it.isNotBlank() }?.let { medicineDao.getById(it) }
                ?: medicineDao.getAll().find {
                    normalizePatientId(it.patientId) == normalizePatientId(existing.patientId) &&
                        it.name.equals(existing.medicineName, ignoreCase = true)
                }
            if (med?.currentQuantity != null) {
                val delta = (med.dosagePerDose ?: 1.0).coerceAtLeast(0.0)
                val restoredRaw = med.currentQuantity + delta
                val restored = if (med.totalQuantity != null && med.totalQuantity > 0.0) {
                    restoredRaw.coerceAtMost(med.totalQuantity)
                } else {
                    restoredRaw
                }
                if (restored != med.currentQuantity) {
                    updateMedicine(med.toModel().copy(currentQuantity = restored))
                }
            }
        }
        rescheduleAlarmsFromDb()
        val cloudUid = activeCloudUid() ?: return
        syncDeleteOrQueue("delete-dose-log", "doseLogs", id, cloudUid)
    }

    suspend fun recoverMissedDose(
        reminder: Reminder,
        missedLogId: String,
        scheduledTime: String,
    ): DoseLog {
        deleteDoseLog(missedLogId)
        return logDose(
            reminderId = reminder.id,
            medicineName = reminder.medicineName,
            dose = reminder.dose,
            scheduledTime = scheduledTime,
            action = "taken",
            patientId = reminder.patientId,
        )
    }

    // --- Wellness Logs ---

    suspend fun addWellnessLog(log: WellnessLog): WellnessLog {
        val cloudUid = activeCloudUid()
        val uid = cloudUid ?: "local"
        val id = log.id.ifBlank { "lwell-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(5)}" }
        val effPatientId = normalizePatientId(log.patientId ?: prefsFlow.value.selectedPatientId)
        val effType = log.type.takeIf { it in listOf("food", "symptom", "mood") } ?: "symptom"
        val item = log.copy(
            id = id,
            type = effType,
            userId = uid,
            patientId = effPatientId,
            timestamp = log.timestamp.ifBlank { ScheduleLogic.nowIso() },
        )
        wellnessLogDao.upsert(WellnessLogEntity.fromModel(item, json))
        refreshCurrentDay()

        if (cloudUid != null) {
            val nestedData = LinkedHashMap<String, Any?>()
            item.data?.forEach { (k, v) ->
                val converted = jsonElementToAny(v)
                if (converted != null) nestedData[k] = converted
            }
            item.mood?.let { nestedData["mood"] = it }
            item.energy?.let { nestedData["energy"] = it }
            item.symptoms?.let { nestedData["symptoms"] = it }

            val map = buildMap<String, Any?> {
                put("id", item.id)
                put("type", item.type)
                put("timestamp", item.timestamp)
                put("date", item.date)
                put("mood", item.mood)
                put("energy", item.energy)
                put("symptoms", item.symptoms)
                put("notes", item.notes)
                if (nestedData.isNotEmpty()) put("data", nestedData)
                put("patientId", item.patientId)
                put("userId", cloudUid)
                put("createdAt", item.createdAt ?: item.timestamp)
            }.filterValues { it != null }
            syncWriteOrQueue("add-wellness-log", "wellnessLogs", id, map, cloudUid)
        }
        return item
    }

    suspend fun deleteWellnessLog(id: String) {
        wellnessLogDao.deleteById(id)
        val cloudUid = activeCloudUid() ?: return
        syncDeleteOrQueue("delete-wellness-log", "wellnessLogs", id, cloudUid)
    }

    // --- Patients ---

    suspend fun addPatient(p: Patient): Patient {
        val cloudUid = activeCloudUid()
        val uid = cloudUid ?: "local"
        val id = p.id.ifBlank { "lpat-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(6)}" }
        val item = p.copy(
            id = id,
            managedBy = uid,
            createdAt = p.createdAt.ifBlank { ScheduleLogic.nowIso() },
        )
        patientDao.upsert(PatientEntity.fromModel(item, json))
        if (cloudUid != null) {
            val map = patientToFirestoreMap(item, cloudUid)
            syncWriteOrQueue("add-patient", "patients", id, map, cloudUid)
        }
        return item
    }

    suspend fun updatePatient(p: Patient) {
        val cloudUid = activeCloudUid()
        val updated = p.copy(
            managedBy = cloudUid ?: p.managedBy,
            updatedAt = ScheduleLogic.nowIso(),
        )
        patientDao.upsert(PatientEntity.fromModel(updated, json))
        if (cloudUid != null) {
            val map = patientToFirestoreMap(updated, cloudUid)
            syncWriteOrQueue("update-patient", "patients", updated.id, map, cloudUid)
        }
    }

    suspend fun deletePatient(id: String) {
        // Cascade-delete patient-owned records (matches Web AppContext.tsx)
        val relatedMeds = medicineDao.getAll().filter { it.patientId == id }
        val relatedRems = reminderDao.getAll().filter { it.patientId == id }
        val relatedLogs = doseLogDao.getAll().filter { it.patientId == id }
        val relatedWell = wellnessLogDao.getAll().filter { it.patientId == id }

        for (med in relatedMeds) deleteMedicine(med.id)
        for (rem in relatedRems) deleteReminder(rem.id)
        for (log in relatedLogs) deleteDoseLog(log.id)
        for (well in relatedWell) deleteWellnessLog(well.id)

        patientDao.deleteById(id)
        if (prefsFlow.value.selectedPatientId == id) {
            prefs.setSelectedPatientId(null)
        }
        val cloudUid = activeCloudUid() ?: return
        syncDeleteOrQueue("delete-patient", "patients", id, cloudUid)
    }

    private fun patientToFirestoreMap(item: Patient, uid: String): Map<String, Any?> = linkedMapOf(
        "id" to item.id,
        "managedBy" to uid,
        "name" to item.name,
        "age" to item.age,
        "dateOfBirth" to item.dateOfBirth,
        "gender" to item.gender,
        "weight" to item.weight,
        "relation" to item.relation,
        "type" to item.type,
        "conditions" to item.conditions,
        "allergies" to item.allergies,
        "bloodType" to item.bloodType,
        "color" to item.color,
        "notes" to item.notes,
        "createdAt" to item.createdAt.ifBlank { ScheduleLogic.nowIso() },
        "updatedAt" to (item.updatedAt ?: ScheduleLogic.nowIso()),
    )

    // --- Cloud Sync Helpers (Compaction, Timeouts, Backend Fallback on PERMISSION_DENIED) ---

    private suspend fun tryBackendFallbackWrite(
        opType: String,
        collectionName: String,
        docId: String,
        data: Map<String, Any?>,
        uid: String,
    ): Result<Unit> = runCatching {
        val payload = mapToJsonObject(data)
        withTimeout(15_000L) {
            when (collectionName) {
                "medicines" -> {
                    if (opType.startsWith("add-")) apiService.createMedicine(payload)
                    else apiService.updateMedicine(docId, payload)
                }
                "reminders" -> {
                    if (opType.startsWith("add-")) apiService.createReminder(payload)
                    else apiService.updateReminder(docId, payload)
                }
                "patients" -> {
                    if (opType.startsWith("add-")) apiService.createPatient(payload)
                    else apiService.updatePatient(docId, payload)
                }
                "doseLogs" -> {
                    apiService.createDoseLog(payload)
                }
                "wellnessLogs" -> {
                    apiService.createWellnessLog(payload)
                }
                "users" -> {
                    val userPayload = JsonObject(payload + ("uid" to JsonPrimitive(uid)))
                    apiService.upsertUser(userPayload)
                }
                else -> throw UnsupportedOperationException("No backend fallback for $collectionName")
            }
        }
        Unit
    }

    private suspend fun tryBackendFallbackDelete(
        collectionName: String,
        docId: String,
    ): Result<Unit> = runCatching {
        withTimeout(15_000L) {
            when (collectionName) {
                "medicines" -> apiService.deleteMedicine(docId)
                "reminders" -> apiService.deleteReminder(docId)
                "patients" -> apiService.deletePatient(docId)
                "doseLogs" -> apiService.deleteDoseLog(docId)
                "wellnessLogs" -> apiService.deleteWellnessLog(docId)
                else -> throw UnsupportedOperationException("No backend delete fallback for $collectionName")
            }
        }
        Unit
    }

    private suspend fun syncWriteOrQueue(
        opType: String,
        collectionName: String,
        docId: String,
        data: Map<String, Any?>,
        uid: String,
    ) {
        val fs = firestore
        if (fs != null && checkCurrentConnectivity()) {
            _isOnline.value = true
            var permissionDenied = false
            val ok = runCatching {
                withTimeout(10_000L) {
                    fs.collection(collectionName).document(docId)
                        .set(data, SetOptions.merge())
                        .await()
                }
                true
            }.onFailure { err ->
                if (err is FirebaseFirestoreException && err.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    permissionDenied = true
                }
                Log.w(TAG, "Write $collectionName/$docId failed: ${err.message}")
            }.getOrDefault(false)
            if (ok) {
                prefs.setLastSyncTimestamp(ScheduleLogic.nowIso())
                _lastSyncError.value = null
                return
            }
            if (permissionDenied) {
                val fallback = tryBackendFallbackWrite(opType, collectionName, docId, data, uid)
                if (fallback.isSuccess) {
                    prefs.setLastSyncTimestamp(ScheduleLogic.nowIso())
                    _lastSyncError.value = null
                    return
                }
                val err = fallback.exceptionOrNull()
                if (err is HttpException && err.code() in 400..499) {
                    _lastSyncError.value = "Server rejected $collectionName update (${err.code()})."
                    Log.e(TAG, "Permanent 4xx rejecting $collectionName/$docId: ${err.message}")
                    return
                }
            }
        } else {
            _isOnline.value = false
        }

        val jsonObj = mapToJsonObject(data)
        enqueueCompactedOp(
            opType = opType,
            collectionName = collectionName,
            docId = docId,
            dataJson = json.encodeToString(jsonObj),
            uid = uid,
        )
        CloudSyncWorker.enqueueOnReconnect(context)
    }

    private suspend fun syncDeleteOrQueue(
        opType: String,
        collectionName: String,
        docId: String,
        uid: String,
    ) {
        val fs = firestore
        if (fs != null && checkCurrentConnectivity()) {
            _isOnline.value = true
            var permissionDenied = false
            val ok = runCatching {
                withTimeout(10_000L) {
                    fs.collection(collectionName).document(docId).delete().await()
                }
                true
            }.recover { err ->
                if (err is FirebaseFirestoreException && err.code == FirebaseFirestoreException.Code.NOT_FOUND) {
                    true
                } else {
                    if (err is FirebaseFirestoreException && err.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        permissionDenied = true
                    }
                    Log.w(TAG, "Delete $collectionName/$docId failed: ${err.message}")
                    false
                }
            }.getOrDefault(false)
            if (ok) {
                prefs.setLastSyncTimestamp(ScheduleLogic.nowIso())
                _lastSyncError.value = null
                return
            }
            if (permissionDenied) {
                val fallback = tryBackendFallbackDelete(collectionName, docId)
                if (fallback.isSuccess) {
                    prefs.setLastSyncTimestamp(ScheduleLogic.nowIso())
                    _lastSyncError.value = null
                    return
                }
                val err = fallback.exceptionOrNull()
                if (err is HttpException && err.code() in 400..499) {
                    _lastSyncError.value = "Server rejected $collectionName delete (${err.code()})."
                    return
                }
            }
        } else {
            _isOnline.value = false
        }

        enqueueCompactedOp(
            opType = opType,
            collectionName = collectionName,
            docId = docId,
            dataJson = null,
            uid = uid,
        )
        CloudSyncWorker.enqueueOnReconnect(context)
    }

    private suspend fun enqueueCompactedOp(
        opType: String,
        collectionName: String,
        docId: String,
        dataJson: String?,
        uid: String,
    ) {
        val existing = offlineOpDao.getByCollectionAndDocId(collectionName, docId)
        val existingAdd = existing.firstOrNull { it.type.startsWith("add-") }

        if (opType.startsWith("delete-")) {
            offlineOpDao.deleteByCollectionAndDocId(collectionName, docId)
            if (existingAdd != null) {
                // Created & deleted offline before ever syncing — nothing to send to Firestore!
                return
            }
            offlineOpDao.upsert(
                OfflineOpEntity(
                    id = "op-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(5)}",
                    type = opType,
                    collection = collectionName,
                    docId = docId,
                    dataJson = null,
                    userId = uid,
                )
            )
            return
        }

        if (opType.startsWith("update-") && existingAdd != null && dataJson != null) {
            val baseObj = existingAdd.dataJson?.let {
                runCatching { json.parseToJsonElement(it) as? JsonObject }.getOrNull()
            } ?: JsonObject(emptyMap())
            val patchObj = runCatching { json.parseToJsonElement(dataJson) as? JsonObject }.getOrNull()
                ?: JsonObject(emptyMap())
            val mergedObj = JsonObject(baseObj + patchObj)
            offlineOpDao.upsert(
                existingAdd.copy(
                    dataJson = json.encodeToString(mergedObj),
                    userId = uid,
                    createdAt = System.currentTimeMillis(),
                )
            )
            return
        }

        if (opType.startsWith("update-") && existing.isNotEmpty() && dataJson != null) {
            val existingUpdate = existing.lastOrNull { it.type.startsWith("update-") }
            if (existingUpdate != null) {
                val baseObj = existingUpdate.dataJson?.let {
                    runCatching { json.parseToJsonElement(it) as? JsonObject }.getOrNull()
                } ?: JsonObject(emptyMap())
                val patchObj = runCatching { json.parseToJsonElement(dataJson) as? JsonObject }.getOrNull()
                    ?: JsonObject(emptyMap())
                val mergedObj = JsonObject(baseObj + patchObj)
                offlineOpDao.deleteByCollectionAndDocId(collectionName, docId)
                offlineOpDao.upsert(
                    existingUpdate.copy(
                        type = opType,
                        dataJson = json.encodeToString(mergedObj),
                        userId = uid,
                        createdAt = System.currentTimeMillis(),
                    )
                )
                return
            }
        }

        offlineOpDao.upsert(
            OfflineOpEntity(
                id = "op-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(5)}",
                type = opType,
                collection = collectionName,
                docId = docId,
                dataJson = dataJson,
                userId = uid,
            )
        )
    }

    private fun collectionPriority(col: String): Int = when (col) {
        "users" -> 0
        "patients" -> 1
        "medicines" -> 2
        "reminders" -> 3
        "doseLogs" -> 4
        "wellnessLogs" -> 5
        "scheduleAuditLogs" -> 6
        else -> 99
    }

    suspend fun flushOfflineQueue() = syncMutex.withLock {
        val online = checkCurrentConnectivity()
        _isOnline.value = online
        if (!online) return@withLock
        val uid = activeCloudUid() ?: return@withLock

        val ops = offlineOpDao.getAll().sortedWith(
            compareBy<OfflineOpEntity>({ collectionPriority(it.collection) }, { it.createdAt })
        )
        if (ops.isEmpty()) return@withLock

        val fs = firestore ?: return@withLock
        var syncedCount = 0
        for (op in ops) {
            if (op.userId != "local" && op.userId != uid) continue

            var permissionDenied = false
            var parsedMapForFallback: Map<String, Any?>? = null
            val success = runCatching {
                val docRef = fs.collection(op.collection).document(op.docId)
                if (op.type.startsWith("delete-")) {
                    withTimeout(10_000L) {
                        docRef.delete().await()
                    }
                    true
                } else {
                    val parsed = op.dataJson?.let {
                        runCatching { json.parseToJsonElement(it) as? JsonObject }.getOrNull()
                    }
                    if (parsed == null) {
                        true
                    } else {
                        val map = jsonObjectToMap(parsed).toMutableMap()
                        if (op.collection == "patients") {
                            if (op.userId == "local" || map["managedBy"] == null || map["managedBy"] == "local") {
                                map["managedBy"] = uid
                            }
                        } else if (op.collection == "users") {
                            map.remove("role")
                            map.remove("isAdmin")
                            map.remove("isProfessional")
                        } else {
                            if (op.userId == "local" || map["userId"] == null || map["userId"] == "local") {
                                map["userId"] = uid
                            }
                            if ("patientId" in map) {
                                map["patientId"] = normalizePatientId(map["patientId"] as? String)
                            }
                        }
                        parsedMapForFallback = map

                        // Timestamp-aware conflict resolution on updates: never overwrite newer cloud data
                        if (op.type.startsWith("update-")) {
                            val cloudSnap = runCatching {
                                withTimeout(10_000L) { docRef.get(Source.SERVER).await() }
                            }.getOrNull()
                            if (cloudSnap != null && cloudSnap.exists()) {
                                val cloudUpdatedMs = cloudSnap.readIsoString("updatedAt")
                                    ?.let { ScheduleLogic.parseIsoToDate(it)?.time } ?: 0L
                                val offlineUpdatedMs = (map["updatedAt"] as? String)
                                    ?.let { ScheduleLogic.parseIsoToDate(it)?.time } ?: op.createdAt
                                if (cloudUpdatedMs > offlineUpdatedMs) {
                                    Log.i(TAG, "Skipping stale offline update for ${op.collection}/${op.docId}")
                                    return@runCatching true
                                }
                            }
                        }

                        withTimeout(10_000L) {
                            docRef.set(map, SetOptions.merge()).await()
                        }
                        true
                    }
                }
            }.recover { err ->
                if (op.type.startsWith("delete-") &&
                    err is FirebaseFirestoreException &&
                    err.code == FirebaseFirestoreException.Code.NOT_FOUND
                ) {
                    true
                } else {
                    if (err is FirebaseFirestoreException && err.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        permissionDenied = true
                    }
                    Log.w(TAG, "Flush failed for ${op.collection}/${op.docId}: ${err.message}")
                    false
                }
            }.getOrDefault(false)

            var handled = success
            if (!handled && permissionDenied) {
                val fb = if (op.type.startsWith("delete-")) {
                    tryBackendFallbackDelete(op.collection, op.docId)
                } else if (parsedMapForFallback != null) {
                    tryBackendFallbackWrite(op.type, op.collection, op.docId, parsedMapForFallback!!, uid)
                } else {
                    Result.failure(IllegalStateException("Missing payload"))
                }
                if (fb.isSuccess) {
                    handled = true
                } else {
                    val fbErr = fb.exceptionOrNull()
                    if (fbErr is HttpException && fbErr.code() in 400..499) {
                        Log.e(TAG, "Dropping permanently rejected offline op ${op.collection}/${op.docId}: ${fbErr.code()}")
                        _lastSyncError.value = "Dropped invalid pending ${op.collection} change (${fbErr.code()})."
                        offlineOpDao.deleteById(op.id)
                        continue
                    }
                }
            }

            if (handled) {
                offlineOpDao.deleteById(op.id)
                syncedCount++
            }
        }

        if (syncedCount > 0) {
            prefs.setLastSyncTimestamp(ScheduleLogic.nowIso())
            _statusToast.value = DawaToastNotice(
                title = "Offline Sync Complete",
                subtitle = "$syncedCount clinical record${if (syncedCount == 1) "" else "s"} synced to cloud vault.",
                kind = DawaToastKind.OFFLINE_SYNCED,
            )
            pullFreshCloudSnapshot()
        }
    }

    private fun anyToJsonElement(value: Any?): JsonElement = when (value) {
        null -> JsonNull
        is JsonElement -> value
        is String -> JsonPrimitive(value)
        is Boolean -> JsonPrimitive(value)
        is Int -> JsonPrimitive(value)
        is Long -> JsonPrimitive(value)
        is Double -> JsonPrimitive(value)
        is Float -> JsonPrimitive(value.toDouble())
        is Number -> JsonPrimitive(value.toDouble())
        is List<*> -> JsonArray(value.map { anyToJsonElement(it) })
        is Map<*, *> -> JsonObject(
            value.entries.mapNotNull { (k, v) ->
                val key = k as? String ?: return@mapNotNull null
                if (v == null) null else key to anyToJsonElement(v)
            }.toMap()
        )
        else -> JsonPrimitive(value.toString())
    }

    private fun mapToJsonObject(raw: Map<*, *>): JsonObject = JsonObject(
        raw.entries.mapNotNull { (k, v) ->
            val key = k as? String ?: return@mapNotNull null
            key to anyToJsonElement(v)
        }.toMap()
    )

    private fun jsonObjectToMap(obj: JsonObject): Map<String, Any?> =
        obj.mapValues { (_, el) -> jsonElementToAny(el) }

    private fun jsonElementToAny(el: JsonElement): Any? = when (el) {
        is JsonNull -> null
        is JsonPrimitive -> when {
            el.isString -> el.content
            el.content == "true" || el.content == "false" -> el.content.toBooleanStrictOrNull()
            el.content.contains('.') || el.content.contains('e', ignoreCase = true) -> el.content.toDoubleOrNull()
            else -> el.content.toLongOrNull() ?: el.content
        }
        is JsonArray -> el.map { jsonElementToAny(it) }
        is JsonObject -> jsonObjectToMap(el)
    }

    private fun evaluateSmartScheduleSuggestion(reminder: Reminder) {
        val recentTaken = doseLogs.value
            .filter { it.reminderId == reminder.id && it.action == "taken" }
            .sortedByDescending { ScheduleLogic.parseIsoToDate(it.actionTime)?.time ?: 0L }
            .take(3)
        if (recentTaken.size < 3) return
        val offsets = recentTaken.mapNotNull { l ->
            val act = ScheduleLogic.parseIsoToDate(l.actionTime)?.time ?: return@mapNotNull null
            val sch = ScheduleLogic.parseIsoToDate(l.scheduledTime)?.time ?: return@mapNotNull null
            kotlin.math.round((act - sch) / 60_000.0).toInt()
        }
        if (offsets.size < 3) return
        val allLate = offsets.all { it > 5 }
        val allEarly = offsets.all { it < -5 }
        if (!allLate && !allEarly) return
        val avg = kotlin.math.round(offsets.average()).toInt()
        val shifted = ScheduleLogic.parseReminderTimes(reminder.time).map { t ->
            val (h, m) = t.split(":").map { it.toInt() }
            val total = (((h * 60 + m + avg) % (24 * 60)) + 24 * 60) % (24 * 60)
            String.format(Locale.US, "%02d:%02d", total / 60, total % 60)
        }.joinToString(", ")
        _smartScheduleSuggestion.value = SmartScheduleSuggestion(
            reminderId = reminder.id,
            medicineName = reminder.medicineName,
            patientName = reminder.patientName,
            avgOffsetMinutes = avg,
            suggestedTimeStr = shifted,
        )
    }

    private fun evaluateStreakMilestone(patientId: String?) {
        val activeRems = reminders.value.filter { it.enabled && matchesPatientScope(it.patientId, patientId) }
        if (activeRems.isEmpty()) return

        val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val cal = java.util.Calendar.getInstance()
        val scopedLogs = doseLogs.value.filter { matchesPatientScope(it.patientId, patientId) && it.action == "taken" }
        val logDatesByRem = scopedLogs.groupBy({ it.reminderId }, { log ->
            ScheduleLogic.parseIsoToDate(log.actionTime)?.let { dayFmt.format(it) } ?: log.actionTime.take(10)
        })

        var streak = 0
        for (offset in 0 until 365) {
            val c = (cal.clone() as java.util.Calendar).apply { add(java.util.Calendar.DAY_OF_YEAR, -offset) }
            val dayDate = c.time
            val dayKey = dayFmt.format(dayDate)
            val scheduledToday = activeRems.filter {
                ScheduleLogic.isReminderScheduledOnDate(it, dayDate, scopedLogs)
            }
            if (scheduledToday.isEmpty()) {
                if (offset == 0) continue else continue
            }
            val allTakenOnDay = scheduledToday.all { rem ->
                logDatesByRem[rem.id]?.contains(dayKey) == true
            }
            if (allTakenOnDay) {
                streak++
            } else if (offset > 0) {
                break
            } else {
                return
            }
        }

        val milestones = setOf(3, 7, 14, 30, 60, 90, 180, 365)
        if (streak !in milestones) return

        val todayStr = dayFmt.format(Date())
        val dedupePrefs = context.getSharedPreferences("dawa_streak_dedupe", Context.MODE_PRIVATE)
        val dedupeKey = "streak_${patientId ?: "self"}_${streak}_$todayStr"
        if (dedupePrefs.getBoolean(dedupeKey, false)) return
        dedupePrefs.edit().putBoolean(dedupeKey, true).apply()

        val subtitle = when (streak) {
            3 -> "You have taken every scheduled dose for 3 days in a row. Keep the momentum going!"
            7 -> "One full week of 100% medication adherence. Extraordinary consistency!"
            14 -> "Two full weeks of consistent adherence — your routine is rock solid!"
            30 -> "30 days of complete adherence! You are a health champion!"
            else -> "$streak consecutive days of 100% medication adherence!"
        }
        val title = "$streak-Day Medication Streak!"
        _streakCelebration.value = StreakCelebration(
            title = title,
            subtitle = subtitle,
            emoji = if (streak >= 14) "💎" else "🏆",
            streakDays = streak,
        )
        alarmManager.fireStreakNotification(streak, "🔥 $title", subtitle)
    }

    /**
     * Merges Local-Only SQLCipher rows into the authenticated user's Firestore collections
     * (matching `AppContext.tsx` `syncLocalToCloud`), preserving patient ID remapping and
     * marking duplicate medication conflicts (`isConflict = true`).
     */
    suspend fun syncLocalToCloud(): Int = syncMutex.withLock {
        val uid = activeCloudUid() ?: return@withLock 0
        var syncedCount = 0

        // Merge any local clinical profile (conditions, allergies, demographics) up to the cloud profile
        userProfileDao.getById("local")?.toModel(json)?.let { localProf ->
            val hasData = localProf.conditions.isNotEmpty() ||
                localProf.allergies.isNotEmpty() ||
                !localProf.dateOfBirth.isNullOrBlank() ||
                !localProf.gender.isNullOrBlank() ||
                localProf.name.isNotBlank()
            if (hasData) {
                val baseCloud = _userProfile.value ?: userProfileDao.getById(uid)?.toModel(json)
                    ?: UserProfile(id = uid, email = auth?.currentUser?.email)
                val mergedProf = baseCloud.copy(
                    id = uid,
                    name = baseCloud.name.ifBlank { localProf.name },
                    dateOfBirth = baseCloud.dateOfBirth ?: localProf.dateOfBirth,
                    gender = baseCloud.gender ?: localProf.gender,
                    conditions = normalizeClinicalTags(baseCloud.conditions + localProf.conditions),
                    allergies = normalizeClinicalTags(baseCloud.allergies + localProf.allergies),
                )
                _userProfile.value = mergedProf
                userProfileDao.upsert(UserProfileEntity.fromModel(mergedProf, json))
                val payload = linkedMapOf<String, Any?>(
                    "id" to uid,
                    "name" to mergedProf.name,
                    "dateOfBirth" to mergedProf.dateOfBirth,
                    "gender" to mergedProf.gender,
                    "conditions" to mergedProf.conditions,
                    "allergies" to mergedProf.allergies,
                    "updatedAt" to ScheduleLogic.nowIso(),
                )
                syncWriteOrQueue("update-profile", "users", uid, payload, uid)
                syncedCount++
            }
        }

        val localPats = patientDao.getAll().filter { it.managedBy == "local" }.map { it.toModel(json) }
        val patientIdMap = mutableMapOf<String, String>()

        for (pat in localPats) {
            val newId = "pat-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(6)}"
            val migrated = pat.copy(id = newId, managedBy = uid)
            patientDao.deleteById(pat.id)
            patientDao.upsert(PatientEntity.fromModel(migrated, json))
            patientIdMap[pat.id] = newId
            val map = patientToFirestoreMap(migrated, uid)
            syncWriteOrQueue("add-patient", "patients", newId, map, uid)
            syncedCount++
        }

        // Remap selectedPatientId if the active local patient received a new cloud ID.
        prefsFlow.value.selectedPatientId?.let { sel ->
            patientIdMap[sel]?.let { remapped -> prefs.setSelectedPatientId(remapped) }
        }

        val allMeds = medicineDao.getAll().map { it.toModel() }
        val cloudKeys = allMeds
            .filter { it.userId == uid }
            .map { "${it.patientId ?: "self"}::${it.name.lowercase()}" }
            .toMutableSet()
        for (med in allMeds.filter { it.userId == "local" }) {
            val mappedPat = normalizePatientId(med.patientId?.let { patientIdMap[it] ?: it })
            val scopeKey = "${mappedPat ?: "self"}::${med.name.lowercase()}"
            if (cloudKeys.contains(scopeKey)) {
                medicineDao.upsert(MedicineEntity.fromModel(med.copy(isConflict = true, userId = uid, patientId = mappedPat)))
                continue
            }
            cloudKeys += scopeKey
            val migrated = med.copy(userId = uid, patientId = mappedPat)
            medicineDao.upsert(MedicineEntity.fromModel(migrated))
            val map = medicineToFirestoreMap(migrated, uid)
            syncWriteOrQueue("add-medicine", "medicines", migrated.id, map, uid)
            syncedCount++
        }

        for (rem in reminderDao.getAll().filter { it.userId == "local" }.map { it.toModel(json) }) {
            val mappedPat = normalizePatientId(rem.patientId?.let { patientIdMap[it] ?: it })
            val migrated = rem.copy(userId = uid, patientId = mappedPat)
            reminderDao.upsert(ReminderEntity.fromModel(migrated, json))
            val map = reminderToFirestoreMap(migrated, uid)
            syncWriteOrQueue("add-reminder", "reminders", migrated.id, map, uid)
            syncedCount++
        }

        for (log in doseLogDao.getAll().filter { it.userId == "local" }.map { it.toModel() }) {
            val mappedPat = normalizePatientId(log.patientId?.let { patientIdMap[it] ?: it })
            val migrated = log.copy(userId = uid, patientId = mappedPat)
            doseLogDao.upsert(DoseLogEntity.fromModel(migrated))
            val map = buildMap<String, Any?> {
                put("id", migrated.id)
                put("reminderId", migrated.reminderId)
                put("medicineId", migrated.medicineId)
                put("medicineName", migrated.medicineName)
                put("dose", migrated.dose)
                put("scheduledTime", migrated.scheduledTime)
                put("actionTime", migrated.actionTime)
                put("action", migrated.action)
                put("isSnoozed", migrated.isSnoozed)
                put("snoozeUntil", migrated.snoozeUntil)
                put("patientId", mappedPat)
                put("userId", uid)
                put("idempotencyKey", migrated.idempotencyKey ?: migrated.id)
            }.filterValues { it != null }
            syncWriteOrQueue("add-dose-log", "doseLogs", migrated.id, map, uid)
            syncedCount++
        }

        for (well in wellnessLogDao.getAll().filter { it.userId == "local" }.map { it.toModel(json) }) {
            val mappedPat = normalizePatientId(well.patientId?.let { patientIdMap[it] ?: it })
            val migrated = well.copy(
                userId = uid,
                patientId = mappedPat,
                type = well.type.takeIf { it in listOf("food", "symptom", "mood") } ?: "symptom",
            )
            wellnessLogDao.upsert(WellnessLogEntity.fromModel(migrated, json))
            val nestedData = LinkedHashMap<String, Any?>()
            migrated.data?.forEach { (k, v) ->
                val converted = jsonElementToAny(v)
                if (converted != null) nestedData[k] = converted
            }
            migrated.mood?.let { nestedData["mood"] = it }
            migrated.energy?.let { nestedData["energy"] = it }
            migrated.symptoms?.let { nestedData["symptoms"] = it }
            val map = buildMap<String, Any?> {
                put("id", migrated.id)
                put("type", migrated.type)
                put("timestamp", migrated.timestamp)
                put("date", migrated.date)
                put("mood", migrated.mood)
                put("energy", migrated.energy)
                put("symptoms", migrated.symptoms)
                put("notes", migrated.notes)
                if (nestedData.isNotEmpty()) put("data", nestedData)
                put("patientId", mappedPat)
                put("userId", uid)
                put("createdAt", migrated.createdAt ?: migrated.timestamp)
            }.filterValues { it != null }
            syncWriteOrQueue("add-wellness-log", "wellnessLogs", migrated.id, map, uid)
            syncedCount++
        }

        for (audit in auditLogDao.getAll().filter { it.userId == "local" }.map { it.toModel() }) {
            val mappedPat = normalizePatientId(audit.patientId?.let { patientIdMap[it] ?: it })
            val migrated = audit.copy(userId = uid, patientId = mappedPat)
            auditLogDao.upsert(ScheduleAuditLogEntity.fromModel(migrated))
            val map = buildMap<String, Any?> {
                put("id", migrated.id)
                put("reminderId", migrated.reminderId)
                put("medicineName", migrated.medicineName)
                put("originalTime", migrated.originalTime)
                put("adjustedTime", migrated.adjustedTime)
                put("actionTime", migrated.actionTime)
                put("triggerEvent", migrated.triggerEvent)
                put("timeOffsetMinutes", migrated.timeOffsetMinutes)
                put("userId", uid)
                put("patientId", mappedPat)
                put("createdAt", migrated.actionTime)
            }.filterValues { it != null }
            syncWriteOrQueue("add-schedule-audit", "scheduleAuditLogs", migrated.id, map, uid)
            syncedCount++
        }

        if (syncedCount > 0) {
            prefs.setStorageMode(StorageMode.CLOUD)
            prefs.setLastSyncTimestamp(ScheduleLogic.nowIso())
        }
        return syncedCount
    }

    suspend fun clearAllData() {
        reminders.value.forEach { alarmManager.cancelReminderAlarm(it.id) }
        NativeRecurrenceStore.clearAll(context)
        medicineDao.deleteAll()
        reminderDao.deleteAll()
        doseLogDao.deleteAll()
        wellnessLogDao.deleteAll()
        patientDao.deleteAll()
        auditLogDao.deleteAll()
        offlineOpDao.deleteAll()
        userProfileDao.deleteAll()
        screenCache.clearAll()
        prefs.clearAll()
    }

    suspend fun logout() {
        detachFirestoreListeners()
        // Cancel persisted alarms from Room DB (not only the in-memory StateFlow snapshot).
        runCatching {
            reminderDao.getAll().forEach { alarmManager.cancelReminderAlarm(it.id) }
        }
        reminders.value.forEach { alarmManager.cancelReminderAlarm(it.id) }
        runCatching {
            context.stopService(android.content.Intent(context, com.dawainnovation.lens.adherence.AdherenceGuardianService::class.java))
        }
        runCatching {
            context.getSharedPreferences("dawa_refill_notif_dedupe", Context.MODE_PRIVATE).edit().clear().apply()
            context.getSharedPreferences("dawa_streak_dedupe", Context.MODE_PRIVATE).edit().clear().apply()
        }
        NativeRecurrenceStore.clearAll(context)
        medicineDao.deleteAll()
        reminderDao.deleteAll()
        doseLogDao.deleteAll()
        wellnessLogDao.deleteAll()
        patientDao.deleteAll()
        auditLogDao.deleteAll()
        offlineOpDao.deleteAll()
        userProfileDao.deleteAll()
        screenCache.clearAll()
        prefs.setSelectedPatientId(null)
        auth?.signOut()
        _currentUserId.value = null
        _userProfile.value = null
        prefs.setStorageMode(StorageMode.LOCAL)
    }

    // --- Crash-Proof Firestore Field Readers ---

    private fun utcIsoFormat(): SimpleDateFormat =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }

    private fun DocumentSnapshot.readIsoString(field: String): String? = when (val v = get(field)) {
        null -> null
        is String -> v
        is Timestamp -> utcIsoFormat().format(v.toDate())
        is Date -> utcIsoFormat().format(v)
        is Number -> utcIsoFormat().format(Date(v.toLong()))
        else -> v.toString()
    }

    private fun DocumentSnapshot.readString(field: String): String? = when (val v = get(field)) {
        null -> null
        is String -> v
        is Timestamp -> utcIsoFormat().format(v.toDate())
        is Date -> utcIsoFormat().format(v)
        else -> v.toString()
    }

    private fun DocumentSnapshot.readDouble(field: String): Double? = when (val v = get(field)) {
        null -> null
        is Number -> v.toDouble()
        is String -> v.toDoubleOrNull()
        else -> null
    }

    private fun DocumentSnapshot.readInt(field: String): Int? = when (val v = get(field)) {
        null -> null
        is Number -> v.toInt()
        is String -> v.toIntOrNull() ?: v.toDoubleOrNull()?.toInt()
        else -> null
    }

    private fun DocumentSnapshot.readBool(field: String): Boolean? = when (val v = get(field)) {
        null -> null
        is Boolean -> v
        is String -> v.lowercase().toBooleanStrictOrNull()
        else -> null
    }

    // --- Firestore Document Mappers ---

    private fun DocumentSnapshot.toUserProfile(uid: String): UserProfile = UserProfile(
        id = uid,
        name = readString("name") ?: readString("displayName") ?: auth?.currentUser?.displayName ?: "",
        email = readString("email") ?: auth?.currentUser?.email,
        dateOfBirth = readString("dateOfBirth"),
        gender = readString("gender"),
        isProfessional = readBool("isProfessional") ?: false,
        language = readString("language") ?: "en",
        photoURL = readString("photoURL"),
        allergies = (get("allergies") as? List<*>)?.mapNotNull { it?.toString() }.orEmpty(),
        conditions = (get("conditions") as? List<*>)?.mapNotNull { it?.toString() }.orEmpty(),
    )

    private fun DocumentSnapshot.toMedicine(uid: String): Medicine? = runCatching {
        val medName = readString("name")?.takeIf { it.isNotBlank() } ?: return null
        Medicine(
            id = id,
            name = medName,
            genericName = readString("genericName"),
            dosage = readString("dosage") ?: "",
            form = readString("form"),
            totalQuantity = readDouble("totalQuantity"),
            currentQuantity = readDouble("currentQuantity"),
            dosagePerDose = readDouble("dosagePerDose") ?: 1.0,
            frequencyPerDay = readDouble("frequencyPerDay"),
            unit = readString("unit") ?: "tablets",
            imageUrl = readString("imageUrl"),
            notes = readString("notes"),
            rxcui = readString("rxcui"),
            expiryDate = readString("expiryDate"),
            batchNumber = readString("batchNumber"),
            addedAt = readIsoString("addedAt") ?: "",
            updatedAt = readIsoString("updatedAt"),
            isConflict = readBool("isConflict"),
            color = readString("color"),
            icon = readString("icon"),
            patientId = normalizePatientId(readString("patientId")),
            userId = uid,
        )
    }.onFailure { Log.w(TAG, "Skipping malformed medicine $id: ${it.message}") }.getOrNull()

    private fun DocumentSnapshot.toReminder(uid: String): Reminder? = runCatching {
        val medName = readString("medicineName")?.takeIf { it.isNotBlank() } ?: return null
        Reminder(
            id = id,
            medicineId = readString("medicineId"),
            medicineName = medName,
            dose = readString("dose") ?: "",
            time = readString("time") ?: "08:00",
            repeatSchedule = readString("repeatSchedule") ?: "daily",
            repeatDays = (get("repeatDays") as? List<*>)?.mapNotNull { (it as? Number)?.toInt() ?: it?.toString()?.toIntOrNull() },
            startDate = readString("startDate"),
            endDate = readString("endDate"),
            intervalDays = readInt("intervalDays"),
            cycleOnDays = readInt("cycleOnDays"),
            cycleOffDays = readInt("cycleOffDays"),
            cycleStartDate = readString("cycleStartDate"),
            prnMaxDailyDoses = readInt("prnMaxDailyDoses"),
            prnMinIntervalHours = readDouble("prnMinIntervalHours"),
            mealTiming = readString("mealTiming"),
            customChimeId = readString("customChimeId"),
            snoozeMinutes = readInt("snoozeMinutes"),
            notes = readString("notes"),
            enabled = readBool("enabled") ?: true,
            createdAt = readIsoString("createdAt") ?: "",
            updatedAt = readIsoString("updatedAt"),
            color = readString("color"),
            icon = readString("icon"),
            patientId = normalizePatientId(readString("patientId")),
            patientName = readString("patientName"),
            userId = uid,
        )
    }.onFailure { Log.w(TAG, "Skipping malformed reminder $id: ${it.message}") }.getOrNull()

    private fun DocumentSnapshot.toDoseLog(uid: String): DoseLog? = runCatching {
        val medName = readString("medicineName")?.takeIf { it.isNotBlank() } ?: return null
        DoseLog(
            id = id,
            reminderId = readString("reminderId") ?: "",
            medicineId = readString("medicineId"),
            medicineName = medName,
            dose = readString("dose") ?: "",
            scheduledTime = readIsoString("scheduledTime") ?: "",
            actionTime = readIsoString("actionTime") ?: "",
            action = readString("action") ?: "taken",
            isSnoozed = readBool("isSnoozed"),
            snoozeUntil = readIsoString("snoozeUntil"),
            patientId = normalizePatientId(readString("patientId")),
            userId = uid,
            idempotencyKey = readString("idempotencyKey"),
        )
    }.onFailure { Log.w(TAG, "Skipping malformed doseLog $id: ${it.message}") }.getOrNull()

    private fun DocumentSnapshot.toPatient(uid: String): Patient? = runCatching {
        val patName = readString("name")?.takeIf { it.isNotBlank() } ?: return null
        Patient(
            id = id,
            name = patName,
            age = readInt("age"),
            dateOfBirth = readString("dateOfBirth"),
            gender = readString("gender"),
            weight = readDouble("weight"),
            relation = readString("relation"),
            type = readString("type") ?: "family",
            conditions = (get("conditions") as? List<*>)?.mapNotNull { it?.toString() },
            allergies = (get("allergies") as? List<*>)?.mapNotNull { it?.toString() },
            bloodType = readString("bloodType"),
            color = readString("color") ?: "blue",
            notes = readString("notes"),
            managedBy = uid,
            createdAt = readIsoString("createdAt") ?: "",
            updatedAt = readIsoString("updatedAt"),
        )
    }.onFailure { Log.w(TAG, "Skipping malformed patient $id: ${it.message}") }.getOrNull()

    private fun DocumentSnapshot.toWellnessLog(uid: String): WellnessLog? = runCatching {
        val dataMap = get("data") as? Map<*, *>
        val resolvedMood = readInt("mood")
            ?: (dataMap?.get("mood") as? Number)?.toInt()
            ?: dataMap?.get("mood")?.toString()?.toIntOrNull()
        val resolvedEnergy = readInt("energy")
            ?: (dataMap?.get("energy") as? Number)?.toInt()
            ?: dataMap?.get("energy")?.toString()?.toIntOrNull()
        val resolvedSymptoms = ((get("symptoms") as? List<*>) ?: (dataMap?.get("symptoms") as? List<*>))
            ?.mapNotNull { it?.toString() }
        WellnessLog(
            id = id,
            type = readString("type") ?: "symptom",
            timestamp = readIsoString("timestamp") ?: readIsoString("createdAt") ?: "",
            date = readString("date"),
            mood = resolvedMood,
            energy = resolvedEnergy,
            symptoms = resolvedSymptoms,
            notes = readString("notes") ?: (dataMap?.get("meal") as? String),
            data = dataMap?.let { mapToJsonObject(it) },
            userId = uid,
            patientId = normalizePatientId(readString("patientId")),
            createdAt = readIsoString("createdAt"),
        )
    }.onFailure { Log.w(TAG, "Skipping malformed wellnessLog $id: ${it.message}") }.getOrNull()

    private fun DocumentSnapshot.toScheduleAuditLog(uid: String): ScheduleAuditLog? = runCatching {
        val remId = readString("reminderId") ?: return null
        val medName = readString("medicineName") ?: return null
        ScheduleAuditLog(
            id = id,
            reminderId = remId,
            medicineName = medName,
            originalTime = readString("originalTime") ?: "",
            adjustedTime = readString("adjustedTime") ?: "",
            actionTime = readIsoString("actionTime") ?: readIsoString("createdAt") ?: "",
            triggerEvent = readString("triggerEvent") ?: "late-dose",
            timeOffsetMinutes = readInt("timeOffsetMinutes") ?: 0,
            userId = uid,
            patientId = normalizePatientId(readString("patientId")),
        )
    }.onFailure { Log.w(TAG, "Skipping malformed scheduleAuditLog $id: ${it.message}") }.getOrNull()

    // --- Backend /api/v1/sync/snapshot JSON Mappers ---

    private fun JsonObject.jStr(key: String): String? =
        (get(key) as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.takeIf { it.isNotBlank() && it != "null" }

    private fun JsonObject.jDouble(key: String): Double? =
        (get(key) as? JsonPrimitive)?.let { it.doubleOrNull ?: it.content.toDoubleOrNull() }

    private fun JsonObject.jInt(key: String): Int? =
        (get(key) as? JsonPrimitive)?.let { it.intOrNull ?: it.doubleOrNull?.toInt() ?: it.content.toIntOrNull() }

    private fun JsonObject.jBool(key: String): Boolean? =
        (get(key) as? JsonPrimitive)?.content?.lowercase(Locale.ROOT)?.toBooleanStrictOrNull()

    private fun JsonObject.jStrList(key: String): List<String>? =
        (get(key) as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p !is JsonNull }?.content }

    private fun JsonObject.jIntList(key: String): List<Int>? =
        (get(key) as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.let { p -> p.intOrNull ?: p.content.toIntOrNull() } }

    private fun JsonObject.toUserProfileFromJson(uid: String): UserProfile = UserProfile(
        id = uid,
        name = jStr("name") ?: jStr("displayName") ?: auth?.currentUser?.displayName ?: "",
        email = jStr("email") ?: auth?.currentUser?.email,
        dateOfBirth = jStr("dateOfBirth"),
        gender = jStr("gender"),
        isProfessional = jBool("isProfessional") ?: false,
        language = jStr("language") ?: "en",
        photoURL = jStr("photoURL"),
        allergies = jStrList("allergies").orEmpty(),
        conditions = jStrList("conditions").orEmpty(),
    )

    private fun JsonObject.toMedicineFromJson(uid: String): Medicine? {
        val docId = jStr("id") ?: jStr("_id") ?: return null
        val medName = jStr("name") ?: return null
        return Medicine(
            id = docId,
            name = medName,
            genericName = jStr("genericName"),
            dosage = jStr("dosage") ?: "",
            form = jStr("form"),
            totalQuantity = jDouble("totalQuantity"),
            currentQuantity = jDouble("currentQuantity"),
            dosagePerDose = jDouble("dosagePerDose") ?: 1.0,
            frequencyPerDay = jDouble("frequencyPerDay"),
            unit = jStr("unit") ?: "tablets",
            imageUrl = jStr("imageUrl"),
            notes = jStr("notes"),
            rxcui = jStr("rxcui"),
            addedAt = jStr("addedAt") ?: jStr("createdAt") ?: "",
            updatedAt = jStr("updatedAt"),
            isConflict = jBool("isConflict"),
            color = jStr("color"),
            icon = jStr("icon"),
            patientId = normalizePatientId(jStr("patientId")),
            userId = uid,
        )
    }

    private fun JsonObject.toReminderFromJson(uid: String): Reminder? {
        val docId = jStr("id") ?: jStr("_id") ?: return null
        val medName = jStr("medicineName") ?: return null
        return Reminder(
            id = docId,
            medicineId = jStr("medicineId"),
            medicineName = medName,
            dose = jStr("dose") ?: "",
            time = jStr("time") ?: "08:00",
            repeatSchedule = jStr("repeatSchedule") ?: "daily",
            repeatDays = jIntList("repeatDays"),
            startDate = jStr("startDate"),
            endDate = jStr("endDate"),
            intervalDays = jInt("intervalDays"),
            cycleOnDays = jInt("cycleOnDays"),
            cycleOffDays = jInt("cycleOffDays"),
            cycleStartDate = jStr("cycleStartDate"),
            prnMaxDailyDoses = jInt("prnMaxDailyDoses"),
            prnMinIntervalHours = jDouble("prnMinIntervalHours"),
            mealTiming = jStr("mealTiming"),
            customChimeId = jStr("customChimeId"),
            snoozeMinutes = jInt("snoozeMinutes"),
            notes = jStr("notes"),
            enabled = jBool("enabled") ?: true,
            createdAt = jStr("createdAt") ?: "",
            updatedAt = jStr("updatedAt"),
            color = jStr("color"),
            icon = jStr("icon"),
            patientId = normalizePatientId(jStr("patientId")),
            patientName = jStr("patientName"),
            userId = uid,
        )
    }

    private fun JsonObject.toDoseLogFromJson(uid: String): DoseLog? {
        val docId = jStr("id") ?: jStr("_id") ?: return null
        val medName = jStr("medicineName") ?: return null
        return DoseLog(
            id = docId,
            reminderId = jStr("reminderId") ?: "",
            medicineId = jStr("medicineId"),
            medicineName = medName,
            dose = jStr("dose") ?: "",
            scheduledTime = jStr("scheduledTime") ?: "",
            actionTime = jStr("actionTime") ?: "",
            action = jStr("action") ?: "taken",
            isSnoozed = jBool("isSnoozed"),
            snoozeUntil = jStr("snoozeUntil"),
            patientId = normalizePatientId(jStr("patientId")),
            userId = uid,
            idempotencyKey = jStr("idempotencyKey"),
        )
    }

    private fun JsonObject.toPatientFromJson(uid: String): Patient? {
        val docId = jStr("id") ?: jStr("_id") ?: return null
        val patName = jStr("name") ?: return null
        return Patient(
            id = docId,
            name = patName,
            age = jInt("age"),
            dateOfBirth = jStr("dateOfBirth"),
            gender = jStr("gender"),
            weight = jDouble("weight"),
            relation = jStr("relation") ?: jStr("relationship"),
            type = jStr("type") ?: "family",
            conditions = jStrList("conditions"),
            allergies = jStrList("allergies"),
            bloodType = jStr("bloodType"),
            color = jStr("color") ?: "blue",
            notes = jStr("notes"),
            managedBy = uid,
            createdAt = jStr("createdAt") ?: "",
            updatedAt = jStr("updatedAt"),
        )
    }

    private fun JsonObject.toWellnessLogFromJson(uid: String): WellnessLog? {
        val docId = jStr("id") ?: jStr("_id") ?: return null
        val dataObj = get("data") as? JsonObject
        val mood = jInt("mood") ?: dataObj?.jInt("mood")
        val energy = jInt("energy") ?: dataObj?.jInt("energy")
        val symptoms = jStrList("symptoms") ?: dataObj?.jStrList("symptoms")
        return WellnessLog(
            id = docId,
            type = jStr("type") ?: "symptom",
            timestamp = jStr("timestamp") ?: jStr("createdAt") ?: "",
            date = jStr("date"),
            mood = mood,
            energy = energy,
            symptoms = symptoms,
            notes = jStr("notes") ?: dataObj?.jStr("meal"),
            data = dataObj,
            userId = uid,
            patientId = normalizePatientId(jStr("patientId")),
            createdAt = jStr("createdAt"),
        )
    }

    private fun JsonObject.toScheduleAuditLogFromJson(uid: String): ScheduleAuditLog? {
        val docId = jStr("id") ?: jStr("_id") ?: return null
        val remId = jStr("reminderId") ?: return null
        val medName = jStr("medicineName") ?: return null
        return ScheduleAuditLog(
            id = docId,
            reminderId = remId,
            medicineName = medName,
            originalTime = jStr("originalTime") ?: "",
            adjustedTime = jStr("adjustedTime") ?: "",
            actionTime = jStr("actionTime") ?: jStr("createdAt") ?: "",
            triggerEvent = jStr("triggerEvent") ?: "late-dose",
            timeOffsetMinutes = jInt("timeOffsetMinutes") ?: 0,
            userId = uid,
            patientId = normalizePatientId(jStr("patientId")),
        )
    }

    // ─── Phase 5: Cross-Account Caregiver Sharing, Encrypted Backup & Account Deletion ───

    suspend fun createCaregiverInvite(patientName: String? = null): Result<Pair<String, String>> = runCatching {
        val uid = activeCloudUid() ?: error("Sign in required to create an invite code.")
        val resolvedName = patientName?.takeIf { it.isNotBlank() } ?: userProfile.value?.name ?: "Dawa Lens User"
        val apiResp = runCatching {
            apiService.createCaregiverInvite(buildJsonObject { put("patientName", resolvedName) })
        }.getOrNull()
        if (apiResp != null) {
            val code = apiResp["code"]?.jsonPrimitive?.content.orEmpty()
            val exp = apiResp["expiresAt"]?.jsonPrimitive?.content.orEmpty()
            if (code.isNotBlank()) return@runCatching code to exp
        }
        val alphabet = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
        val code = buildString {
            repeat(6) { append(alphabet[(Math.random() * alphabet.length).toInt().coerceIn(0, alphabet.lastIndex)]) }
        }
        val now = Date()
        val exp = Date(now.time + 48L * 3600_000L)
        val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val doc = hashMapOf(
            "code" to code,
            "patientUserId" to uid,
            "patientName" to resolvedName,
            "status" to "active",
            "createdAt" to iso.format(now),
            "expiresAt" to iso.format(exp),
        )
        val fs = firestore ?: error("Cloud sync is unavailable in this build.")
        fs.collection("caregiverInvites").document(code).set(doc).await()
        code to iso.format(exp)
    }

    suspend fun claimCaregiverInvite(codeRaw: String, relationship: String): Result<String> = runCatching {
        val uid = activeCloudUid() ?: error("Sign in required to link a caregiver account.")
        val code = codeRaw.uppercase(Locale.US).replace(Regex("[^A-Z0-9]"), "").take(8)
        require(code.length == 6) { "Enter a valid 6-character invite code." }
        val rel = relationship.trim().ifBlank { "Family Caregiver" }
        val cgName = userProfile.value?.name?.takeIf { it.isNotBlank() } ?: "Caregiver"
        val cgEmail = userProfile.value?.email

        val apiResp = runCatching {
            apiService.claimCaregiverInvite(buildJsonObject {
                put("code", code)
                put("caregiverName", cgName)
                if (cgEmail != null) put("caregiverEmail", cgEmail)
                put("relationship", rel)
            })
        }.getOrNull()
        if (apiResp != null) {
            return@runCatching apiResp["patientName"]?.jsonPrimitive?.content ?: "Patient"
        }

        val fs = firestore ?: error("Cloud sync is unavailable in this build.")
        val invRef = fs.collection("caregiverInvites").document(code)
        val snap = invRef.get().await()
        require(snap.exists()) { "Invite code not found." }
        val status = snap.getString("status") ?: ""
        require(status == "active") { "Invite code has already been used or revoked." }
        val patientUid = snap.getString("patientUserId") ?: error("Invalid invite record.")
        require(patientUid != uid) { "You cannot link your own account as your caregiver." }
        val patientName = snap.getString("patientName") ?: "Patient"
        val linkId = "${patientUid}_$uid"
        val nowIso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date())
        fs.collection("caregiverLinks").document(linkId).set(
            hashMapOf(
                "id" to linkId,
                "patientUserId" to patientUid,
                "patientName" to patientName,
                "caregiverUserId" to uid,
                "caregiverName" to cgName,
                "caregiverEmail" to cgEmail,
                "relationship" to rel,
                "inviteCode" to code,
                "status" to "active",
                "notifyMissedDoses" to true,
                "createdAt" to nowIso,
                "updatedAt" to nowIso,
            )
        ).await()
        invRef.update(mapOf("status" to "claimed", "claimedBy" to uid, "claimedAt" to nowIso)).await()
        patientName
    }

    data class CaregiverLinkUi(
        val id: String,
        val patientName: String,
        val caregiverName: String,
        val relationship: String,
        val notifyMissedDoses: Boolean = true,
        val adherence7d: Int? = null,
        val activeRemindersCount: Int = 0,
    )

    suspend fun fetchCaregiverLinks(): Pair<List<CaregiverLinkUi>, List<CaregiverLinkUi>> {
        val uid = activeCloudUid() ?: return emptyList<CaregiverLinkUi>() to emptyList()
        val apiResp = runCatching { apiService.getCaregiverLinks() }.getOrNull()
        if (apiResp != null) {
            fun parseList(arr: JsonArray?): List<CaregiverLinkUi> = arr.orEmpty().mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val summary = obj["summary"] as? JsonObject
                CaregiverLinkUi(
                    id = obj["id"]?.jsonPrimitive?.content ?: return@mapNotNull null,
                    patientName = obj["patientName"]?.jsonPrimitive?.content ?: "Patient",
                    caregiverName = obj["caregiverName"]?.jsonPrimitive?.content ?: "Caregiver",
                    relationship = obj["relationship"]?.jsonPrimitive?.content ?: "Caregiver",
                    notifyMissedDoses = obj["notifyMissedDoses"]?.jsonPrimitive?.content?.toBooleanStrictOrNull() ?: true,
                    adherence7d = summary?.get("adherence7d")?.jsonPrimitive?.intOrNull,
                    activeRemindersCount = summary?.get("activeRemindersCount")?.jsonPrimitive?.intOrNull ?: 0,
                )
            }
            return parseList(apiResp["myCaregivers"] as? JsonArray) to parseList(apiResp["monitoring"] as? JsonArray)
        }
        val fs = firestore ?: return emptyList<CaregiverLinkUi>() to emptyList()
        val asPatient = fs.collection("caregiverLinks").whereEqualTo("patientUserId", uid).get().await()
        val asCaregiver = fs.collection("caregiverLinks").whereEqualTo("caregiverUserId", uid).get().await()
        val myCg = asPatient.documents.filter { it.getString("status") == "active" }.map {
            CaregiverLinkUi(
                id = it.id,
                patientName = it.getString("patientName") ?: "Patient",
                caregiverName = it.getString("caregiverName") ?: "Caregiver",
                relationship = it.getString("relationship") ?: "Caregiver",
                notifyMissedDoses = it.getBoolean("notifyMissedDoses") ?: true,
            )
        }
        val mon = asCaregiver.documents.filter { it.getString("status") == "active" }.map {
            CaregiverLinkUi(
                id = it.id,
                patientName = it.getString("patientName") ?: "Patient",
                caregiverName = it.getString("caregiverName") ?: "Caregiver",
                relationship = it.getString("relationship") ?: "Caregiver",
                notifyMissedDoses = it.getBoolean("notifyMissedDoses") ?: true,
            )
        }
        return myCg to mon
    }

    suspend fun revokeCaregiverLink(linkId: String): Result<Unit> = runCatching {
        val apiOk = runCatching { apiService.revokeCaregiverLink(linkId); true }.getOrDefault(false)
        if (!apiOk) {
            val fs = firestore ?: error("Cloud sync is unavailable in this build.")
            fs.collection("caregiverLinks").document(linkId).delete().await()
        }
    }

    suspend fun exportEncryptedBackupJson(passphrase: String): String {
        val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date())
        val payload = buildJsonObject {
            put("exportedAt", iso)
            put("app", "Dawa Lens")
            put("medicines", json.encodeToJsonElement(kotlinx.serialization.builtins.ListSerializer(Medicine.serializer()), medicines.value))
            put("reminders", json.encodeToJsonElement(kotlinx.serialization.builtins.ListSerializer(Reminder.serializer()), reminders.value))
            put("doseLogs", json.encodeToJsonElement(kotlinx.serialization.builtins.ListSerializer(DoseLog.serializer()), doseLogs.value))
            put("wellnessLogs", json.encodeToJsonElement(kotlinx.serialization.builtins.ListSerializer(WellnessLog.serializer()), wellnessLogs.value))
            put("patients", json.encodeToJsonElement(kotlinx.serialization.builtins.ListSerializer(Patient.serializer()), patients.value))
        }
        return EncryptedBackupManager.encrypt(payload.toString(), passphrase, iso)
    }

    suspend fun deleteAccountPermanently(): Result<Unit> = runCatching {
        val user = auth?.currentUser
        if (user != null) {
            val serverOk = runCatching { apiService.deleteUserAccount(user.uid); true }.getOrDefault(false)
            if (!serverOk) {
                runCatching { firestore?.collection("users")?.document(user.uid)?.delete()?.await() }
                runCatching { user.delete().await() }
            }
        }
        runCatching { chatMessageDao.deleteAll() }
        clearAllData()
    }
}
