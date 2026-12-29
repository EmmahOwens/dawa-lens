package com.dawainnovation.lens.ui.navigation

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import com.dawainnovation.lens.ui.components.DawaDialogTone
import com.dawainnovation.lens.ui.components.DawaEditorialDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.dawainnovation.lens.BuildConfig
import com.dawainnovation.lens.adherence.CloudSyncWorker
import com.dawainnovation.lens.adherence.MissedDoseWorker
import com.dawainnovation.lens.adherence.NativeAlarmManager
import com.dawainnovation.lens.adherence.OemReliabilityInfo
import com.dawainnovation.lens.core.data.cache.ScreenDataCache
import com.dawainnovation.lens.core.data.prefs.StorageMode
import com.dawainnovation.lens.core.data.repository.DawaRepository
import com.dawainnovation.lens.core.data.repository.ScheduleLogic
import com.dawainnovation.lens.core.network.DawaApiService
import com.dawainnovation.lens.core.ota.RemoteAppConfig
import com.dawainnovation.lens.core.ota.RemoteConfigStore
import com.dawainnovation.lens.core.search.NativeSearchEngine
import com.dawainnovation.lens.core.telemetry.DawaTelemetry
import com.dawainnovation.lens.core.updater.AppInstallEvent
import com.dawainnovation.lens.core.updater.AppUpdateInstallBus
import com.dawainnovation.lens.core.updater.AppUpdateProgress
import com.dawainnovation.lens.core.updater.AppUpdateRelease
import com.dawainnovation.lens.core.updater.AppUpdateUiState
import com.dawainnovation.lens.core.updater.NativeAppUpdater
import com.dawainnovation.lens.core.updater.UpdateReleaseMatcher
import com.dawainnovation.lens.core.util.NativeHapticsManager
import com.dawainnovation.lens.core.util.NativeLocationManager
import com.dawainnovation.lens.core.util.NativeMapsNavigationManager
import com.dawainnovation.lens.core.util.NativePdfReportGenerator
import com.dawainnovation.lens.core.util.NativeSoundManager
import com.dawainnovation.lens.feature.auth.AuthScreen
import com.dawainnovation.lens.feature.auth.AuthViewModel
import com.dawainnovation.lens.feature.auth.OnboardingScreen
import com.dawainnovation.lens.feature.auth.WelcomeScreen
import com.dawainnovation.lens.feature.clinical.FamilyHubScreen
import com.dawainnovation.lens.feature.clinical.InteractionsScreen
import com.dawainnovation.lens.feature.clinical.ReportScreen
import com.dawainnovation.lens.feature.clinical.TravelCompanionScreen
import com.dawainnovation.lens.feature.clinical.WellnessScreen
import com.dawainnovation.lens.feature.dashboard.DashboardScreen
import com.dawainnovation.lens.feature.dawagpt.DawaGPTFloatingOrb
import com.dawainnovation.lens.feature.dawagpt.DawaGPTSheet
import com.dawainnovation.lens.feature.dawagpt.DawaGPTViewModel
import com.dawainnovation.lens.feature.history.HistoryScreen
import com.dawainnovation.lens.feature.medications.MedVaultScreen
import com.dawainnovation.lens.feature.medications.MedicationsScreen
import com.dawainnovation.lens.feature.pharmacy.NdaPharmacyService
import com.dawainnovation.lens.feature.pharmacy.PharmacyFinderScreen
import com.dawainnovation.lens.feature.reminders.AddReminderScreen
import com.dawainnovation.lens.feature.reminders.RemindersScreen
import com.dawainnovation.lens.feature.scan.MedicineInfoScreen
import com.dawainnovation.lens.feature.scan.ResultsScreen
import com.dawainnovation.lens.feature.scan.ScanScreen
import com.dawainnovation.lens.feature.scan.ScanViewModel
import com.dawainnovation.lens.feature.settings.SettingsScreen
import com.dawainnovation.lens.ui.components.FloatingBottomDock
import com.dawainnovation.lens.ui.components.OemNotificationSetupModal
import com.dawainnovation.lens.ui.components.PatientContextBannerBar
import com.dawainnovation.lens.ui.components.RiveMoji
import com.dawainnovation.lens.ui.components.StackedFrostedToastOverlay
import com.dawainnovation.lens.ui.components.StoreUpdateModal
import com.dawainnovation.lens.ui.components.liquidGlassBackdropSource
import com.dawainnovation.lens.ui.components.rememberLiquidGlassBackdropState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import com.dawainnovation.lens.ui.theme.DawaMotion
import com.dawainnovation.lens.ui.theme.DawaShapes
import com.dawainnovation.lens.ui.theme.DawaTheme
import com.dawainnovation.lens.ui.theme.LocalIsActiveScreen
import com.dawainnovation.lens.ui.theme.rememberReducedMotion
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class AppShellViewModel @Inject constructor(
    val repository: DawaRepository,
    val alarmManager: NativeAlarmManager,
    val haptics: NativeHapticsManager,
    val soundManager: NativeSoundManager,
    val searchEngine: NativeSearchEngine,
    val apiService: DawaApiService,
    val pharmacyService: NdaPharmacyService,
    val locationManager: NativeLocationManager,
    val mapsNavigation: NativeMapsNavigationManager,
    val pdfGenerator: NativePdfReportGenerator,
    val appUpdater: NativeAppUpdater,
    val screenCache: ScreenDataCache,
    val remoteConfigStore: RemoteConfigStore,
) : ViewModel() {

    private val _updateState = MutableStateFlow<AppUpdateUiState>(AppUpdateUiState.Hidden)
    val updateState: StateFlow<AppUpdateUiState> = _updateState.asStateFlow()

    private val _reliabilityInfo = MutableStateFlow(alarmManager.getReliabilityInfo())
    val reliabilityInfo: StateFlow<OemReliabilityInfo> = _reliabilityInfo.asStateFlow()

    private val _showOemSetupModal = MutableStateFlow(false)
    val showOemSetupModal: StateFlow<Boolean> = _showOemSetupModal.asStateFlow()

    private val _installerLaunchIntents = MutableSharedFlow<Intent>(extraBufferCapacity = 4)
    val installerLaunchIntents: SharedFlow<Intent> = _installerLaunchIntents.asSharedFlow()

    private var checkJob: Job? = null
    private var downloadJob: Job? = null
    private var dismissedVersionThisLaunch: String? = null
    private var lastBackgroundedAtMs: Long = 0L
    private var awaitingPermissionReturn: Boolean = false
    private var usedActionViewFallback: Boolean = false

    init {
        viewModelScope.launch(Dispatchers.IO) {
            appUpdater.cleanupStaleApks()
        }
        observeInstallEvents()
        checkForUpdateOnLaunch(initialDelayMs = 1_250L)
    }

    private fun observeInstallEvents() {
        viewModelScope.launch {
            AppUpdateInstallBus.events.collect { event ->
                when (event) {
                    is AppInstallEvent.ConfirmRequired -> {
                        _installerLaunchIntents.tryEmit(event.confirmIntent)
                    }

                    is AppInstallEvent.Succeeded -> {
                        viewModelScope.launch(Dispatchers.IO) {
                            appUpdater.cleanupStaleApks()
                        }
                        _updateState.value = AppUpdateUiState.Hidden
                    }

                    is AppInstallEvent.Cancelled -> {
                        val (release, apkFile) = currentReleaseAndApk() ?: return@collect
                        _updateState.value = AppUpdateUiState.ReadyToInstall(
                            release = release,
                            apkFile = apkFile,
                            message = "Installation was cancelled. Tap Install Update whenever you're ready.",
                        )
                    }

                    is AppInstallEvent.Failed -> {
                        val (release, apkFile) = currentReleaseAndApk() ?: return@collect
                        if (event.canFallbackToActionView && !usedActionViewFallback) {
                            usedActionViewFallback = true
                            _installerLaunchIntents.tryEmit(appUpdater.createActionViewInstallIntent(apkFile))
                            _updateState.value = AppUpdateUiState.ReadyToInstall(
                                release = release,
                                apkFile = apkFile,
                                message = "System installer opened. Tap Install Update if you need to open it again.",
                            )
                        } else {
                            val isConflict = event.status == android.content.pm.PackageInstaller.STATUS_FAILURE_CONFLICT
                            val isFatalArtifact = isConflict ||
                                event.status == android.content.pm.PackageInstaller.STATUS_FAILURE_INVALID ||
                                event.status == android.content.pm.PackageInstaller.STATUS_FAILURE_INCOMPATIBLE
                            if (isFatalArtifact) {
                                viewModelScope.launch(Dispatchers.IO) {
                                    runCatching { apkFile.delete() }
                                }
                            }
                            _updateState.value = AppUpdateUiState.Error(
                                release = release,
                                message = event.message,
                                cachedApkFile = apkFile.takeIf { !isFatalArtifact && it.isFile },
                                isSignatureConflict = isConflict,
                            )
                        }
                    }
                }
            }
        }
    }

    fun checkForUpdateOnLaunch(initialDelayMs: Long = 300L) {
        if (_updateState.value !is AppUpdateUiState.Hidden) return
        checkJob?.cancel()
        checkJob = viewModelScope.launch {
            delay(initialDelayMs)
            if (!repository.isOnline.value) {
                repository.isOnline.first { it }
            }
            val release = appUpdater.checkForUpdate(BuildConfig.VERSION_NAME) ?: return@launch
            if (dismissedVersionThisLaunch == release.latestVersion) return@launch
            if (_updateState.value !is AppUpdateUiState.Hidden) return@launch

            val cached = appUpdater.findVerifiedCachedApk(release)
            _updateState.value = if (cached != null) {
                AppUpdateUiState.ReadyToInstall(release = release, apkFile = cached)
            } else {
                AppUpdateUiState.Available(release = release)
            }
        }
    }

    fun onAppBackgrounded() {
        lastBackgroundedAtMs = System.currentTimeMillis()
    }

    fun onLauncherIconRelaunch() {
        if (_updateState.value is AppUpdateUiState.Hidden) {
            dismissedVersionThisLaunch = null
            checkForUpdateOnLaunch(initialDelayMs = 250L)
        }
    }

    fun startInAppUpdate() {
        val release = currentRelease() ?: return
        if (downloadJob?.isActive == true) return
        usedActionViewFallback = false

        downloadJob = viewModelScope.launch {
            appUpdater.downloadApk(release).collect { progress ->
                when (progress) {
                    is AppUpdateProgress.Downloading -> {
                        _updateState.value = AppUpdateUiState.Downloading(
                            release = release,
                            percent = progress.percent,
                            downloadedBytes = progress.downloadedBytes,
                            totalBytes = progress.totalBytes,
                        )
                    }

                    is AppUpdateProgress.Verifying -> {
                        _updateState.value = AppUpdateUiState.Verifying(release = release)
                    }

                    is AppUpdateProgress.ReadyToInstall -> {
                        proceedToInstall(release, progress.apkFile)
                    }

                    is AppUpdateProgress.Error -> {
                        _updateState.value = AppUpdateUiState.Error(
                            release = release,
                            message = progress.message,
                        )
                    }
                }
            }
        }
    }

    fun cancelUpdateDownload() {
        downloadJob?.cancel()
        downloadJob = null
        val release = currentRelease() ?: return
        _updateState.value = AppUpdateUiState.Available(release = release)
    }

    fun triggerInstallFromCurrentState() {
        val (release, apkFile) = currentReleaseAndApk() ?: run {
            startInAppUpdate()
            return
        }
        proceedToInstall(release, apkFile)
    }

    private fun proceedToInstall(release: AppUpdateRelease, apkFile: File) {
        if (!apkFile.isFile || apkFile.length() <= 0L) {
            _updateState.value = AppUpdateUiState.Error(
                release = release,
                message = "The downloaded update file is no longer available. Please download it again.",
            )
            return
        }
        if (!appUpdater.canRequestPackageInstalls()) {
            _updateState.value = AppUpdateUiState.NeedsInstallPermission(
                release = release,
                apkFile = apkFile,
            )
            return
        }
        _updateState.value = AppUpdateUiState.Installing(release = release, apkFile = apkFile)
        viewModelScope.launch {
            val result = appUpdater.installViaPackageInstaller(apkFile)
            result.onFailure {
                triggerActionViewInstall(release, apkFile)
            }
        }
    }

    fun onOpeningInstallPermissionSettings() {
        awaitingPermissionReturn = true
    }

    fun onUnknownSourcesSettingsResult() {
        awaitingPermissionReturn = false
        val state = _updateState.value as? AppUpdateUiState.NeedsInstallPermission ?: return
        if (appUpdater.canRequestPackageInstalls()) {
            proceedToInstall(state.release, state.apkFile)
        } else {
            _updateState.value = state.copy(
                hint = "Permission is still turned off. Toggle 'Allow from this source' to continue.",
            )
        }
    }

    fun triggerActionViewInstallFromCurrentState() {
        val (release, apkFile) = currentReleaseAndApk() ?: return
        triggerActionViewInstall(release, apkFile)
    }

    private fun triggerActionViewInstall(release: AppUpdateRelease, apkFile: File) {
        runCatching {
            _installerLaunchIntents.tryEmit(appUpdater.createActionViewInstallIntent(apkFile))
            _updateState.value = AppUpdateUiState.ReadyToInstall(
                release = release,
                apkFile = apkFile,
                message = "Tap Install Update again if the Android installer did not open.",
            )
        }.onFailure {
            _updateState.value = AppUpdateUiState.Error(
                release = release,
                message = "Couldn't open the Android installer for this update.",
                cachedApkFile = apkFile.takeIf { it.isFile },
            )
        }
    }

    fun dismissUpdateModal() {
        dismissedVersionThisLaunch = currentRelease()?.latestVersion
        downloadJob?.cancel()
        downloadJob = null
        awaitingPermissionReturn = false
        _updateState.value = AppUpdateUiState.Hidden
    }

    private fun currentRelease(): AppUpdateRelease? = when (val s = _updateState.value) {
        is AppUpdateUiState.Hidden -> null
        is AppUpdateUiState.Available -> s.release
        is AppUpdateUiState.Downloading -> s.release
        is AppUpdateUiState.Verifying -> s.release
        is AppUpdateUiState.NeedsInstallPermission -> s.release
        is AppUpdateUiState.ReadyToInstall -> s.release
        is AppUpdateUiState.Installing -> s.release
        is AppUpdateUiState.Error -> s.release
    }

    private fun currentReleaseAndApk(): Pair<AppUpdateRelease, File>? = when (val s = _updateState.value) {
        is AppUpdateUiState.NeedsInstallPermission -> s.release to s.apkFile
        is AppUpdateUiState.ReadyToInstall -> s.release to s.apkFile
        is AppUpdateUiState.Installing -> s.release to s.apkFile
        is AppUpdateUiState.Error -> s.cachedApkFile?.let { s.release to it }
        else -> null
    }

    fun onAppResumed() {
        _reliabilityInfo.value = alarmManager.getReliabilityInfo()
        viewModelScope.launch {
            repository.refreshOnForeground()
            val hasActive = repository.rescheduleAllPersistedAlarms()
            if (hasActive) {
                alarmManager.startGuardianService()
            } else {
                alarmManager.stopGuardianService()
            }
        }
        val bgAt = lastBackgroundedAtMs
        lastBackgroundedAtMs = 0L
        if (awaitingPermissionReturn || _updateState.value is AppUpdateUiState.NeedsInstallPermission) {
            onUnknownSourcesSettingsResult()
        } else if (_updateState.value is AppUpdateUiState.Hidden &&
            bgAt > 0L &&
            System.currentTimeMillis() - bgAt >= WARM_RECHECK_THRESHOLD_MS
        ) {
            dismissedVersionThisLaunch = null
            checkForUpdateOnLaunch(initialDelayMs = 300L)
        }
    }

    fun refreshReliabilityAndMaybePrompt(canPromptNow: Boolean) {
        val info = alarmManager.getReliabilityInfo()
        _reliabilityInfo.value = info
        if (canPromptNow &&
            !_showOemSetupModal.value &&
            _updateState.value is AppUpdateUiState.Hidden &&
            alarmManager.shouldShowGuidedSetupPrompt()
        ) {
            _showOemSetupModal.value = true
        }
    }

    fun openOemSetupModal() {
        _reliabilityInfo.value = alarmManager.getReliabilityInfo()
        _showOemSetupModal.value = true
    }

    fun completeOemSetupModal() {
        alarmManager.markGuidedSetupCompleted()
        _showOemSetupModal.value = false
    }

    fun snoozeOemSetupModal() {
        alarmManager.snoozeGuidedSetupPrompt()
        _showOemSetupModal.value = false
    }

    companion object {
        private const val WARM_RECHECK_THRESHOLD_MS = 10_000L
    }
}

