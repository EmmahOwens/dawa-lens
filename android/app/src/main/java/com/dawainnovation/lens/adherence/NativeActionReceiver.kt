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
import com.dawainnovation.lens.core.data.repository.ScheduleLogic
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.json.JSONObject
import java.util.Date
import java.util.Locale
import java.text.SimpleDateFormat
import java.util.TimeZone
import kotlin.math.abs

/**
 * Headless BroadcastReceiver for notification actions (Take / Skip / Snooze).
 * Writes directly to the SQLCipher-encrypted Room database and queues cloud sync if needed.
 */
class NativeActionReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_TAKE = "com.dawainnovation.lens.ACTION_TAKE"
        const val ACTION_SKIP = "com.dawainnovation.lens.ACTION_SKIP"
        const val ACTION_SNOOZE = "com.dawainnovation.lens.ACTION_SNOOZE"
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
            scheduleSnoozeAlarm(context, reminderId, medicineName, dose, now + 15 * 60_000L, scheduledIso, patientId, extraStr)
        }

        if (!unlocked) return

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

        val logEntity = DoseLogEntity(
            id = logId,
            reminderId = reminderId,
            medicineId = rem?.medicineId,
            medicineName = medicineName,
            dose = dose,
            scheduledTime = scheduledIso,
            actionTime = nowIso,
            action = doseAction,
            isSnoozed = action == ACTION_SNOOZE,
            snoozeUntil = snoozeUntil,
            patientId = patientId,
            userId = uid,
            idempotencyKey = logId,
        )
        db.doseLogDao().upsert(logEntity)

        if (action == ACTION_TAKE && rem?.medicineId != null) {
            val med = db.medicineDao().getById(rem.medicineId)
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
        }

        if (uid != "local") {
            val payload = buildJsonObject {
                put("id", logId)
                put("reminderId", reminderId)
                rem?.medicineId?.let { put("medicineId", it) }
                put("medicineName", medicineName)
                put("dose", dose)
                put("scheduledTime", scheduledIso)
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
