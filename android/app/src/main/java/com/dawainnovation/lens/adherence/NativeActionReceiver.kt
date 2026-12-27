package com.dawainnovation.lens.adherence

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.os.UserManager
import com.dawainnovation.lens.MainActivity
import com.dawainnovation.lens.core.data.db.DawaDatabase
import com.dawainnovation.lens.core.data.db.DoseLogEntity
import com.dawainnovation.lens.core.data.db.OfflineOpEntity
import com.dawainnovation.lens.core.data.db.ScheduleAuditLogEntity
import com.dawainnovation.lens.core.data.repository.ScheduleLogic
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.json.JSONObject
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.text.SimpleDateFormat
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.round

/**
 * Headless BroadcastReceiver for notification actions (Take / Skip / Snooze).
 * Writes directly to the SQLCipher-encrypted Room database and queues cloud sync if needed.
 */
class NativeActionReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_TAKE = "com.dawainnovation.lens.ACTION_TAKE"
        const val ACTION_SKIP = "com.dawainnovation.lens.ACTION_SKIP"
        const val ACTION_SNOOZE = "com.dawainnovation.lens.ACTION_SNOOZE"
        const val ACTION_DISMISS_GUARDIAN = AdherenceGuardianService.ACTION_DISMISS
        private const val DP_PENDING_PREFS = "dawa_dp_pending_actions"
        private const val KEY_PENDING_JSON = "pending_actions_json"
        private val recentActionDedupe = mutableMapOf<String, Long>()

        private fun dpPrefs(context: Context): android.content.SharedPreferences {
            val dpCtx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                context.createDeviceProtectedStorageContext()
            } else context
            return dpCtx.getSharedPreferences(DP_PENDING_PREFS, Context.MODE_PRIVATE)
        }

        private fun enqueuePendingDirectBootAction(
            context: Context,
            action: String,
            reminderId: String,
            medicineName: String,
            dose: String,
            scheduledIso: String,
            actionIso: String,
            patientId: String?,
        ) {
            val prefs = dpPrefs(context)
            val arr = runCatching { org.json.JSONArray(prefs.getString(KEY_PENDING_JSON, "[]") ?: "[]") }
                .getOrElse { org.json.JSONArray() }
            arr.put(org.json.JSONObject().apply {
                put("action", action)
                put("reminderId", reminderId)
                put("medicineName", medicineName)
                put("dose", dose)
                put("scheduledIso", scheduledIso)
                put("actionIso", actionIso)
                if (patientId != null) put("patientId", patientId)
            })
            prefs.edit().putString(KEY_PENDING_JSON, arr.toString()).apply()
        }

        suspend fun replayPendingDirectBootActions(context: Context) {
            val prefs = dpPrefs(context)
            val raw = prefs.getString(KEY_PENDING_JSON, null) ?: return
            prefs.edit().remove(KEY_PENDING_JSON).apply()
            val arr = runCatching { org.json.JSONArray(raw) }.getOrNull() ?: return
            val db = runCatching { DawaDatabase.getInstance(context) }.getOrNull() ?: return
            val uid = runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull() ?: "local"
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val act = obj.optString("action")
                val doseAction = when (act) {
                    ACTION_TAKE -> "taken"
                    ACTION_SKIP -> "skipped"
                    else -> continue
                }
                val remId = obj.optString("reminderId")
                val medName = obj.optString("medicineName", "Medication")
                val dose = obj.optString("dose", "")
                val schedIso = obj.optString("scheduledIso")
                val actIso = obj.optString("actionIso")
                val patId = obj.optString("patientId").takeIf { it.isNotEmpty() && !obj.isNull("patientId") }
                val logId = "dblog-${remId.hashCode()}-${actIso.hashCode()}"
                db.doseLogDao().upsert(
                    DoseLogEntity(
                        id = logId,
                        reminderId = remId,
                        medicineId = db.reminderDao().getById(remId)?.medicineId,
                        medicineName = medName,
                        dose = dose,
                        scheduledTime = schedIso,
                        actionTime = actIso,
                        action = doseAction,
                        patientId = patId,
                        userId = uid,
                        idempotencyKey = logId,
                    )
                )
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "DawaLens:ActionReceiverLock")
        wakeLock?.acquire(10_000L)

        CoroutineScope(Dispatchers.IO).launch {
            try {
                handleAction(context, intent)
            } finally {
                if (wakeLock?.isHeld == true) runCatching { wakeLock.release() }
                runCatching { pendingResult.finish() }
            }
        }
    }

    private suspend fun handleAction(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == ACTION_DISMISS_GUARDIAN) {
            val triggerMs = intent.getLongExtra("dismiss_trigger_ms", -1L)
            if (triggerMs > 0L) AdherenceGuardianService.setDismissedTrigger(context, triggerMs)
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(AdherenceGuardianService.NOTIFICATION_ID)
            runCatching { context.stopService(Intent(context, AdherenceGuardianService::class.java)) }
            return
        }
        val notificationId = intent.getIntExtra("notificationId", 0)
        val reminderId = intent.getStringExtra("reminderId") ?: ""
        val medicineName = intent.getStringExtra("medicineName") ?: "Medication"
        val dose = intent.getStringExtra("dose") ?: ""
        val scheduledTimeRaw = intent.getStringExtra("scheduledTime") ?: ""
        val patientId = intent.getStringExtra("patientId")
            ?.takeIf { it.isNotBlank() && it != "null" && it != "undefined" && it != "host" }
        val extraStr = intent.getStringExtra("extra") ?: ""

        if (notificationId != 0) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(notificationId)
        }

        val um = context.getSystemService(Context.USER_SERVICE) as? UserManager
        val unlocked = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) um?.isUserUnlocked ?: true else true
        val now = System.currentTimeMillis()
        val isoFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val nowIso = isoFmt.format(Date(now))
        val scheduledIso = scheduledTimeRaw.toLongOrNull()?.let { isoFmt.format(Date(it)) }
            ?: scheduledTimeRaw.ifBlank { nowIso }

        if (action == ACTION_SNOOZE) {
            val defaultSnooze = com.dawainnovation.lens.core.data.prefs.AdherencePrefsMirror.getDefaultSnoozeMinutes(context)
            val snoozeMins = intent.getIntExtra("snoozeMinutes", defaultSnooze).coerceIn(1, 120)
            scheduleSnoozeAlarm(context, reminderId, medicineName, dose, now + snoozeMins * 60_000L, scheduledIso, patientId, extraStr)
        }

        if (!unlocked) {
            // Buffer locked-boot Take/Skip actions in Device-Protected storage for replay on USER_UNLOCKED.
            if (action == ACTION_TAKE || action == ACTION_SKIP) {
                enqueuePendingDirectBootAction(context, action, reminderId, medicineName, dose, scheduledIso, nowIso, patientId)
            }
            return
        }

        // Deduplicate rapid double-taps for the same reminder slot within a 10-second window.
        val dedupeKey = "${action}:${reminderId}:${scheduledIso}"
        val nowCheck = System.currentTimeMillis()
        synchronized(recentActionDedupe) {
            val prev = recentActionDedupe[dedupeKey]
            if (prev != null && nowCheck - prev < 10_000L) return
            recentActionDedupe[dedupeKey] = nowCheck
            if (recentActionDedupe.size > 64) {
                recentActionDedupe.entries.removeAll { nowCheck - it.value > 30_000L }
            }
        }

        val db = runCatching { DawaDatabase.getInstance(context) }.getOrNull() ?: return
        val rem = if (reminderId.isNotEmpty()) db.reminderDao().getById(reminderId) else null
        if (reminderId.isNotEmpty() && (rem == null || !rem.enabled)) {
            NativeRecurrenceStore.removeReminder(context, reminderId)
            return
        }

        val uid = runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull() ?: "local"
        val doseAction = when (action) {
            ACTION_TAKE -> "taken"
            ACTION_SKIP -> "skipped"
            ACTION_SNOOZE -> "snoozed"
            else -> return
        }
        val logId = "nlog-${now}-${(1000..9999).random()}"
        val snoozeUntil = if (action == ACTION_SNOOZE) isoFmt.format(Date(now + 15 * 60_000L)) else null
        var effectiveScheduledIso = scheduledIso
        val json = Json { ignoreUnknownKeys = true }
        val nativeAlarmManager = NativeAlarmManager(context)

        val logEntity = DoseLogEntity(
            id = logId,
            reminderId = reminderId,
            medicineId = rem?.medicineId,
            medicineName = medicineName,
            dose = dose,
            scheduledTime = effectiveScheduledIso,
            actionTime = nowIso,
            action = doseAction,
            isSnoozed = action == ACTION_SNOOZE,
            snoozeUntil = snoozeUntil,
            patientId = patientId,
            userId = uid,
            idempotencyKey = logId,
        )
        db.doseLogDao().upsert(logEntity)

        if (action == ACTION_TAKE) {
            val allMeds = db.medicineDao().getAll()
            val med = rem?.medicineId?.takeIf { it.isNotBlank() }?.let { medId ->
                allMeds.find { it.id == medId }
            } ?: allMeds.find {
                it.name.trim().equals(medicineName.trim(), ignoreCase = true) &&
                    (patientId == null || it.patientId == patientId)
            } ?: allMeds.find {
                it.name.trim().equals(medicineName.trim(), ignoreCase = true)
            }

            if (med != null && med.currentQuantity != null) {
                val nowUpdatedAt = ScheduleLogic.nowIso()
                val nextQty = (med.currentQuantity - (med.dosagePerDose ?: 1.0)).coerceAtLeast(0.0)
                val updatedMed = med.copy(currentQuantity = nextQty, updatedAt = nowUpdatedAt)
                db.medicineDao().upsert(updatedMed)
                if (uid != "local") {
                    val medPayload = buildJsonObject {
                        put("id", updatedMed.id)
                        put("userId", uid)
                        put("name", updatedMed.name)
                        updatedMed.genericName?.let { put("genericName", it) }
                        put("dosage", updatedMed.dosage)
                        updatedMed.form?.let { put("form", it) }
                        updatedMed.totalQuantity?.let { put("totalQuantity", it) }
                        put("currentQuantity", nextQty)
                        updatedMed.dosagePerDose?.let { put("dosagePerDose", it) }
                        updatedMed.frequencyPerDay?.let { put("frequencyPerDay", it) }
                        updatedMed.unit?.let { put("unit", it) }
                        updatedMed.notes?.let { put("notes", it) }
                        updatedMed.rxcui?.let { put("rxcui", it) }
                        updatedMed.color?.let { put("color", it) }
                        updatedMed.icon?.let { put("icon", it) }
                        updatedMed.patientId?.let { put("patientId", it) }
                        if (updatedMed.addedAt.isNotBlank()) put("addedAt", updatedMed.addedAt)
                        put("updatedAt", nowUpdatedAt)
                    }.toString()
                    db.offlineOpDao().upsert(
                        OfflineOpEntity(
                            id = "op-med-${updatedMed.id}-$now",
                            type = "update-medicine",
                            collection = "medicines",
                            docId = updatedMed.id,
                            dataJson = medPayload,
                            userId = uid,
                        )
                    )
                }
            }

            // Dynamic schedule shifting (mirrors Web AppContext.tsx & DawaRepository.kt)
            if (rem != null && rem.repeatSchedule != "once") {
                val schedDate = ScheduleLogic.parseIsoToDate(effectiveScheduledIso)
                val actualDate = Date(now)
                if (schedDate != null) {
                    val diffMins = round((actualDate.time - schedDate.time) / 60_000.0).toInt()
                    if (abs(diffMins) >= 1) {
                        val slots = ScheduleLogic.parseReminderTimes(rem.time)
                        val slotIdx = ScheduleLogic.findSlotIndexForTime(slots, schedDate)
                        if (slotIdx >= 0) {
                            val shift = ScheduleLogic.calculateDynamicSchedule(slots, slotIdx, actualDate)
                            if (shift.hasChanges) {
                                val originalTime = rem.time
                                val updatedRem = rem.copy(time = shift.newTimeStr, updatedAt = nowIso)
                                db.reminderDao().upsert(updatedRem)

                                val shiftedCal = Calendar.getInstance().apply {
                                    time = actualDate
                                    set(Calendar.SECOND, 0)
                                    set(Calendar.MILLISECOND, 0)
                                }
                                effectiveScheduledIso = isoFmt.format(shiftedCal.time)
                                db.doseLogDao().upsert(logEntity.copy(scheduledTime = effectiveScheduledIso))

                                if (uid != "local") {
                                    val remPayload = buildJsonObject {
                                        put("id", updatedRem.id)
                                        put("userId", uid)
                                        updatedRem.medicineId?.let { put("medicineId", it) }
                                        put("medicineName", updatedRem.medicineName)
                                        put("dose", updatedRem.dose)
                                        put("time", updatedRem.time)
                                        put("repeatSchedule", updatedRem.repeatSchedule)
                                        updatedRem.repeatDaysJson?.let { daysJson ->
                                            runCatching { json.decodeFromString<List<Int>>(daysJson) }.getOrNull()?.let { days ->
                                                put("repeatDays", buildJsonArray { days.forEach { add(it) } })
                                            }
                                        }
                                        updatedRem.notes?.let { put("notes", it) }
                                        put("enabled", updatedRem.enabled)
                                        updatedRem.color?.let { put("color", it) }
                                        updatedRem.icon?.let { put("icon", it) }
                                        updatedRem.patientId?.let { put("patientId", it) }
                                        updatedRem.patientName?.let { put("patientName", it) }
                                        put("createdAt", updatedRem.createdAt.ifBlank { nowIso })
                                        put("updatedAt", nowIso)
                                    }.toString()
                                    db.offlineOpDao().upsert(
                                        OfflineOpEntity(
                                            id = "op-rem-${updatedRem.id}-$now",
                                            type = "update-reminder",
                                            collection = "reminders",
                                            docId = updatedRem.id,
                                            dataJson = remPayload,
                                            userId = uid,
                                        )
                                    )
                                }

                                val nextSlot = shift.newTimes[(slotIdx + 1) % shift.newTimes.size]
                                nativeAlarmManager.scheduleAdjustmentNotification(
                                    medicineName = rem.medicineName,
                                    nextDoseTime = nextSlot,
                                    absDiffMinutes = abs(diffMins),
                                    direction = if (diffMins < 0) "earlier" else "later",
                                    hasSubsequentSlots = shift.newTimes.size > 1,
                                )

                                val auditId = "audit-$now-${(1000..9999).random()}"
                                val triggerEvent = if (diffMins < 0) "early-dose" else "late-dose"
                                val auditEntity = ScheduleAuditLogEntity(
                                    id = auditId,
                                    reminderId = rem.id,
                                    medicineName = rem.medicineName,
                                    originalTime = originalTime,
                                    adjustedTime = shift.newTimeStr,
                                    actionTime = nowIso,
                                    triggerEvent = triggerEvent,
                                    timeOffsetMinutes = diffMins,
                                    userId = uid,
                                    patientId = patientId,
                                )
                                db.scheduleAuditLogDao().upsert(auditEntity)
                                if (uid != "local") {
                                    val auditPayload = buildJsonObject {
                                        put("id", auditId)
                                        put("reminderId", rem.id)
                                        put("medicineName", rem.medicineName)
                                        put("originalTime", originalTime)
                                        put("adjustedTime", shift.newTimeStr)
                                        put("actionTime", nowIso)
                                        put("triggerEvent", triggerEvent)
                                        put("timeOffsetMinutes", diffMins)
                                        put("userId", uid)
                                        if (patientId != null) put("patientId", patientId)
                                        put("createdAt", nowIso)
                                    }.toString()
                                    db.offlineOpDao().upsert(
                                        OfflineOpEntity(
                                            id = "op-$auditId",
                                            type = "add-schedule-audit",
                                            collection = "scheduleAuditLogs",
                                            docId = auditId,
                                            dataJson = auditPayload,
                                            userId = uid,
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (rem != null && rem.repeatSchedule == "once" && action in listOf(ACTION_TAKE, ACTION_SKIP)) {
            db.reminderDao().deleteById(rem.id)
            NativeRecurrenceStore.removeReminder(context, rem.id)
            nativeAlarmManager.cancelReminderAlarm(rem.id)
            if (uid != "local") {
                db.offlineOpDao().upsert(
                    OfflineOpEntity(
                        id = "op-del-rem-${rem.id}-$now",
                        type = "delete-reminder",
                        collection = "reminders",
                        docId = rem.id,
                        dataJson = null,
                        userId = uid,
                    )
                )
            }
        }

        if (uid != "local") {
            val payload = buildJsonObject {
                put("id", logId)
                put("reminderId", reminderId)
                rem?.medicineId?.let { put("medicineId", it) }
                put("medicineName", medicineName)
                put("dose", dose)
                put("scheduledTime", effectiveScheduledIso)
                put("actionTime", nowIso)
                put("action", doseAction)
                put("userId", uid)
                put("idempotencyKey", logId)
                if (patientId != null) put("patientId", patientId)
                if (snoozeUntil != null) put("snoozeUntil", snoozeUntil)
                put("isSnoozed", action == ACTION_SNOOZE)
            }.toString()
            db.offlineOpDao().upsert(
                OfflineOpEntity(
                    id = "op-$logId",
                    type = "add-dose-log",
                    collection = "doseLogs",
                    docId = logId,
                    dataJson = payload,
                    userId = uid,
                )
            )
            CloudSyncWorker.enqueueOnReconnect(context)
        }

        // Reconcile alarms & daily refill notifications with updated stock, shifted times, and logs
        runCatching {
            val allRems = db.reminderDao().getAll().map { it.toModel(json) }
            val allMeds = db.medicineDao().getAll().map { it.toModel() }
            val allLogs = db.doseLogDao().getAll().map { it.toModel() }
            nativeAlarmManager.scheduleAllReminders(allRems, allMeds, allLogs)
        }

        if (action == ACTION_TAKE) {
            nativeAlarmManager.firePostDoseEncouragement(medicineName)
        } else if (action == ACTION_SKIP) {
            nativeAlarmManager.fireSkipDoseMotivation(medicineName)
        }
        com.dawainnovation.lens.widget.NextDoseGlanceWidget.requestRefresh(context)
    }

    private fun scheduleSnoozeAlarm(
        context: Context,
        reminderId: String,
        medicineName: String,
        dose: String,
        snoozeEpoch: Long,
        scheduledTime: String,
        patientId: String?,
        extraStr: String,
    ) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val snoozeId = abs("${reminderId}_snooze_$snoozeEpoch".hashCode() % Int.MAX_VALUE) + 1
        val updatedExtra = runCatching {
            val obj = if (extraStr.isNotEmpty()) JSONObject(extraStr) else JSONObject()
            obj.put("type", "reminder")
            obj.put("reminderId", reminderId)
            obj.put("medicineName", medicineName)
            obj.put("dose", dose)
            obj.put("scheduledTime", scheduledTime)
            obj.put("isSnoozed", true)
            if (patientId != null) obj.put("patientId", patientId)
            obj.toString()
        }.getOrDefault(extraStr)

        val alarmIntent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra("notificationId", snoozeId)
            putExtra("title", "Snoozed: $medicineName")
            putExtra("body", if (dose.isNotEmpty()) "Time to take $dose of $medicineName" else "Time to take $medicineName")
            putExtra("extra", updatedExtra)
        }
        val pi = PendingIntent.getBroadcast(
            context, snoozeId, alarmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val showPi = PendingIntent.getActivity(
            context, snoozeId, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) am.canScheduleExactAlarms() else true
        if (canExact) {
            runCatching { am.setAlarmClock(AlarmManager.AlarmClockInfo(snoozeEpoch, showPi), pi) }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, snoozeEpoch, pi) }
        }
    }
}
