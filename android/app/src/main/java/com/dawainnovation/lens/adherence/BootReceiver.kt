package com.dawainnovation.lens.adherence

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.os.UserManager
import androidx.core.content.ContextCompat
import androidx.work.BackoffPolicy
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.dawainnovation.lens.MainActivity
import com.dawainnovation.lens.core.data.db.DawaDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.abs

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val allowedActions = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            "android.intent.action.QUICKBOOT_POWERON",
            "com.htc.intent.action.QUICKBOOT_POWERON",
            "miui.intent.action.BOOT_COMPLETED",
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_USER_UNLOCKED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
            "com.transsion.intent.action.BOOT_COMPLETED",
            "com.transsion.powercenter.POWER_ON",
            Intent.ACTION_REBOOT,
        )
        if (!allowedActions.contains(action)) return

        val pendingResult = goAsync()
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "DawaLens:BootReceiverLock")
        wakeLock?.acquire(15_000L)

        CoroutineScope(Dispatchers.IO).launch {
            try {
                reconcileAndReschedule(context)
            } finally {
                if (wakeLock?.isHeld == true) runCatching { wakeLock.release() }
                runCatching { pendingResult.finish() }
            }
        }
    }

    private suspend fun reconcileAndReschedule(context: Context) {
        val um = context.getSystemService(Context.USER_SERVICE) as? UserManager
        val unlocked = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) um?.isUserUnlocked ?: true else true
        val now = System.currentTimeMillis()

        if (unlocked) {
            runCatching {
                val db = DawaDatabase.getInstance(context)
                val json = Json { ignoreUnknownKeys = true }
                val activeReminders = db.reminderDao().getAll().filter { it.enabled }.map { e ->
                    val days = e.repeatDaysJson?.let { runCatching { json.decodeFromString<List<Int>>(it) }.getOrNull() }
                    NativeRecurrenceStore.StoredReminder(
                        id = e.id,
                        time = e.time,
                        repeatSchedule = e.repeatSchedule,
                        repeatDays = days,
                        enabled = true,
                        createdAt = now,
                        genericTitle = if (!e.patientName.isNullOrBlank()) "Time for ${e.patientName}'s ${e.medicineName}" else "Time for your ${e.medicineName}",
                        genericBody = if (e.dose.isNotBlank()) "Dose: ${e.dose}" else "You have a scheduled medication dose.",
                        patientId = e.patientId,
                        patientName = e.patientName,
                    )
                }
                NativeRecurrenceStore.saveReminders(context, activeReminders)
            }
        }

        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        AlarmReceiver.ensureChannels(context)
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) am.canScheduleExactAlarms() else true
        val stored = NativeRecurrenceStore.getReminders(context)
        for (r in stored) {
            if (!r.enabled) continue
            val next = NativeRecurrenceEngine.computeNextOccurrence(r.toEngineSchedule(), now) ?: continue
            val id = abs(r.id.hashCode() % Int.MAX_VALUE).let { if (it == 0) 1 else it }
            val extra = JSONObject().apply {
                put("type", "reminder")
                put("reminderId", r.id)
                put("scheduledTime", next.toString())
                if (r.patientId != null) put("patientId", r.patientId)
            }.toString()
            val intent = Intent(context, AlarmReceiver::class.java).apply {
                putExtra("notificationId", id)
                putExtra("title", r.genericTitle)
                putExtra("body", r.genericBody)
                putExtra("extra", extra)
            }
            val pi = PendingIntent.getBroadcast(context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            if (canExact) {
                val showPi = PendingIntent.getActivity(context, id, Intent(context, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                runCatching { am.setAlarmClock(AlarmManager.AlarmClockInfo(next, showPi), pi) }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi) }
            }
            NativeRecurrenceStore.updateReminderNextTrigger(context, r.id, next)
        }

        NativeAlarmManager(context).scheduleEngagementNotifications(
            hasActiveReminders = stored.any { it.enabled }
        )

        if (stored.any { it.enabled }) {
            runCatching {
                val gi = Intent(context, AdherenceGuardianService::class.java).apply {
                    action = AdherenceGuardianService.ACTION_START
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ContextCompat.startForegroundService(context, gi)
                } else {
                    context.startService(gi)
                }
            }
        }

        runCatching {
            val req = PeriodicWorkRequestBuilder<MissedDoseWorker>(15, TimeUnit.MINUTES)
                .addTag("missed_dose_check")
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 5, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "missed_dose_check",
                ExistingPeriodicWorkPolicy.KEEP,
                req,
            )
        }
    }
}
