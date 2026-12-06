package com.dawainnovation.lens.feature.settings

import android.content.Context
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import com.dawainnovation.lens.BuildConfig
import com.dawainnovation.lens.adherence.AdherenceGuardianService
import com.dawainnovation.lens.adherence.NativeAlarmManager
import com.dawainnovation.lens.adherence.OemReliabilityInfo
import com.dawainnovation.lens.adherence.SoundPrefsReader
import com.dawainnovation.lens.core.data.prefs.AppPreferences
import com.dawainnovation.lens.core.data.prefs.StorageMode
import com.dawainnovation.lens.core.data.prefs.UserPrefsSnapshot
import com.dawainnovation.lens.core.data.repository.DawaRepository
import com.dawainnovation.lens.core.telemetry.DawaTelemetry
import com.dawainnovation.lens.core.network.GitHubReleaseAsset
import com.dawainnovation.lens.core.network.GitHubReleaseResponse
import com.dawainnovation.lens.core.util.AppUpdateProgress
import com.dawainnovation.lens.core.util.HapticImpactStyle
import com.dawainnovation.lens.core.util.HapticNotifyType
import com.dawainnovation.lens.core.util.NativeAppUpdater
import com.dawainnovation.lens.core.util.NativeHapticsManager
import com.dawainnovation.lens.core.util.NativeSoundManager
import com.dawainnovation.lens.ui.components.EditorialCard
import com.dawainnovation.lens.ui.components.EditorialEyebrow
import com.dawainnovation.lens.ui.components.EditorialPanelCard
import com.dawainnovation.lens.ui.components.EditorialSegmentRail
import com.dawainnovation.lens.ui.theme.DawaJewelBrushes
import com.dawainnovation.lens.ui.theme.DawaShapes
import com.dawainnovation.lens.ui.theme.DawaTheme
import com.dawainnovation.lens.ui.theme.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import javax.inject.Inject

data class SoundCategoryMeta(
    val key: String,
    val label: String,
    val description: String,
    val defaultSoundId: String,
    val icon: ImageVector,
    val accent: Color,
)

private val SOUND_CATEGORIES_META = listOf(
    SoundCategoryMeta(
        key = "medication",
        label = "Medication Dose Alarms",
        description = "Scheduled pill reminders and high-priority dose notifications",
        defaultSoundId = "mixkit_software_interface_start_2574",
        icon = Icons.Default.Medication,
        accent = Color(0xFF0066CC),
    ),
    SoundCategoryMeta(
        key = "hydration",
        label = "Hydration Nudges",
        description = "Morning and evening water intake dissolution prompts",
        defaultSoundId = "mixkit_long_pop_2358",
        icon = Icons.Default.WaterDrop,
        accent = Color(0xFF0891B2),
    ),
    SoundCategoryMeta(
        key = "quotes",
        label = "Wellness & Mindful Breaks",
        description = "Posture, eye rest, nutrition, and wind-down wellness touchpoints",
        defaultSoundId = "mixkit_uplifting_flute_notification_2317",
        icon = Icons.Default.AutoAwesome,
        accent = Color(0xFFD97706),
    ),
    SoundCategoryMeta(
        key = "taken",
        label = "Dose Taken Confirmation",
        description = "Positive chime when marking a scheduled dose as taken",
        defaultSoundId = "mixkit_positive_notification_951",
        icon = Icons.Default.CheckCircle,
        accent = Color(0xFF059669),
    ),
    SoundCategoryMeta(
        key = "skipped",
        label = "Dose Skipped / Snoozed",
        description = "Subtle acknowledgement when skipping or snoozing a dose",
        defaultSoundId = "mixkit_software_interface_back_2575",
        icon = Icons.Default.SkipNext,
        accent = Color(0xFF64748B),
    ),
    SoundCategoryMeta(
        key = "missed",
        label = "Missed Dose Escalation",
        description = "Alert tone when a scheduled medication window is missed",
        defaultSoundId = "mixkit_urgent_simple_tone_loop_2976",
        icon = Icons.Default.Warning,
        accent = Color(0xFFE11D48),
    ),
    SoundCategoryMeta(
        key = "refill",
        label = "Med Vault Low-Stock Alert",
        description = "Refill reminder when pill inventory drops below 5 days",
        defaultSoundId = "mixkit_guitar_notification_alert_2320",
        icon = Icons.Default.Inventory2,
        accent = Color(0xFF7C3AED),
    ),
)

private data class WellnessSamplePreview(
    val title: String,
    val body: String,
    val category: String,
)

private val WELLNESS_PREVIEWS = listOf(
    WellnessSamplePreview(
        title = "Posture & Movement Break",
        body = "Roll your shoulders back and stand for 60 seconds — gentle circulation supports steady drug absorption.",
        category = "quotes",
    ),
    WellnessSamplePreview(
        title = "Mindful Breath & Stress Reset",
        body = "Inhale 4s, hold 7s, exhale 8s. Calming cortisol helps stabilize blood pressure alongside your regimen.",
        category = "quotes",
    ),
    WellnessSamplePreview(
        title = "Balanced Fuel & Nutrition",
        body = "Pair midday medications with balanced whole foods to protect your stomach lining and sustain energy.",
        category = "quotes",
    ),
    WellnessSamplePreview(
        title = "20-20-20 Eye Rest Break",
        body = "Look at something 20 feet away for 20 seconds to relax ciliary eye muscles and ease screen fatigue.",
        category = "quotes",
    ),
    WellnessSamplePreview(
        title = "Hydration & Metabolism",
        body = "Drink a full glass of clean water now to assist tablet dissolution and kidney clearance.",
        category = "hydration",
    ),
    WellnessSamplePreview(
        title = "Wind-Down & Sleep Preparation",
        body = "Dim bright screens 30 minutes before sleep and confirm your nightly doses are logged.",
        category = "quotes",
    ),
)

