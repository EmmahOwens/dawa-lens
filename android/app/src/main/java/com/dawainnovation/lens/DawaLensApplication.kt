package com.dawainnovation.lens

import android.app.Application
import android.util.Log
import androidx.camera.camera2.Camera2Config
import androidx.camera.core.CameraXConfig
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.dawainnovation.lens.adherence.AlarmReceiver
import com.dawainnovation.lens.adherence.CloudSyncWorker
import com.dawainnovation.lens.adherence.EngagementQuotesCatalog
import com.dawainnovation.lens.adherence.MissedDoseWorker
import com.dawainnovation.lens.adherence.NativeAlarmManager
import com.dawainnovation.lens.adherence.NativeRecurrenceStore
import com.dawainnovation.lens.core.ml.EastAfricanDosageParser
import com.dawainnovation.lens.core.ota.OtaSyncWorker
import com.dawainnovation.lens.core.telemetry.DawaTelemetry
import com.dawainnovation.lens.core.util.SpecialDayResolver
import com.dawainnovation.lens.feature.dashboard.WellnessPulseQuoteStore
import com.dawainnovation.lens.feature.dawagpt.DawaGPTContextualSuggestions
import com.dawainnovation.lens.ui.components.preloadDawaAssetSync
import com.google.firebase.FirebaseApp
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class DawaLensApplication : Application(), Configuration.Provider, CameraXConfig.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun getCameraXConfig(): CameraXConfig =
        CameraXConfig.Builder.fromConfig(Camera2Config.defaultConfig())
            .setMinimumLoggingLevel(Log.ERROR)
            .build()

    override fun onCreate() {
        super.onCreate()
        Thread(
            {
                preloadDawaAssetSync(this@DawaLensApplication, "images/logo.webp")
                preloadDawaAssetSync(this@DawaLensApplication, "images/dawa-gpt.webp")
            },
            "dawa-splash-prewarm",
        ).apply {
            priority = Thread.MAX_PRIORITY
            start()
        }
        val um = getSystemService(USER_SERVICE) as? android.os.UserManager
        val isUnlocked = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
            um?.isUserUnlocked ?: true
        } else true

        if (isUnlocked) {
            Thread(
                {
                    runCatching { EngagementQuotesCatalog.loadOtaOverrides(this@DawaLensApplication) }
                    runCatching { WellnessPulseQuoteStore.loadOtaOverrides(this@DawaLensApplication) }
                    runCatching { SpecialDayResolver.loadOtaOverrides(this@DawaLensApplication) }
                    runCatching { DawaGPTContextualSuggestions.loadOtaOverrides(this@DawaLensApplication) }
                    runCatching { EastAfricanDosageParser.loadOtaOverrides(this@DawaLensApplication) }
                },
                "dawa-ota-preload",
            ).start()
            runCatching { AlarmReceiver.ensureChannels(this) }
            Thread(
                {
                    runCatching {
                        val hasStoredActive = NativeRecurrenceStore.getReminders(this@DawaLensApplication).any { it.enabled }
                        NativeAlarmManager(this@DawaLensApplication).scheduleEngagementNotificationsIfStale(
                            hasActiveReminders = hasStoredActive,
                            minIntervalMs = 3_600_000L,
                        )
                    }
                },
                "dawa-alarm-bootstrap",
            ).start()
            MissedDoseWorker.enqueuePeriodic(this)
            CloudSyncWorker.enqueuePeriodic(this)
            OtaSyncWorker.enqueuePeriodic(this)
            OtaSyncWorker.enqueueImmediate(this)
        }
        runCatching {
            if (FirebaseApp.getApps(this).isEmpty()) {
                FirebaseApp.initializeApp(this)
            }
        }
        DawaTelemetry.initialize()
    }
}
