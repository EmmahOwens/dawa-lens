package com.dawainnovation.lens.adherence

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.PowerManager
import android.os.UserManager
import androidx.core.app.NotificationCompat
import com.dawainnovation.lens.MainActivity
import com.dawainnovation.lens.core.data.db.DawaDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

class AlarmReceiver : BroadcastReceiver() {

    companion object {
        const val CHANNEL_REMINDERS = "dawa_reminders_v2"
        const val CHANNEL_MISSED = "dawa_missed_v2"

        private val recentlyFiredSlots = ConcurrentHashMap<String, Long>()

        fun markSlotFired(reminderId: String, triggerMs: Long): Boolean {
            val key = "$reminderId:${triggerMs / 60_000L}"
            val now = System.currentTimeMillis()
            recentlyFiredSlots.entries.removeIf { now - it.value > 1_800_000L }
            return recentlyFiredSlots.putIfAbsent(key, now) == null
        }

        fun ensureCustomMedicationChannel(context: Context, customChimeId: String): String {
            val clean = customChimeId.trim()
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || clean.isEmpty()) {
                return SoundPrefsReader.getChannelIdForCategory(context, "medication")
            }
            val channelId = SoundPrefsReader.getChannelIdForCustomChime(clean)
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return channelId
            if (nm.getNotificationChannel(channelId) != null) return channelId
            val isSilent = clean == "silent"
            val soundUri = when {
                isSilent -> null
                clean == "default" -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                else -> SoundPrefsReader.buildSoundUri(context, clean)
            }
            val attrs = if (!isSilent && soundUri != null) {
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .build()
            } else null
            val label = SoundPrefsReader.AVAILABLE_SOUNDS.firstOrNull { it.first == clean }?.second ?: clean
            val channel = NotificationChannel(channelId, "Medicine Alarm ($label)", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Per-reminder custom medication chime"
                enableVibration(!isSilent)
                if (!isSilent) vibrationPattern = longArrayOf(0, 500, 200, 500)
                setSound(soundUri, attrs)
                setShowBadge(true)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            }
            nm.createNotificationChannel(channel)
            return channelId
        }

        fun ensureChannels(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

            fun ensureCategoryChannel(
                categoryKey: String,
                name: String,
                description: String,
                importance: Int,
                useAlarmAttributes: Boolean = false,
            ) {
                val targetId = SoundPrefsReader.getChannelIdForCategory(context, categoryKey)
                val prefix = "dawa_${categoryKey}_"
                runCatching {
                    for (existing in nm.notificationChannels) {
                        if (existing.id.startsWith(prefix) && existing.id != targetId) {
                            nm.deleteNotificationChannel(existing.id)
                        }
                    }
                }
                val resourceName = SoundPrefsReader.getResourceNameForCategory(context, categoryKey)
                val isSilent = resourceName.isEmpty() || resourceName == "silent"

                val soundUri = when {
                    isSilent -> null
                    resourceName == "default" -> {
                        if (useAlarmAttributes) {
                            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                        } else {
                            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                        }
                    }
                    else -> SoundPrefsReader.buildSoundUri(context, resourceName)
                }

                val attrs = if (!isSilent && soundUri != null) {
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .setUsage(if (useAlarmAttributes) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_NOTIFICATION)
                        .build()
                } else null

                val channel = NotificationChannel(targetId, name, importance).apply {
                    this.description = description
                    enableVibration(importance >= NotificationManager.IMPORTANCE_DEFAULT && !isSilent)
                    if (useAlarmAttributes && !isSilent) vibrationPattern = longArrayOf(0, 500, 200, 500)
                    setSound(soundUri, attrs)
                    setShowBadge(true)
                    lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
                }
                nm.createNotificationChannel(channel)
            }

            ensureCategoryChannel("medication", "Medicine Reminders", "Critical medication dose alarms", NotificationManager.IMPORTANCE_HIGH, true)
            ensureCategoryChannel("missed", "Missed Dose Alerts", "Urgent alerts when a scheduled dose was missed", NotificationManager.IMPORTANCE_HIGH, true)
            ensureCategoryChannel("taken", "Achievements & Streaks", "Adherence milestones and celebrations", NotificationManager.IMPORTANCE_HIGH)
            ensureCategoryChannel("quotes", "Health Quotes & Summaries", "Motivational quotes and schedule adjustments", NotificationManager.IMPORTANCE_HIGH)
            ensureCategoryChannel("hydration", "Hydration Reminders", "Periodic hydration breaks", NotificationManager.IMPORTANCE_HIGH)
            ensureCategoryChannel("skipped", "Dose Skipped & Support", "Supportive guidance when a scheduled dose is skipped", NotificationManager.IMPORTANCE_DEFAULT)
            ensureCategoryChannel("refill", "Refill Alerts", "Low stock warnings and refill reminders", NotificationManager.IMPORTANCE_HIGH)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "DawaLens:AlarmReceiverWakeLock")
        wakeLock?.acquire(20_000L)

