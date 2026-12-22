package com.dawainnovation.lens.adherence

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import com.dawainnovation.lens.MainActivity
import com.dawainnovation.lens.R
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

class AdherenceGuardianService : Service() {

    internal data class ActiveCountdown(
        val reminder: NativeRecurrenceStore.StoredReminder,
        val triggerMs: Long,
        val activeCount: Int,
    )

    companion object {
        const val CHANNEL_ID = "dawa_guardian_v2"
        private const val LEGACY_CHANNEL_ID = "dawa_guardian_v1"
        const val NOTIFICATION_ID = 9901
        private const val TAG = "AdherenceGuardian"
        const val ACTION_START = "com.dawainnovation.lens.ACTION_START_GUARDIAN"
        const val ACTION_STOP = "com.dawainnovation.lens.ACTION_STOP_GUARDIAN"
        const val ACTION_REFRESH = "com.dawainnovation.lens.ACTION_REFRESH_GUARDIAN"
        const val ACTION_DISMISS = "com.dawainnovation.lens.ACTION_DISMISS_GUARDIAN_NOTIF"

        private const val PREFS_NAME = "dawa_guardian_prefs"
        private const val KEY_DISMISSED_TRIGGER = "guardian_dismissed_trigger_ms"

        @Volatile
        var isRunning = false
            private set

        fun isDismissedForTrigger(context: Context, triggerMs: Long?): Boolean {
            if (triggerMs == null || triggerMs <= 0L) return false
            val saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getLong(KEY_DISMISSED_TRIGGER, 0L)
            return saved == triggerMs
        }

        fun setDismissedTrigger(context: Context, triggerMs: Long) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putLong(KEY_DISMISSED_TRIGGER, triggerMs)
                .apply()
        }

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            runCatching { nm.deleteNotificationChannel(LEGACY_CHANNEL_ID) }
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Upcoming Dose Countdown",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Shows a live countdown only while you have an active medication reminder"
                setSound(null, null)
                enableVibration(false)
                enableLights(false)
                setShowBadge(false)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            }
            nm.createNotificationChannel(channel)
        }

        internal fun selectNextTriggerMs(
            reminder: NativeRecurrenceStore.StoredReminder,
            now: Long,
        ): Long? {
            if (!reminder.enabled) return null
            return reminder.lastScheduledTrigger.takeIf { it > now }
                ?: NativeRecurrenceEngine.computeNextOccurrence(reminder.toEngineSchedule(), now)
        }

        internal fun findNextActiveReminder(context: Context, now: Long): ActiveCountdown? {
            val stored = NativeRecurrenceStore.getReminders(context).filter { it.enabled }
            if (stored.isEmpty()) return null

            var soonest: NativeRecurrenceStore.StoredReminder? = null
            var soonestMs: Long? = null
            var upcomingCount = 0

            for (r in stored) {
                val next = selectNextTriggerMs(r, now) ?: continue
                upcomingCount++
                if (soonestMs == null || next < soonestMs) {
                    soonestMs = next
                    soonest = r
                }
            }

            val target = soonest ?: return null
            val trigger = soonestMs ?: return null
            return ActiveCountdown(reminder = target, triggerMs = trigger, activeCount = upcomingCount)
        }

        internal fun formatCountdown(diffMs: Long): String {
            val mins = (diffMs / 60_000L).coerceAtLeast(1L)
            val days = mins / 1_440L
            val hours = (mins % 1_440L) / 60L
            val remMins = mins % 60L
            return when {
                days > 0 -> "${days}d ${hours}h"
                hours > 0 -> "${hours}h ${remMins}m"
                else -> "${remMins}m"
            }
        }

        internal fun buildCountdownNotification(
            context: Context,
            active: ActiveCountdown,
            now: Long,
        ): Notification {
            val rem = active.reminder
            val countdown = formatCountdown(active.triggerMs - now)
            val dueTimeLabel = SimpleDateFormat("hh:mm a", Locale.getDefault())
                .format(Date(active.triggerMs))
                .uppercase(Locale.getDefault())

            val medTitle = when {
                rem.medicineName.isNotBlank() && !rem.patientName.isNullOrBlank() ->
                    "${rem.patientName} · ${rem.medicineName}"
                rem.medicineName.isNotBlank() -> rem.medicineName
                else -> rem.genericTitle
                    .removePrefix("Time for your ")
                    .removePrefix("Time for ")
                    .ifBlank { "Medication Dose" }
            }

            val expandedSubtitle = buildString {
                if (rem.dose.isNotBlank()) {
                    append(rem.dose)
                    append(" · ")
                }
                append("Due ")
                append(dueTimeLabel)
            }

            val tapPi = PendingIntent.getActivity(
                context,
                NOTIFICATION_ID,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val dismissPi = PendingIntent.getBroadcast(
                context,
                NOTIFICATION_ID + 1,
                Intent(context, NativeActionReceiver::class.java).apply {
                    action = NativeActionReceiver.ACTION_DISMISS_GUARDIAN
                    putExtra("dismiss_trigger_ms", active.triggerMs)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_dawa_guardian_stat)
                .setColor(0xFF059669.toInt())
                .setContentTitle("Next Dose · $medTitle")
                .setContentText("Due in $countdown · $dueTimeLabel")
                .setOngoing(true)
                .setSilent(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setContentIntent(tapPi)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

            runCatching {
                val compactViews = RemoteViews(context.packageName, R.layout.notification_countdown_compact).apply {
                    setTextViewText(R.id.tv_compact_eyebrow, "NEXT DOSE · $dueTimeLabel")
                    setTextViewText(R.id.tv_compact_title, medTitle)
                    setTextViewText(R.id.tv_compact_countdown, countdown)
                }

                val expandedViews = RemoteViews(context.packageName, R.layout.notification_countdown_expanded).apply {
                    setTextViewText(
                        R.id.tv_expanded_active_count,
                        "${active.activeCount} ACTIVE",
                    )
                    setTextViewText(R.id.tv_expanded_title, medTitle)
                    setTextViewText(R.id.tv_expanded_subtitle, expandedSubtitle)
                    setTextViewText(R.id.tv_expanded_countdown, countdown)
                    setOnClickPendingIntent(R.id.btn_expanded_open, tapPi)
                    setOnClickPendingIntent(R.id.btn_expanded_hide, dismissPi)
                }

                builder
                    .setStyle(NotificationCompat.DecoratedCustomViewStyle())
                    .setCustomContentView(compactViews)
                    .setCustomBigContentView(expandedViews)
            }.onFailure { err ->
                Log.w(TAG, "Falling back to standard countdown notification: ${err.message}")
            }

            return builder.build()
        }

        fun postCountdownNotificationFallback(context: Context): Boolean {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && !nm.areNotificationsEnabled()) {
                return false
            }
            ensureChannel(context)
            val now = System.currentTimeMillis()
            val next = findNextActiveReminder(context, now)
            if (next == null || isDismissedForTrigger(context, next.triggerMs)) {
                nm.cancel(NOTIFICATION_ID)
                return false
            }
            return runCatching {
                nm.notify(NOTIFICATION_ID, buildCountdownNotification(context, next, now))
                true
            }.onFailure { err ->
                Log.w(TAG, "Unable to post fallback countdown notification: ${err.message}")
            }.getOrDefault(false)
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            checkOverdueWatchdogAndRefresh()
            if (isRunning) {
                handler.postDelayed(this, 60_000L)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel(this)
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager

        if (intent?.action == ACTION_STOP) {
            stopForegroundAndSelf(nm)
            return START_NOT_STICKY
        }

        if (intent?.action == ACTION_DISMISS) {
            val triggerMs = intent.getLongExtra("dismiss_trigger_ms", -1L)
            if (triggerMs > 0L) setDismissedTrigger(this, triggerMs)
            stopForegroundAndSelf(nm)
            return START_NOT_STICKY
        }

        val now = System.currentTimeMillis()
        val next = findNextActiveReminder(this, now)
        if (next == null || isDismissedForTrigger(this, next.triggerMs)) {
            // Android 8+ requires startForeground if launched via startForegroundService;
            // satisfy the contract briefly and immediately remove the notification & stop.
            if (!isRunning && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val transient = NotificationCompat.Builder(this, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_dawa_guardian_stat)
                    .setSilent(true)
                    .setPriority(NotificationCompat.PRIORITY_MIN)
                    .build()
                startForegroundCompat(transient)
            }
            stopForegroundAndSelf(nm)
            return START_NOT_STICKY
        }

        val notification = buildCountdownNotification(this, next, now)
        if (!startForegroundCompat(notification)) {
            runCatching { nm.notify(NOTIFICATION_ID, notification) }
                .onFailure { err -> Log.w(TAG, "Unable to post countdown notification fallback: ${err.message}") }
            isRunning = false
            stopSelf()
            return START_NOT_STICKY
        }
        isRunning = true
        handler.removeCallbacks(ticker)
        handler.postDelayed(ticker, 60_000L)
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        isRunning = false
        super.onDestroy()
    }

    private fun startForegroundCompat(notification: Notification): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        }.onFailure { err ->
            Log.w(TAG, "Unable to enter foreground safely: ${err.message}")
        }.getOrDefault(false)
    }

    private fun stopForegroundAndSelf(nm: NotificationManager) {
        handler.removeCallbacks(ticker)
        nm.cancel(NOTIFICATION_ID)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        isRunning = false
        stopSelf()
    }

    private fun checkOverdueWatchdogAndRefresh() {
        val now = System.currentTimeMillis()
        val stored = NativeRecurrenceStore.getReminders(this).filter { it.enabled }

        // Watchdog: if an OEM suppressed AlarmManager within the last 3 minutes, fire directly
        for (r in stored) {
            val lastSched = r.lastScheduledTrigger
            if (lastSched in (now - 180_000L)..now) {
                val id = abs(r.id.hashCode() % Int.MAX_VALUE).let { if (it == 0) 1 else it }
                val extra = JSONObject().apply {
                    put("type", "reminder")
                    put("reminderId", r.id)
                    put("medicineName", r.medicineName)
                    put("dose", r.dose)
                    put("scheduledTime", lastSched.toString())
                    if (r.patientId != null) put("patientId", r.patientId)
                    if (r.patientName != null) put("patientName", r.patientName)
                }.toString()
                sendBroadcast(
                    Intent(this, AlarmReceiver::class.java).apply {
                        putExtra("notificationId", id)
                        putExtra("title", r.genericTitle)
                        putExtra("body", r.genericBody)
                        putExtra("extra", extra)
                    }
                )
            }
        }

        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val next = findNextActiveReminder(this, now)
        if (next == null || isDismissedForTrigger(this, next.triggerMs)) {
            stopForegroundAndSelf(nm)
            return
        }
        runCatching {
            nm.notify(NOTIFICATION_ID, buildCountdownNotification(this, next, now))
        }.onFailure { err ->
            Log.w(TAG, "Unable to refresh countdown notification: ${err.message}")
        }
    }
}
