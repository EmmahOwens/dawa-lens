package com.dawainnovation.lens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import com.dawainnovation.lens.adherence.AlarmReceiver
import com.dawainnovation.lens.core.data.cache.MapAssetCache
import com.dawainnovation.lens.core.data.prefs.AppPreferences
import com.dawainnovation.lens.core.data.prefs.UserPrefsSnapshot
import com.dawainnovation.lens.core.data.repository.DawaRepository
import com.dawainnovation.lens.feature.clinical.FoodDrugCsvEngine
import com.dawainnovation.lens.feature.clinical.TravelDraRegistry
import com.dawainnovation.lens.ui.components.DawaSplashScreen
import com.dawainnovation.lens.ui.components.preloadDawaAsset
import com.dawainnovation.lens.ui.navigation.DawaAppShell
import com.dawainnovation.lens.ui.theme.DawaMotion
import com.dawainnovation.lens.ui.theme.DawaTheme
import com.dawainnovation.lens.ui.theme.ThemeMode
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var appPreferences: AppPreferences

    @Inject
    lateinit var repository: DawaRepository

    private var pendingNotificationExtra by mutableStateOf<String?>(null)
    private var launchTrigger by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            splashScreen.setOnExitAnimationListener { splashView ->
                splashView.remove()
            }
        }
        enableEdgeToEdge()
        window.decorView.isVerticalScrollBarEnabled = false
        window.decorView.isHorizontalScrollBarEnabled = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }

        pendingNotificationExtra = intent?.getStringExtra("notification_extra")
        applyLockScreenFlagsForAlarm(intent)

        setContent {
            val prefs by appPreferences.prefsFlow.collectAsState(initial = UserPrefsSnapshot())
            val systemDark = isSystemInDarkTheme()
            val isDark = when (prefs.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            val view = LocalView.current
            if (!view.isInEditMode) {
                SideEffect {
                    view.isVerticalScrollBarEnabled = false
                    view.isHorizontalScrollBarEnabled = false
                    val controller = WindowCompat.getInsetsController(window, view)
                    controller.isAppearanceLightStatusBars = !isDark
                    controller.isAppearanceLightNavigationBars = !isDark
                }
            }

            val notifPermLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission(),
                onResult = { granted ->
                    if (granted) {
                        AlarmReceiver.ensureChannels(this@MainActivity)
                        lifecycleScope.launch {
                            repository.rescheduleAllPersistedAlarms()
                        }
                    }
                },
            )
            LaunchedEffect(prefs.hasSeenWelcome) {
                if (prefs.hasSeenWelcome && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val granted = ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.POST_NOTIFICATIONS,
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!granted) {
                        notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }

            var showStartupSplash by rememberSaveable { mutableStateOf(true) }
            var mountAppShell by remember { mutableStateOf(!showStartupSplash) }
            LaunchedEffect(Unit) {
                if (showStartupSplash) {
                    // Let Frame 0 render DawaSplashScreen with the ready logo before mounting heavy shell
                    withFrameNanos { }
                    mountAppShell = true
                    launch(Dispatchers.IO) {
                        val prewarmAssets = listOf(
                            "images/dawa-gpt.webp",
                            "images/screens/reminders-schedule.webp",
                            "images/screens/med-vault.webp",
                            "images/screens/interactions-safety.webp",
                            "images/screens/wellness-tracker.webp",
                            "images/screens/travel-companion.webp",
                            "images/screens/care-report.webp",
                            "images/screens/family-hub.webp",
                        )
                        prewarmAssets.forEach { preloadDawaAsset(this@MainActivity, it) }
                        TravelDraRegistry.preload(this@MainActivity)
                        FoodDrugCsvEngine.getRules(this@MainActivity)
                        MapAssetCache.getWorldLandJson(this@MainActivity)
                        MapAssetCache.getUgandaBoundaryJson(this@MainActivity)
                        // Only pre-warm CameraX when permission is already granted (some OEM ROMs cache empty lists otherwise)
                        if (ContextCompat.checkSelfPermission(
                                this@MainActivity,
                                Manifest.permission.CAMERA,
                            ) == PackageManager.PERMISSION_GRANTED
                        ) {
                            runCatching { ProcessCameraProvider.getInstance(applicationContext) }
                        }
                    }
                    delay(1_150L)
                    showStartupSplash = false
                } else {
                    mountAppShell = true
                }
            }

            val todayMoodLevel by repository.todayMoodLevel.collectAsState()

            DawaTheme(
                themeMode = prefs.themeMode,
                adaptiveMoodEnabled = prefs.adaptiveMoodEnabled,
                activeMoodLevel = todayMoodLevel,
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (mountAppShell) {
                        DawaAppShell(
                            notificationExtraJson = pendingNotificationExtra,
                            onNotificationExtraConsumed = { pendingNotificationExtra = null },
                            launchTrigger = launchTrigger,
                        )
                    }
                    // 1:1 Web App SplashScreen.tsx overlay on cold launch
                    AnimatedVisibility(
                        visible = showStartupSplash,
                        exit = fadeOut(animationSpec = tween(280, easing = DawaMotion.EditorialOut)),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        DawaSplashScreen()
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        repository.refreshCurrentDay()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        repository.refreshCurrentDay()
        if (intent.action == Intent.ACTION_MAIN) {
            launchTrigger++
        }
        intent.getStringExtra("notification_extra")?.let { extra ->
            pendingNotificationExtra = extra
        }
        applyLockScreenFlagsForAlarm(intent)
    }

    private fun applyLockScreenFlagsForAlarm(intent: Intent?) {
        val extra = intent?.getStringExtra("notification_extra") ?: return
        val isAlarmLaunch = extra.contains("\"reminder\"") ||
            extra.contains("\"missed_alert\"") ||
            extra.contains("\"test_alarm\"")
        if (isAlarmLaunch) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                setShowWhenLocked(true)
                setTurnScreenOn(true)
            } else {
                @Suppress("DEPRECATION")
                window.addFlags(
                    android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                )
            }
        }
    }
}
