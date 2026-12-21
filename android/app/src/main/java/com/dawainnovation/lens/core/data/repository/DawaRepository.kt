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
import com.dawainnovation.lens.core.data.db.UserProfileDao
import com.dawainnovation.lens.core.data.db.UserProfileEntity
import com.dawainnovation.lens.core.data.db.WellnessLogDao
import com.dawainnovation.lens.core.data.db.WellnessLogEntity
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
import com.google.firebase.messaging.FirebaseMessaging
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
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
import kotlinx.serialization.json.put
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "DawaSync"

@Singleton
class DawaRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json,
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore,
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
    private val capacitorMigrator: CapacitorUpgradeMigrator,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()

    private val _isOnline = MutableStateFlow(checkCurrentConnectivity())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _currentUserId = MutableStateFlow(auth.currentUser?.uid)
    val currentUserId: StateFlow<String?> = _currentUserId.asStateFlow()

    private val _isEmailVerified = MutableStateFlow(auth.currentUser?.isEmailVerified ?: false)
    val isEmailVerified: StateFlow<Boolean> = _isEmailVerified.asStateFlow()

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

    fun dismissStreakCelebration() {
        _streakCelebration.value = null
    }

    fun activeCloudUid(): String? = _currentUserId.value ?: auth.currentUser?.uid

    suspend fun hasPendingOfflineOps(): Boolean = offlineOpDao.getAll().isNotEmpty()

    private fun normalizePatientId(raw: String?): String? =
        raw?.takeIf { it.isNotBlank() && it != "null" && it != "undefined" }

    // Scoped selectors matching active patient scope (null = Self)
    val scopedMedicines: StateFlow<List<Medicine>> =
        combine(medicines, prefsFlow) { meds, p ->
            meds.filter { (it.patientId ?: "") == (p.selectedPatientId ?: "") }
        }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    val scopedReminders: StateFlow<List<Reminder>> =
        combine(reminders, prefsFlow) { rems, p ->
            rems.filter { (it.patientId ?: "") == (p.selectedPatientId ?: "") }
        }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    val scopedDoseLogs: StateFlow<List<DoseLog>> =
        combine(doseLogs, prefsFlow) { logs, p ->
            logs.filter { (it.patientId ?: "") == (p.selectedPatientId ?: "") }
        }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    val scopedWellnessLogs: StateFlow<List<WellnessLog>> =
        combine(wellnessLogs, prefsFlow) { logs, p ->
            logs.filter { (it.patientId ?: "") == (p.selectedPatientId ?: "") }
        }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    private val snapshotListeners = mutableListOf<ListenerRegistration>()

    init {
        scope.launch {
            capacitorMigrator.migrateIfNeeded()
        }
        observeNetwork()
        auth.addAuthStateListener { firebaseAuth ->
            val user = firebaseAuth.currentUser
            _currentUserId.value = user?.uid
            _isEmailVerified.value = user?.isEmailVerified == true
            scope.launch {
                if (user != null) {
                    prefs.setStorageMode(StorageMode.CLOUD)
                    DawaTelemetry.updateUserSession(user.uid, "cloud")
                    loadUserProfile(user.uid)
                    registerFcmToken(user.uid)
                    syncLocalToCloud()
                    flushOfflineQueue()
                    attachFirestoreListeners(user.uid)
                    pullFreshCloudSnapshot()
                } else {
                    DawaTelemetry.updateUserSession(null, "local")
                    detachFirestoreListeners()
                    _userProfile.value = null
                }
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
    }

    private fun checkCurrentConnectivity(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val isValidated = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } else {
            true
        }
        return hasInternet && isValidated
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
                val hasInternet = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                val isValidated = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                } else {
                    true
                }
                val becameOnline = hasInternet && isValidated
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
        scope.launch {
            runCatching { auth.currentUser?.reload()?.await() }
            val u = auth.currentUser
            _currentUserId.value = u?.uid
            _isEmailVerified.value = u?.isEmailVerified == true
        }
    }

    suspend fun refreshOnForeground() {
        val online = checkCurrentConnectivity()
        _isOnline.value = online
        val uid = activeCloudUid() ?: return
        if (snapshotListeners.isEmpty()) {
            attachFirestoreListeners(uid)
        }
        if (online) {
            syncLocalToCloud()
            flushOfflineQueue()
            pullFreshCloudSnapshot()
        }
    }

    private suspend fun loadUserProfile(uid: String) {
        userProfileDao.getById(uid)?.let { _userProfile.value = it.toModel(json) }
        if (!_isOnline.value) return
        runCatching {
            val snap = withTimeout(10_000L) {
                firestore.collection("users").document(uid).get().await()
            }
            if (snap.exists()) {
                val prof = snap.toUserProfile(uid)
                _userProfile.value = prof
                userProfileDao.upsert(UserProfileEntity.fromModel(prof, json))
            }
        }.onFailure { Log.w(TAG, "loadUserProfile failed: ${it.message}") }
    }

    private suspend fun registerFcmToken(uid: String) {
        runCatching {
            val token = FirebaseMessaging.getInstance().token.await()
            prefs.setFcmToken(token)
            firestore.collection("users").document(uid)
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
    }

    private fun attachFirestoreListeners(uid: String) {
        detachFirestoreListeners()

        snapshotListeners += firestore.collection("users").document(uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "users listener error: ${err.message}")
                    return@addSnapshotListener
                }
                if (snap == null || !snap.exists()) return@addSnapshotListener
                scope.launch {
                    val prof = snap.toUserProfile(uid)
                    _userProfile.value = prof
                    userProfileDao.upsert(UserProfileEntity.fromModel(prof, json))
                }
            }

        snapshotListeners += firestore.collection("medicines")
            .whereEqualTo("userId", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "medicines listener error: ${err.message}")
                    return@addSnapshotListener
                }
                if (snap == null) return@addSnapshotListener
                if (snap.isEmpty && (snap.metadata.isFromCache || !_isOnline.value)) return@addSnapshotListener
                scope.launch {
                    val items = snap.documents.mapNotNull { it.toMedicine(uid) }
                    reconcileMedicines(uid, items)
                }
            }

        snapshotListeners += firestore.collection("reminders")
            .whereEqualTo("userId", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "reminders listener error: ${err.message}")
                    return@addSnapshotListener
                }
                if (snap == null) return@addSnapshotListener
                if (snap.isEmpty && (snap.metadata.isFromCache || !_isOnline.value)) return@addSnapshotListener
                scope.launch {
                    val items = snap.documents.mapNotNull { it.toReminder(uid) }
                    reconcileReminders(uid, items)
                }
            }

        snapshotListeners += firestore.collection("doseLogs")
            .whereEqualTo("userId", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "doseLogs listener error: ${err.message}")
                    return@addSnapshotListener
                }
                if (snap == null) return@addSnapshotListener
                if (snap.isEmpty && (snap.metadata.isFromCache || !_isOnline.value)) return@addSnapshotListener
                scope.launch {
                    val items = snap.documents.mapNotNull { it.toDoseLog(uid) }
                    reconcileDoseLogs(uid, items)
                }
            }

        snapshotListeners += firestore.collection("patients")
            .whereEqualTo("managedBy", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "patients listener error: ${err.message}")
                    return@addSnapshotListener
                }
                if (snap == null) return@addSnapshotListener
                if (snap.isEmpty && (snap.metadata.isFromCache || !_isOnline.value)) return@addSnapshotListener
                scope.launch {
                    val items = snap.documents.mapNotNull { it.toPatient(uid) }
                    reconcilePatients(uid, items)
                }
            }

        snapshotListeners += firestore.collection("wellnessLogs")
            .whereEqualTo("userId", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "wellnessLogs listener error: ${err.message}")
                    return@addSnapshotListener
                }
                if (snap == null) return@addSnapshotListener
                if (snap.isEmpty && (snap.metadata.isFromCache || !_isOnline.value)) return@addSnapshotListener
                scope.launch {
                    val items = snap.documents.mapNotNull { it.toWellnessLog(uid) }
                    reconcileWellnessLogs(uid, items)
                }
            }

        snapshotListeners += firestore.collection("scheduleAuditLogs")
            .whereEqualTo("userId", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "scheduleAuditLogs listener error: ${err.message}")
                    return@addSnapshotListener
                }
                if (snap == null) return@addSnapshotListener
                if (snap.isEmpty && (snap.metadata.isFromCache || !_isOnline.value)) return@addSnapshotListener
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
            .filter { it.userId == uid && it.id !in cloudIds && it.id !in pendingWriteIds }
            .forEach { medicineDao.deleteById(it.id) }

        val toUpsert = cloudItems.filter { it.id !in pendingDeleteIds && it.id !in pendingWriteIds }
        if (toUpsert.isNotEmpty()) {
            medicineDao.upsertAll(toUpsert.map { MedicineEntity.fromModel(it) })
        }
    }

    private suspend fun reconcileReminders(uid: String, cloudItems: List<Reminder>) {
        val ops = offlineOpDao.getAll().filter { it.collection == "reminders" }
        val pendingDeleteIds = ops.filter { it.type.startsWith("delete-") }.map { it.docId }.toSet()
        val pendingWriteIds = ops.filter { !it.type.startsWith("delete-") }.map { it.docId }.toSet()
        val cloudIds = cloudItems.map { it.id }.toSet()

        val deletedIds = reminderDao.getAll()
            .filter { it.userId == uid && it.id !in cloudIds && it.id !in pendingWriteIds }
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

        alarmManager.scheduleAllReminders(reminderDao.getAll().map { it.toModel(json) })
    }

    private suspend fun reconcileDoseLogs(uid: String, cloudItems: List<DoseLog>) {
        val ops = offlineOpDao.getAll().filter { it.collection == "doseLogs" }
        val pendingDeleteIds = ops.filter { it.type.startsWith("delete-") }.map { it.docId }.toSet()
        val pendingWriteIds = ops.filter { !it.type.startsWith("delete-") }.map { it.docId }.toSet()
        val cloudIds = cloudItems.map { it.id }.toSet()

        doseLogDao.getAll()
            .filter { it.userId == uid && it.id !in cloudIds && it.id !in pendingWriteIds }
            .forEach { doseLogDao.deleteById(it.id) }

        val toUpsert = cloudItems.filter { it.id !in pendingDeleteIds && it.id !in pendingWriteIds }
        if (toUpsert.isNotEmpty()) {
            doseLogDao.upsertAll(toUpsert.map { DoseLogEntity.fromModel(it) })
        }
    }

    private suspend fun reconcilePatients(uid: String, cloudItems: List<Patient>) {
        val ops = offlineOpDao.getAll().filter { it.collection == "patients" }
        val pendingDeleteIds = ops.filter { it.type.startsWith("delete-") }.map { it.docId }.toSet()
        val pendingWriteIds = ops.filter { !it.type.startsWith("delete-") }.map { it.docId }.toSet()
        val cloudIds = cloudItems.map { it.id }.toSet()

        patientDao.getAll()
            .filter { it.managedBy == uid && it.id !in cloudIds && it.id !in pendingWriteIds }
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
            .filter { it.userId == uid && it.id !in cloudIds && it.id !in pendingWriteIds }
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
            .filter { it.userId == uid && it.id !in cloudIds && it.id !in pendingWriteIds }
            .forEach { auditLogDao.deleteById(it.id) }

        val toUpsert = cloudItems.filter { it.id !in pendingDeleteIds && it.id !in pendingWriteIds }
        if (toUpsert.isNotEmpty()) {
            auditLogDao.upsertAll(toUpsert.map { ScheduleAuditLogEntity.fromModel(it) })
        }
    }

    suspend fun pullFreshCloudSnapshot() {
        val uid = activeCloudUid() ?: return
        if (!checkCurrentConnectivity()) {
            _isOnline.value = false
            return
        }
        _isOnline.value = true

        runCatching {
            withTimeout(15_000L) {
                val userSnap = firestore.collection("users").document(uid).get().await()
                if (userSnap.exists()) {
                    val prof = userSnap.toUserProfile(uid)
                    _userProfile.value = prof
                    userProfileDao.upsert(UserProfileEntity.fromModel(prof, json))
                }

                val medsSnap = firestore.collection("medicines").whereEqualTo("userId", uid).get().await()
                val remsSnap = firestore.collection("reminders").whereEqualTo("userId", uid).get().await()
                val logsSnap = firestore.collection("doseLogs").whereEqualTo("userId", uid).get().await()
                val patsSnap = firestore.collection("patients").whereEqualTo("managedBy", uid).get().await()
                val wellSnap = firestore.collection("wellnessLogs").whereEqualTo("userId", uid).get().await()
                val auditSnap = firestore.collection("scheduleAuditLogs").whereEqualTo("userId", uid).get().await()

                reconcilePatients(uid, patsSnap.documents.mapNotNull { it.toPatient(uid) })
                reconcileMedicines(uid, medsSnap.documents.mapNotNull { it.toMedicine(uid) })
                reconcileReminders(uid, remsSnap.documents.mapNotNull { it.toReminder(uid) })
                reconcileDoseLogs(uid, logsSnap.documents.mapNotNull { it.toDoseLog(uid) })
                reconcileWellnessLogs(uid, wellSnap.documents.mapNotNull { it.toWellnessLog(uid) })
                reconcileScheduleAuditLogs(uid, auditSnap.documents.mapNotNull { it.toScheduleAuditLog(uid) })
                prefs.setLastSyncTimestamp(ScheduleLogic.nowIso())
            }
        }.onFailure {
            Log.w(TAG, "pullFreshCloudSnapshot failed: ${it.message}")
        }
    }

    // --- Profile & Settings ---

    suspend fun completeOnboarding(name: String, dateOfBirth: String, gender: String) {
        val uid = activeCloudUid() ?: return
        val email = auth.currentUser?.email
        val existing = _userProfile.value
        val prof = UserProfile(
            id = uid,
            name = name.trim(),
            email = email,
            dateOfBirth = dateOfBirth,
            gender = gender,
            isProfessional = existing?.isProfessional ?: false,
            language = existing?.language ?: "en",
            photoURL = existing?.photoURL ?: auth.currentUser?.photoUrl?.toString(),
            allergies = existing?.allergies.orEmpty(),
            conditions = existing?.conditions.orEmpty(),
        )
        _userProfile.value = prof
        userProfileDao.upsert(UserProfileEntity.fromModel(prof, json))
        val map = buildMap<String, Any?> {
            put("id", uid)
            put("name", prof.name)
            put("email", email)
            put("dateOfBirth", dateOfBirth)
            put("gender", gender)
            put("language", prof.language)
            put("updatedAt", ScheduleLogic.nowIso())
        }.filterValues { it != null }
        syncWriteOrQueue("update-profile", "users", uid, map, uid)
    }

    suspend fun updateUserProfile(updates: Map<String, Any?>) {
        val uid = activeCloudUid() ?: return
        val cur = _userProfile.value ?: UserProfile(id = uid, email = auth.currentUser?.email)
        val merged = cur.copy(
            name = (updates["name"] as? String)?.trim() ?: cur.name,
            dateOfBirth = (updates["dateOfBirth"] as? String) ?: cur.dateOfBirth,
            gender = (updates["gender"] as? String) ?: cur.gender,
            language = (updates["language"] as? String) ?: cur.language,
            photoURL = (updates["photoURL"] as? String) ?: cur.photoURL,
        )
        _userProfile.value = merged
        userProfileDao.upsert(UserProfileEntity.fromModel(merged, json))
        val payload = updates.toMutableMap().apply {
            remove("role")
            remove("isAdmin")
            remove("isProfessional")
            put("id", uid)
            put("updatedAt", ScheduleLogic.nowIso())
        }.filterValues { it != null }
        syncWriteOrQueue("update-profile", "users", uid, payload, uid)
    }

    suspend fun setSelectedPatient(patientId: String?) = prefs.setSelectedPatientId(patientId)
    suspend fun setHasSeenWelcome(seen: Boolean) = prefs.setHasSeenWelcome(seen)
    suspend fun setThemeMode(mode: com.dawainnovation.lens.ui.theme.ThemeMode) = prefs.setThemeMode(mode)
    suspend fun setAdaptiveMoodEnabled(enabled: Boolean) = prefs.setAdaptiveMoodEnabled(enabled)
    suspend fun setIsProfessionalMode(enabled: Boolean) = prefs.setIsProfessionalMode(enabled)
    suspend fun setSoundId(soundId: String) = prefs.setSelectedSoundId(soundId)

    suspend fun switchStorageMode(mode: StorageMode) {
        prefs.setStorageMode(mode)
        if (mode == StorageMode.LOCAL) {
            detachFirestoreListeners()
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

    private fun medicineToFirestoreMap(item: Medicine, uid: String): Map<String, Any?> = buildMap<String, Any?> {
        put("id", item.id)
        put("userId", uid)
        put("name", item.name)
        put("genericName", item.genericName)
        put("dosage", item.dosage)
        put("form", item.form)
        put("totalQuantity", item.totalQuantity)
        put("currentQuantity", item.currentQuantity)
        put("dosagePerDose", item.dosagePerDose)
        put("frequencyPerDay", item.frequencyPerDay)
        put("unit", item.unit)
        put("notes", item.notes)
        put("rxcui", item.rxcui)
        put("imageUrl", item.imageUrl)
        put("color", item.color)
        put("icon", item.icon)
        put("patientId", normalizePatientId(item.patientId))
        put("addedAt", item.addedAt.ifBlank { ScheduleLogic.nowIso() })
        put("updatedAt", item.updatedAt)
        put("isConflict", item.isConflict)
    }.filterValues { it != null }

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
        alarmManager.scheduleAllReminders(reminderDao.getAll().map { it.toModel(json) })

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
        alarmManager.scheduleAllReminders(reminderDao.getAll().map { it.toModel(json) })

        if (cloudUid != null) {
            val map = reminderToFirestoreMap(updated, cloudUid)
            syncWriteOrQueue("update-reminder", "reminders", updated.id, map, cloudUid)
        }
    }

    suspend fun deleteReminder(id: String) {
        reminderDao.deleteById(id)
        NativeRecurrenceStore.removeReminder(context, id)
        alarmManager.cancelReminderAlarm(id)
        alarmManager.scheduleAllReminders(reminderDao.getAll().map { it.toModel(json) })

        val cloudUid = activeCloudUid() ?: return
        syncDeleteOrQueue("delete-reminder", "reminders", id, cloudUid)
    }

    private fun reminderToFirestoreMap(item: Reminder, uid: String): Map<String, Any?> = buildMap<String, Any?> {
        put("id", item.id)
        put("userId", uid)
        put("medicineId", item.medicineId)
        put("medicineName", item.medicineName)
        put("dose", item.dose)
        put("time", item.time)
        put("repeatSchedule", item.repeatSchedule)
        put("repeatDays", item.repeatDays)
        put("notes", item.notes)
        put("enabled", item.enabled)
        put("color", item.color)
        put("icon", item.icon)
        put("patientId", normalizePatientId(item.patientId))
        put("patientName", item.patientName)
        put("createdAt", item.createdAt.ifBlank { ScheduleLogic.nowIso() })
        put("updatedAt", item.updatedAt)
    }.filterValues { it != null }

    suspend fun rescheduleAllPersistedAlarms(): Boolean {
        com.dawainnovation.lens.adherence.AlarmReceiver.ensureChannels(context)
        val persisted = reminderDao.getAll().map { it.toModel(json) }
        alarmManager.scheduleAllReminders(persisted)
        return persisted.any { it.enabled }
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

        var entry = DoseLog(
            id = logId,
            reminderId = reminderId,
            medicineId = reminder?.medicineId,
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
            // 1. Stock decrement
            val med = medicines.value.find {
                it.id == reminder?.medicineId || it.name.equals(medicineName, ignoreCase = true)
            }
            if (med != null && med.currentQuantity != null) {
                val nextQty = (med.currentQuantity - (med.dosagePerDose ?: 1.0)).coerceAtLeast(0.0)
                updateMedicine(med.copy(currentQuantity = nextQty))
            }

            // 2. Dynamic schedule shifting
            if (reminder != null && reminder.repeatSchedule != "once") {
                val schedDate = ScheduleLogic.parseIsoToDate(scheduledTime)
                val actualDate = Date()
                if (schedDate != null) {
                    val diffMins = ((actualDate.time - schedDate.time) / 60_000L).toInt()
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
                                    val auditMap = buildMap<String, Any?> {
                                        put("id", audit.id)
                                        put("reminderId", audit.reminderId)
                                        put("medicineName", audit.medicineName)
                                        put("originalTime", audit.originalTime)
                                        put("adjustedTime", audit.adjustedTime)
                                        put("actionTime", audit.actionTime)
                                        put("triggerEvent", audit.triggerEvent)
                                        put("timeOffsetMinutes", audit.timeOffsetMinutes)
                                        put("userId", cloudUid)
                                        put("patientId", effPatientId)
                                        put("createdAt", nowIso)
                                    }.filterValues { it != null }
                                    syncWriteOrQueue("add-schedule-audit", "scheduleAuditLogs", audit.id, auditMap, cloudUid)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (reminder != null && reminder.repeatSchedule == "once" && action in listOf("taken", "skipped", "missed")) {
            deleteReminder(reminder.id)
        } else if (action == "taken" && reminder != null) {
            alarmManager.firePostDoseEncouragement(medicineName)
            evaluateSmartScheduleSuggestion(reminder)
            evaluateStreakMilestone(effPatientId)
        } else if (action == "taken") {
            alarmManager.firePostDoseEncouragement(medicineName)
        }

        if (cloudUid != null) {
            val map = buildMap<String, Any?> {
                put("id", entry.id)
                put("reminderId", entry.reminderId)
                put("medicineId", entry.medicineId)
                put("medicineName", entry.medicineName)
                put("dose", entry.dose)
                put("scheduledTime", entry.scheduledTime)
                put("actionTime", entry.actionTime)
                put("action", entry.action)
                put("isSnoozed", entry.isSnoozed)
                put("snoozeUntil", entry.snoozeUntil)
                put("patientId", entry.patientId)
                put("userId", cloudUid)
                put("idempotencyKey", entry.idempotencyKey)
            }.filterValues { it != null }
            syncWriteOrQueue("add-dose-log", "doseLogs", logId, map, cloudUid)
        }
        return entry
    }

    suspend fun deleteDoseLog(id: String) {
        doseLogDao.deleteById(id)
        val cloudUid = activeCloudUid() ?: return
        syncDeleteOrQueue("delete-dose-log", "doseLogs", id, cloudUid)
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
        if (item.mood != null && item.mood in 1..5) {
            prefs.setActiveMoodLevel(item.mood)
        }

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

    private fun patientToFirestoreMap(item: Patient, uid: String): Map<String, Any?> = buildMap<String, Any?> {
        put("id", item.id)
        put("managedBy", uid)
        put("name", item.name)
        put("age", item.age)
        put("dateOfBirth", item.dateOfBirth)
        put("gender", item.gender)
        put("weight", item.weight)
        put("relation", item.relation)
        put("type", item.type)
        put("conditions", item.conditions)
        put("allergies", item.allergies)
        put("bloodType", item.bloodType)
        put("color", item.color)
        put("notes", item.notes)
        put("createdAt", item.createdAt.ifBlank { ScheduleLogic.nowIso() })
        put("updatedAt", item.updatedAt)
    }.filterValues { it != null }

    // --- Cloud Sync Helpers (Compaction, Timeouts, Dependency Ordering, Conflict Check) ---

    private suspend fun syncWriteOrQueue(
        opType: String,
        collectionName: String,
        docId: String,
        data: Map<String, Any?>,
        uid: String,
    ) {
        if (checkCurrentConnectivity()) {
            _isOnline.value = true
            val ok = runCatching {
                withTimeout(10_000L) {
                    firestore.collection(collectionName).document(docId)
                        .set(data, SetOptions.merge())
                        .await()
                }
                true
            }.onFailure { err ->
                Log.w(TAG, "Write $collectionName/$docId failed, queueing offline: ${err.message}")
            }.getOrDefault(false)
            if (ok) {
                prefs.setLastSyncTimestamp(ScheduleLogic.nowIso())
                return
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
        if (checkCurrentConnectivity()) {
            _isOnline.value = true
            val ok = runCatching {
                withTimeout(10_000L) {
                    firestore.collection(collectionName).document(docId).delete().await()
                }
                true
            }.recover { err ->
                if (err is FirebaseFirestoreException && err.code == FirebaseFirestoreException.Code.NOT_FOUND) {
                    true
                } else {
                    Log.w(TAG, "Delete $collectionName/$docId failed, queueing offline: ${err.message}")
                    false
                }
            }.getOrDefault(false)
            if (ok) {
                prefs.setLastSyncTimestamp(ScheduleLogic.nowIso())
                return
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

        var syncedCount = 0
        for (op in ops) {
            if (op.userId != "local" && op.userId != uid) continue

            val success = runCatching {
                val docRef = firestore.collection(op.collection).document(op.docId)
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
                        }

                        // Timestamp-aware conflict resolution on updates: never overwrite newer cloud data
                        if (op.type.startsWith("update-")) {
                            val cloudSnap = runCatching {
                                withTimeout(10_000L) { docRef.get().await() }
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
                    Log.w(TAG, "Flush failed for ${op.collection}/${op.docId}: ${err.message}")
                    false
                }
            }.getOrDefault(false)

            if (success) {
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
            if (v == null) null else key to anyToJsonElement(v)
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
            ((act - sch) / 60_000L).toInt()
        }
        if (offsets.size < 3) return
        val allLate = offsets.all { it > 5 }
        val allEarly = offsets.all { it < -5 }
        if (!allLate && !allEarly) return
        val avg = offsets.sum() / offsets.size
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
        val activeRems = reminders.value.filter { it.enabled && (it.patientId ?: "") == (patientId ?: "") }
        if (activeRems.isEmpty()) return

        val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val cal = java.util.Calendar.getInstance()
        val scopedLogs = doseLogs.value.filter { (it.patientId ?: "") == (patientId ?: "") && it.action == "taken" }

        var streak = 0
        for (offset in 0 until 365) {
            val c = (cal.clone() as java.util.Calendar).apply { add(java.util.Calendar.DAY_OF_YEAR, -offset) }
            val dayKey = dayFmt.format(c.time)
            val allTakenOnDay = activeRems.all { rem ->
                scopedLogs.any { log -> log.reminderId == rem.id && log.actionTime.startsWith(dayKey) }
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
    suspend fun syncLocalToCloud(): Int {
        val uid = activeCloudUid() ?: return 0
        var syncedCount = 0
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

        val allMeds = medicineDao.getAll().map { it.toModel() }
        val cloudNames = allMeds.filter { it.userId == uid }.map { it.name.lowercase() }.toMutableSet()
        for (med in allMeds.filter { it.userId == "local" }) {
            if (cloudNames.contains(med.name.lowercase())) {
                medicineDao.upsert(MedicineEntity.fromModel(med.copy(isConflict = true, userId = uid)))
                continue
            }
            cloudNames += med.name.lowercase()
            val mappedPat = normalizePatientId(med.patientId?.let { patientIdMap[it] ?: it })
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
        prefs.clearAll()
    }

    suspend fun logout() {
        detachFirestoreListeners()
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
        prefs.setSelectedPatientId(null)
        auth.signOut()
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
        name = readString("name") ?: readString("displayName") ?: auth.currentUser?.displayName ?: "",
        email = readString("email") ?: auth.currentUser?.email,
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
}
