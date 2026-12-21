package com.dawainnovation.lens.ui.navigation

import android.app.Activity
import android.net.Uri
import androidx.activity.compose.BackHandler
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
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Velocity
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
import com.dawainnovation.lens.core.util.AppUpdateProgress
import com.dawainnovation.lens.core.util.NativeAppUpdater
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
import com.dawainnovation.lens.ui.icons.DawaIcons
import com.dawainnovation.lens.ui.theme.DawaMotion
import com.dawainnovation.lens.ui.theme.DawaShapes
import com.dawainnovation.lens.ui.theme.DawaTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

data class StartupUpdatePrompt(
    val newVersion: String,
    val assetName: String,
    val downloadUrl: String,
    val sha256: String?,
    val releaseNotes: String?,
)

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

    private val _startupUpdate = MutableStateFlow<StartupUpdatePrompt?>(null)
    val startupUpdate: StateFlow<StartupUpdatePrompt?> = _startupUpdate.asStateFlow()

    private val _updateDownloadPct = MutableStateFlow<Int?>(null)
    val updateDownloadPct: StateFlow<Int?> = _updateDownloadPct.asStateFlow()

    private val _updateError = MutableStateFlow<String?>(null)
    val updateError: StateFlow<String?> = _updateError.asStateFlow()

    private var checkedStartupUpdate = false

    init {
        checkStartupReleaseOnce()
    }

    private fun checkStartupReleaseOnce() {
        if (checkedStartupUpdate) return
        checkedStartupUpdate = true
        viewModelScope.launch {
            delay(3_000L)
            if (!repository.isOnline.value) return@launch
            val release = appUpdater.fetchLatestRelease() ?: return@launch
            val latestVer = release.tag_name.removePrefix("v").trim()
            if (latestVer.isBlank() || !appUpdater.isNewerVersion(latestVer, BuildConfig.VERSION_NAME)) {
                return@launch
            }
            val abi = appUpdater.primaryAbi()
            val apks = release.assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
            val matched = apks.firstOrNull { it.name.contains(abi, ignoreCase = true) }
                ?: apks.firstOrNull()
                ?: return@launch
            val sha = appUpdater.resolveAssetSha256(release, matched)
            _startupUpdate.value = StartupUpdatePrompt(
                newVersion = latestVer,
                assetName = matched.name,
                downloadUrl = matched.browser_download_url,
                sha256 = sha,
                releaseNotes = release.body.takeIf { it.isNotBlank() },
            )
        }
    }

    fun dismissUpdateModal() {
        _startupUpdate.value = null
        _updateDownloadPct.value = null
        _updateError.value = null
    }

    fun startInAppUpdate() {
        val prompt = _startupUpdate.value ?: return
        viewModelScope.launch {
            _updateError.value = null
            appUpdater.downloadApk(prompt.downloadUrl, prompt.sha256).collect { prog ->
                when (prog) {
                    is AppUpdateProgress.Downloading -> _updateDownloadPct.value = prog.percent
                    is AppUpdateProgress.ReadyToInstall -> {
                        _updateDownloadPct.value = 100
                        appUpdater.launchInstaller(prog.uri)
                        _startupUpdate.value = null
                    }
                    is AppUpdateProgress.Error -> {
                        _updateDownloadPct.value = null
                        _updateError.value = prog.message
                    }
                }
            }
        }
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
    }
}

