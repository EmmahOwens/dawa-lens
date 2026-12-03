package com.dawainnovation.lens.adherence

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import com.dawainnovation.lens.MainActivity

class AdherenceGuardianService : Service() {

    companion object {
        const val CHANNEL_ID = "dawa_guardian_v1"
        const val NOTIFICATION_ID = 9901
        const val ACTION_START = "com.dawainnovation.lens.ACTION_START_GUARDIAN"
        const val ACTION_STOP = "com.dawainnovation.lens.ACTION_STOP_GUARDIAN"
        const val ACTION_REFRESH = "com.dawainnovation.lens.ACTION_REFRESH_GUARDIAN"

        @Volatile
        var isRunning = false
            private set
    }

    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            updateCountdownNotification()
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

        val subtitle = if (soonestMs != null) {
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

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Dawa Lens Guardian Active")
            .setContentText(subtitle)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(tapPi)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun updateCountdownNotification() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification())
    }
}
