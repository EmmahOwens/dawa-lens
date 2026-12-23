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
import androidx.compose.foundation.background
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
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
import com.dawainnovation.lens.core.data.prefs.StorageMode
import com.dawainnovation.lens.core.data.repository.DawaRepository
import com.dawainnovation.lens.core.data.repository.ScheduleLogic
import com.dawainnovation.lens.core.network.DawaApiService
import com.dawainnovation.lens.core.search.NativeSearchEngine
import com.dawainnovation.lens.core.telemetry.DawaTelemetry
import com.dawainnovation.lens.core.updater.AppInstallEvent
import com.dawainnovation.lens.core.updater.AppUpdateInstallBus
import com.dawainnovation.lens.core.updater.AppUpdateProgress
import com.dawainnovation.lens.core.updater.AppUpdateRelease
import com.dawainnovation.lens.core.updater.AppUpdateUiState
import com.dawainnovation.lens.core.updater.NativeAppUpdater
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
) : ViewModel() {

    private val _updateState = MutableStateFlow<AppUpdateUiState>(AppUpdateUiState.Hidden)
    val updateState: StateFlow<AppUpdateUiState> = _updateState.asStateFlow()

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
                            _updateState.value = AppUpdateUiState.Error(
                                release = release,
                                message = event.message,
                                cachedApkFile = apkFile.takeIf {
                                    event.status != android.content.pm.PackageInstaller.STATUS_FAILURE_INVALID &&
                                        it.isFile
                                },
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
    val userProfile by shellViewModel.repository.userProfile.collectAsState()
    val patients by shellViewModel.repository.patients.collectAsState()
    val allReminders by shellViewModel.repository.reminders.collectAsState()
    val scopedReminders by shellViewModel.repository.scopedReminders.collectAsState()
    val allDoseLogs by shellViewModel.repository.doseLogs.collectAsState()

    val updateState by shellViewModel.updateState.collectAsState()
    val streakCelebration by shellViewModel.repository.streakCelebration.collectAsState()
    val statusToast by shellViewModel.repository.statusToast.collectAsState()

    val startDestination = remember {
        when {
            !prefs.hasSeenWelcome -> "welcome"
            prefs.storageMode == StorageMode.CLOUD && currentUserId == null -> "auth"
            else -> "dashboard"
        }
    }

    val navController: NavHostController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: startDestination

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
                    "reminder", "missed_alert", "test_alarm" -> navigateSingleTop(navController, "reminders")
                    "refill", "low_stock" -> navigateSingleTop(navController, "medvault")
                    "wellness_nudge", "evening_checkin", "movement", "outdoor_reset", "nutrition", "eye_rest", "mindfulness", "wind_down" ->
                        navigateSingleTop(navController, "wellness")
                    "weekly_summary", "streak" -> navigateSingleTop(navController, "history")
                    else -> navigateSingleTop(navController, "dashboard")
                }
            }
            onNotificationExtraConsumed()
        }
    }

    // Root Back button moves task to background instead of cold-killing Activity (matches Capacitor behavior)
    val isAtRoot = currentRoute in setOf("dashboard", "welcome", "auth")
    BackHandler(enabled = isAtRoot) {
        (context as? Activity)?.moveTaskToBack(true)
    }

    val fullScreenRoutes = setOf("welcome", "auth", "onboarding", "scan")
    val isFullScreen = fullScreenRoutes.any { currentRoute.startsWith(it) }
    val pendingReminderCount = remember(scopedReminders, allDoseLogs) {
        val todayPrefix = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val loggedIds = allDoseLogs.asSequence()
            .filter { it.actionTime.startsWith(todayPrefix) && it.action != "snoozed" }
            .map { it.reminderId }
            .toSet()
        scopedReminders.count { it.enabled && it.id !in loggedIds }
    }

    val isLowRam = remember(context) {
        (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice == true
    }
    val useNativeLiquidGlass = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val liquidGlassState = rememberLiquidGlassBackdropState()
    val hazeState = rememberHazeState(blurEnabled = !useNativeLiquidGlass && !isLowRam)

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
                PatientContextBannerBar(
                    selectedPatientId = prefs.selectedPatientId,
                    patients = patients,
                    allReminders = allReminders,
                    allDoseLogs = allDoseLogs,
                    onSelectPatient = { id ->
                        scope.launch { shellViewModel.repository.setSelectedPatient(id) }
                    },
                    onTakeCaregiverDose = { rem, slotIso ->
                        scope.launch {
                            shellViewModel.repository.logDose(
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

            Box(modifier = Modifier.weight(1f)) {
                val onNavigateSmart = remember(navController) { { route: String -> navigateSmart(navController, route) } }
                NavHost(
                    navController = navController,
                    startDestination = startDestination,
                    enterTransition = {
                        if (initialState.destination.route in DOCK_ROUTES && targetState.destination.route in DOCK_ROUTES) {
                            DawaMotion.tabEnter()
                        } else {
                            DawaMotion.pageEnter()
                        }
                    },
                    exitTransition = {
                        if (initialState.destination.route in DOCK_ROUTES && targetState.destination.route in DOCK_ROUTES) {
                            DawaMotion.tabExit()
                        } else {
                            DawaMotion.pageExit()
                        }
                    },
                    popEnterTransition = {
                        if (initialState.destination.route in DOCK_ROUTES && targetState.destination.route in DOCK_ROUTES) {
                            DawaMotion.tabEnter()
                        } else {
                            DawaMotion.popEnter()
                        }
                    },
                    popExitTransition = {
                        if (initialState.destination.route in DOCK_ROUTES && targetState.destination.route in DOCK_ROUTES) {
                            DawaMotion.tabExit()
                        } else {
                            DawaMotion.popExit()
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    composable("welcome") {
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

                    composable("auth") {
                        AuthScreen(
                            viewModel = authViewModel,
                            onAuthenticated = { needsOnboarding ->
                                val next = if (needsOnboarding) "onboarding" else "dashboard"
                                navController.navigate(next) {
                                    popUpTo("auth") { inclusive = true }
                                }
                            },
                            onContinueLocal = {
                                authViewModel.continueLocalOnly {
                                    navController.navigate("dashboard") {
                                        popUpTo("auth") { inclusive = true }
                                    }
                                }
                            },
                        )
                    }

                    composable("onboarding") {
                        OnboardingScreen(
                            viewModel = authViewModel,
                            onCompleted = {
                                navController.navigate("dashboard") {
                                    popUpTo("onboarding") { inclusive = true }
                                }
                            },
                        )
                    }

                    composable("dashboard") {
                        DashboardScreen(
                            repository = shellViewModel.repository,
                            alarmManager = shellViewModel.alarmManager,
                            haptics = shellViewModel.haptics,
                            soundManager = shellViewModel.soundManager,
                            onNavigate = onNavigateSmart,
                            onOpenDawaGpt = remember(dawaGptViewModel) { { prompt: String? -> dawaGptViewModel.open("dashboard", prompt) } },
                            onOpenPharmacies = remember(navController) { { navigateSmart(navController, "pharmacies") } },
                        )
                    }

                    composable("scan") {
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

                    composable("results") {
                        ResultsScreen(
                            viewModel = scanViewModel,
                            onBack = { navController.popBackStack() },
                            onCreateReminder = { medName, dosage ->
                                val encName = Uri.encode(medName)
                                val encDose = Uri.encode(dosage)
                                navController.navigate("add_reminder?medName=$encName&dose=$encDose")
                            },
                            onOpenMedicineInfo = { medName ->
                                navController.navigate("medicine_info/${Uri.encode(medName)}")
                            },
                            onEditReminder = { editId ->
                                navController.navigate("add_reminder?editId=${Uri.encode(editId)}")
                            },
                        )
                    }

                    composable(
                        route = "medicine_info/{query}",
                        arguments = listOf(navArgument("query") { type = NavType.StringType; defaultValue = "" }),
                    ) { backStack ->
                        val q = backStack.arguments?.getString("query").orEmpty()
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
                        )
                    }

                    composable("search") {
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
                        )
                    }

                    composable("reminders") {
                        RemindersScreen(
                            repository = shellViewModel.repository,
                            onAddReminder = { navController.navigate("add_reminder") },
                            onEditReminder = { editId ->
                                navController.navigate("add_reminder?editId=${Uri.encode(editId)}")
                            },
                            onOpenMedications = remember(navController) { { navigateSmart(navController, "medications") } },
                            onOpenMedVault = remember(navController) { { navigateSmart(navController, "medvault") } },
                        )
                    }

                    composable(
                        route = "add_reminder?editId={editId}&medName={medName}&dose={dose}",
                        arguments = listOf(
                            navArgument("editId") { type = NavType.StringType; nullable = true; defaultValue = null },
                            navArgument("medName") { type = NavType.StringType; nullable = true; defaultValue = null },
                            navArgument("dose") { type = NavType.StringType; nullable = true; defaultValue = null },
                        ),
                    ) { backStack ->
                        AddReminderScreen(
                            repository = shellViewModel.repository,
                            searchEngine = shellViewModel.searchEngine,
                            editId = backStack.arguments?.getString("editId"),
                            prefillMedicineName = backStack.arguments?.getString("medName"),
                            prefillDose = backStack.arguments?.getString("dose"),
                            onBack = { navController.popBackStack() },
                        )
                    }

                    composable("history") {
                        HistoryScreen(
                            repository = shellViewModel.repository,
                            onNavigate = onNavigateSmart,
                        )
                    }

                    composable("medications") {
                        MedicationsScreen(
                            repository = shellViewModel.repository,
                            onCreateReminder = { medName, dosage ->
                                if (medName.isBlank()) {
                                    navController.navigate("add_reminder")
                                } else {
                                    navController.navigate(
                                        "add_reminder?medName=${Uri.encode(medName)}&dose=${Uri.encode(dosage)}"
                                    )
                                }
                            },
                            onOpenMonograph = { medName ->
                                navController.navigate("medicine_info/${Uri.encode(medName)}")
                            },
                            onOpenMedVault = { navigateSmart(navController, "medvault") },
                        )
                    }

                    composable("medvault") {
                        MedVaultScreen(
                            repository = shellViewModel.repository,
                            onOpenPharmacies = { navigateSmart(navController, "pharmacies") },
                            onOpenMedications = { navigateSmart(navController, "medications") },
                            onOpenMonograph = { medName ->
                                navController.navigate("medicine_info/${Uri.encode(medName)}")
                            },
                        )
                    }

                    composable("pharmacies") {
                        PharmacyFinderScreen(
                            pharmacyService = shellViewModel.pharmacyService,
                            locationManager = shellViewModel.locationManager,
                            mapsNavigation = shellViewModel.mapsNavigation,
                            onBack = { navController.popBackStack() },
                        )
                    }

                    composable("interactions") {
                        InteractionsScreen(
                            repository = shellViewModel.repository,
                            searchEngine = shellViewModel.searchEngine,
                            apiService = shellViewModel.apiService,
                            haptics = shellViewModel.haptics,
                            onConsultDawaGpt = { prompt -> dawaGptViewModel.open("interactions", prompt) },
                        )
                    }

                    composable("family") {
                        FamilyHubScreen(
                            repository = shellViewModel.repository,
                            haptics = shellViewModel.haptics,
                            onNavigate = onNavigateSmart,
                        )
                    }

                    composable("wellness") {
                        WellnessScreen(
                            repository = shellViewModel.repository,
                            searchEngine = shellViewModel.searchEngine,
                            apiService = shellViewModel.apiService,
                            haptics = shellViewModel.haptics,
                        )
                    }

                    composable("travel") {
                        TravelCompanionScreen(
                            repository = shellViewModel.repository,
                            apiService = shellViewModel.apiService,
                            locationManager = shellViewModel.locationManager,
                            haptics = shellViewModel.haptics,
                        )
                    }

                    composable("report") {
                        ReportScreen(
                            repository = shellViewModel.repository,
                            searchEngine = shellViewModel.searchEngine,
                            apiService = shellViewModel.apiService,
                            pdfGenerator = shellViewModel.pdfGenerator,
                            haptics = shellViewModel.haptics,
                        )
                    }

                    composable("settings") {
                        SettingsScreen(
                            onNavigate = onNavigateSmart,
                        )
                    }
                }
            }
        }

        // Floating DawaGPT Orb (bottom-right above dock)
        DawaGPTFloatingOrb(
            currentRoute = currentRoute,
            onClick = { dawaGptViewModel.open(currentRoute.substringBefore("?")) },
            modifier = Modifier.align(Alignment.BottomEnd),
        )

        val onNavigateDockRoot = remember(navController) { { route: String -> navigateSingleTop(navController, route) } }
        val onNavigateSmartRoot = remember(navController) { { route: String -> navigateSmart(navController, route) } }
        // Floating Frosted Capsule Bottom Dock with 3-tier live liquid-glass backdrop blur
        FloatingBottomDock(
            currentRoute = currentRoute.substringBefore("?"),
            pendingReminderCount = pendingReminderCount,
            haptics = shellViewModel.haptics,
            onNavigate = onNavigateDockRoot,
            modifier = Modifier.align(Alignment.BottomCenter),
            liquidGlassState = if (useNativeLiquidGlass) liquidGlassState else null,
            hazeState = if (useNativeLiquidGlass) null else hazeState,
        )

        // Stacked Frosted Confirmation Toast Card ("Dose Logged", "Saved to Cabinet", "Offline Sync Complete")
        StackedFrostedToastOverlay(
            notice = statusToast,
            onDismiss = { shellViewModel.repository.dismissStatusToast() },
            modifier = Modifier.align(Alignment.TopCenter),
        )

        // DawaGPT Modal Sheet Overlay
        DawaGPTSheet(
            currentRoute = currentRoute.substringBefore("?"),
            viewModel = dawaGptViewModel,
            onNavigate = onNavigateSmartRoot,
        )

        // Streak Milestone Achievement Celebration Overlay (`AchievementOverlay.tsx` parity)
        streakCelebration?.let { milestone ->
            LaunchedEffect(milestone) {
                delay(5_500L)
                shellViewModel.repository.dismissStreakCelebration()
            }
            AlertDialog(
                onDismissRequest = { shellViewModel.repository.dismissStreakCelebration() },
                icon = {
                    RiveMoji(emoji = milestone.emoji, size = 68.dp)
                },
                title = {
                    Text(
                        text = milestone.title,
                        style = DawaTheme.typography.headlineSmall,
                    )
                },
                text = {
                    Text(
                        text = milestone.subtitle,
                        style = DawaTheme.typography.bodyMedium,
                        color = palette.mutedForeground,
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { shellViewModel.repository.dismissStreakCelebration() },
                        shape = DawaShapes.pill,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Awesome!")
                    }
                },
            )
        }

        // In-app GitHub Release StoreUpdateModal
        StoreUpdateModal(
            state = updateState,
            haptics = shellViewModel.haptics,
            onStartDownload = { shellViewModel.startInAppUpdate() },
            onCancelDownload = { shellViewModel.cancelUpdateDownload() },
            onOpenInstallPermissionSettings = {
                shellViewModel.onOpeningInstallPermissionSettings()
                val settingsIntent = shellViewModel.appUpdater.createUnknownAppSourcesIntent()
                runCatching { unknownSourcesLauncher.launch(settingsIntent) }
                    .onFailure {
                        shellViewModel.onUnknownSourcesSettingsResult()
                    }
            },
            onTriggerInstall = { shellViewModel.triggerInstallFromCurrentState() },
            onManualInstallFallback = { shellViewModel.triggerActionViewInstallFromCurrentState() },
            onDismiss = { shellViewModel.dismissUpdateModal() },
        )
    }
}

private val DOCK_ROUTES = setOf("dashboard", "reminders", "history", "settings")

private fun navigateSingleTop(navController: NavHostController, route: String) {
    if (route == "scan") {
        navController.navigate("scan") { launchSingleTop = true }
        return
    }
    if (route == "dashboard") {
        // Pop any child sub-page (travel, medvault, interactions, etc.) cleanly back to Home
        // without restoring cached sub-routes over DashboardScreen.
        val popped = navController.popBackStack("dashboard", inclusive = false)
        if (!popped && navController.currentDestination?.route != "dashboard") {
            navController.navigate("dashboard") {
                popUpTo(0) { inclusive = true }
                launchSingleTop = true
            }
        }
        return
    }
    navController.navigate(route) {
        popUpTo("dashboard") { inclusive = false; saveState = false }
        launchSingleTop = true
        restoreState = false
    }
}

private fun navigateSmart(navController: NavHostController, route: String) {
    val dockTabs = setOf("dashboard", "reminders", "history", "settings")
    if (route in dockTabs) {
        navigateSingleTop(navController, route)
    } else if (route in setOf("welcome", "auth")) {
        navController.navigate(route) {
            popUpTo(0) { inclusive = true }
            launchSingleTop = true
        }
    } else {
        navController.navigate(route) { launchSingleTop = true }
    }
}
