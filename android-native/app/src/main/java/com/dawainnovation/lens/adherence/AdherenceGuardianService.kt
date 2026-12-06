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
import androidx.core.app.NotificationCompat
import com.dawainnovation.lens.MainActivity
import org.json.JSONObject
import kotlin.math.abs

class AdherenceGuardianService : Service() {

    companion object {
        const val CHANNEL_ID = "dawa_guardian_v1"
        const val NOTIFICATION_ID = 9901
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

        private fun setDismissedTrigger(context: Context, triggerMs: Long) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putLong(KEY_DISMISSED_TRIGGER, triggerMs)
                .apply()
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            checkOverdueWatchdogAndRefresh()
            handler.postDelayed(this, 60_000L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            handler.removeCallbacks(ticker)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) stopForeground(STOP_FOREGROUND_REMOVE)
            else @Suppress("DEPRECATION") stopForeground(true)
            stopSelf()
            isRunning = false
            return START_NOT_STICKY
        }

        if (intent?.action == ACTION_DISMISS) {
            val triggerMs = intent.getLongExtra("dismiss_trigger_ms", -1L)
            setDismissedTrigger(this, triggerMs)
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(NOTIFICATION_ID)
            if (Build.VERSION.SDK_INT < 34) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) stopForeground(STOP_FOREGROUND_DETACH)
                else @Suppress("DEPRECATION") stopForeground(false)
            }
            return START_STICKY
        }

        ensureChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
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

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Adherence Guardian",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Persistent countdown & OEM background delivery safeguard"
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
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
        nm.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val now = System.currentTimeMillis()
        val stored = NativeRecurrenceStore.getReminders(this).filter { it.enabled }
        var soonestMs: Long? = null
        var soonestTitle = "No active schedules"

        for (r in stored) {
            val next = NativeRecurrenceEngine.computeNextOccurrence(r.toEngineSchedule(), now) ?: continue
            if (soonestMs == null || next < soonestMs) {
                soonestMs = next
                soonestTitle = r.genericTitle
            }
        }

        val subtitle = if (soonestMs != null && !isDismissedForTrigger(this, soonestMs)) {
            val mins = ((soonestMs - now) / 60_000L).coerceAtLeast(1L)
            val h = mins / 60L
            val m = mins % 60L
            val countdown = if (h > 0) "${h}h ${m}m" else "${m}m"
            "$soonestTitle in $countdown"
        } else {
            "Monitoring ${stored.size} medication schedules"
        }

        val tapPi = PendingIntent.getActivity(
            this,
            NOTIFICATION_ID,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Dawa Lens Guardian Active")
            .setContentText(subtitle)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(tapPi)
            .setPriority(NotificationCompat.PRIORITY_LOW)

        if (soonestMs != null && !isDismissedForTrigger(this, soonestMs)) {
            val dismissPi = PendingIntent.getService(
                this,
                NOTIFICATION_ID + 1,
                Intent(this, AdherenceGuardianService::class.java).apply {
                    action = ACTION_DISMISS
                    putExtra("dismiss_trigger_ms", soonestMs)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(0, "Hide Countdown", dismissPi)
        }

        return builder.build()
    }
}