@Composable
fun DawaAppShell(
    notificationExtraJson: String? = null,
    onNotificationExtraConsumed: () -> Unit = {},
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

    val startupUpdate by shellViewModel.startupUpdate.collectAsState()
    val updateDownloadPct by shellViewModel.updateDownloadPct.collectAsState()
    val updateError by shellViewModel.updateError.collectAsState()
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

    // Handle foreground resume sync & alarm refresh
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                shellViewModel.onAppResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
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

    val backdropLayer = rememberGraphicsLayer()
    var backdropRootOffset by remember { mutableStateOf(Offset.Zero) }
    var backdropDrawTick by remember { mutableIntStateOf(0) }
    var backdropPulseKey by remember { mutableIntStateOf(0) }
    val backdropNestedScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (available != Offset.Zero) {
                    backdropDrawTick++
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (consumed != Offset.Zero || available != Offset.Zero) {
                    backdropDrawTick++
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                backdropPulseKey++
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                backdropPulseKey++
                return Velocity.Zero
            }
        }
    }

    LaunchedEffect(backdropPulseKey) {
        if (backdropPulseKey > 0) {
            val startNanos = System.nanoTime()
            while (System.nanoTime() - startNanos < 450_000_000L) {
                withFrameNanos { backdropDrawTick++ }
            }
        }
    }

    LaunchedEffect(
        currentRoute,
        palette.isDark,
        allReminders.size,
        allDoseLogs.size,
        patients.size,
        prefs.selectedPatientId,
        statusToast,
    ) {
        val startNanos = System.nanoTime()
        while (System.nanoTime() - startNanos < 900_000_000L) {
            withFrameNanos { backdropDrawTick++ }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .nestedScroll(backdropNestedScroll)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        backdropPulseKey++
                    }
                }
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    backdropRootOffset = coords.positionInWindow()
                }
                .drawWithContent {
                    // Reading backdropDrawTick ensures Compose re-records the backdrop layer during scroll
                    val recordTick = backdropDrawTick
                    if (recordTick >= 0 && size.width > 0f && size.height > 0f) {
                        backdropLayer.record {
                            drawRect(color = palette.background)
                            this@drawWithContent.drawContent()
                        }
                        drawLayer(backdropLayer)
                    } else {
                        this@drawWithContent.drawContent()
                    }
                }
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
                NavHost(
                    navController = navController,
                    startDestination = startDestination,
                    enterTransition = { DawaMotion.pageEnter() },
                    exitTransition = { DawaMotion.pageExit() },
                    popEnterTransition = { DawaMotion.popEnter() },
                    popExitTransition = { DawaMotion.popExit() },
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
                            onNavigate = { route -> navigateSmart(navController, route) },
                            onOpenDawaGpt = { prompt -> dawaGptViewModel.open("dashboard", prompt) },
                            onOpenPharmacies = { navigateSmart(navController, "pharmacies") },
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
                            onOpenMedications = { navigateSmart(navController, "medications") },
                            onOpenMedVault = { navigateSmart(navController, "medvault") },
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
                            onNavigate = { route -> navigateSmart(navController, route) },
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
                            onNavigate = { route -> navigateSmart(navController, route) },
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
                            onNavigate = { route -> navigateSmart(navController, route) },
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

        // Floating Frosted Capsule Bottom Dock with live GPU backdrop blur
        FloatingBottomDock(
            currentRoute = currentRoute.substringBefore("?"),
            pendingReminderCount = pendingReminderCount,
            haptics = shellViewModel.haptics,
            onNavigate = { route -> navigateSingleTop(navController, route) },
            modifier = Modifier.align(Alignment.BottomCenter),
            backdropLayer = backdropLayer,
            backdropRootOffset = backdropRootOffset,
            backdropTickProvider = { backdropDrawTick },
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
            onNavigate = { route -> navigateSmart(navController, route) },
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

        // Startup GitHub Release StoreUpdateModal (matches StoreUpdateModal.tsx)
        startupUpdate?.let { prompt ->
            AlertDialog(
                onDismissRequest = {
                    if (updateDownloadPct == null) shellViewModel.dismissUpdateModal()
                },
                icon = {
                    Icon(
                        imageVector = DawaIcons.Download,
                        contentDescription = null,
                        tint = palette.primary,
                        modifier = Modifier.size(28.dp),
                    )
                },
                title = {
                    Text(
                        text = "Update Available · v${prompt.newVersion}",
                        style = DawaTheme.typography.headlineSmall,
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "A newer build of Dawa Lens (${prompt.assetName}) is ready on GitHub Releases.",
                            style = DawaTheme.typography.bodyMedium,
                        )
                        if (!prompt.releaseNotes.isNullOrBlank()) {
                            Text(
                                text = prompt.releaseNotes.take(280),
                                style = DawaTheme.typography.bodySmall,
                                color = palette.mutedForeground,
                            )
                        }
                        if (updateDownloadPct != null) {
                            LinearProgressIndicator(
                                progress = { (updateDownloadPct ?: 0) / 100f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(DawaShapes.pill),
                            )
                            Text(
                                text = "Downloading & verifying SHA-256… ${updateDownloadPct}%",
                                style = DawaTheme.typography.monoSmall,
                                color = palette.mutedForeground,
                            )
                        }
                        if (updateError != null) {
                            Text(
                                text = updateError.orEmpty(),
                                style = DawaTheme.typography.bodySmall,
                                color = palette.destructive,
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { shellViewModel.startInAppUpdate() },
                        enabled = updateDownloadPct == null,
                        shape = DawaShapes.pill,
                    ) {
                        Text(if (updateDownloadPct != null) "Downloading…" else "Update Now")
                    }
                },
                dismissButton = {
                    if (updateDownloadPct == null) {
                        TextButton(onClick = { shellViewModel.dismissUpdateModal() }) {
                            Text("Later")
                        }
                    }
                },
            )
        }
    }
}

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
