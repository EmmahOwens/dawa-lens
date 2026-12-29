package com.dawainnovation.lens.messaging

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.dawainnovation.lens.MainActivity
import com.dawainnovation.lens.adherence.AlarmReceiver
import com.dawainnovation.lens.adherence.SoundPrefsReader
import com.dawainnovation.lens.core.data.prefs.AppPreferences
import com.dawainnovation.lens.core.di.FirebaseClients
import com.google.firebase.firestore.SetOptions
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.inject.Inject
import kotlin.math.abs

@AndroidEntryPoint
class DawaFirebaseMessagingService : FirebaseMessagingService() {

    @Inject lateinit var appPreferences: AppPreferences
    @Inject lateinit var firebaseClients: FirebaseClients

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        CoroutineScope(Dispatchers.IO).launch {
            appPreferences.setFcmToken(token)
            val uid = firebaseClients.auth?.currentUser?.uid ?: return@launch
            val fs = firebaseClients.firestore ?: return@launch
            val isoFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            fs.collection("users").document(uid)
                .set(
                    mapOf("fcmToken" to token, "fcmUpdatedAt" to isoFmt.format(Date())),
                    SetOptions.merge(),
                )
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val title = message.notification?.title ?: message.data["title"] ?: "Dawa Lens"
        val body = message.notification?.body ?: message.data["body"] ?: return
        val type = message.data["type"] ?: "reminder"

        AlarmReceiver.ensureChannels(this)
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val channelId = SoundPrefsReader.getChannelIdForNotificationType(this, type)

        val tapPi = PendingIntent.getActivity(
            this,
            9001,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notif = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(tapPi)
            .setAutoCancel(true)
            .build()

        nm.notify(abs((title + body).hashCode()), notif)
    }
}