        CoroutineScope(Dispatchers.IO).launch {
            try {
                handleAlarm(context, intent)
            } finally {
                if (wakeLock?.isHeld == true) runCatching { wakeLock.release() }
                runCatching { pendingResult.finish() }
            }
        }
    }

    private suspend fun handleAlarm(context: Context, intent: Intent) {
        val notificationId = intent.getIntExtra("notificationId", 101)
        val extraStr = intent.getStringExtra("extra") ?: ""
        var notifType = ""
        var reminderId = ""
        var medicineName = ""
        var dose = ""
        var scheduledTime = ""
        var patientId: String? = null
        var patientName: String? = null
        var customChimeId: String? = null
        var snoozeMinutes: Int = com.dawainnovation.lens.core.data.prefs.AdherencePrefsMirror.getDefaultSnoozeMinutes(context)
        var dayKey = -1
        var slotIdx = -1

        if (extraStr.isNotEmpty()) {
            runCatching {
                val obj = JSONObject(extraStr)
                notifType = obj.optString("type", "")
                reminderId = obj.optString("reminderId", "")
                medicineName = obj.optString("medicineName", "")
                dose = obj.optString("dose", "")
                scheduledTime = obj.optString("scheduledTime", "")
                if (!obj.isNull("patientId")) patientId = obj.optString("patientId").takeIf { it.isNotEmpty() }
                if (!obj.isNull("patientName")) patientName = obj.optString("patientName").takeIf { it.isNotEmpty() }
                if (!obj.isNull("customChimeId")) customChimeId = obj.optString("customChimeId").takeIf { it.isNotEmpty() }
                if (obj.has("snoozeMinutes") && !obj.isNull("snoozeMinutes")) {
                    snoozeMinutes = obj.optInt("snoozeMinutes", snoozeMinutes).coerceIn(1, 120)
                }
                dayKey = obj.optInt("dayKey", -1)
                slotIdx = obj.optInt("slotIdx", -1)
            }
        }

        val isEventNotification = notifType in listOf(
            "encouragement", "skip_encouragement", "skipped", "streak", "wellness_nudge", "hydration", "daily_quote",
            "movement", "outdoor_reset", "nutrition", "eye_rest", "mindfulness", "wind_down",
            "evening_checkin", "weekly_summary", "refill", "low_stock", "test_alarm", "schedule_adjusted"
        )
        val isGentleEngagement = notifType in listOf(
            "hydration", "daily_quote", "wellness_nudge", "movement", "outdoor_reset",
            "nutrition", "eye_rest", "mindfulness", "wind_down", "evening_checkin", "weekly_summary"
        )

        if (isGentleEngagement && dayKey > 0 && slotIdx >= 0 &&
            NativeAlarmManager.isEngagementSlotFired(context, dayKey, slotIdx)
        ) {
            return
        }

        val inQuietHours = com.dawainnovation.lens.core.data.prefs.AdherencePrefsMirror.isWithinQuietHours(context)
        if (isGentleEngagement && inQuietHours) {
            return
        }

        val scheduledTimeMs = scheduledTime.toLongOrNull() ?: 0L
        if (scheduledTimeMs > 0L && reminderId.isNotEmpty() && !isEventNotification) {
            if (!markSlotFired(reminderId, scheduledTimeMs)) return
        }

        // Verify reminder still exists & is enabled (using encrypted Room if unlocked, else Direct-Boot store)
        if (reminderId.isNotEmpty() && !isEventNotification) {
            val um = context.getSystemService(Context.USER_SERVICE) as? UserManager
            val unlocked = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) um?.isUserUnlocked ?: true else true

            var active = false
            if (unlocked) {
                val db = runCatching { DawaDatabase.getInstance(context) }.getOrNull()
                if (db != null) {
                    val rem = runCatching { db.reminderDao().getById(reminderId) }.getOrNull()
                    val isOutOfStock = if (rem != null && rem.enabled) {
                        val med = rem.medicineId?.takeIf { it.isNotBlank() }?.let { medId ->
                            runCatching { db.medicineDao().getById(medId) }.getOrNull()
                        } ?: runCatching {
                            db.medicineDao().getAll().find {
                                it.name.trim().equals(rem.medicineName.trim(), ignoreCase = true) &&
                                    it.patientId == rem.patientId
                            }
                        }.getOrNull()
                        med?.currentQuantity != null && med.currentQuantity <= 0.0
                    } else false
                    active = rem?.enabled == true && !isOutOfStock
                } else {
                    active = NativeRecurrenceStore.getReminders(context).find { it.id == reminderId }?.enabled == true
                }
            } else {
                active = NativeRecurrenceStore.getReminders(context).find { it.id == reminderId }?.enabled == true
            }

            if (!active) {
                NativeRecurrenceStore.removeReminder(context, reminderId)
                return
            }
        }

        ensureChannels(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val category = SoundPrefsReader.TYPE_TO_CATEGORY[notifType] ?: "medication"
        val silenceForQuietHours = inQuietHours &&
            !com.dawainnovation.lens.core.data.prefs.AdherencePrefsMirror.allowCriticalMedsInQuietHours(context)
        val channelId = when {
            silenceForQuietHours && category == "medication" -> ensureCustomMedicationChannel(context, "silent")
            category == "medication" && !customChimeId.isNullOrBlank() -> ensureCustomMedicationChannel(context, customChimeId!!)
            else -> SoundPrefsReader.getChannelIdForCategory(context, category)
        }
        val title = intent.getStringExtra("title") ?: "Dawa Lens"
        val body = intent.getStringExtra("body") ?: "Medication reminder"

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("notification_extra", extraStr)
            putExtra("notification_id", notificationId)
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            notificationId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val publicNotification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle("Medication Reminder")
            .setContentText("You have a scheduled dose to take.")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .build()

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(if (isGentleEngagement) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_MAX)
            .setCategory(if (!isEventNotification || notifType == "missed_alert") NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(if (isEventNotification) NotificationCompat.VISIBILITY_PUBLIC else NotificationCompat.VISIBILITY_PRIVATE)
            .apply {
                if (!isEventNotification) setPublicVersion(publicNotification)
            }
            .setContentIntent(contentIntent)
            .setAutoCancel(true)

        if (!isEventNotification || notifType == "missed_alert" || notifType == "test_alarm") {
            val canFsi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                nm.canUseFullScreenIntent()
            } else {
                true
            }
            if (canFsi) {
                builder.setFullScreenIntent(contentIntent, true)
            }
        }

        if (!isEventNotification && reminderId.isNotEmpty()) {
            val effMed = medicineName.ifBlank { title.removePrefix("Time for ") }
            fun actionPi(actionName: String, reqOffset: Int): PendingIntent {
                val ai = Intent(context, NativeActionReceiver::class.java).apply {
                    action = actionName
                    putExtra("notificationId", notificationId)
                    putExtra("reminderId", reminderId)
                    putExtra("medicineName", effMed)
                    putExtra("dose", dose)
                    putExtra("scheduledTime", scheduledTime)
                    putExtra("snoozeMinutes", snoozeMinutes)
                    if (patientId != null) putExtra("patientId", patientId)
                    putExtra("extra", extraStr)
                }
                val safeReqCode = ((notificationId and 0x0FFFFFFF) % 100_000_000) * 10 + reqOffset
                return PendingIntent.getBroadcast(
                    context,
                    safeReqCode,
                    ai,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            }
            builder.addAction(android.R.drawable.ic_menu_agenda, "Mark as Taken", actionPi(NativeActionReceiver.ACTION_TAKE, 1))
            builder.addAction(android.R.drawable.ic_menu_close_clear_cancel, "Skip Dose", actionPi(NativeActionReceiver.ACTION_SKIP, 2))
            builder.addAction(android.R.drawable.ic_popup_sync, "Snooze (${snoozeMinutes}m)", actionPi(NativeActionReceiver.ACTION_SNOOZE, 3))
        }

        nm.notify(notificationId, builder.build())

        if (isGentleEngagement && dayKey > 0 && slotIdx >= 0 &&
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.N || nm.areNotificationsEnabled())
        ) {
            NativeAlarmManager.markEngagementSlotFired(context, dayKey, slotIdx)
        }

        // Keep the rolling engagement schedule fresh without needing the app opened
        if (isGentleEngagement) {
            val hasActive = NativeRecurrenceStore.getReminders(context).any { it.enabled }
            NativeAlarmManager(context).scheduleEngagementNotificationsIfStale(hasActiveReminders = hasActive)
        }

        // Reschedule single successor alarm atomically
        if (!isEventNotification && reminderId.isNotEmpty()) {
            val storeMatch = NativeRecurrenceStore.getReminders(context).find { it.id == reminderId } ?: return
            if (!storeMatch.enabled) return
            val nextTrigger = NativeRecurrenceEngine.computeNextOccurrence(
                storeMatch.toEngineSchedule(),
                System.currentTimeMillis() + 60_000L,
            ) ?: return

            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) am.canScheduleExactAlarms() else true
            val nextId = abs(reminderId.hashCode() % Int.MAX_VALUE).let { if (it == 0) 1 else it }
            val nextExtra = JSONObject().apply {
                put("type", "reminder")
                put("reminderId", reminderId)
                put("medicineName", medicineName)
                put("dose", dose)
                put("scheduledTime", nextTrigger.toString())
                if (patientId != null) put("patientId", patientId)
                if (patientName != null) put("patientName", patientName)
                if (!storeMatch.customChimeId.isNullOrBlank()) put("customChimeId", storeMatch.customChimeId)
                if (storeMatch.snoozeMinutes != null) put("snoozeMinutes", storeMatch.snoozeMinutes)
            }.toString()

            val nextIntent = Intent(context, AlarmReceiver::class.java).apply {
                putExtra("notificationId", nextId)
                putExtra("title", title)
                putExtra("body", body)
                putExtra("extra", nextExtra)
            }
            val nextPi = PendingIntent.getBroadcast(
                context, nextId, nextIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            if (canExact) {
                val showPi = PendingIntent.getActivity(
                    context, nextId, Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                runCatching { am.setAlarmClock(AlarmManager.AlarmClockInfo(nextTrigger, showPi), nextPi) }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextTrigger, nextPi) }
            }
            NativeRecurrenceStore.updateReminderNextTrigger(context, reminderId, nextTrigger)
        }
    }
}
