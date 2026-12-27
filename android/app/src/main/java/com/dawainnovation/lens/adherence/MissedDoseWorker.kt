package com.dawainnovation.lens.adherence

import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.UserManager
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit
import com.dawainnovation.lens.core.data.db.DoseLogDao
import com.dawainnovation.lens.core.data.db.DoseLogEntity
import com.dawainnovation.lens.core.data.db.MedicineDao
import com.dawainnovation.lens.core.data.db.OfflineOpDao
import com.dawainnovation.lens.core.data.db.OfflineOpEntity
import com.dawainnovation.lens.core.data.db.ReminderDao
import com.dawainnovation.lens.core.data.repository.ScheduleLogic
import com.google.firebase.auth.FirebaseAuth
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

@HiltWorker
class MissedDoseWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val reminderDao: ReminderDao,
    private val doseLogDao: DoseLogDao,
    private val medicineDao: MedicineDao,
    private val offlineOpDao: OfflineOpDao,
    private val json: Json,
) : CoroutineWorker(appContext, params) {

    companion object {
        private const val WORK_NAME = "dawa_missed_dose_periodic"

        fun enqueuePeriodic(context: Context) {
            runCatching {
                val request = PeriodicWorkRequestBuilder<MissedDoseWorker>(15, TimeUnit.MINUTES).build()
                WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request,
                )
            }
        }
    }

    override suspend fun doWork(): Result {
        val um = applicationContext.getSystemService(Context.USER_SERVICE) as? UserManager
        val unlocked = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) um?.isUserUnlocked ?: true else true
        if (!unlocked) return Result.success()

        val reminders = reminderDao.getAll().filter { it.enabled }
        val alarmMgr = NativeAlarmManager(applicationContext)
        alarmMgr.scheduleEngagementNotificationsIfStale(
            hasActiveReminders = reminders.isNotEmpty()
        )
        alarmMgr.deliverMissedEngagementNotifications(
            hasActiveReminders = reminders.isNotEmpty()
        )
        if (reminders.isNotEmpty() && !AdherenceGuardianService.isRunning) {
            AdherenceGuardianService.postCountdownNotificationFallback(applicationContext)
        }
        if (reminders.isEmpty()) return Result.success()

        val medicines = medicineDao.getAll().map { it.toModel() }
        val existingLogEntities = doseLogDao.getAll()
        val existingLogs = existingLogEntities.map { it.toModel() }
        val now = System.currentTimeMillis()
        val nowDate = Date(now)
        val twoHoursAgo = now - 2L * 3_600_000L
        val twentyFourHoursAgo = now - 24L * 3_600_000L

        val isoFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }

        AlarmReceiver.ensureChannels(applicationContext)
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = SoundPrefsReader.getChannelIdForCategory(applicationContext, "missed")

        for (rem in reminders) {
            val remModel = rem.toModel(json)
            // Skip out-of-stock reminders (mirrors Web scheduleReminders / refill guard)
            val linkedMed = remModel.medicineId?.takeIf { it.isNotBlank() }?.let { medId ->
                medicines.find { it.id == medId }
            } ?: medicines.find {
                it.name.trim().equals(remModel.medicineName.trim(), ignoreCase = true) &&
                    it.patientId == remModel.patientId
            }
            if (linkedMed?.currentQuantity != null && linkedMed.currentQuantity <= 0.0) {
                continue
            }

            val createdMs = ScheduleLogic.parseIsoToDate(rem.createdAt)?.time ?: (now - 30L * 86_400_000L)
            val slots = ScheduleLogic.parseReminderTimes(rem.time)
            val shiftOffsetMinutes = ScheduleLogic.computeShiftOffset(remModel, existingLogs, nowDate)
            val normalizedPatientId = rem.patientId
                ?.takeIf { it.isNotBlank() && it != "null" && it != "undefined" && it != "host" }

            for (slot in slots) {
                val parts = slot.split(":")
                val h = parts.getOrNull(0)?.toIntOrNull() ?: continue
                val m = parts.getOrNull(1)?.toIntOrNull() ?: continue
                if (h !in 0..23 || m !in 0..59) continue
                for (dayOffset in listOf(-1, 0)) {
                    val cal = Calendar.getInstance().apply {
                        add(Calendar.DAY_OF_YEAR, dayOffset)
                        set(Calendar.HOUR_OF_DAY, h)
                        set(Calendar.MINUTE, m)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    val scheduledDate = cal.time
                    val schedMs = cal.timeInMillis

                    // Rule 0: Must be scheduled to repeat on this day of the week / date
                    if (!ScheduleLogic.isReminderScheduledOnDate(remModel, scheduledDate, existingLogs)) {
                        continue
                    }

                    // Rule 1: Must be within last 24h and at least 2h old
                    if (schedMs < twentyFourHoursAgo || schedMs > twoHoursAgo) continue
                    // Rule 2: Must be after reminder creation
                    if (schedMs <= createdMs) continue

                    // Rule 3: Exact Web checkMissedDoses log matcher
                    val schedIso = isoFmt.format(scheduledDate)
                    val shiftedSchedIso = isoFmt.format(Date(schedMs + shiftOffsetMinutes * 60_000L))
                    val thisSlotMinutes = h * 60 + m

                    val alreadyLogged = existingLogs.any { log ->
                        val logPatientId = log.patientId
                            ?.takeIf { it.isNotBlank() && it != "null" && it != "undefined" && it != "host" }
                        if (logPatientId != normalizedPatientId) return@any false

                        val matchesReminder = log.reminderId == rem.id ||
                            (log.medicineName.isNotBlank() &&
                                rem.medicineName.isNotBlank() &&
                                log.medicineName.trim().equals(rem.medicineName.trim(), ignoreCase = true))
                        if (!matchesReminder) return@any false

                        if (log.scheduledTime == schedIso || log.scheduledTime == shiftedSchedIso) {
                            return@any true
                        }

                        val logDate = ScheduleLogic.parseIsoToDate(log.scheduledTime.ifBlank { log.actionTime })
                            ?: return@any false
                        val logCal = Calendar.getInstance().apply { time = logDate }
                        val sameDay = logCal.get(Calendar.ERA) == cal.get(Calendar.ERA) &&
                            logCal.get(Calendar.YEAR) == cal.get(Calendar.YEAR) &&
                            logCal.get(Calendar.DAY_OF_YEAR) == cal.get(Calendar.DAY_OF_YEAR)
                        if (!sameDay) return@any false

                        if (slots.size <= 1) return@any true

                        val logMinutes = logCal.get(Calendar.HOUR_OF_DAY) * 60 + logCal.get(Calendar.MINUTE)
                        val thisSlotDiff = ScheduleLogic.getCircularDiffMinutes(thisSlotMinutes, logMinutes)
                        slots.all { otherSlot ->
                            if (otherSlot == slot) true
                            else thisSlotDiff <= ScheduleLogic.getCircularDiffMinutes(
                                ScheduleLogic.timeStrToMinutes(otherSlot),
                                logMinutes,
                            )
                        }
                    }

                    if (!alreadyLogged) {
                        val missedId = "missed-${rem.id}-$schedMs"
                        val actIso = isoFmt.format(Date(now))
                        val uid = runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull()
                        val effectiveUid = uid ?: rem.userId
                        doseLogDao.upsert(
                            DoseLogEntity(
                                id = missedId,
                                reminderId = rem.id,
                                medicineId = rem.medicineId,
                                medicineName = rem.medicineName,
                                dose = rem.dose,
                                scheduledTime = schedIso,
                                actionTime = actIso,
                                action = "missed",
                                patientId = normalizedPatientId,
                                userId = effectiveUid,
                                idempotencyKey = missedId,
                            )
                        )
                        if (uid != null) {
                            val payload = buildJsonObject {
                                put("id", missedId)
                                put("reminderId", rem.id)
                                rem.medicineId?.let { put("medicineId", it) }
                                put("medicineName", rem.medicineName)
                                put("dose", rem.dose)
                                put("scheduledTime", schedIso)
                                put("actionTime", actIso)
                                put("action", "missed")
                                put("userId", uid)
                                put("idempotencyKey", missedId)
                                normalizedPatientId?.let { put("patientId", it) }
                            }.toString()
                            offlineOpDao.upsert(
                                OfflineOpEntity(
                                    id = "op-$missedId",
                                    type = "add-dose-log",
                                    collection = "doseLogs",
                                    docId = missedId,
                                    dataJson = payload,
                                    userId = uid,
                                )
                            )
                            CloudSyncWorker.enqueueOnReconnect(applicationContext)
                        }
                        val notif = NotificationCompat.Builder(applicationContext, channelId)
                            .setSmallIcon(android.R.drawable.ic_dialog_alert)
                            .setContentTitle("Missed Dose: ${rem.medicineName}")
                            .setContentText("Scheduled ${slot}${if (rem.dose.isNotBlank()) " (${rem.dose})" else ""} was not logged.")
                            .setPriority(NotificationCompat.PRIORITY_HIGH)
                            .setAutoCancel(true)
                            .build()
                        nm.notify(missedId.hashCode() and 0x7FFFFFFF, notif)
                    }
                }
            }
        }
        return Result.success()
    }
}
