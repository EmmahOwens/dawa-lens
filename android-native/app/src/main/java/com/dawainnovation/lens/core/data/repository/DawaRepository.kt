package com.dawainnovation.lens.core.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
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
import com.dawainnovation.lens.core.data.model.OfflineOp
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
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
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
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.Date
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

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
                    attachFirestoreListeners(user.uid)
                    flushOfflineQueue()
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
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun observeNetwork() {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val req = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        cm.registerNetworkCallback(req, object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                _isOnline.value = true
                scope.launch { flushOfflineQueue() }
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

    private suspend fun loadUserProfile(uid: String) {
        userProfileDao.getById(uid)?.let { _userProfile.value = it.toModel(json) }
        runCatching {
            val snap = firestore.collection("users").document(uid).get().await()
            if (snap.exists()) {
                val prof = UserProfile(
                    id = uid,
                    name = snap.getString("name") ?: snap.getString("displayName") ?: auth.currentUser?.displayName ?: "",
                    email = snap.getString("email") ?: auth.currentUser?.email,
                    dateOfBirth = snap.getString("dateOfBirth"),
                    gender = snap.getString("gender"),
                    isProfessional = snap.getBoolean("isProfessional") ?: false,
                    language = snap.getString("language") ?: "en",
                    photoURL = snap.getString("photoURL"),
                )
                _userProfile.value = prof
                userProfileDao.upsert(UserProfileEntity.fromModel(prof, json))
            }
        }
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
        }
    }

    private fun detachFirestoreListeners() {
        snapshotListeners.forEach { runCatching { it.remove() } }
        snapshotListeners.clear()
    }

    private fun attachFirestoreListeners(uid: String) {
        detachFirestoreListeners()

        snapshotListeners += firestore.collection("medicines")
            .whereEqualTo("userId", uid)
            .addSnapshotListener { snap, _ ->
                if (snap == null) return@addSnapshotListener
                scope.launch {
                    val items = snap.documents.mapNotNull { it.toMedicine(uid) }
                    medicineDao.upsertAll(items.map { MedicineEntity.fromModel(it) })
                }
            }

        snapshotListeners += firestore.collection("reminders")
            .whereEqualTo("userId", uid)
            .addSnapshotListener { snap, _ ->
                if (snap == null) return@addSnapshotListener
                scope.launch {
                    val items = snap.documents.mapNotNull { it.toReminder(uid) }
                    reminderDao.upsertAll(items.map { ReminderEntity.fromModel(it, json) })
                    alarmManager.scheduleAllReminders(reminderDao.getAll().map { it.toModel(json) })
                }
            }

        snapshotListeners += firestore.collection("doseLogs")
            .whereEqualTo("userId", uid)
            .addSnapshotListener { snap, _ ->
                if (snap == null) return@addSnapshotListener
                scope.launch {
                    val items = snap.documents.mapNotNull { it.toDoseLog(uid) }
                    doseLogDao.upsertAll(items.map { DoseLogEntity.fromModel(it) })
                }
            }

        snapshotListeners += firestore.collection("patients")
            .whereEqualTo("managedBy", uid)
            .addSnapshotListener { snap, _ ->
                if (snap == null) return@addSnapshotListener
                scope.launch {
                    val items = snap.documents.mapNotNull { it.toPatient(uid) }
                    patientDao.upsertAll(items.map { PatientEntity.fromModel(it, json) })
                }
            }

        snapshotListeners += firestore.collection("wellnessLogs")
            .whereEqualTo("userId", uid)
            .addSnapshotListener { snap, _ ->
                if (snap == null) return@addSnapshotListener
                scope.launch {
                    val items = snap.documents.mapNotNull { it.toWellnessLog(uid) }
                    wellnessLogDao.upsertAll(items.map { WellnessLogEntity.fromModel(it, json) })
                }
            }
    }

    // --- Profile & Settings ---

    suspend fun completeOnboarding(name: String, dateOfBirth: String, gender: String) {
        val uid = _currentUserId.value ?: return
        val email = auth.currentUser?.email
        val prof = UserProfile(
            id = uid,
            name = name.trim(),
            email = email,
            dateOfBirth = dateOfBirth,
            gender = gender,
            language = "en",
        )
        _userProfile.value = prof
        userProfileDao.upsert(UserProfileEntity.fromModel(prof, json))
        firestore.collection("users").document(uid)
            .set(
                mapOf(
                    "id" to uid,
                    "name" to prof.name,
                    "email" to email,
                    "dateOfBirth" to dateOfBirth,
                    "gender" to gender,
                    "language" to "en",
                ),
                SetOptions.merge(),
            )
            .await()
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
            _currentUserId.value?.let { attachFirestoreListeners(it) }
        }
    }

    // --- Medicines ---

    suspend fun addMedicine(med: Medicine, emitToast: Boolean = true): Medicine {
        val uid = if (prefsFlow.value.storageMode == StorageMode.LOCAL) "local" else (_currentUserId.value ?: "local")
        val id = med.id.ifBlank { "lmed-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(6)}" }
        val patientId = med.patientId ?: prefsFlow.value.selectedPatientId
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

        if (uid != "local" && prefsFlow.value.storageMode == StorageMode.CLOUD) {
            val map = mapOf(
                "id" to item.id,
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
                "color" to item.color,
                "icon" to item.icon,
                "patientId" to item.patientId,
                "userId" to uid,
                "addedAt" to item.addedAt,
            ).filterValues { it != null }
            syncWriteOrQueue("add-medicine", "medicines", id, map, uid)
        }
        return item
    }

    suspend fun updateMedicine(medicine: Medicine) {
        val updated = medicine.copy(updatedAt = ScheduleLogic.nowIso())
        medicineDao.upsert(MedicineEntity.fromModel(updated))
        val uid = _currentUserId.value ?: return
        if (prefsFlow.value.storageMode == StorageMode.CLOUD) {
            val map = mapOf(
                "name" to updated.name,
                "genericName" to updated.genericName,
                "dosage" to updated.dosage,
                "totalQuantity" to updated.totalQuantity,
                "currentQuantity" to updated.currentQuantity,
                "dosagePerDose" to updated.dosagePerDose,
                "frequencyPerDay" to updated.frequencyPerDay,
                "unit" to updated.unit,
                "notes" to updated.notes,
                "color" to updated.color,
                "icon" to updated.icon,
                "updatedAt" to updated.updatedAt,
            ).filterValues { it != null }
            syncWriteOrQueue("update-medicine", "medicines", updated.id, map, uid)
        }
    }

    suspend fun deleteMedicine(id: String) {
        medicineDao.deleteById(id)
        val uid = _currentUserId.value ?: return
        if (prefsFlow.value.storageMode == StorageMode.CLOUD) {
            syncDeleteOrQueue("delete-medicine", "medicines", id, uid)
        }
    }

    // --- Reminders ---

    suspend fun addReminder(rem: Reminder): Reminder {
        val uid = if (prefsFlow.value.storageMode == StorageMode.LOCAL) "local" else (_currentUserId.value ?: "local")
        val id = rem.id.ifBlank { "lrem-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(6)}" }
        val effPatientId = rem.patientId ?: prefsFlow.value.selectedPatientId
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

        if (uid != "local" && prefsFlow.value.storageMode == StorageMode.CLOUD) {
            val map = buildMap<String, Any?> {
                put("id", item.id)
                put("medicineId", item.medicineId)
                put("medicineName", item.medicineName)
                put("dose", item.dose)
                put("time", item.time)
                put("repeatSchedule", item.repeatSchedule)
                put("repeatDays", item.repeatDays)
                put("notes", item.notes)
                put("enabled", item.enabled)
                put("patientId", item.patientId)
                put("patientName", item.patientName)
                put("userId", uid)
                put("createdAt", item.createdAt)
                put("color", item.color)
                put("icon", item.icon)
            }.filterValues { it != null }
            syncWriteOrQueue("add-reminder", "reminders", id, map, uid)
        }
        return item
    }

    suspend fun updateReminder(rem: Reminder) {
        val updated = rem.copy(updatedAt = ScheduleLogic.nowIso())
        reminderDao.upsert(ReminderEntity.fromModel(updated, json))
        alarmManager.scheduleAllReminders(reminderDao.getAll().map { it.toModel(json) })

        val uid = _currentUserId.value ?: return
        if (prefsFlow.value.storageMode == StorageMode.CLOUD) {
            val map = buildMap<String, Any?> {
                put("medicineName", updated.medicineName)
                put("dose", updated.dose)
                put("time", updated.time)
                put("repeatSchedule", updated.repeatSchedule)
                put("repeatDays", updated.repeatDays)
                put("notes", updated.notes)
                put("enabled", updated.enabled)
                put("updatedAt", updated.updatedAt)
            }.filterValues { it != null }
            syncWriteOrQueue("update-reminder", "reminders", updated.id, map, uid)
        }
    }

    suspend fun deleteReminder(id: String) {
        reminderDao.deleteById(id)
        NativeRecurrenceStore.removeReminder(context, id)
        alarmManager.cancelReminderAlarm(id)
        alarmManager.scheduleAllReminders(reminderDao.getAll().map { it.toModel(json) })

        val uid = _currentUserId.value ?: return
        if (prefsFlow.value.storageMode == StorageMode.CLOUD) {
            syncDeleteOrQueue("delete-reminder", "reminders", id, uid)
        }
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
        val uid = if (prefsFlow.value.storageMode == StorageMode.LOCAL) "local" else (_currentUserId.value ?: "local")
        val reminder = reminders.value.find { it.id == reminderId }
        val effPatientId = patientId ?: reminder?.patientId ?: prefsFlow.value.selectedPatientId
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
                                val nextSlot = shift.newTimes[(slotIdx + 1) % shift.newTimes.size]
                                alarmManager.scheduleAdjustmentNotification(
                                    medicineName = reminder.medicineName,
                                    nextDoseTime = nextSlot,
                                    absDiffMinutes = kotlin.math.abs(diffMins),
                                    direction = if (diffMins < 0) "earlier" else "later",
                                    hasSubsequentSlots = shift.newTimes.size > 1,
                                )
                                val audit = ScheduleAuditLog(
                                    id = "audit-${System.currentTimeMillis()}",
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
                            }
                        }
                    }
                }
            }
        }

        if (reminder != null && reminder.repeatSchedule == "once" && action in listOf("taken", "skipped", "missed")) {
            deleteReminder(reminder.id)
        } else if (action == "taken" && reminder != null) {
            evaluateSmartScheduleSuggestion(reminder)
            evaluateStreakMilestone(effPatientId)
        }

        if (uid != "local" && prefsFlow.value.storageMode == StorageMode.CLOUD) {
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
                put("patientId", entry.patientId)
                put("userId", uid)
                put("idempotencyKey", entry.idempotencyKey)
            }.filterValues { it != null }
            syncWriteOrQueue("add-dose-log", "doseLogs", logId, map, uid)
        }
        return entry
    }

    suspend fun deleteDoseLog(id: String) {
        doseLogDao.deleteById(id)
        val uid = _currentUserId.value ?: return
        if (prefsFlow.value.storageMode == StorageMode.CLOUD) {
            syncDeleteOrQueue("delete-dose-log", "doseLogs", id, uid)
        }
    }

    // --- Wellness Logs ---

    suspend fun addWellnessLog(log: WellnessLog): WellnessLog {
        val uid = if (prefsFlow.value.storageMode == StorageMode.LOCAL) "local" else (_currentUserId.value ?: "local")
        val id = log.id.ifBlank { "lwell-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(5)}" }
        val effPatientId = log.patientId ?: prefsFlow.value.selectedPatientId
        val item = log.copy(
            id = id,
            userId = uid,
            patientId = effPatientId,
            timestamp = log.timestamp.ifBlank { ScheduleLogic.nowIso() },
        )
        wellnessLogDao.upsert(WellnessLogEntity.fromModel(item, json))
        if (item.mood != null && item.mood in 1..5) {
            prefs.setActiveMoodLevel(item.mood)
        }

        if (uid != "local" && prefsFlow.value.storageMode == StorageMode.CLOUD) {
            val nestedData = buildMap<String, Any?> {
                put("mood", item.mood)
                put("energy", item.energy)
                put("symptoms", item.symptoms)
                item.data?.forEach { (k, v) ->
                    when (v) {
                        is JsonPrimitive -> put(k, v.content)
                        is JsonObject -> {
                            put(
                                k,
                                v.entries.associate { (ik, iv) ->
                                    ik to (iv as? JsonPrimitive)?.content
                                },
                            )
                        }
                        else -> {}
                    }
                }
            }.filterValues { it != null }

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
                put("userId", uid)
            }.filterValues { it != null }
            syncWriteOrQueue("add-wellness-log", "wellnessLogs", id, map, uid)
        }
        return item
    }

    suspend fun deleteWellnessLog(id: String) {
        wellnessLogDao.deleteById(id)
        val uid = _currentUserId.value ?: return
        if (prefsFlow.value.storageMode == StorageMode.CLOUD) {
            syncDeleteOrQueue("delete-wellness-log", "wellnessLogs", id, uid)
        }
    }

    // --- Patients ---

    suspend fun addPatient(p: Patient): Patient {
        val uid = if (prefsFlow.value.storageMode == StorageMode.LOCAL) "local" else (_currentUserId.value ?: "local")
        val id = p.id.ifBlank { "lpat-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(6)}" }
        val item = p.copy(
            id = id,
            managedBy = uid,
            createdAt = p.createdAt.ifBlank { ScheduleLogic.nowIso() },
        )
        patientDao.upsert(PatientEntity.fromModel(item, json))
        if (uid != "local" && prefsFlow.value.storageMode == StorageMode.CLOUD) {
            val map = buildMap<String, Any?> {
                put("id", item.id)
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
                put("managedBy", uid)
                put("createdAt", item.createdAt)
            }.filterValues { it != null }
            syncWriteOrQueue("add-patient", "patients", id, map, uid)
        }
        return item
    }

    suspend fun updatePatient(p: Patient) {
        val updated = p.copy(updatedAt = ScheduleLogic.nowIso())
        patientDao.upsert(PatientEntity.fromModel(updated, json))
        val uid = _currentUserId.value ?: return
        if (prefsFlow.value.storageMode == StorageMode.CLOUD) {
            val map = buildMap<String, Any?> {
                put("name", updated.name)
                put("age", updated.age)
                put("dateOfBirth", updated.dateOfBirth)
                put("gender", updated.gender)
                put("weight", updated.weight)
                put("relation", updated.relation)
                put("conditions", updated.conditions)
                put("allergies", updated.allergies)
                put("bloodType", updated.bloodType)
                put("color", updated.color)
                put("notes", updated.notes)
                put("updatedAt", updated.updatedAt)
            }.filterValues { it != null }
            syncWriteOrQueue("update-patient", "patients", updated.id, map, uid)
        }
    }

    suspend fun deletePatient(id: String) {
        patientDao.deleteById(id)
        wellnessLogDao.deleteByPatientId(id)
        if (prefsFlow.value.selectedPatientId == id) {
            prefs.setSelectedPatientId(null)
        }
        val uid = _currentUserId.value ?: return
        if (prefsFlow.value.storageMode == StorageMode.CLOUD) {
            syncDeleteOrQueue("delete-patient", "patients", id, uid)
        }
    }

    // --- Cloud Sync Helpers ---

    private suspend fun syncWriteOrQueue(
        opType: String,
        collectionName: String,
        docId: String,
        data: Map<String, Any?>,
        uid: String,
    ) {
        if (_isOnline.value) {
            val ok = runCatching {
                firestore.collection(collectionName).document(docId)
                    .set(data, SetOptions.merge())
                    .await()
                true
            }.getOrDefault(false)
            if (ok) return
        }

        val jsonObj = buildJsonObject {
            data.forEach { (k, v) ->
                when (v) {
                    is String -> put(k, v)
                    is Number -> put(k, v)
                    is Boolean -> put(k, v)
                    is List<*> -> put(
                        k,
                        kotlinx.serialization.json.JsonArray(
                            v.mapNotNull { item ->
                                when (item) {
                                    is String -> JsonPrimitive(item)
                                    is Number -> JsonPrimitive(item)
                                    else -> null
                                }
                            }
                        )
                    )
                }
            }
        }
        offlineOpDao.upsert(
            OfflineOpEntity(
                id = "op-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(5)}",
                type = opType,
                collection = collectionName,
                docId = docId,
                dataJson = json.encodeToString(jsonObj),
                userId = uid,
            )
        )
    }

    private suspend fun syncDeleteOrQueue(
        opType: String,
        collectionName: String,
        docId: String,
        uid: String,
    ) {
        if (_isOnline.value) {
            val ok = runCatching {
                firestore.collection(collectionName).document(docId).delete().await()
                true
            }.getOrDefault(false)
            if (ok) return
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
    }

    suspend fun flushOfflineQueue() {
        if (!_isOnline.value || _currentUserId.value == null) return
        val ops = offlineOpDao.getAll()
        var syncedCount = 0
        for (op in ops) {
            val success = runCatching {
                if (op.type.startsWith("delete-")) {
                    firestore.collection(op.collection).document(op.docId).delete().await()
                } else {
                    val parsed = op.dataJson?.let { json.parseToJsonElement(it) as? JsonObject }
                    if (parsed != null) {
                        val map = jsonObjectToMap(parsed)
                        firestore.collection(op.collection).document(op.docId)
                            .set(map, SetOptions.merge())
                            .await()
                    }
                }
                true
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
        }
    }

    private fun jsonObjectToMap(obj: JsonObject): Map<String, Any?> =
        obj.mapValues { (_, el) -> jsonElementToAny(el) }

    private fun jsonElementToAny(el: JsonElement): Any? = when (el) {
        is JsonNull -> null
        is JsonPrimitive -> when {
            el.isString -> el.content
            el.content == "true" || el.content == "false" -> el.content.toBooleanStrictOrNull()
            el.content.contains('.') -> el.content.toDoubleOrNull()
            else -> el.content.toLongOrNull() ?: el.content
        }
        is kotlinx.serialization.json.JsonArray -> el.map { jsonElementToAny(it) }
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
            String.format(java.util.Locale.US, "%02d:%02d", total / 60, total % 60)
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

        val dayFmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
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
        val uid = _currentUserId.value ?: return 0
        var syncedCount = 0
        val localPats = patients.value.filter { it.managedBy == "local" }
        val patientIdMap = mutableMapOf<String, String>()

        for (pat in localPats) {
            val newId = "pat-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(6)}"
            val migrated = pat.copy(id = newId, managedBy = uid)
            patientDao.deleteById(pat.id)
            patientDao.upsert(PatientEntity.fromModel(migrated, json))
            patientIdMap[pat.id] = newId
            val map = buildMap<String, Any?> {
                put("id", newId)
                put("name", migrated.name)
                put("age", migrated.age)
                put("dateOfBirth", migrated.dateOfBirth)
                put("gender", migrated.gender)
                put("weight", migrated.weight)
                put("relation", migrated.relation)
                put("type", migrated.type)
                put("conditions", migrated.conditions)
                put("allergies", migrated.allergies)
                put("bloodType", migrated.bloodType)
                put("color", migrated.color)
                put("notes", migrated.notes)
                put("managedBy", uid)
                put("createdAt", migrated.createdAt.ifBlank { ScheduleLogic.nowIso() })
            }.filterValues { it != null }
            syncWriteOrQueue("add-patient", "patients", newId, map, uid)
            syncedCount++
        }

        val cloudNames = medicines.value.filter { it.userId == uid }.map { it.name.lowercase() }.toMutableSet()
        for (med in medicines.value.filter { it.userId == "local" }) {
            if (cloudNames.contains(med.name.lowercase())) {
                medicineDao.upsert(MedicineEntity.fromModel(med.copy(isConflict = true, userId = uid)))
                continue
            }
            cloudNames += med.name.lowercase()
            val mappedPat = med.patientId?.let { patientIdMap[it] ?: it }
            val migrated = med.copy(userId = uid, patientId = mappedPat)
            medicineDao.upsert(MedicineEntity.fromModel(migrated))
            val map = buildMap<String, Any?> {
                put("id", migrated.id)
                put("name", migrated.name)
                put("genericName", migrated.genericName)
                put("dosage", migrated.dosage)
                put("totalQuantity", migrated.totalQuantity)
                put("currentQuantity", migrated.currentQuantity)
                put("dosagePerDose", migrated.dosagePerDose)
                put("unit", migrated.unit)
                put("notes", migrated.notes)
                put("patientId", mappedPat)
                put("userId", uid)
                put("addedAt", migrated.addedAt.ifBlank { ScheduleLogic.nowIso() })
            }.filterValues { it != null }
            syncWriteOrQueue("add-medicine", "medicines", migrated.id, map, uid)
            syncedCount++
        }

        for (rem in reminders.value.filter { it.userId == "local" }) {
            val mappedPat = rem.patientId?.let { patientIdMap[it] ?: it }
            val migrated = rem.copy(userId = uid, patientId = mappedPat)
            reminderDao.upsert(ReminderEntity.fromModel(migrated, json))
            val map = buildMap<String, Any?> {
                put("id", migrated.id)
                put("medicineId", migrated.medicineId)
                put("medicineName", migrated.medicineName)
                put("dose", migrated.dose)
                put("time", migrated.time)
                put("repeatSchedule", migrated.repeatSchedule)
                put("repeatDays", migrated.repeatDays)
                put("enabled", migrated.enabled)
                put("patientId", mappedPat)
                put("patientName", migrated.patientName)
                put("userId", uid)
                put("createdAt", migrated.createdAt.ifBlank { ScheduleLogic.nowIso() })
            }.filterValues { it != null }
            syncWriteOrQueue("add-reminder", "reminders", migrated.id, map, uid)
            syncedCount++
        }

        for (log in doseLogs.value.filter { it.userId == "local" }) {
            val mappedPat = log.patientId?.let { patientIdMap[it] ?: it }
            val migrated = log.copy(userId = uid, patientId = mappedPat)
            doseLogDao.upsert(DoseLogEntity.fromModel(migrated))
            val map = buildMap<String, Any?> {
                put("id", migrated.id)
                put("reminderId", migrated.reminderId)
                put("medicineName", migrated.medicineName)
                put("dose", migrated.dose)
                put("scheduledTime", migrated.scheduledTime)
                put("actionTime", migrated.actionTime)
                put("action", migrated.action)
                put("patientId", mappedPat)
                put("userId", uid)
            }.filterValues { it != null }
            syncWriteOrQueue("add-dose-log", "doseLogs", migrated.id, map, uid)
            syncedCount++
        }

        for (well in wellnessLogs.value.filter { it.userId == "local" }) {
            val mappedPat = well.patientId?.let { patientIdMap[it] ?: it }
            val migrated = well.copy(userId = uid, patientId = mappedPat)
            wellnessLogDao.upsert(WellnessLogEntity.fromModel(migrated, json))
            val map = buildMap<String, Any?> {
                put("id", migrated.id)
                put("type", migrated.type)
                put("timestamp", migrated.timestamp)
                put("mood", migrated.mood)
                put("energy", migrated.energy)
                put("symptoms", migrated.symptoms)
                put("notes", migrated.notes)
                put("patientId", mappedPat)
                put("userId", uid)
            }.filterValues { it != null }
            syncWriteOrQueue("add-wellness-log", "wellnessLogs", migrated.id, map, uid)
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
        auth.signOut()
        _currentUserId.value = null
        _userProfile.value = null
        prefs.setStorageMode(StorageMode.LOCAL)
    }

    // --- Firestore Document Mappers ---

    private fun DocumentSnapshot.toMedicine(uid: String): Medicine? {
        val medName = getString("name") ?: return null
        return Medicine(
            id = id,
            name = medName,
            genericName = getString("genericName"),
            dosage = getString("dosage") ?: "",
            form = getString("form"),
            totalQuantity = getDouble("totalQuantity"),
            currentQuantity = getDouble("currentQuantity"),
            dosagePerDose = getDouble("dosagePerDose") ?: 1.0,
            frequencyPerDay = getDouble("frequencyPerDay"),
            unit = getString("unit") ?: "tablets",
            imageUrl = getString("imageUrl"),
            notes = getString("notes"),
            rxcui = getString("rxcui"),
            addedAt = getString("addedAt") ?: "",
            updatedAt = getString("updatedAt"),
            isConflict = getBoolean("isConflict"),
            color = getString("color"),
            icon = getString("icon"),
            patientId = getString("patientId"),
            userId = uid,
        )
    }

    private fun DocumentSnapshot.toReminder(uid: String): Reminder? {
        val medName = getString("medicineName") ?: return null
        return Reminder(
            id = id,
            medicineId = getString("medicineId"),
            medicineName = medName,
            dose = getString("dose") ?: "",
            time = getString("time") ?: "08:00",
            repeatSchedule = getString("repeatSchedule") ?: "daily",
            repeatDays = (get("repeatDays") as? List<*>)?.mapNotNull { (it as? Number)?.toInt() },
            notes = getString("notes"),
            enabled = getBoolean("enabled") ?: true,
            createdAt = getString("createdAt") ?: "",
            updatedAt = getString("updatedAt"),
            color = getString("color"),
            icon = getString("icon"),
            patientId = getString("patientId"),
            patientName = getString("patientName"),
            userId = uid,
        )
    }

    private fun DocumentSnapshot.toDoseLog(uid: String): DoseLog? {
        val medName = getString("medicineName") ?: return null
        return DoseLog(
            id = id,
            reminderId = getString("reminderId") ?: "",
            medicineId = getString("medicineId"),
            medicineName = medName,
            dose = getString("dose") ?: "",
            scheduledTime = getString("scheduledTime") ?: "",
            actionTime = getString("actionTime") ?: "",
            action = getString("action") ?: "taken",
            isSnoozed = getBoolean("isSnoozed"),
            snoozeUntil = getString("snoozeUntil"),
            patientId = getString("patientId"),
            userId = uid,
            idempotencyKey = getString("idempotencyKey"),
        )
    }

    private fun DocumentSnapshot.toPatient(uid: String): Patient? {
        val patName = getString("name") ?: return null
        return Patient(
            id = id,
            name = patName,
            age = (get("age") as? Number)?.toInt(),
            dateOfBirth = getString("dateOfBirth"),
            gender = getString("gender"),
            weight = (get("weight") as? Number)?.toDouble(),
            relation = getString("relation"),
            type = getString("type") ?: "family",
            conditions = (get("conditions") as? List<*>)?.mapNotNull { it as? String },
            allergies = (get("allergies") as? List<*>)?.mapNotNull { it as? String },
            bloodType = getString("bloodType"),
            color = getString("color") ?: "blue",
            notes = getString("notes"),
            managedBy = uid,
            createdAt = getString("createdAt") ?: "",
            updatedAt = getString("updatedAt"),
        )
    }

    private fun mapToJsonObject(raw: Map<*, *>): JsonObject = buildJsonObject {
        raw.forEach { (k, v) ->
            val key = k as? String ?: return@forEach
            when (v) {
                is String -> put(key, v)
                is Number -> put(key, v.toDouble())
                is Boolean -> put(key, v)
                is Map<*, *> -> put(key, mapToJsonObject(v))
                is List<*> -> put(
                    key,
                    kotlinx.serialization.json.JsonArray(
                        v.mapNotNull { el ->
                            when (el) {
                                is String -> JsonPrimitive(el)
                                is Number -> JsonPrimitive(el.toDouble())
                                is Boolean -> JsonPrimitive(el)
                                is Map<*, *> -> mapToJsonObject(el)
                                else -> null
                            }
                        }
                    ),
                )
            }
        }
    }

    private fun DocumentSnapshot.toWellnessLog(uid: String): WellnessLog? {
        val dataMap = get("data") as? Map<*, *>
        val resolvedMood = (get("mood") as? Number)?.toInt()
            ?: (dataMap?.get("mood") as? Number)?.toInt()
        val resolvedEnergy = (get("energy") as? Number)?.toInt()
            ?: (dataMap?.get("energy") as? Number)?.toInt()
        val resolvedSymptoms = ((get("symptoms") as? List<*>) ?: (dataMap?.get("symptoms") as? List<*>))
            ?.mapNotNull { it as? String }
        return WellnessLog(
            id = id,
            type = getString("type") ?: "symptom",
            timestamp = getString("timestamp") ?: "",
            date = getString("date"),
            mood = resolvedMood,
            energy = resolvedEnergy,
            symptoms = resolvedSymptoms,
            notes = getString("notes") ?: (dataMap?.get("meal") as? String),
            data = dataMap?.let { mapToJsonObject(it) },
            userId = uid,
            patientId = getString("patientId"),
        )
    }
}