@Composable
fun DawaAppShell(
    notificationExtraJson: String? = null,
    onNotificationExtraConsumed: () -> Unit = {},
    launchTrigger: Int = 0,
    shellViewModel: AppShellViewModel = hiltViewModel(),
    authViewModel: AuthViewModel = hiltViewModel(),
    scanViewModel: ScanViewModel = hiltViewModel(),
    dawaGptViewModel: DawaGPTViewModel = hiltViewModel(),
) {
    val palette = DawaTheme.palette
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val prefsLoaded by produceState<com.dawainnovation.lens.core.data.prefs.UserPrefsSnapshot?>(
        initialValue = null,
        key1 = shellViewModel.repository,
    ) {
        shellViewModel.repository.rawPrefsFlow.collect { value = it }
    }
    if (prefsLoaded == null) {
        Box(modifier = Modifier.fillMaxSize().background(palette.background))
        return
    }
    val prefs = prefsLoaded!!
    val currentUserId by shellViewModel.repository.currentUserId.collectAsState()
    val remoteConfig by shellViewModel.remoteConfigStore.config.collectAsState()
    val updateState by shellViewModel.updateState.collectAsState()
    val reliabilityInfo by shellViewModel.reliabilityInfo.collectAsState()
    val showOemSetupModal by shellViewModel.showOemSetupModal.collectAsState()
    var dismissedBannerText by rememberSaveable { mutableStateOf<String?>(null) }

    val startDestination = remember {
        when {
            !prefs.hasSeenWelcome -> "welcome"
            prefs.storageMode == StorageMode.CLOUD && currentUserId == null -> "auth"
            else -> MAIN_TABS_ROUTE
        }
    }

    var activeDockTab by rememberSaveable { mutableStateOf("dashboard") }

    val navController: NavHostController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val navRoute = navBackStackEntry?.destination?.route ?: startDestination
    val currentRoute = if (navRoute == MAIN_TABS_ROUTE) activeDockTab else navRoute

    val isAuthOrOnboarding = navRoute in setOf("welcome", "auth", "onboarding")
    LaunchedEffect(isAuthOrOnboarding, updateState) {
        if (!isAuthOrOnboarding && updateState is AppUpdateUiState.Hidden) {
            delay(1_800L)
            shellViewModel.refreshReliabilityAndMaybePrompt(canPromptNow = true)
        }
    }
    val activeWarmKey: String? = when {
        navRoute == MAIN_TABS_ROUTE -> activeDockTab
        navRoute in WARM_SECONDARY_ROUTES -> navRoute
        else -> null
    }
    val warmPoolState = rememberWarmRoutePoolState(
        activeWarmKey = activeWarmKey,
        initialTab = activeDockTab,
    )
    LaunchedEffect(isAuthOrOnboarding) {
        if (isAuthOrOnboarding) {
            warmPoolState.resetForLogout(initialTab = "dashboard")
        }
    }

    val selectDockTab = remember(navController) {
        { tab: String ->
            val targetTab = if (tab in DOCK_ROUTES) tab else "dashboard"
            activeDockTab = targetTab
            if (navController.currentDestination?.route != MAIN_TABS_ROUTE) {
                val popped = navController.popBackStack(MAIN_TABS_ROUTE, inclusive = false)
                if (!popped && navController.currentDestination?.route != MAIN_TABS_ROUTE) {
                    navController.navigate(MAIN_TABS_ROUTE) {
                        popUpTo(0) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            }
        }
    }
    val onNavigateDockRoot = remember(navController, selectDockTab) {
        { route: String ->
            if (route == "scan") {
                navController.navigate("scan") { launchSingleTop = true }
            } else {
                selectDockTab(route)
            }
        }
    }
    val onNavigateSmart = remember(navController, selectDockTab) {
        { route: String ->
            when {
                route in DOCK_ROUTES -> selectDockTab(route)
                route in setOf("welcome", "auth") -> {
                    navController.navigate(route) {
                        popUpTo(0) { inclusive = true }
                        launchSingleTop = true
                    }
                }
                else -> navController.navigate(route) { launchSingleTop = true }
            }
        }
    }

    // Log navigation breadcrumbs to Crashlytics & enforce periodic MissedDoseWorker + CloudSyncWorker
    LaunchedEffect(Unit) {
        MissedDoseWorker.enqueuePeriodic(context)
        CloudSyncWorker.enqueuePeriodic(context)
    }

    LaunchedEffect(currentRoute) {
        DawaTelemetry.logNavigationBreadcrumb(currentRoute.substringBefore("?").substringBefore("/"))
    }

    // Handle foreground resume sync, alarm refresh & warm-launch update checks
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> shellViewModel.onAppResumed()
                Lifecycle.Event.ON_STOP -> shellViewModel.onAppBackgrounded()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Re-check for updates whenever user taps the launcher icon on an already-running task
    LaunchedEffect(launchTrigger) {
        if (launchTrigger > 0) {
            shellViewModel.onLauncherIconRelaunch()
        }
    }

    // Track foreground Activity presence so PackageInstaller confirmation launches without BAL blocks
    DisposableEffect(Unit) {
        AppUpdateInstallBus.hasActiveForegroundCollector = true
        onDispose { AppUpdateInstallBus.hasActiveForegroundCollector = false }
    }

    val unknownSourcesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        shellViewModel.onUnknownSourcesSettingsResult()
    }

    LaunchedEffect(shellViewModel, context) {
        shellViewModel.installerLaunchIntents.collect { intent ->
            val launchIntent = if (context is Activity) {
                Intent(intent)
            } else {
                Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(launchIntent) }
        }
    }

    // Handle deep-link from AlarmReceiver notification tap
    LaunchedEffect(notificationExtraJson) {
        if (!notificationExtraJson.isNullOrBlank()) {
            runCatching {
                val obj = JSONObject(notificationExtraJson)
                val type = obj.optString("type", "")
                val targetPatient = obj.optString("patientId", "").takeIf { it.isNotBlank() }
                if (targetPatient != null) {
                    shellViewModel.repository.setSelectedPatient(targetPatient)
                }
                when (type) {
                    "reminder", "missed_alert", "test_alarm" -> onNavigateDockRoot("reminders")
                    "refill", "low_stock" -> onNavigateSmart("medvault")
                    "wellness_nudge", "evening_checkin", "movement", "outdoor_reset", "nutrition", "eye_rest", "mindfulness", "wind_down" ->
                        onNavigateSmart("wellness")
                    "weekly_summary", "streak" -> onNavigateDockRoot("history")
                    else -> onNavigateDockRoot("dashboard")
                }
            }
            onNotificationExtraConsumed()
        }
    }

    // Pressing back on secondary dock tab returns to Home; back on root moves task to background
    val isOnSecondaryDockTab = navRoute == MAIN_TABS_ROUTE && activeDockTab != "dashboard"
    BackHandler(enabled = isOnSecondaryDockTab) {
        activeDockTab = "dashboard"
    }
    val isAtRoot = (navRoute == MAIN_TABS_ROUTE && activeDockTab == "dashboard") ||
        navRoute in setOf("welcome", "auth")
    BackHandler(enabled = isAtRoot) {
        (context as? Activity)?.moveTaskToBack(true)
    }

    val fullScreenRoutes = setOf("welcome", "auth", "onboarding", "scan")
    val isFullScreen = fullScreenRoutes.any { currentRoute.startsWith(it) }

    val isLowRam = remember(context) {
        (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice == true
    }
    val useNativeLiquidGlass = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val liquidGlassState = rememberLiquidGlassBackdropState()
    val hazeState = rememberHazeState(blurEnabled = !useNativeLiquidGlass && !isLowRam)

    // Freeze double offscreen blur re-recording during route/tab transitions for smooth 120Hz switches
    var lastObservedRoute by remember { mutableStateOf(currentRoute) }
    LaunchedEffect(currentRoute) {
        if (currentRoute != lastObservedRoute) {
            lastObservedRoute = currentRoute
            liquidGlassState.isTransitioning = true
            try {
                delay(220L)
            } finally {
                liquidGlassState.isTransitioning = false
                liquidGlassState.invalidateEffect(force = true)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    when {
                        isFullScreen -> Modifier
                        useNativeLiquidGlass -> Modifier.liquidGlassBackdropSource(
                            state = liquidGlassState,
                            backgroundColor = palette.background,
                        )
                        else -> Modifier.hazeSource(state = hazeState)
                    }
                )
                .background(palette.background)
                .then(if (isFullScreen) Modifier else Modifier.statusBarsPadding()),
        ) {
            if (!isFullScreen) {
                ShellPatientBanner(
                    selectedPatientId = prefs.selectedPatientId,
                    repository = shellViewModel.repository,
                )
                ShellRemoteConfigBanner(
                    config = remoteConfig,
                    dismissedBannerText = dismissedBannerText,
                    onDismissBanner = { text -> dismissedBannerText = text },
                    onTapUpdate = {
                        shellViewModel.checkForUpdateOnLaunch(initialDelayMs = 0L)
                    },
                    onOpenUrl = { url ->
                        val parsed = runCatching { Uri.parse(url) }.getOrNull()
                        if (parsed != null && parsed.scheme.equals("https", ignoreCase = true)) {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, parsed))
                            }
                        }
                    },
                )
            }

            val onPopBack = remember(navController) { { navController.popBackStack(); Unit } }
            val onAddReminderNav = remember(navController) { { navController.navigate("add_reminder") } }
            val onEditReminderNav = remember(navController) {
                { editId: String -> navController.navigate("add_reminder?editId=${Uri.encode(editId)}") }
            }

            Box(modifier = Modifier.weight(1f)) {
                // Persistent base layer: keeps dock tabs + bounded LRU secondary clinical screens warm
                // and lifecycle-paused (0 layout/draw & 0 flow collection when inactive).
                if (!isAuthOrOnboarding) {
                    WarmScreensLayer(
                        activeWarmKey = activeWarmKey,
                        poolState = warmPoolState,
                        shellViewModel = shellViewModel,
                        dawaGptViewModel = dawaGptViewModel,
                        onNavigate = onNavigateSmart,
                        onBack = onPopBack,
                        onAddReminder = onAddReminderNav,
                        onEditReminder = onEditReminderNav,
                    )
                }

                NavHost(
                    navController = navController,
                    startDestination = startDestination,
                    enterTransition = {
                        val fromWarm = initialState.destination.route == MAIN_TABS_ROUTE ||
                            initialState.destination.route in WARM_SECONDARY_ROUTES
                        val toWarm = targetState.destination.route == MAIN_TABS_ROUTE ||
                            targetState.destination.route in WARM_SECONDARY_ROUTES
                        when {
                            fromWarm && toWarm -> EnterTransition.None
                            initialState.destination.route in DOCK_ROUTES && targetState.destination.route in DOCK_ROUTES -> DawaMotion.tabEnter()
                            else -> DawaMotion.pageEnter()
                        }
                    },
                    exitTransition = {
                        val fromWarm = initialState.destination.route == MAIN_TABS_ROUTE ||
                            initialState.destination.route in WARM_SECONDARY_ROUTES
                        val toWarm = targetState.destination.route == MAIN_TABS_ROUTE ||
                            targetState.destination.route in WARM_SECONDARY_ROUTES
                        when {
                            fromWarm && toWarm -> ExitTransition.None
                            initialState.destination.route in DOCK_ROUTES && targetState.destination.route in DOCK_ROUTES -> DawaMotion.tabExit()
                            else -> DawaMotion.pageExit()
                        }
                    },
                    popEnterTransition = {
                        val fromWarm = initialState.destination.route == MAIN_TABS_ROUTE ||
                            initialState.destination.route in WARM_SECONDARY_ROUTES
                        val toWarm = targetState.destination.route == MAIN_TABS_ROUTE ||
                            targetState.destination.route in WARM_SECONDARY_ROUTES
                        when {
                            fromWarm && toWarm -> EnterTransition.None
                            initialState.destination.route in DOCK_ROUTES && targetState.destination.route in DOCK_ROUTES -> DawaMotion.tabEnter()
                            else -> DawaMotion.popEnter()
                        }
                    },
                    popExitTransition = {
                        val fromWarm = initialState.destination.route == MAIN_TABS_ROUTE ||
                            initialState.destination.route in WARM_SECONDARY_ROUTES
                        val toWarm = targetState.destination.route == MAIN_TABS_ROUTE ||
                            targetState.destination.route in WARM_SECONDARY_ROUTES
                        when {
                            fromWarm && toWarm -> ExitTransition.None
                            initialState.destination.route in DOCK_ROUTES && targetState.destination.route in DOCK_ROUTES -> DawaMotion.tabExit()
                            else -> DawaMotion.popExit()
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    composable("welcome") {
                        Box(modifier = Modifier.fillMaxSize().background(palette.background)) {
                            WelcomeScreen(
                                haptics = shellViewModel.haptics,
                                onFinished = {
                                    authViewModel.finishWelcome {
                                        navController.navigate("auth") {
                                            popUpTo("welcome") { inclusive = true }
                                        }
                                    }
                                },
                            )
                        }
                    }

                    composable("auth") {
                        Box(modifier = Modifier.fillMaxSize().background(palette.background)) {
                            AuthScreen(
                                viewModel = authViewModel,
                                onAuthenticated = { needsOnboarding ->
                                    if (needsOnboarding) {
                                        navController.navigate("onboarding") {
                                            popUpTo("auth") { inclusive = true }
                                        }
                                    } else {
                                        activeDockTab = "dashboard"
                                        navController.navigate(MAIN_TABS_ROUTE) {
                                            popUpTo("auth") { inclusive = true }
                                        }
                                    }
                                },
                                onContinueLocal = {
                                    activeDockTab = "dashboard"
                                    navController.navigate(MAIN_TABS_ROUTE) {
                                        popUpTo("auth") { inclusive = true }
                                    }
                                },
                            )
                        }
                    }

                    composable("onboarding") {
                        Box(modifier = Modifier.fillMaxSize().background(palette.background)) {
                            OnboardingScreen(
                                viewModel = authViewModel,
                                onCompleted = {
                                    activeDockTab = "dashboard"
                                    navController.navigate(MAIN_TABS_ROUTE) {
                                        popUpTo("onboarding") { inclusive = true }
                                    }
                                },
                            )
                        }
                    }

                    // Transparent anchor: actual UI is rendered by WarmScreensLayer underneath.
                    composable(MAIN_TABS_ROUTE) {
                        Box(modifier = Modifier.fillMaxSize())
                    }

                    composable(
                        route = "scan",
                        enterTransition = { EnterTransition.None },
                        exitTransition = { ExitTransition.None },
                        popEnterTransition = { EnterTransition.None },
                        popExitTransition = { ExitTransition.None },
                    ) {
                        Box(modifier = Modifier.fillMaxSize().background(palette.background)) {
                            ScanScreen(
                                viewModel = scanViewModel,
                                haptics = shellViewModel.haptics,
                                onClose = { navController.popBackStack() },
                                onCaptured = {
                                    navController.navigate("results") {
                                        popUpTo("scan") { inclusive = true }
                                    }
                                },
                            )
                        }
                    }

                    composable("results") {
                        Box(modifier = Modifier.fillMaxSize().background(palette.background)) {
                            ResultsScreen(
                                viewModel = scanViewModel,
                                onBack = {
                                    navController.navigate("scan") {
                                        popUpTo("results") { inclusive = true }
                                    }
                                },
                                onCreateReminder = { medName, dosage, times ->
                                    val encName = Uri.encode(medName)
                                    val encDose = Uri.encode(dosage)
                                    val route = if (times.isNotEmpty()) {
                                        "add_reminder?medName=$encName&dose=$encDose&times=${Uri.encode(times.joinToString(","))}"
                                    } else {
                                        "add_reminder?medName=$encName&dose=$encDose"
                                    }
                                    navController.navigate(route)
                                },
                                onOpenMedicineInfo = { medName ->
                                    navController.navigate("medicine_info/${Uri.encode(medName)}")
                                },
                                onEditReminder = { editId ->
                                    navController.navigate("add_reminder?editId=${Uri.encode(editId)}")
                                },
                            )
                        }
                    }

                    composable(
                        route = "medicine_info/{query}",
                        arguments = listOf(navArgument("query") { type = NavType.StringType; defaultValue = "" }),
                    ) { backStack ->
                        val q = backStack.arguments?.getString("query").orEmpty()
                        Box(modifier = Modifier.fillMaxSize().background(palette.background)) {
                            MedicineInfoScreen(
                                initialQuery = q,
                                repository = shellViewModel.repository,
                                searchEngine = shellViewModel.searchEngine,
                                apiService = shellViewModel.apiService,
                                onBack = { navController.popBackStack() },
                                onCreateReminder = { medName ->
                                    navController.navigate("add_reminder?medName=${Uri.encode(medName)}")
                                },
                                onEditReminder = { editId ->
                                    navController.navigate("add_reminder?editId=${Uri.encode(editId)}")
                                },
                                screenCache = shellViewModel.screenCache,
                            )
                        }
                    }

                    composable("search") {
                        Box(modifier = Modifier.fillMaxSize().background(palette.background)) {
                            MedicineInfoScreen(
                                initialQuery = "",
                                repository = shellViewModel.repository,
                                searchEngine = shellViewModel.searchEngine,
                                apiService = shellViewModel.apiService,
                                onBack = { navController.popBackStack() },
                                onCreateReminder = { medName ->
                                    navController.navigate("add_reminder?medName=${Uri.encode(medName)}")
                                },
                                onEditReminder = { editId ->
                                    navController.navigate("add_reminder?editId=${Uri.encode(editId)}")
                                },
                                screenCache = shellViewModel.screenCache,
                            )
                        }
                    }

                    composable(
                        route = "add_reminder?editId={editId}&medName={medName}&dose={dose}&times={times}",
                        arguments = listOf(
                            navArgument("editId") { type = NavType.StringType; nullable = true; defaultValue = null },
                            navArgument("medName") { type = NavType.StringType; nullable = true; defaultValue = null },
                            navArgument("dose") { type = NavType.StringType; nullable = true; defaultValue = null },
                            navArgument("times") { type = NavType.StringType; nullable = true; defaultValue = null },
                        ),
                    ) { backStack ->
                        Box(modifier = Modifier.fillMaxSize().background(palette.background)) {
                            AddReminderScreen(
                                repository = shellViewModel.repository,
                                searchEngine = shellViewModel.searchEngine,
                                editId = backStack.arguments?.getString("editId"),
                                prefillMedicineName = backStack.arguments?.getString("medName"),
                                prefillDose = backStack.arguments?.getString("dose"),
                                prefillTimes = backStack.arguments?.getString("times"),
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }

                    // Transparent back-stack anchors for LRU-cached warm secondary clinical routes.
                    // Actual composables live in WarmScreensLayer underneath NavHost.
                    WARM_SECONDARY_ROUTES.forEach { warmRoute ->
                        composable(warmRoute) {
                            Box(modifier = Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }

        // Floating DawaGPT Orb (bottom-right above dock) — respects remote kill-switch
        if (remoteConfig.features.dawaGptEnabled) {
            DawaGPTFloatingOrb(
                currentRoute = currentRoute,
                onClick = { dawaGptViewModel.open(currentRoute.substringBefore("?")) },
                modifier = Modifier.align(Alignment.BottomEnd),
            )
        }

        // Floating Frosted Capsule Bottom Dock with 3-tier live liquid-glass backdrop blur
        ShellBottomDock(
            currentRoute = currentRoute.substringBefore("?"),
            repository = shellViewModel.repository,
            haptics = shellViewModel.haptics,
            onNavigate = onNavigateDockRoot,
            modifier = Modifier.align(Alignment.BottomCenter),
            liquidGlassState = if (useNativeLiquidGlass) liquidGlassState else null,
            hazeState = if (useNativeLiquidGlass) null else hazeState,
        )

        // Stacked Frosted Confirmation Toast Card ("Dose Logged", "Saved to Cabinet", "Offline Sync Complete")
        ShellToastOverlay(
            repository = shellViewModel.repository,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        // DawaGPT Modal Sheet Overlay
        DawaGPTSheet(
            currentRoute = currentRoute.substringBefore("?"),
            viewModel = dawaGptViewModel,
            onNavigate = onNavigateSmart,
        )

        // Streak Milestone Achievement Celebration Overlay (`AchievementOverlay.tsx` parity)
        ShellStreakDialog(repository = shellViewModel.repository)

        // In-app GitHub Release StoreUpdateModal
        ShellUpdateModal(
            shellViewModel = shellViewModel,
            onRequestInstallPermission = {
                shellViewModel.onOpeningInstallPermissionSettings()
                val settingsIntent = shellViewModel.appUpdater.createUnknownAppSourcesIntent()
                runCatching { unknownSourcesLauncher.launch(settingsIntent) }
                    .onFailure {
                        shellViewModel.onUnknownSourcesSettingsResult()
                    }
            },
        )

        // Proactive 6-step background notification setup modal (Infinix/XOS & OEMs)
        if (showOemSetupModal && updateState is AppUpdateUiState.Hidden) {
            OemNotificationSetupModal(
                reliability = reliabilityInfo,
                alarmManager = shellViewModel.alarmManager,
                haptics = shellViewModel.haptics,
                onComplete = { shellViewModel.completeOemSetupModal() },
                onDismissLater = { shellViewModel.snoozeOemSetupModal() },
            )
        }
    }
}

@Composable
private fun ShellPatientBanner(
    selectedPatientId: String?,
    repository: DawaRepository,
) {
    val scope = rememberCoroutineScope()
    val patients by repository.patients.collectAsState()
    val allReminders by repository.reminders.collectAsState()
    val allDoseLogs by repository.doseLogs.collectAsState()

    PatientContextBannerBar(
        selectedPatientId = selectedPatientId,
        patients = patients,
        allReminders = allReminders,
        allDoseLogs = allDoseLogs,
        onSelectPatient = { id ->
            scope.launch { repository.setSelectedPatient(id) }
        },
        onTakeCaregiverDose = { rem, slotIso ->
            scope.launch {
                repository.logDose(
                    reminderId = rem.id,
                    medicineName = rem.medicineName,
                    dose = rem.dose,
                    scheduledTime = slotIso,
                    action = "taken",
                    patientId = null,
                )
            }
        },
    )
}

@Composable
private fun ShellBottomDock(
    currentRoute: String,
    repository: DawaRepository,
    haptics: NativeHapticsManager,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier,
    liquidGlassState: com.dawainnovation.lens.ui.components.LiquidGlassBackdropState?,
    hazeState: dev.chrisbanes.haze.HazeState?,
) {
    val scopedReminders by repository.scopedReminders.collectAsState()
    val allDoseLogs by repository.doseLogs.collectAsState()
    val todayFmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val pendingReminderCount = remember(scopedReminders, allDoseLogs) {
        val todayPrefix = todayFmt.format(Date())
        scopedReminders.filter { it.enabled }.count { rem ->
            val expectedSlots = ScheduleLogic.parseReminderTimes(rem.time).size.coerceAtLeast(1)
            val loggedToday = allDoseLogs.count {
                it.reminderId == rem.id && it.actionTime.startsWith(todayPrefix) && it.action != "snoozed"
            }
            loggedToday < expectedSlots
        }
    }

    FloatingBottomDock(
        currentRoute = currentRoute,
        pendingReminderCount = pendingReminderCount,
        haptics = haptics,
        onNavigate = onNavigate,
        modifier = modifier,
        liquidGlassState = liquidGlassState,
        hazeState = hazeState,
    )
}

@Composable
private fun ShellToastOverlay(
    repository: DawaRepository,
    modifier: Modifier = Modifier,
) {
    val statusToast by repository.statusToast.collectAsState()
    StackedFrostedToastOverlay(
        notice = statusToast,
        onDismiss = { repository.dismissStatusToast() },
        modifier = modifier,
    )
}

@Composable
private fun ShellStreakDialog(
    repository: DawaRepository,
) {
    val palette = DawaTheme.palette
    val streakCelebration by repository.streakCelebration.collectAsState()
    streakCelebration?.let { milestone ->
        LaunchedEffect(milestone) {
            delay(5_500L)
            repository.dismissStreakCelebration()
        }
        DawaEditorialDialog(
            onDismissRequest = { repository.dismissStreakCelebration() },
            tone = DawaDialogTone.CELEBRATION,
            eyebrow = "STREAK MILESTONE",
            eyebrowIndex = "01",
            customHeaderVisual = { RiveMoji(emoji = milestone.emoji, size = 54.dp) },
            title = milestone.title,
            message = milestone.subtitle,
            confirmLabel = "Awesome!",
            onConfirm = { repository.dismissStreakCelebration() },
            dismissLabel = null,
        )
    }
}

@Composable
private fun ShellUpdateModal(
    shellViewModel: AppShellViewModel,
    onRequestInstallPermission: () -> Unit,
) {
    val updateState by shellViewModel.updateState.collectAsState()
    StoreUpdateModal(
        state = updateState,
        haptics = shellViewModel.haptics,
        onStartDownload = { shellViewModel.startInAppUpdate() },
        onCancelDownload = { shellViewModel.cancelUpdateDownload() },
        onOpenInstallPermissionSettings = onRequestInstallPermission,
        onTriggerInstall = { shellViewModel.triggerInstallFromCurrentState() },
        onManualInstallFallback = { shellViewModel.triggerActionViewInstallFromCurrentState() },
        onDismiss = { shellViewModel.dismissUpdateModal() },
    )
}

@Composable
private fun ShellRemoteConfigBanner(
    config: RemoteAppConfig,
    dismissedBannerText: String?,
    onDismissBanner: (String) -> Unit,
    onTapUpdate: () -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val palette = DawaTheme.palette
    val requiresUpdate = !config.minSupportedAppVersion.isNullOrBlank() &&
        UpdateReleaseMatcher.isNewerVersion(config.minSupportedAppVersion, BuildConfig.VERSION_NAME)

    val (message, isDismissible, onClick) = when {
        config.maintenanceMode -> Triple(
            config.maintenanceMessage?.takeIf { it.isNotBlank() }
                ?: "Cloud features are temporarily under maintenance. Offline features remain available.",
            false,
            null,
        )
        requiresUpdate -> Triple(
            "App update available (${config.minSupportedAppVersion}+ required for all features). Tap to check for update.",
            false,
            onTapUpdate,
        )
        !config.announcementBanner.isNullOrBlank() && config.announcementBanner != dismissedBannerText -> {
            val text = config.announcementBanner.trim()
            val url = config.announcementUrl?.trim()?.takeIf { it.startsWith("https://", ignoreCase = true) }
            Triple(text, true, url?.let { target -> { onOpenUrl(target) } })
        }
        else -> return
    }

    val containerColor = if (config.maintenanceMode || requiresUpdate) {
        palette.destructive.copy(alpha = 0.12f)
    } else {
        palette.primary.copy(alpha = 0.10f)
    }
    val contentColor = if (config.maintenanceMode || requiresUpdate) {
        palette.destructive
    } else {
        palette.primary
    }

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = message,
                color = contentColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (isDismissible) {
                Text(
                    text = "✕",
                    color = contentColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable { onDismissBanner(message) }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
        }
    }
}