data class UpdateCheckState(
    val isChecking: Boolean = false,
    val latestVersion: String? = null,
    val isUpdateAvailable: Boolean = false,
    val matchedAssetName: String? = null,
    val downloadUrl: String? = null,
    val sha256: String? = null,
    val releaseNotes: String? = null,
    val downloadPercent: Int? = null,
    val readyApkUri: Uri? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    val repository: DawaRepository,
    val prefs: AppPreferences,
    val alarmManager: NativeAlarmManager,
    val soundManager: NativeSoundManager,
    val haptics: NativeHapticsManager,
    val appUpdater: NativeAppUpdater,
) : ViewModel() {

    val prefsFlow = repository.prefsFlow
    val userProfile = repository.userProfile
    val currentUserId = repository.currentUserId
    val pendingOfflineOps = repository.pendingOfflineOpsCount
    val reminders = repository.reminders

    private val _reliabilityInfo = MutableStateFlow(alarmManager.getReliabilityInfo())
    val reliabilityInfo: StateFlow<OemReliabilityInfo> = _reliabilityInfo.asStateFlow()

    private val _guardianRunning = MutableStateFlow(AdherenceGuardianService.isRunning)
    val guardianRunning: StateFlow<Boolean> = _guardianRunning.asStateFlow()

    private val _testCountdown = MutableStateFlow<Int?>(null)
    val testCountdown: StateFlow<Int?> = _testCountdown.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _isSyncingCloud = MutableStateFlow(false)
    val isSyncingCloud: StateFlow<Boolean> = _isSyncingCloud.asStateFlow()

    private val _updateState = MutableStateFlow(UpdateCheckState())
    val updateState: StateFlow<UpdateCheckState> = _updateState.asStateFlow()

    private var countdownJob: Job? = null

    init {
        soundManager.preload(SoundPrefsReader.AVAILABLE_SOUNDS.map { it.first })
        refreshReliability()
    }

    fun dismissBanner() {
        _bannerMessage.value = null
    }

    fun showBanner(msg: String) {
        _bannerMessage.value = msg
    }

    fun refreshReliability() {
        _reliabilityInfo.value = alarmManager.getReliabilityInfo()
        _guardianRunning.value = AdherenceGuardianService.isRunning
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            prefs.setThemeMode(mode)
        }
    }

    fun setAdaptiveMood(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setAdaptiveMoodEnabled(enabled)
            _bannerMessage.value = if (enabled) {
                "Adaptive Mood Theme enabled — UI colors sync with your daily mood check-in."
            } else {
                "Adaptive Mood Theme disabled — restored standard Dawa Lens palette."
            }
        }
    }

    fun setProfessionalMode(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setIsProfessionalMode(enabled)
            _bannerMessage.value = if (enabled) {
                "Community Health Worker (CHW) mode enabled."
            } else {
                "Personal & Family Caregiver mode active."
            }
        }
    }

    fun setRememberMe(remember: Boolean) {
        viewModelScope.launch {
            prefs.setRememberMe(remember)
            _bannerMessage.value = if (remember) {
                "Session persistence enabled."
            } else {
                "Session will sign out when closed."
            }
        }
    }

    fun switchStorageMode(mode: StorageMode) {
        viewModelScope.launch {
            repository.switchStorageMode(mode)
            _bannerMessage.value = if (mode == StorageMode.CLOUD) {
                "Switched to Cloud Sync mode."
            } else {
                "Switched to Encrypted Local-Only SQLCipher mode."
            }
        }
    }

    fun syncLocalToCloud() {
        if (_isSyncingCloud.value) return
        viewModelScope.launch {
            _isSyncingCloud.value = true
            val count = runCatching { repository.syncLocalToCloud() }.getOrDefault(0)
            repository.flushOfflineQueue()
            _isSyncingCloud.value = false
            _bannerMessage.value = if (count > 0) {
                "Synced $count local record(s) to your encrypted Cloud account."
            } else {
                "All local records are already synced with Cloud."
            }
        }
    }

    fun toggleGuardian(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setGuardianEnabled(enabled)
            if (enabled) {
                alarmManager.startGuardianService()
                delay(250)
                _guardianRunning.value = true
                _bannerMessage.value = "Adherence Guardian activated for continuous background alarm protection."
            } else {
                alarmManager.stopGuardianService()
                delay(250)
                _guardianRunning.value = false
                _bannerMessage.value = "Adherence Guardian paused."
            }
        }
    }

    fun triggerTenSecondTestAlarm() {
        if (_testCountdown.value != null) return
        alarmManager.scheduleTestAlarm(10)
        _testCountdown.value = 10
        _bannerMessage.value = "Test alarm scheduled for 10s! Lock your phone now to verify lock-screen delivery."
        countdownJob?.cancel()
        countdownJob = viewModelScope.launch {
            for (remaining in 9 downTo 1) {
                delay(1_000L)
                _testCountdown.value = remaining
            }
            delay(1_000L)
            _testCountdown.value = null
        }
    }

    fun checkForUpdates() {
        if (_updateState.value.isChecking) return
        viewModelScope.launch {
            _updateState.value = UpdateCheckState(isChecking = true)
            val release = appUpdater.fetchLatestRelease()
            if (release == null) {
                _updateState.value = UpdateCheckState(
                    isChecking = false,
                    errorMessage = "Could not reach GitHub Releases. Check your connection and try again.",
                )
                return@launch
            }
            val latestVer = release.tag_name.removePrefix("v").trim()
            val currentVer = BuildConfig.VERSION_NAME.removePrefix("v").trim()
            val newer = appUpdater.isNewerVersion(latestVer, currentVer)
            val abi = appUpdater.primaryAbi()
            val matchedAsset = pickBestApkAsset(release, abi)
            val extractedSha = matchedAsset?.let { appUpdater.resolveAssetSha256(release, it) }

            _updateState.value = UpdateCheckState(
                isChecking = false,
                latestVersion = latestVer.ifBlank { currentVer },
                isUpdateAvailable = newer && matchedAsset != null,
                matchedAssetName = matchedAsset?.name,
                downloadUrl = matchedAsset?.browser_download_url,
                sha256 = extractedSha,
                releaseNotes = release.body.takeIf { it.isNotBlank() },
                statusMessage = when {
                    newer && matchedAsset != null -> "New release v$latestVer available for $abi (${matchedAsset.name})."
                    newer -> "Release v$latestVer found on GitHub, no direct APK asset attached yet."
                    else -> "You are running the latest version (v$currentVer · $abi)."
                },
            )
        }
    }

    fun downloadAndInstallUpdate() {
        val st = _updateState.value
        val url = st.downloadUrl ?: return
        viewModelScope.launch {
            appUpdater.downloadApk(url, st.sha256).collect { progress ->
                when (progress) {
                    is AppUpdateProgress.Downloading -> {
                        _updateState.value = _updateState.value.copy(
                            downloadPercent = progress.percent,
                            errorMessage = null,
                        )
                    }
                    is AppUpdateProgress.ReadyToInstall -> {
                        _updateState.value = _updateState.value.copy(
                            downloadPercent = 100,
                            readyApkUri = progress.uri,
                            statusMessage = "APK verified and ready to install.",
                        )
                        appUpdater.launchInstaller(progress.uri)
                    }
                    is AppUpdateProgress.Error -> {
                        _updateState.value = _updateState.value.copy(
                            downloadPercent = null,
                            errorMessage = progress.message,
                        )
                    }
                }
            }
        }
    }

    fun signOut(onSignedOut: () -> Unit) {
        viewModelScope.launch {
            repository.logout()
            onSignedOut()
        }
    }

    fun clearAllData(onCleared: () -> Unit) {
        viewModelScope.launch {
            soundManager.stop()
            repository.clearAllData()
            _bannerMessage.value = "All local data and preferences have been permanently erased."
            onCleared()
        }
    }

    private fun pickBestApkAsset(release: GitHubReleaseResponse, abi: String): GitHubReleaseAsset? {
        val apks = release.assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
        if (apks.isEmpty()) return null
        return apks.firstOrNull { it.name.contains(abi, ignoreCase = true) }
            ?: apks.firstOrNull { it.name.contains("universal", ignoreCase = true) }
            ?: apks.first()
    }

    private fun extractSha256FromReleaseBody(body: String, assetName: String): String? {
        if (body.isBlank()) return null
        val escaped = Regex.escape(assetName)
        val lineMatch = Regex("([a-fA-F0-9]{64})\\s+\\*?$escaped").find(body)
            ?: Regex("$escaped[^a-fA-F0-9\\n]*([a-fA-F0-9]{64})").find(body)
        return lineMatch?.groupValues?.getOrNull(1)
    }

    private fun isNewerSemanticVersion(latest: String, current: String): Boolean {
        val lParts = latest.split(".", "-").mapNotNull { it.toIntOrNull() }
        val cParts = current.split(".", "-").mapNotNull { it.toIntOrNull() }
        val maxLen = maxOf(lParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val l = lParts.getOrElse(i) { 0 }
            val c = cParts.getOrElse(i) { 0 }
            if (l > c) return true
            if (l < c) return false
        }
        return false
    }
}

