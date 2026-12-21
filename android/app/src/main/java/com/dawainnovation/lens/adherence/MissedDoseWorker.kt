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
import com.dawainnovation.lens.core.data.db.OfflineOpDao
import com.dawainnovation.lens.core.data.db.OfflineOpEntity
import com.dawainnovation.lens.core.data.db.ReminderDao
import com.dawainnovation.lens.core.data.repository.ScheduleLogic
import com.google.firebase.auth.FirebaseAuth
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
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
    private val offlineOpDao: OfflineOpDao,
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
        NativeAlarmManager(applicationContext).scheduleEngagementNotificationsIfStale(
            hasActiveReminders = reminders.isNotEmpty()
        )
        if (reminders.isEmpty()) return Result.success()

        val existingLogs = doseLogDao.getAll()
        val now = System.currentTimeMillis()
        val twoHoursAgo = now - 2L * 3_600_000L
        val twentyFourHoursAgo = now - 24L * 3_600_000L

        val isoFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)

        AlarmReceiver.ensureChannels(applicationContext)
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = SoundPrefsReader.getChannelIdForCategory(applicationContext, "missed")

        for (rem in reminders) {
            val createdMs = ScheduleLogic.parseIsoToDate(rem.createdAt)?.time ?: (now - 30L * 86_400_000L)
            val slots = ScheduleLogic.parseReminderTimes(rem.time)
            for (slot in slots) {
                val (h, m) = slot.split(":").map { it.toInt() }
                for (dayOffset in listOf(-1, 0)) {
                    val cal = Calendar.getInstance().apply {
                        add(Calendar.DAY_OF_YEAR, dayOffset)
                        set(Calendar.HOUR_OF_DAY, h)
                        set(Calendar.MINUTE, m)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    val schedMs = cal.timeInMillis
                    if (schedMs < twentyFourHoursAgo || schedMs > twoHoursAgo) continue
                    if (schedMs < createdMs) continue

                    val dayPrefix = dayFmt.format(Date(schedMs))
                    val alreadyLogged = existingLogs.any { log ->
                        log.reminderId == rem.id &&
                            (log.scheduledTime.startsWith(dayPrefix) ||
                                abs((ScheduleLogic.parseIsoToDate(log.scheduledTime)?.time ?: 0L) - schedMs) < 3_600_000L)
                    }
                    if (!alreadyLogged) {
                        val missedId = "missed-${rem.id}-$schedMs"
                        val schedIso = isoFmt.format(Date(schedMs))
                        val actIso = isoFmt.format(Date(now))
                        val uid = runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull()
                        val effectiveUid = uid ?: rem.userId
                        val normalizedPatientId = rem.patientId
                            ?.takeIf { it.isNotBlank() && it != "null" && it != "undefined" && it != "host" }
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
                        nm.notify(abs(missedId.hashCode()), notif)
                    }
                }
            }
        }
        return Result.success()
    }
}