@Composable
fun SettingsScreen(
    onNavigate: (String) -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val palette = DawaTheme.palette
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val prefs by viewModel.prefsFlow.collectAsState()
    val profile by viewModel.userProfile.collectAsState()
    val userId by viewModel.currentUserId.collectAsState()
    val pendingOps by viewModel.pendingOfflineOps.collectAsState()
    val reliability by viewModel.reliabilityInfo.collectAsState()
    val guardianRunning by viewModel.guardianRunning.collectAsState()
    val testCountdown by viewModel.testCountdown.collectAsState()
    val bannerMessage by viewModel.bannerMessage.collectAsState()
    val isSyncingCloud by viewModel.isSyncingCloud.collectAsState()
    val updateState by viewModel.updateState.collectAsState()

    var showOemGuide by remember { mutableStateOf(false) }
    var clearDialogOpen by remember { mutableStateOf(false) }
    var wellnessPreviewIdx by remember { mutableIntStateOf(0) }

    // Sound Preferences state mirrored to SoundPrefsReader
    var soundEnabled by remember { mutableStateOf(SoundPrefsReader.isSoundEnabled(context)) }
    var soundVolume by remember { mutableFloatStateOf(0.85f) }
    var categorySounds by remember {
        mutableStateOf(
            SOUND_CATEGORIES_META.associate { cat ->
                val saved = SoundPrefsReader.getResourceNameForCategory(context, cat.key)
                cat.key to (if (saved.isEmpty()) "silent" else saved)
            }
        )
    }
    var activePlayingCategory by remember { mutableStateOf<String?>(null) }

    fun persistSoundPrefs(enabled: Boolean, map: Map<String, String>) {
        val jsonObj = JSONObject()
        map.forEach { (k, v) -> jsonObj.put(k, v) }
        SoundPrefsReader.save(context, enabled, jsonObj.toString())
        map["medication"]?.let { medSound ->
            scope.launch { viewModel.repository.setSoundId(medSound) }
        }
        // Re-schedule active reminders so updated notification channels apply immediately
        viewModel.alarmManager.scheduleAllReminders(viewModel.reminders.value)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshReliability()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.soundManager.stop()
        }
    }

    val isLoggedIn = !userId.isNullOrBlank()
    val calculatedAge = remember(profile?.dateOfBirth) { calculateAgeFromIso(profile?.dateOfBirth) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 128.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Editorial Header
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                EditorialEyebrow(index = "01", label = "System Preferences", dotColor = palette.primary)
                Text(
                    text = "Settings",
                    style = DawaTheme.typography.displayMedium,
                    color = palette.foreground,
                )
                Text(
                    text = "Manage your profile, adaptive visual theme, alarm reliability, and data security.",
                    style = DawaTheme.typography.bodyMedium,
                    color = palette.mutedForeground,
                )
            }
        }

        // Transient feedback toast banner
        if (bannerMessage != null) {
            item {
                Surface(
                    shape = DawaShapes.md,
                    color = palette.primary.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.30f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.dismissBanner() },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = palette.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = bannerMessage.orEmpty(),
                            style = DawaTheme.typography.bodySmall,
                            color = palette.foreground,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // 1. Luminous Clinical Sapphire Profile Spotlight Card
        item {
            EditorialPanelCard(brush = DawaJewelBrushes.heroSapphire) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color.White.copy(alpha = 0.14f))
                                .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(18.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ACTIVE HEALTH PROFILE",
                                style = DawaTheme.typography.eyebrow,
                                color = Color(0xFFBAE6FD),
                            )
                            Text(
                                text = profile?.name?.takeIf { it.isNotBlank() } ?: "Anonymous User",
                                style = DawaTheme.typography.headlineMedium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = if (calculatedAge != null) "$calculatedAge years old" else "Age not set",
                                    style = DawaTheme.typography.monoSmall,
                                    color = Color.White.copy(alpha = 0.78f),
                                )
                                profile?.gender?.takeIf { it.isNotBlank() }?.let { gender ->
                                    val honorificLabel = if (gender.equals("female", ignoreCase = true)) {
                                        "Female · Nyabo"
                                    } else {
                                        "Male · Ssebo"
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(DawaShapes.pill)
                                            .background(Color.White.copy(alpha = 0.14f))
                                            .border(1.dp, Color.White.copy(alpha = 0.22f), DawaShapes.pill)
                                            .padding(horizontal = 9.dp, vertical = 3.dp),
                                    ) {
                                        Text(
                                            text = honorificLabel,
                                            style = DawaTheme.typography.labelSmall,
                                            color = Color(0xFFE0F2FE),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.16f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ProfileSpotlightPill(
                            label = "GENDER",
                            value = when (profile?.gender?.lowercase(Locale.ROOT)) {
                                "female" -> "Female (Nyabo)"
                                "male" -> "Male (Ssebo)"
                                else -> "Not set"
                            },
                            modifier = Modifier.weight(1f),
                        )
                        ProfileSpotlightPill(
                            label = "ACCOUNT",
                            value = if (isLoggedIn) "Cloud Linked" else "Device Only",
                            valueColor = if (isLoggedIn) Color(0xFFA7F3D0) else Color.White,
                            modifier = Modifier.weight(1f),
                        )
                        ProfileSpotlightPill(
                            label = "STORAGE",
                            value = if (prefs.storageMode == StorageMode.CLOUD) "Cloud Sync" else "SQLCipher",
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // 2. Appearance, Adaptive Mood Theme & CHW Mode Bento
        item {
            EditorialCard {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFFF59E0B).copy(alpha = 0.15f))
                                .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.28f), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.DarkMode,
                                contentDescription = null,
                                tint = Color(0xFFD97706),
                                modifier = Modifier.size(19.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Appearance",
                                style = DawaTheme.typography.titleMedium,
                                color = palette.foreground,
                            )
                            Text(
                                text = "THEME MODE",
                                style = DawaTheme.typography.eyebrow,
                                color = palette.mutedForeground,
                            )
                        }
                    }

                    EditorialSegmentRail(
                        options = listOf(
                            ThemeMode.LIGHT to "Light",
                            ThemeMode.DARK to "Dark",
                            ThemeMode.SYSTEM to "System",
                        ),
                        selected = prefs.themeMode,
                        onSelect = { mode ->
                            viewModel.haptics.selection(view)
                            viewModel.setThemeMode(mode)
                        },
                    )

                    HorizontalDivider(color = palette.border)

                    // Adaptive Mood Theme
                    AdaptiveMoodThemeSection(
                        prefs = prefs,
                        onToggle = { enabled ->
                            viewModel.haptics.selection(view)
                            viewModel.setAdaptiveMood(enabled)
                        },
                    )

                    HorizontalDivider(color = palette.border)

                    // Community Health Worker (CHW) Professional Mode
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Community Health Worker (CHW) Mode",
                                style = DawaTheme.typography.titleSmall,
                                color = palette.foreground,
                            )
                            Text(
                                text = "Uses clinical caseload labels ('Client Profiles') across Family Hub & Care Reports.",
                                style = DawaTheme.typography.bodySmall,
                                color = palette.mutedForeground,
                            )
                        }
                        Switch(
                            checked = prefs.isProfessionalMode,
                            onCheckedChange = {
                                viewModel.haptics.selection(view)
                                viewModel.setProfessionalMode(it)
                            },
                            colors = SwitchDefaults.colors(checkedTrackColor = palette.primary),
                        )
                    }
                }
            }
        }

        // 3. Storage, Encryption & Cloud Sync
        item {
            EditorialCard {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            EditorialEyebrow(index = "02", label = "Storage & Privacy", dotColor = palette.success)
                            Text(
                                text = "Storage & Security",
                                style = DawaTheme.typography.headlineSmall,
                                color = palette.foreground,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(DawaShapes.pill)
                                .background(palette.success.copy(alpha = 0.12f))
                                .border(1.dp, palette.success.copy(alpha = 0.28f), DawaShapes.pill)
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = "AES-256 SQLCIPHER",
                                style = DawaTheme.typography.eyebrow,
                                color = palette.success,
                            )
                        }
                    }

                    EditorialSegmentRail(
                        options = listOf(
                            StorageMode.LOCAL to "Encrypted Local-Only",
                            StorageMode.CLOUD to "Cloud Sync",
                        ),
                        selected = prefs.storageMode,
                        onSelect = { mode ->
                            viewModel.haptics.selection(view)
                            if (mode == StorageMode.CLOUD && !isLoggedIn) {
                                onNavigate("auth")
                            } else {
                                viewModel.switchStorageMode(mode)
                            }
                        },
                    )

                    if (isLoggedIn) {
                        Surface(
                            shape = DawaShapes.md,
                            color = palette.secondary.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, palette.border),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CloudSync,
                                    contentDescription = null,
                                    tint = palette.primary,
                                    modifier = Modifier.size(22.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Merge Local Data to Cloud",
                                        style = DawaTheme.typography.titleSmall,
                                        color = palette.foreground,
                                    )
                                    val sub = when {
                                        pendingOps > 0 -> "$pendingOps offline operation(s) queued for sync"
                                        !prefs.lastSyncTimestamp.isNullOrBlank() -> "Last synced: ${prefs.lastSyncTimestamp?.take(16)?.replace('T', ' ')}"
                                        else -> "Upload encrypted local cabinet & logs to Firestore"
                                    }
                                    Text(
                                        text = sub,
                                        style = DawaTheme.typography.bodySmall,
                                        color = palette.mutedForeground,
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        viewModel.haptics.impact(HapticImpactStyle.MEDIUM, view)
                                        viewModel.syncLocalToCloud()
                                    },
                                    enabled = !isSyncingCloud,
                                    shape = DawaShapes.pill,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                ) {
                                    Text(
                                        text = if (isSyncingCloud) "Syncing…" else "Sync Now",
                                        style = DawaTheme.typography.labelMedium,
                                    )
                                }
                            }
                        }
                    }

                    // Remember Account Toggle
                    Surface(
                        shape = DawaShapes.md,
                        color = palette.secondary.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.primary.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = palette.primary,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Remember Account",
                                    style = DawaTheme.typography.titleSmall,
                                    color = palette.foreground,
                                )
                                Text(
                                    text = "Stay signed in across app restarts",
                                    style = DawaTheme.typography.bodySmall,
                                    color = palette.mutedForeground,
                                )
                            }
                            Switch(
                                checked = prefs.rememberMe,
                                onCheckedChange = {
                                    viewModel.haptics.selection(view)
                                    viewModel.setRememberMe(it)
                                },
                                colors = SwitchDefaults.colors(checkedTrackColor = palette.primary),
                            )
                        }
                    }

                    // Quick Battery Optimization Status
                    Surface(
                        shape = DawaShapes.md,
                        color = palette.secondary.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            val exempt = reliability.batteryOptimizationExempt
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (exempt) palette.success.copy(alpha = 0.14f)
                                        else palette.warning.copy(alpha = 0.14f)
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (exempt) Icons.Default.Security else Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = if (exempt) palette.success else palette.warning,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = "Battery Optimization",
                                        style = DawaTheme.typography.titleSmall,
                                        color = palette.foreground,
                                    )
                                    Text(
                                        text = if (exempt) "EXEMPT" else "ACTION NEEDED",
                                        style = DawaTheme.typography.eyebrow,
                                        color = if (exempt) palette.success else palette.warning,
                                    )
                                }
                                Text(
                                    text = if (exempt) "Unrestricted · Deep-sleep alarms protected"
                                    else "Allow unrestricted battery for deep-sleep wakeups",
                                    style = DawaTheme.typography.bodySmall,
                                    color = palette.mutedForeground,
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    viewModel.haptics.impact(HapticImpactStyle.LIGHT, view)
                                    viewModel.alarmManager.requestBatteryOptimizationExemption()
                                },
                                shape = DawaShapes.pill,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = if (exempt) "Manage" else "Configure",
                                    style = DawaTheme.typography.labelMedium,
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Notification & Background Reliability Center
        item {
            EditorialCard {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            EditorialEyebrow(index = "03", label = "Reliability Telemetry", dotColor = palette.primary)
                            Text(
                                text = "Notification & Reliability Center",
                                style = DawaTheme.typography.headlineSmall,
                                color = palette.foreground,
                            )
                            Text(
                                text = "Ensure alarms fire on time when Dawa Lens is closed, locked, or offline.",
                                style = DawaTheme.typography.bodySmall,
                                color = palette.mutedForeground,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(DawaShapes.pill)
                                .background(palette.primary.copy(alpha = 0.10f))
                                .border(1.dp, palette.primary.copy(alpha = 0.25f), DawaShapes.pill)
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Smartphone,
                                    contentDescription = null,
                                    tint = palette.primary,
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = reliability.brand.ifBlank { "Android" },
                                    style = DawaTheme.typography.monoSmall,
                                    color = palette.primary,
                                )
                            }
                        }
                    }

                    // 2x2 Reliability Status Bento Matrix
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ReliabilityCell(
                                title = "EXACT ALARMS",
                                value = if (reliability.canExactAlarms) "Exact Timing" else "Approximate",
                                accent = if (reliability.canExactAlarms) palette.success else palette.warning,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        if (!reliability.canExactAlarms) {
                                            viewModel.alarmManager.openExactAlarmSettings()
                                        }
                                    },
                            )
                            ReliabilityCell(
                                title = "BATTERY DOZE",
                                value = if (reliability.batteryOptimizationExempt) "Unrestricted" else "Optimized",
                                accent = if (reliability.batteryOptimizationExempt) Color(0xFF0D9488) else palette.warning,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { viewModel.alarmManager.requestBatteryOptimizationExemption() },
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ReliabilityCell(
                                title = "GUARDIAN MODE",
                                value = if (guardianRunning) "Active" else "Standby",
                                accent = if (guardianRunning) palette.primary else palette.mutedForeground,
                                modifier = Modifier.weight(1f),
                            )
                            ReliabilityCell(
                                title = "OFFLINE ENGINE",
                                value = "Authoritative",
                                accent = Color(0xFF4F46E5),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    // Action Buttons: Battery & OEM Autostart
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.alarmManager.requestBatteryOptimizationExemption() },
                            shape = DawaShapes.pill,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = if (reliability.batteryOptimizationExempt) "Battery: Unrestricted ✓" else "Unrestrict Battery",
                                style = DawaTheme.typography.labelMedium,
                                maxLines = 1,
                            )
                        }
                        OutlinedButton(
                            onClick = { viewModel.alarmManager.openAutostartSettings() },
                            shape = DawaShapes.pill,
                            border = BorderStroke(1.dp, palette.warning.copy(alpha = 0.45f)),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = null,
                                tint = palette.warning,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Auto-Start Settings",
                                style = DawaTheme.typography.labelMedium,
                                color = palette.warning,
                                maxLines = 1,
                            )
                        }
                    }

                    // Expandable OEM Guidance
                    Surface(
                        shape = DawaShapes.md,
                        color = palette.secondary.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showOemGuide = !showOemGuide },
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Smartphone,
                                        contentDescription = null,
                                        tint = palette.warning,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = "${reliability.brand.ifBlank { "Device" }} Background Reliability Guide",
                                        style = DawaTheme.typography.labelLarge,
                                        color = palette.foreground,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.ExpandMore,
                                    contentDescription = null,
                                    tint = palette.mutedForeground,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            AnimatedVisibility(visible = showOemGuide) {
                                Column(
                                    modifier = Modifier.padding(top = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    HorizontalDivider(color = palette.border)
                                    Text(
                                        text = reliability.guidanceText,
                                        style = DawaTheme.typography.bodySmall,
                                        color = palette.foreground,
                                    )
                                    Text(
                                        text = "1. Set Battery Saver to 'Unrestricted / No restrictions'.\n" +
                                            "2. Enable Auto-start / Secondary launch for Dawa Lens.\n" +
                                            "3. Lock Dawa Lens with the padlock icon in Recent Apps.",
                                        style = DawaTheme.typography.bodySmall,
                                        color = palette.mutedForeground,
                                    )
                                }
                            }
                        }
                    }

                    // Continuous Adherence Guardian Toggle
                    Surface(
                        shape = DawaShapes.md,
                        color = palette.secondary.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (guardianRunning) palette.success.copy(alpha = 0.15f)
                                        else palette.primary.copy(alpha = 0.12f)
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Bolt,
                                    contentDescription = null,
                                    tint = if (guardianRunning) palette.success else palette.primary,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = "Continuous Adherence Guardian",
                                        style = DawaTheme.typography.titleSmall,
                                        color = palette.foreground,
                                    )
                                    if (guardianRunning) {
                                        Text(
                                            text = "RUNNING",
                                            style = DawaTheme.typography.eyebrow,
                                            color = palette.success,
                                        )
                                    }
                                }
                                Text(
                                    text = "Lightweight foreground watchdog that prevents aggressive OEM task killers from silencing scheduled alarms.",
                                    style = DawaTheme.typography.bodySmall,
                                    color = palette.mutedForeground,
                                )
                            }
                            Switch(
                                checked = guardianRunning || prefs.guardianEnabled,
                                onCheckedChange = {
                                    viewModel.haptics.selection(view)
                                    viewModel.toggleGuardian(it)
                                },
                                colors = SwitchDefaults.colors(checkedTrackColor = palette.primary),
                            )
                        }
                    }

                    // Active Daily Wellness Reminders (7 Daily Touchpoints)
                    Surface(
                        shape = DawaShapes.md,
                        color = palette.secondary.copy(alpha = 0.35f),
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Favorite,
                                        contentDescription = null,
                                        tint = Color(0xFFE11D48),
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = "Active Daily Wellness Reminders",
                                        style = DawaTheme.typography.titleSmall,
                                        color = palette.foreground,
                                    )
                                }
                                Text(
                                    text = "7 DAILY TOUCHPOINTS",
                                    style = DawaTheme.typography.eyebrow,
                                    color = palette.success,
                                )
                            }

                            WellnessTouchpointRow(
                                icon = Icons.Default.WaterDrop,
                                accent = Color(0xFF0891B2),
                                title = "Hydration & Metabolism",
                                detail = "08:00 & 18:00 · Assists tablet dissolution & clearance",
                            )
                            WellnessTouchpointRow(
                                icon = Icons.Default.Bolt,
                                accent = Color(0xFF059669),
                                title = "Movement & Posture Break",
                                detail = "10:00 · Spinal decompression & circulation boost",
                            )
                            WellnessTouchpointRow(
                                icon = Icons.Default.AutoAwesome,
                                accent = Color(0xFFD97706),
                                title = "Balanced Fuel & Nutrition",
                                detail = "12:00 · GI protection & midday stamina",
                            )
                            WellnessTouchpointRow(
                                icon = Icons.Default.Visibility,
                                accent = Color(0xFF2563EB),
                                title = "20-20-20 Eye Rest",
                                detail = "14:00 · Relaxes ciliary muscles & screen strain",
                            )
                            WellnessTouchpointRow(
                                icon = Icons.Default.DarkMode,
                                accent = Color(0xFF4F46E5),
                                title = "Wind-Down & Sleep Hygiene",
                                detail = "16:00 Breath Reset & 21:30 Overnight Repair",
                            )

                            HorizontalDivider(color = palette.border)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Hear audio chime & sample nudge:",
                                    style = DawaTheme.typography.bodySmall,
                                    color = palette.mutedForeground,
                                )
                                OutlinedButton(
                                    onClick = {
                                        val sample = WELLNESS_PREVIEWS[wellnessPreviewIdx % WELLNESS_PREVIEWS.size]
                                        wellnessPreviewIdx++
                                        val resName = categorySounds[sample.category] ?: "mixkit_uplifting_flute_notification_2317"
                                        if (soundEnabled && resName != "silent" && resName != "default") {
                                            viewModel.soundManager.play(resName, soundVolume)
                                        }
                                        viewModel.showBanner("${sample.title}: ${sample.body}")
                                    },
                                    shape = DawaShapes.pill,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = null,
                                        tint = palette.primary,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Preview Sample", style = DawaTheme.typography.labelMedium)
                                }
                            }
                        }
                    }

                    // 10-Second Diagnostic Test Alarm
                    Surface(
                        shape = DawaShapes.md,
                        color = palette.primary.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.24f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Schedule,
                                        contentDescription = null,
                                        tint = palette.primary,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = "Alarm Diagnostic Tool",
                                        style = DawaTheme.typography.titleSmall,
                                        color = palette.foreground,
                                    )
                                }
                                Text(
                                    text = if (testCountdown != null) {
                                        "Test alarm rings in ${testCountdown}s — lock your device now."
                                    } else {
                                        "Schedule an authoritative native alarm in 10s to verify lock-screen delivery."
                                    },
                                    style = DawaTheme.typography.bodySmall,
                                    color = palette.mutedForeground,
                                )
                            }
                            Button(
                                onClick = {
                                    viewModel.haptics.notify(HapticNotifyType.SUCCESS, view)
                                    viewModel.triggerTenSecondTestAlarm()
                                },
                                enabled = testCountdown == null,
                                shape = DawaShapes.pill,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (testCountdown != null) palette.warning else palette.primary,
                                ),
                            ) {
                                Text(
                                    text = if (testCountdown != null) "Ringing in ${testCountdown}s" else "Test (10s)",
                                    style = DawaTheme.typography.labelMedium,
                                )
                            }
                        }
                    }
                }
            }
        }

        // 5. Notification Sounds & Audio Studio
        item {
            EditorialCard {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            EditorialEyebrow(index = "04", label = "Audio & Chimes", dotColor = Color(0xFF0EA5E9))
                            Text(
                                text = "Notification Sound Studio",
                                style = DawaTheme.typography.headlineSmall,
                                color = palette.foreground,
                            )
                        }
                        TextButton(
                            onClick = {
                                soundEnabled = true
                                categorySounds = SoundPrefsReader.DEFAULTS
                                persistSoundPrefs(true, SoundPrefsReader.DEFAULTS)
                                viewModel.soundManager.stop()
                                activePlayingCategory = null
                                viewModel.showBanner("Restored recommended notification chimes.")
                            },
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Reset", style = DawaTheme.typography.labelMedium)
                        }
                    }

                    // Master Sound Enable
                    Surface(
                        shape = DawaShapes.md,
                        color = palette.secondary.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = if (soundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                                contentDescription = null,
                                tint = if (soundEnabled) palette.primary else palette.mutedForeground,
                                modifier = Modifier.size(22.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Audio Notifications",
                                    style = DawaTheme.typography.titleSmall,
                                    color = palette.foreground,
                                )
                                Text(
                                    text = if (soundEnabled) "Bundled offline Mixkit chimes active" else "All reminder & feedback chimes muted",
                                    style = DawaTheme.typography.bodySmall,
                                    color = palette.mutedForeground,
                                )
                            }
                            Switch(
                                checked = soundEnabled,
                                onCheckedChange = { enabled ->
                                    soundEnabled = enabled
                                    if (!enabled) {
                                        viewModel.soundManager.stop()
                                        activePlayingCategory = null
                                    }
                                    persistSoundPrefs(enabled, categorySounds)
                                },
                                colors = SwitchDefaults.colors(checkedTrackColor = palette.primary),
                            )
                        }
                    }

                    if (soundEnabled) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Preview Volume",
                                    style = DawaTheme.typography.labelMedium,
                                    color = palette.foreground,
                                )
                                Text(
                                    text = "${(soundVolume * 100).toInt()}%",
                                    style = DawaTheme.typography.monoSmall,
                                    color = palette.mutedForeground,
                                )
                            }
                            Slider(
                                value = soundVolume,
                                onValueChange = { soundVolume = it },
                                valueRange = 0.1f..1.0f,
                                colors = SliderDefaults.colors(
                                    thumbColor = palette.primary,
                                    activeTrackColor = palette.primary,
                                ),
                            )
                        }

                        SOUND_CATEGORIES_META.forEach { cat ->
                            val selectedId = categorySounds[cat.key] ?: cat.defaultSoundId
                            SoundCategorySelectorRow(
                                meta = cat,
                                selectedSoundId = selectedId,
                                isPlaying = activePlayingCategory == cat.key,
                                onSelectSound = { newSoundId ->
                                    val updated = categorySounds.toMutableMap().apply { put(cat.key, newSoundId) }
                                    categorySounds = updated
                                    persistSoundPrefs(soundEnabled, updated)
                                    if (newSoundId != "silent" && newSoundId != "default") {
                                        activePlayingCategory = cat.key
                                        viewModel.soundManager.play(newSoundId, soundVolume)
                                    } else {
                                        viewModel.soundManager.stop()
                                        activePlayingCategory = null
                                    }
                                },
                                onTogglePreview = {
                                    if (activePlayingCategory == cat.key) {
                                        viewModel.soundManager.stop()
                                        activePlayingCategory = null
                                    } else if (selectedId != "silent" && selectedId != "default") {
                                        activePlayingCategory = cat.key
                                        viewModel.soundManager.play(selectedId, soundVolume)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }

        // 6. Self-Update Center (GitHub Releases + ABI Splits + SHA-256)
        item {
            EditorialCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            EditorialEyebrow(index = "05", label = "Over-The-Air Updates", dotColor = palette.primary)
                            Text(
                                text = "GitHub Release Updater",
                                style = DawaTheme.typography.headlineSmall,
                                color = palette.foreground,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(DawaShapes.pill)
                                .background(palette.secondary)
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = "v${BuildConfig.VERSION_NAME} · ${viewModel.appUpdater.primaryAbi()}",
                                style = DawaTheme.typography.monoSmall,
                                color = palette.foreground,
                            )
                        }
                    }

                    Text(
                        text = "Verifies SHA-256 checksums and downloads the exact ABI-split APK built for your processor.",
                        style = DawaTheme.typography.bodySmall,
                        color = palette.mutedForeground,
                    )

                    updateState.statusMessage?.let { msg ->
                        Text(
                            text = msg,
                            style = DawaTheme.typography.bodySmall,
                            color = if (updateState.isUpdateAvailable) palette.primary else palette.success,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    updateState.errorMessage?.let { err ->
                        Text(
                            text = err,
                            style = DawaTheme.typography.bodySmall,
                            color = palette.destructive,
                        )
                    }

                    if (updateState.downloadPercent != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            LinearProgressIndicator(
                                progress = { (updateState.downloadPercent ?: 0) / 100f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(DawaShapes.pill),
                                color = palette.primary,
                            )
                            Text(
                                text = "Downloading APK… ${updateState.downloadPercent}%",
                                style = DawaTheme.typography.monoSmall,
                                color = palette.mutedForeground,
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { viewModel.checkForUpdates() },
                            enabled = !updateState.isChecking,
                            shape = DawaShapes.pill,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (updateState.isChecking) "Checking…" else "Check for Updates",
                                style = DawaTheme.typography.labelMedium,
                            )
                        }
                        if (updateState.isUpdateAvailable && updateState.downloadUrl != null) {
                            Button(
                                onClick = { viewModel.downloadAndInstallUpdate() },
                                enabled = updateState.downloadPercent == null || updateState.downloadPercent == 100,
                                shape = DawaShapes.pill,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = if (updateState.readyApkUri != null) "Install Update" else "Download & Install",
                                    style = DawaTheme.typography.labelMedium,
                                )
                            }
                        }
                    }
                }
            }
        }

        // 6b. Firebase Crashlytics & Performance Monitoring Telemetry Card
        item {
            EditorialCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            EditorialEyebrow(index = "06", label = "Observability", dotColor = palette.success)
                            Text(
                                text = "Crashlytics & Performance",
                                style = DawaTheme.typography.headlineSmall,
                                color = palette.foreground,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(DawaShapes.pill)
                                .background(palette.success.copy(alpha = 0.12f))
                                .border(1.dp, palette.success.copy(alpha = 0.28f), DawaShapes.pill)
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = "JVM + NDK ACTIVE",
                                style = DawaTheme.typography.eyebrow,
                                color = palette.success,
                            )
                        }
                    }

                    Text(
                        text = "Monitors Kotlin Compose frames, OkHttp API latency, and Rust JNI native symbols with zero PII.",
                        style = DawaTheme.typography.bodySmall,
                        color = palette.mutedForeground,
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                DawaTelemetry.sendTestNonFatalEvent()
                                viewModel.showBanner("Sent Crashlytics Non-Fatal verification event to Firebase Console.")
                            },
                            shape = DawaShapes.pill,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Send Non-Fatal Ping", style = DawaTheme.typography.labelMedium)
                        }

                        if (BuildConfig.DEBUG) {
                            OutlinedButton(
                                onClick = {
                                    throw RuntimeException("Dawa Lens Crashlytics Verification Test Crash (Debug)")
                                },
                                shape = DawaShapes.pill,
                                border = BorderStroke(1.dp, palette.destructive.copy(alpha = 0.45f)),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = "Test Crash (Debug)",
                                    style = DawaTheme.typography.labelMedium,
                                    color = palette.destructive,
                                )
                            }
                        }
                    }
                }
            }
        }

        // 7. Session / Account Management
        item {
            EditorialCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    EditorialEyebrow(index = "06", label = "Session", dotColor = Color(0xFF6366F1))
                    Text(
                        text = "Account",
                        style = DawaTheme.typography.headlineSmall,
                        color = palette.foreground,
                    )

                    if (isLoggedIn) {
                        Surface(
                            shape = DawaShapes.md,
                            color = palette.secondary.copy(alpha = 0.5f),
                            border = BorderStroke(1.dp, palette.border),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = profile?.name?.takeIf { it.isNotBlank() } ?: "Signed-In User",
                                        style = DawaTheme.typography.titleSmall,
                                        color = palette.foreground,
                                    )
                                    Text(
                                        text = profile?.email ?: "Authenticated with Firebase",
                                        style = DawaTheme.typography.bodySmall,
                                        color = palette.mutedForeground,
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        viewModel.haptics.impact(HapticImpactStyle.MEDIUM, view)
                                        viewModel.signOut { onNavigate("dashboard") }
                                    },
                                    shape = DawaShapes.pill,
                                    border = BorderStroke(1.dp, palette.destructive.copy(alpha = 0.45f)),
                                ) {
                                    Text(
                                        text = "Sign Out",
                                        style = DawaTheme.typography.labelMedium,
                                        color = palette.destructive,
                                    )
                                }
                            }
                        }
                    } else {
                        Button(
                            onClick = { onNavigate("auth") },
                            shape = DawaShapes.pill,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                        ) {
                            Text("Sign In to Dawa Lens", style = DawaTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        // 8. Danger Zone
        item {
            Surface(
                shape = DawaShapes.xl,
                color = palette.destructive.copy(alpha = 0.06f),
                border = BorderStroke(1.dp, palette.destructive.copy(alpha = 0.28f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.destructive.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteForever,
                                contentDescription = null,
                                tint = palette.destructive,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Text(
                            text = "Danger Zone",
                            style = DawaTheme.typography.headlineSmall,
                            color = palette.destructive,
                        )
                    }

                    Text(
                        text = "Deleting your data is permanent. All medications, reminders, dose logs, and profile information stored on this device will be erased.",
                        style = DawaTheme.typography.bodySmall,
                        color = palette.mutedForeground,
                    )

                    Button(
                        onClick = { clearDialogOpen = true },
                        shape = DawaShapes.pill,
                        colors = ButtonDefaults.buttonColors(containerColor = palette.destructive),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp),
                    ) {
                        Text("Clear All Data", style = DawaTheme.typography.labelLarge, color = Color.White)
                    }
                }
            }
        }

        item {
            Text(
                text = "DAWA LENS • SECURE HEALTH DATA",
                style = DawaTheme.typography.eyebrow,
                color = palette.mutedForeground.copy(alpha = 0.45f),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
            )
        }
    }

    if (clearDialogOpen) {
        AlertDialog(
            onDismissRequest = { clearDialogOpen = false },
            title = { Text("Delete All Data", style = DawaTheme.typography.headlineSmall) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "All medications, reminders, dose logs, wellness entries, and profile information will be permanently deleted from this encrypted SQLCipher database. This cannot be undone.",
                        style = DawaTheme.typography.bodyMedium,
                    )
                    Text(
                        text = "• All medications & Med Vault stock\n• All scheduled alarms & dose logs\n• Profile & Family Hub records",
                        style = DawaTheme.typography.bodySmall,
                        color = palette.destructive,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        clearDialogOpen = false
                        viewModel.haptics.notify(HapticNotifyType.WARNING, view)
                        viewModel.clearAllData { onNavigate("welcome") }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.destructive),
                    shape = DawaShapes.pill,
                ) {
                    Text("Yes, Delete Everything", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { clearDialogOpen = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun ProfileSpotlightPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = Color.White,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.11f))
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = DawaTheme.typography.eyebrow.copy(fontSize = 8.5.sp),
            color = Color.White.copy(alpha = 0.62f),
        )
        Text(
            text = value,
            style = DawaTheme.typography.labelMedium,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AdaptiveMoodThemeSection(
    prefs: UserPrefsSnapshot,
    onToggle: (Boolean) -> Unit,
) {
    val palette = DawaTheme.palette
    val moods = remember {
        listOf(
            Triple(1, "Low", Color(0xFFE11D48)),
            Triple(2, "Meh", Color(0xFFD97706)),
            Triple(3, "Okay", Color(0xFF4F46E5)),
            Triple(4, "Good", Color(0xFF059669)),
            Triple(5, "Great", Color(0xFF7C3AED)),
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = palette.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Adaptive Mood Theme",
                    style = DawaTheme.typography.titleSmall,
                    color = palette.foreground,
                )
                Text(
                    text = if (prefs.adaptiveMoodEnabled) {
                        "UI colors adapt to your daily Wellness mood check-in"
                    } else {
                        "Using standard Dawa Lens Clinical Sapphire palette"
                    },
                    style = DawaTheme.typography.bodySmall,
                    color = palette.mutedForeground,
                )
            }
            Switch(
                checked = prefs.adaptiveMoodEnabled,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(checkedTrackColor = palette.primary),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            moods.forEach { (level, label, dotColor) ->
                val isActive = prefs.adaptiveMoodEnabled && prefs.activeMoodLevel == level
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isActive) palette.primary.copy(alpha = 0.12f) else palette.secondary.copy(alpha = 0.5f))
                        .border(
                            1.dp,
                            if (isActive) palette.primary.copy(alpha = 0.45f) else palette.border,
                            RoundedCornerShape(10.dp),
                        )
                        .padding(vertical = 6.dp, horizontal = 4.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(dotColor),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = label,
                        style = DawaTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = if (isActive) palette.primary else palette.mutedForeground,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReliabilityCell(
    title: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val palette = DawaTheme.palette
    Column(
        modifier = modifier
            .clip(DawaShapes.md)
            .background(accent.copy(alpha = 0.08f))
            .border(1.dp, accent.copy(alpha = 0.25f), DawaShapes.md)
            .padding(vertical = 11.dp, horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = title,
            style = DawaTheme.typography.eyebrow.copy(fontSize = 9.sp),
            color = palette.mutedForeground,
        )
        Text(
            text = value,
            style = DawaTheme.typography.labelLarge,
            color = accent,
            maxLines = 1,
        )
    }
}

@Composable
private fun WellnessTouchpointRow(
    icon: ImageVector,
    accent: Color,
    title: String,
    detail: String,
) {
    val palette = DawaTheme.palette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.07f))
            .border(1.dp, accent.copy(alpha = 0.20f), RoundedCornerShape(12.dp))
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = DawaTheme.typography.labelMedium, color = palette.foreground)
            Text(text = detail, style = DawaTheme.typography.bodySmall, color = palette.mutedForeground)
        }
    }
}

@Composable
private fun SoundCategorySelectorRow(
    meta: SoundCategoryMeta,
    selectedSoundId: String,
    isPlaying: Boolean,
    onSelectSound: (String) -> Unit,
    onTogglePreview: () -> Unit,
) {
    val palette = DawaTheme.palette
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = remember(selectedSoundId) {
        SoundPrefsReader.AVAILABLE_SOUNDS.find { it.first == selectedSoundId }?.second ?: "Custom Tone"
    }

    Surface(
        shape = DawaShapes.md,
        color = if (isPlaying) palette.primary.copy(alpha = 0.08f) else palette.secondary.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, if (isPlaying) palette.primary.copy(alpha = 0.45f) else palette.border),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(meta.accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(meta.icon, contentDescription = null, tint = meta.accent, modifier = Modifier.size(17.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = meta.label, style = DawaTheme.typography.titleSmall, color = palette.foreground)
                    Text(
                        text = meta.description,
                        style = DawaTheme.typography.bodySmall,
                        color = palette.mutedForeground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = palette.card,
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expanded = true },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MusicNote,
                                    contentDescription = null,
                                    tint = palette.primary,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = selectedLabel,
                                    style = DawaTheme.typography.labelMedium,
                                    color = palette.foreground,
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.ExpandMore,
                                contentDescription = null,
                                tint = palette.mutedForeground,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                    ) {
                        SoundPrefsReader.AVAILABLE_SOUNDS.forEach { (id, name) ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = name,
                                        fontWeight = if (id == selectedSoundId) FontWeight.SemiBold else FontWeight.Normal,
                                    )
                                },
                                onClick = {
                                    expanded = false
                                    onSelectSound(id)
                                },
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = onTogglePreview,
                    enabled = selectedSoundId != "silent" && selectedSoundId != "default",
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Stop preview" else "Play preview",
                        tint = palette.primary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

private fun calculateAgeFromIso(dob: String?): Int? {
    if (dob.isNullOrBlank()) return null
    return runCatching {
        val clean = dob.take(10)
        val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(clean) ?: return null
        val dobCal = Calendar.getInstance().apply { time = parsed }
        val nowCal = Calendar.getInstance()
        var age = nowCal.get(Calendar.YEAR) - dobCal.get(Calendar.YEAR)
        if (nowCal.get(Calendar.DAY_OF_YEAR) < dobCal.get(Calendar.DAY_OF_YEAR)) {
            age--
        }
        age.takeIf { it in 0..130 }
    }.getOrNull()
}
