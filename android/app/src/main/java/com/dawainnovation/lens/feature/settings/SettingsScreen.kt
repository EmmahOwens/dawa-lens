package com.dawainnovation.lens.feature.settings

import android.Manifest
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import com.dawainnovation.lens.ui.components.DawaDialogTone
import com.dawainnovation.lens.ui.components.DawaEditorialDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import com.dawainnovation.lens.adherence.AdherenceGuardianService
import com.dawainnovation.lens.adherence.NativeAlarmManager
import com.dawainnovation.lens.adherence.OemReliabilityInfo
import com.dawainnovation.lens.adherence.SoundPrefsReader
import com.dawainnovation.lens.core.data.prefs.AppPreferences
import com.dawainnovation.lens.feature.clinical.ProfileBackupAndDeleteSection
import com.dawainnovation.lens.core.data.prefs.UserPrefsSnapshot
import com.dawainnovation.lens.core.data.repository.DawaRepository
import com.dawainnovation.lens.core.util.DeviceCalendarReader
import com.dawainnovation.lens.core.util.HapticImpactStyle
import com.dawainnovation.lens.core.util.HapticNotifyType
import com.dawainnovation.lens.core.util.NativeHapticsManager
import com.dawainnovation.lens.core.util.NativeSoundManager
import com.dawainnovation.lens.core.util.SpecialDayRegion
import com.dawainnovation.lens.ui.components.DropdownOption
import com.dawainnovation.lens.ui.components.EditorialEyebrow
import com.dawainnovation.lens.ui.components.EditorialFilterDropdown
import com.dawainnovation.lens.ui.components.EditorialIconActionButton
import com.dawainnovation.lens.ui.components.EditorialPanelCard
import com.dawainnovation.lens.ui.components.EditorialPillButton
import com.dawainnovation.lens.ui.components.JewelTone
import com.dawainnovation.lens.ui.components.OemNotificationSetupModal
import com.dawainnovation.lens.ui.icons.DawaIcons
import com.dawainnovation.lens.ui.theme.DawaMotion
import com.dawainnovation.lens.ui.theme.DawaShapes
import com.dawainnovation.lens.ui.theme.DawaTheme
import com.dawainnovation.lens.ui.theme.ThemeMode
import com.dawainnovation.lens.ui.theme.rememberReducedMotion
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

private data class SettingsTones(
    val canvas: Color,
    val surface: Color,
    val inset: Color,
    val sapphire: Color,
    val sage: Color,
    val teal: Color,
    val ochre: Color,
    val crimson: Color,
    val slate: Color,
)

@Composable
private fun rememberSettingsTones(): SettingsTones {
    val palette = DawaTheme.palette
    val isDark = palette.isDark
    val hasMood = palette.moodLevel != null
    return remember(isDark, hasMood, palette.background, palette.card, palette.primary) {
        SettingsTones(
            canvas = if (hasMood) palette.background else if (isDark) Color(0xFF0B0D12) else Color(0xFFF3F5F9),
            surface = if (hasMood) palette.card else if (isDark) Color(0xFF171A21) else Color(0xFFFDFEFF),
            inset = if (isDark) Color(0xFF101319) else Color(0xFFEAEEF5),
            sapphire = palette.primary,
            sage = if (isDark) Color(0xFF34D399) else Color(0xFF0F8A65),
            teal = if (isDark) Color(0xFF2DD4BF) else Color(0xFF0E7C86),
            ochre = if (isDark) Color(0xFFFBBF24) else Color(0xFFC97A12),
            crimson = if (isDark) Color(0xFFFB7185) else Color(0xFFC82847),
            slate = if (isDark) Color(0xFF94A3B8) else Color(0xFF475569),
        )
    }
}

@Composable
private fun SettingsGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    accentTint: Color? = null,
    rimOverride: Color? = null,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = DawaTheme.palette
    val isDark = palette.isDark
    val tones = rememberSettingsTones()
    val shape = RoundedCornerShape(cornerRadius)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tones.surface)
            .drawWithCache {
                val rPx = cornerRadius.toPx()
                val cr = CornerRadius(rPx, rPx)
                val rimStroke = 1.25.dp.toPx()
                val halfStroke = rimStroke / 2f
                val rimColors = when {
                    rimOverride != null -> listOf(
                        rimOverride.copy(alpha = 0.48f),
                        rimOverride.copy(alpha = 0.14f),
                        rimOverride.copy(alpha = 0.05f),
                        rimOverride.copy(alpha = 0.14f),
                        rimOverride.copy(alpha = 0.42f),
                    )
                    isDark -> listOf(
                        Color.White.copy(alpha = 0.28f),
                        Color.White.copy(alpha = 0.08f),
                        Color.White.copy(alpha = 0.02f),
                        Color.White.copy(alpha = 0.08f),
                        Color.White.copy(alpha = 0.22f),
                    )
                    else -> listOf(
                        Color.White.copy(alpha = 0.96f),
                        Color(0xFFCBD5E1).copy(alpha = 0.55f),
                        Color(0xFFCBD5E1).copy(alpha = 0.28f),
                        Color(0xFFCBD5E1).copy(alpha = 0.55f),
                        Color.White.copy(alpha = 0.90f),
                    )
                }
                val rimBrush = Brush.verticalGradient(colors = rimColors)
                val cornerBrush = accentTint?.let { tint ->
                    Brush.radialGradient(
                        colors = listOf(
                            tint.copy(alpha = if (isDark) 0.10f else 0.055f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.92f, size.height * 0.06f),
                        radius = size.maxDimension * 0.65f,
                    )
                }
                // Deterministic subtle micro-grain positions
                val grainPoints = ArrayList<Offset>(28)
                var seed = 1337
                for (i in 0 until 28) {
                    seed = (seed * 1103515245 + 12345) and 0x7fffffff
                    val gx = (seed % 1000) / 1000f * size.width
                    seed = (seed * 1103515245 + 12345) and 0x7fffffff
                    val gy = (seed % 1000) / 1000f * size.height
                    grainPoints.add(Offset(gx, gy))
                }
                val grainColor = (if (isDark) Color.White else Color.Black).copy(alpha = if (isDark) 0.025f else 0.015f)

                onDrawBehind {
                    if (cornerBrush != null) {
                        drawRoundRect(brush = cornerBrush, cornerRadius = cr)
                    }
                    grainPoints.forEach { pt ->
                        drawCircle(color = grainColor, radius = 0.9f, center = pt)
                    }
                    drawRoundRect(
                        brush = rimBrush,
                        topLeft = Offset(halfStroke, halfStroke),
                        size = Size(size.width - rimStroke, size.height - rimStroke),
                        cornerRadius = cr,
                        style = Stroke(width = rimStroke),
                    )
                }
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            content = content,
        )
    }
}

@Composable
private fun SettingsInsetWell(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp,
    containerColor: Color? = null,
    borderColor: Color? = null,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = DawaTheme.palette
    val tones = rememberSettingsTones()
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .background(containerColor ?: tones.inset)
            .border(1.dp, borderColor ?: palette.border.copy(alpha = if (palette.isDark) 0.45f else 0.65f), shape),
        contentAlignment = contentAlignment,
        content = content,
    )
}

@Composable
private fun SettingsIconTile(
    icon: ImageVector,
    accent: Color,
    size: Dp = 38.dp,
    iconSize: Dp = 17.dp,
    cornerRadius: Dp = 12.dp,
) {
    val palette = DawaTheme.palette
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(accent.copy(alpha = if (palette.isDark) 0.16f else 0.10f))
            .border(1.dp, accent.copy(alpha = if (palette.isDark) 0.28f else 0.20f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(iconSize),
        )
    }
}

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
        icon = DawaIcons.Pill,
        accent = Color(0xFF0066CC),
    ),
    SoundCategoryMeta(
        key = "hydration",
        label = "Hydration Nudges",
        description = "Morning and evening water intake dissolution prompts",
        defaultSoundId = "mixkit_long_pop_2358",
        icon = DawaIcons.Droplets,
        accent = Color(0xFF0E7C86),
    ),
    SoundCategoryMeta(
        key = "quotes",
        label = "Wellness & Mindful Breaks",
        description = "Posture, eye rest, nutrition, and wind-down wellness touchpoints",
        defaultSoundId = "mixkit_uplifting_flute_notification_2317",
        icon = DawaIcons.Sparkles,
        accent = Color(0xFFC97A12),
    ),
    SoundCategoryMeta(
        key = "taken",
        label = "Dose Taken Confirmation",
        description = "Positive chime when marking a scheduled dose as taken",
        defaultSoundId = "mixkit_positive_notification_951",
        icon = DawaIcons.CheckCircle,
        accent = Color(0xFF0F8A65),
    ),
    SoundCategoryMeta(
        key = "skipped",
        label = "Dose Skipped / Snoozed",
        description = "Subtle acknowledgement when skipping or snoozing a dose",
        defaultSoundId = "mixkit_software_interface_back_2575",
        icon = DawaIcons.SkipForward,
        accent = Color(0xFF64748B),
    ),
    SoundCategoryMeta(
        key = "missed",
        label = "Missed Dose Escalation",
        description = "Alert tone when a scheduled medication window is missed",
        defaultSoundId = "mixkit_urgent_simple_tone_loop_2976",
        icon = DawaIcons.Danger,
        accent = Color(0xFFC82847),
    ),
    SoundCategoryMeta(
        key = "refill",
        label = "Med Vault Low-Stock Alert",
        description = "Refill reminder when pill inventory drops below threshold",
        defaultSoundId = "mixkit_guitar_notification_alert_2320",
        icon = DawaIcons.Package,
        accent = Color(0xFF6366F1),
    ),
)

private val GENTLE_SOUND_PRESET = mapOf(
    "medication" to "mixkit_bell_notification_933",
    "hydration" to "mixkit_long_pop_2358",
    "quotes" to "mixkit_uplifting_flute_notification_2317",
    "taken" to "mixkit_positive_notification_951",
    "skipped" to "silent",
    "missed" to "mixkit_bell_notification_933",
    "refill" to "mixkit_guitar_notification_alert_2320",
)

private data class OemGuideProfile(
    val key: String,
    val label: String,
    val intro: String,
    val steps: List<String>,
)

private val OEM_GUIDE_PROFILES = listOf(
    OemGuideProfile(
        key = "transsion",
        label = "Infinix / Tecno (XOS)",
        intro = "Keep offline dose alarms, hydration alerts, and daily quotes reliable inside XOS:",
        steps = listOf(
            "Allow notifications: Settings > Apps & notifications > Dawa Lens > Notifications — turn on notifications, pop-up, sound, and lock screen.",
            "Enable auto-start: Phone Master > Auto-start management (under Toolbox or App management) — switch Dawa Lens ON.",
            "Turn off battery optimisation: Settings > Apps & notifications > Special app access > Battery optimisation > All apps > Dawa Lens > Don't optimise.",
            "Relax power saving: Settings > Battery (or Power Marathon) — turn off Ultra Power, power saving modes, and options that freeze background apps.",
            "Allow background data: App info > Mobile data & Wi-Fi — enable Background data and Unrestricted data usage if using Data Saver.",
            "Lock in Recents: open Recent Apps and tap the lock icon on Dawa Lens (or pull down to lock). Avoid force-stopping the app.",
        ),
    ),
    OemGuideProfile(
        key = "xiaomi",
        label = "Xiaomi / Redmi (HyperOS)",
        intro = "Prevent MIUI/HyperOS battery savers from delaying scheduled doses:",
        steps = listOf(
            "Set Battery Saver to No restrictions under App info > Dawa Lens.",
            "Enable Autostart inside Security > Permissions > Autostart.",
            "Lock Dawa Lens in Recent Apps using the padlock icon.",
        ),
    ),
    OemGuideProfile(
        key = "samsung",
        label = "Samsung (One UI)",
        intro = "Exclude Dawa Lens from adaptive sleeping apps:",
        steps = listOf(
            "Open Device care > Battery > Background usage limits > Never sleeping apps and add Dawa Lens.",
            "Set App info > Battery to Unrestricted.",
            "Confirm Alarms & reminders permission is allowed.",
        ),
    ),
    OemGuideProfile(
        key = "standard",
        label = "Standard Android",
        intro = "Keep scheduled medication reminders punctual during deep sleep:",
        steps = listOf(
            "Select Unrestricted or No restrictions under App info > Battery.",
            "Verify exact Alarms & reminders permission is enabled.",
            "Keep Dawa Lens notification channels unmuted.",
        ),
    ),
)

private data class WellnessTouchpointItem(
    val key: String,
    val window: String,
    val title: String,
    val detail: String,
    val previewBody: String,
    val category: String,
    val icon: ImageVector,
    val accent: Color,
)

private val WELLNESS_TOUCHPOINTS = listOf(
    WellnessTouchpointItem(
        key = "hydration",
        window = "08:00 & 18:00",
        title = "Hydration & Metabolism",
        detail = "Assists tablet dissolution and kidney clearance twice daily.",
        previewBody = "Drink a full glass of clean water now to assist tablet dissolution and kidney clearance.",
        category = "hydration",
        icon = DawaIcons.Droplets,
        accent = Color(0xFF0E7C86),
    ),
    WellnessTouchpointItem(
        key = "movement",
        window = "10:00",
        title = "Movement & Posture",
        detail = "Spinal decompression and gentle circulation reset mid-morning.",
        previewBody = "Roll your shoulders back and stand for 60 seconds — gentle circulation supports steady absorption.",
        category = "quotes",
        icon = DawaIcons.Bolt,
        accent = Color(0xFF0F8A65),
    ),
    WellnessTouchpointItem(
        key = "nutrition",
        window = "12:00",
        title = "Balanced Nutrition",
        detail = "GI lining protection and steady midday stamina alongside doses.",
        previewBody = "Pair midday medications with balanced whole foods to protect your stomach lining and sustain energy.",
        category = "quotes",
        icon = DawaIcons.Sparkles,
        accent = Color(0xFFC97A12),
    ),
    WellnessTouchpointItem(
        key = "eyerest",
        window = "14:00",
        title = "20-20-20 Eye Rest",
        detail = "Relaxes ciliary eye muscles and eases afternoon screen strain.",
        previewBody = "Look at something 20 feet away for 20 seconds to relax ciliary eye muscles and ease screen fatigue.",
        category = "quotes",
        icon = DawaIcons.Eye,
        accent = Color(0xFF0066CC),
    ),
    WellnessTouchpointItem(
        key = "mindfulness",
        window = "16:00",
        title = "Mindful Breath & Reset",
        detail = "4-7-8 breathing cue and daylight pause to regulate daily stress.",
        previewBody = "Inhale 4s, hold 7s, exhale 8s. Calming cortisol helps stabilize blood pressure alongside your regimen.",
        category = "quotes",
        icon = DawaIcons.Heart,
        accent = Color(0xFF6366F1),
    ),
    WellnessTouchpointItem(
        key = "winddown",
        window = "21:30",
        title = "Wind-Down & Sleep",
        detail = "Gentle screen dimming and overnight cellular recovery cue.",
        previewBody = "Dim bright screens 30 minutes before sleep and confirm your nightly doses are logged.",
        category = "quotes",
        icon = DawaIcons.Moon,
        accent = Color(0xFF475569),
    ),
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    val repository: DawaRepository,
    val prefs: AppPreferences,
    val alarmManager: NativeAlarmManager,
    val soundManager: NativeSoundManager,
    val haptics: NativeHapticsManager,
) : ViewModel() {

    val prefsFlow = repository.prefsFlow
    val todayMoodLevel: StateFlow<Int?> = repository.todayMoodLevel
    val userProfile = repository.userProfile
    val currentUserId = repository.currentUserId
    val reminders = repository.reminders
    val isOnline = repository.isOnline
    val isSyncing = repository.isSyncing
    val pendingOfflineOpsCount = repository.pendingOfflineOpsCount
    val lastSyncError = repository.lastSyncError

    fun syncNow() {
        viewModelScope.launch {
            val ok = repository.manualSyncNow()
            _bannerMessage.value = if (ok) {
                "Cloud vault synced with web & backend."
            } else {
                repository.lastSyncError.value ?: "Sync could not finish. Check your connection."
            }
        }
    }

    private val _reliabilityInfo = MutableStateFlow(alarmManager.getReliabilityInfo())
    val reliabilityInfo: StateFlow<OemReliabilityInfo> = _reliabilityInfo.asStateFlow()

    private val _guardianRunning = MutableStateFlow(AdherenceGuardianService.isRunning)
    val guardianRunning: StateFlow<Boolean> = _guardianRunning.asStateFlow()

    private val _testCountdown = MutableStateFlow<Int?>(null)
    val testCountdown: StateFlow<Int?> = _testCountdown.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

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

    fun setRememberMe(remember: Boolean) {
        viewModelScope.launch {
            prefs.setRememberMe(remember)
            _bannerMessage.value = if (remember) {
                "Account preference saved."
            } else {
                "Remember Account disabled (re-auth preference saved)."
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
}

@Composable
fun SettingsScreen(
    onNavigate: (String) -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val tones = rememberSettingsTones()
    val reducedMotion = rememberReducedMotion()
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val prefs by viewModel.prefsFlow.collectAsStateWithLifecycle()
    val todayMoodLevel by viewModel.todayMoodLevel.collectAsStateWithLifecycle()
    val profile by viewModel.userProfile.collectAsStateWithLifecycle()
    val userId by viewModel.currentUserId.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val pendingOpsCount by viewModel.pendingOfflineOpsCount.collectAsStateWithLifecycle()
    val lastSyncError by viewModel.lastSyncError.collectAsStateWithLifecycle()
    val reliability by viewModel.reliabilityInfo.collectAsStateWithLifecycle()
    val guardianRunning by viewModel.guardianRunning.collectAsStateWithLifecycle()
    val testCountdown by viewModel.testCountdown.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()

    val detectedOemKey = remember(reliability.brand) {
        val b = reliability.brand.lowercase(Locale.ROOT)
        when {
            b.contains("infinix") || b.contains("tecno") || b.contains("itel") -> "transsion"
            b.contains("xiaomi") || b.contains("redmi") || b.contains("poco") -> "xiaomi"
            b.contains("samsung") -> "samsung"
            else -> "standard"
        }
    }
    var selectedOemGuideKey by remember(detectedOemKey) { mutableStateOf(detectedOemKey) }
    var showOemGuide by remember { mutableStateOf(false) }
    var showGuidedOemModal by remember { mutableStateOf(false) }
    var selectedTouchpointKey by remember { mutableStateOf(WELLNESS_TOUCHPOINTS.first().key) }
    var selectedSoundCategoryKey by remember { mutableStateOf(SOUND_CATEGORIES_META.first().key) }
    var soundPresetsMenuOpen by remember { mutableStateOf(false) }
    var clearDialogOpen by remember { mutableStateOf(false) }

    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        scope.launch {
            viewModel.repository.setSpecialDayCalendarSyncEnabled(granted)
        }
    }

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
        scope.launch { viewModel.repository.rescheduleAllPersistedAlarms() }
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
    val guideChevronRotation by animateFloatAsState(
        targetValue = if (showOemGuide) 180f else 0f,
        animationSpec = if (reducedMotion) tween(0) else DawaMotion.editorialTween(220),
        label = "oem_guide_chevron",
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(tones.canvas),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 128.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Editorial Header (single calm hero flow — no redundant image banner)
        item(key = "settings_header", contentType = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                EditorialEyebrow(
                    index = "00",
                    label = "System Preferences",
                    dotColor = tones.sapphire,
                )
                Text(
                    text = buildAnnotatedString {
                        append("Personalize your ")
                        withStyle(
                            SpanStyle(
                                fontFamily = typo.serifAccent.fontFamily,
                                fontStyle = typo.serifAccent.fontStyle,
                                color = palette.mutedForeground,
                            )
                        ) {
                            append("lens.")
                        }
                    },
                    style = typo.displayLarge.copy(
                        fontSize = 34.sp,
                        lineHeight = 38.sp,
                        letterSpacing = (-0.9).sp,
                        color = palette.foreground,
                    ),
                )
                Text(
                    text = "Tailor your profile, visual mood theme, audio chimes, and alarm reliability.",
                    style = typo.bodySmall.copy(color = palette.mutedForeground, lineHeight = 18.sp),
                )
            }
        }

        // Transient feedback banner
        if (bannerMessage != null) {
            item(key = "settings_banner", contentType = "banner") {
                SettingsGlassCard(
                    accentTint = tones.sapphire,
                    rimOverride = tones.sapphire.copy(alpha = 0.55f),
                    cornerRadius = 18.dp,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    modifier = Modifier.clickable { viewModel.dismissBanner() },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = DawaIcons.CheckCircle,
                            contentDescription = null,
                            tint = tones.sapphire,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = bannerMessage.orEmpty(),
                            style = typo.bodySmall,
                            color = palette.foreground,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // Luminous Clinical Sapphire Profile Spotlight Card
        item(key = "settings_profile_hero", contentType = "profile_hero") {
            EditorialPanelCard(
                tone = JewelTone.ADAPTIVE_HERO,
                cornerRadius = 26.dp,
            ) {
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
                                imageVector = DawaIcons.User,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ACTIVE HEALTH PROFILE",
                                style = typo.monoEyebrow.copy(fontSize = 9.sp, color = Color(0xFFBAE6FD)),
                            )
                            Text(
                                text = profile?.name?.takeIf { it.isNotBlank() } ?: "Anonymous User",
                                style = typo.headlineMedium.copy(color = Color.White),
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
                                    style = typo.monoSmall.copy(color = Color.White.copy(alpha = 0.78f)),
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
                                            style = typo.labelSmall.copy(color = Color(0xFFE0F2FE)),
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
                                "female" -> "Female · Nyabo"
                                "male" -> "Male · Ssebo"
                                else -> "Not set"
                            },
                            modifier = Modifier.weight(1f),
                        )
                        ProfileSpotlightPill(
                            label = "ACCOUNT",
                            value = if (isLoggedIn) "Cloud Synced" else "Guest",
                            valueColor = if (isLoggedIn) Color(0xFFA7F3D0) else Color.White,
                            modifier = Modifier.weight(1f),
                        )
                        ProfileSpotlightPill(
                            label = "GUARDIAN",
                            value = if (guardianRunning) "Active" else "Standby",
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // 01 / Appearance & Theme (single cohesive dropdown replaces duplicate switch + rail)
        item(key = "settings_appearance", contentType = "section_card") {
            SettingsGlassCard(accentTint = tones.ochre) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        EditorialEyebrow(index = "01", label = "Appearance", dotColor = tones.sapphire)
                        Text(
                            text = "Theme & Mood Palette",
                            style = typo.headlineSmall,
                            color = palette.foreground,
                        )
                    }

                    val themeOptions = remember(tones) {
                        listOf(
                            DropdownOption("LIGHT", "Light Mode", dotColor = tones.ochre),
                            DropdownOption("DARK", "Dark Mode", dotColor = tones.slate),
                            DropdownOption("SYSTEM", "Match System", dotColor = tones.sapphire),
                        )
                    }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            SettingsIconTile(
                                icon = if (palette.isDark) DawaIcons.Moon else DawaIcons.Sun,
                                accent = tones.ochre,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Theme Mode",
                                    style = typo.titleSmall,
                                    color = palette.foreground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "Surface brightness preference",
                                    style = typo.bodySmall,
                                    color = palette.mutedForeground,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        EditorialFilterDropdown(
                            options = themeOptions,
                            selected = prefs.themeMode.name,
                            onSelect = { key ->
                                viewModel.haptics.selection(view)
                                viewModel.setThemeMode(ThemeMode.valueOf(key))
                            },
                            prefixLabel = null,
                            leadingIcon = if (palette.isDark) DawaIcons.Moon else DawaIcons.Sun,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    HorizontalDivider(color = palette.border.copy(alpha = 0.65f))

                    AdaptiveMoodThemeSection(
                        prefs = prefs,
                        activeMoodLevel = todayMoodLevel,
                        tones = tones,
                        onToggle = { enabled ->
                            viewModel.haptics.selection(view)
                            viewModel.setAdaptiveMood(enabled)
                        },
                    )
                }
            }
        }

        // 02 / Reliability Telemetry, OEM Setup Dropdown & Wellness Touchpoints Dropdown
        item(key = "settings_reliability", contentType = "section_card") {
            SettingsGlassCard(accentTint = tones.sapphire) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        EditorialEyebrow(
                            index = "02",
                            label = "Reliability Telemetry",
                            dotColor = tones.sapphire,
                        )
                        Text(
                            text = "Notification & Reliability Center",
                            style = typo.headlineSmall,
                            color = palette.foreground,
                        )
                        Text(
                            text = "Keep alarms punctual when Dawa Lens is closed, locked, or offline.",
                            style = typo.bodySmall,
                            color = palette.mutedForeground,
                        )
                    }

                    // Calm recessed 2x2 tabular telemetry grid with status dots
                    SettingsInsetWell(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 18.dp,
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.fillMaxWidth()) {
                                ReliabilityTelemetryCell(
                                    title = "EXACT ALARMS",
                                    value = if (reliability.canExactAlarms) "Exact Timing" else "Approximate",
                                    dotColor = if (reliability.canExactAlarms) tones.sage else tones.ochre,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable {
                                            if (!reliability.canExactAlarms) {
                                                viewModel.alarmManager.openExactAlarmSettings()
                                            }
                                        },
                                )
                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .height(56.dp)
                                        .background(palette.border.copy(alpha = 0.6f)),
                                )
                                ReliabilityTelemetryCell(
                                    title = "BATTERY DOZE",
                                    value = if (reliability.batteryOptimizationExempt) "Unrestricted" else "Optimized",
                                    dotColor = if (reliability.batteryOptimizationExempt) tones.teal else tones.ochre,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { viewModel.alarmManager.requestBatteryOptimizationExemption() },
                                )
                            }
                            HorizontalDivider(color = palette.border.copy(alpha = 0.6f))
                            Row(modifier = Modifier.fillMaxWidth()) {
                                ReliabilityTelemetryCell(
                                    title = "GUARDIAN MODE",
                                    value = if (guardianRunning) "Active" else "Always On",
                                    dotColor = tones.sapphire,
                                    modifier = Modifier.weight(1f),
                                )
                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .height(56.dp)
                                        .background(palette.border.copy(alpha = 0.6f)),
                                )
                                ReliabilityTelemetryCell(
                                    title = "OFFLINE ENGINE",
                                    value = "Authoritative",
                                    dotColor = Color(0xFF6366F1),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    // Full-Screen Alarm Permission (Android 14+ / API 34+)
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        val canFsi = viewModel.alarmManager.canUseFullScreenIntent()
                        OutlinedButton(
                            onClick = { viewModel.alarmManager.openFullScreenIntentSettings() },
                            shape = DawaShapes.pill,
                            border = BorderStroke(
                                1.dp,
                                if (canFsi) tones.sage.copy(alpha = 0.4f) else tones.ochre.copy(alpha = 0.45f),
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp),
                        ) {
                            Text(
                                text = if (canFsi) "Full-Screen Alerts: Allowed" else "Allow Full-Screen Lock-Screen Alerts",
                                style = typo.labelMedium,
                                color = if (canFsi) tones.sage else tones.ochre,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    // Battery & Auto-Start Action Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.alarmManager.requestBatteryOptimizationExemption() },
                            shape = DawaShapes.pill,
                            border = BorderStroke(
                                1.dp,
                                if (reliability.batteryOptimizationExempt) tones.sage.copy(alpha = 0.4f) else tones.ochre.copy(alpha = 0.45f),
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp),
                        ) {
                            Text(
                                text = if (reliability.batteryOptimizationExempt) "Battery: Unrestricted" else "Unrestrict Battery",
                                style = typo.labelMedium,
                                color = if (reliability.batteryOptimizationExempt) tones.sage else tones.ochre,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        EditorialIconActionButton(
                            icon = DawaIcons.ExternalLink,
                            contentDescription = "Open Auto-Start Settings",
                            onClick = { viewModel.alarmManager.openAutostartSettings() },
                            size = 42.dp,
                            iconSize = 18.dp,
                            containerColor = tones.inset,
                            contentColor = tones.ochre,
                            borderColor = tones.ochre.copy(alpha = 0.4f),
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            viewModel.refreshReliability()
                            showGuidedOemModal = true
                        },
                        shape = DawaShapes.pill,
                        border = BorderStroke(1.dp, tones.sapphire.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp),
                    ) {
                        Text(
                            text = "Guided 6-Step Notification Setup",
                            style = typo.labelMedium,
                            color = tones.sapphire,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    // OEM Setup Guide Dropdown + Collapsible Instructions
                    val oemOptions = remember {
                        OEM_GUIDE_PROFILES.map {
                            DropdownOption(value = it.key, label = it.label)
                        }
                    }
                    val activeOemGuide = remember(selectedOemGuideKey) {
                        OEM_GUIDE_PROFILES.find { it.key == selectedOemGuideKey } ?: OEM_GUIDE_PROFILES.last()
                    }
                    SettingsInsetWell(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 18.dp,
                        contentAlignment = Alignment.TopStart,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(13.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    EditorialFilterDropdown(
                                        options = oemOptions,
                                        selected = selectedOemGuideKey,
                                        onSelect = {
                                            selectedOemGuideKey = it
                                            showOemGuide = true
                                        },
                                        prefixLabel = "Guide",
                                        leadingIcon = DawaIcons.Smartphone,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                SettingsInsetWell(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clickable { showOemGuide = !showOemGuide },
                                    cornerRadius = 19.dp,
                                    containerColor = tones.surface,
                                ) {
                                    Icon(
                                        imageVector = DawaIcons.ChevronDown,
                                        contentDescription = "Toggle OEM guide",
                                        tint = palette.mutedForeground,
                                        modifier = Modifier
                                            .size(16.dp)
                                            .graphicsLayer { rotationZ = guideChevronRotation },
                                    )
                                }
                            }

                            AnimatedVisibility(visible = showOemGuide) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    HorizontalDivider(color = palette.border.copy(alpha = 0.6f))
                                    Text(
                                        text = activeOemGuide.intro,
                                        style = typo.labelMedium,
                                        color = palette.foreground,
                                    )
                                    activeOemGuide.steps.forEachIndexed { idx, step ->
                                        Text(
                                            text = "${idx + 1}. $step",
                                            style = typo.bodySmall.copy(lineHeight = 17.sp),
                                            color = palette.mutedForeground,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Daily Wellness Touchpoints — Dropdown Previewer
                    val touchpointOptions = remember {
                        WELLNESS_TOUCHPOINTS.map { tp ->
                            DropdownOption(
                                value = tp.key,
                                label = "${tp.window} · ${tp.title}",
                                dotColor = tp.accent,
                            )
                        }
                    }
                    val activeTouchpoint = remember(selectedTouchpointKey) {
                        WELLNESS_TOUCHPOINTS.find { it.key == selectedTouchpointKey } ?: WELLNESS_TOUCHPOINTS.first()
                    }
                    SettingsInsetWell(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 18.dp,
                        contentAlignment = Alignment.TopStart,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(13.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = DawaIcons.Heart,
                                        contentDescription = null,
                                        tint = tones.crimson,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = "Daily Wellness Reminders",
                                        style = typo.titleSmall,
                                        color = palette.foreground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    text = "7 TOUCHPOINTS",
                                    style = typo.monoEyebrow.copy(fontSize = 8.5.sp, color = tones.sage),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    EditorialFilterDropdown(
                                        options = touchpointOptions,
                                        selected = selectedTouchpointKey,
                                        onSelect = { selectedTouchpointKey = it },
                                        prefixLabel = null,
                                        leadingIcon = activeTouchpoint.icon,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                EditorialIconActionButton(
                                    icon = DawaIcons.Play,
                                    contentDescription = "Preview wellness touchpoint",
                                    onClick = {
                                        val resName = categorySounds[activeTouchpoint.category]
                                            ?: "mixkit_uplifting_flute_notification_2317"
                                        if (soundEnabled && resName != "silent" && resName != "default") {
                                            viewModel.soundManager.play(resName, soundVolume)
                                        }
                                        viewModel.showBanner("${activeTouchpoint.title}: ${activeTouchpoint.previewBody}")
                                    },
                                    size = 40.dp,
                                    iconSize = 16.dp,
                                    containerColor = activeTouchpoint.accent.copy(alpha = 0.12f),
                                    contentColor = activeTouchpoint.accent,
                                    borderColor = activeTouchpoint.accent.copy(alpha = 0.30f),
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                SettingsIconTile(
                                    icon = activeTouchpoint.icon,
                                    accent = activeTouchpoint.accent,
                                    size = 30.dp,
                                    iconSize = 14.dp,
                                    cornerRadius = 9.dp,
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text(
                                        text = "${activeTouchpoint.window} · ${activeTouchpoint.title}",
                                        style = typo.labelMedium,
                                        color = palette.foreground,
                                    )
                                    Text(
                                        text = activeTouchpoint.detail,
                                        style = typo.bodySmall.copy(lineHeight = 16.sp),
                                        color = palette.mutedForeground,
                                    )
                                }
                            }
                        }
                    }

                    // 10-Second Diagnostic Test Alarm
                    SettingsInsetWell(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 18.dp,
                        containerColor = tones.sapphire.copy(alpha = if (palette.isDark) 0.12f else 0.07f),
                        borderColor = tones.sapphire.copy(alpha = 0.24f),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = DawaIcons.Clock,
                                        contentDescription = null,
                                        tint = tones.sapphire,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = "Alarm Diagnostic Tool",
                                        style = typo.titleSmall,
                                        color = palette.foreground,
                                    )
                                }
                                Text(
                                    text = if (testCountdown != null) {
                                        "Test alarm rings in ${testCountdown}s — lock your device now."
                                    } else {
                                        "Schedule a native alarm in 10s to verify lock-screen delivery."
                                    },
                                    style = typo.bodySmall,
                                    color = palette.mutedForeground,
                                )
                            }
                            if (testCountdown != null) {
                                Surface(
                                    shape = DawaShapes.pill,
                                    color = tones.ochre.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, tones.ochre.copy(alpha = 0.35f)),
                                ) {
                                    Text(
                                        text = "${testCountdown}s",
                                        style = typo.monoSmall,
                                        color = tones.ochre,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                    )
                                }
                            } else {
                                EditorialPillButton(
                                    text = "Test 10s",
                                    onClick = {
                                        viewModel.haptics.notify(HapticNotifyType.SUCCESS, view)
                                        viewModel.triggerTenSecondTestAlarm()
                                    },
                                    containerColor = tones.sapphire,
                                    contentColor = Color.White,
                                    trailingChip = {
                                        Icon(
                                            imageVector = DawaIcons.Bell,
                                            contentDescription = null,
                                            tint = tones.sapphire,
                                            modifier = Modifier.size(13.dp),
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Special Days, Birthdays & Local Calendar Sync
        item(key = "settings_special_days", contentType = "section_card") {
            SettingsGlassCard(accentTint = tones.ochre) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f).padding(end = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            EditorialEyebrow(
                                label = "Special Days & Calendar",
                                dotColor = tones.ochre,
                            )
                            Text(
                                text = "Holiday & Birthday Wishes",
                                style = typo.titleSmall,
                                color = palette.foreground,
                            )
                        }
                        Switch(
                            checked = prefs.specialDayGreetingsEnabled,
                            onCheckedChange = { enabled ->
                                viewModel.haptics.selection(view)
                                scope.launch { viewModel.repository.setSpecialDayGreetingsEnabled(enabled) }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = tones.ochre,
                            ),
                        )
                    }

                    Text(
                        text = "Personalize your dashboard greeting and morning wellness quote for birthdays (from your profile and Family Hub), major holidays, and pre-holiday refill alerts.",
                        style = typo.bodySmall,
                        color = palette.mutedForeground,
                    )

                    EditorialFilterDropdown(
                        options = SpecialDayRegion.entries.map {
                            DropdownOption(value = it.code, label = it.label)
                        },
                        selected = prefs.specialDayRegion,
                        onSelect = { regionCode ->
                            viewModel.haptics.selection(view)
                            scope.launch { viewModel.repository.setSpecialDayRegion(regionCode) }
                        },
                        prefixLabel = "Region",
                        leadingIcon = DawaIcons.Calendar,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    HorizontalDivider(color = palette.border.copy(alpha = 0.55f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f).padding(end = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "Sync Device Calendar",
                                style = typo.body.copy(fontWeight = FontWeight.Medium),
                                color = palette.foreground,
                            )
                            Text(
                                text = "Reads holiday & all-day events strictly on-device. Nothing is uploaded.",
                                style = typo.bodySmall,
                                color = palette.mutedForeground,
                            )
                        }
                        Switch(
                            checked = prefs.specialDayCalendarSyncEnabled && DeviceCalendarReader.hasCalendarPermission(context),
                            onCheckedChange = { checked ->
                                viewModel.haptics.selection(view)
                                if (checked) {
                                    if (DeviceCalendarReader.hasCalendarPermission(context)) {
                                        scope.launch { viewModel.repository.setSpecialDayCalendarSyncEnabled(true) }
                                    } else {
                                        calendarPermissionLauncher.launch(Manifest.permission.READ_CALENDAR)
                                    }
                                } else {
                                    scope.launch { viewModel.repository.setSpecialDayCalendarSyncEnabled(false) }
                                }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = tones.sage,
                            ),
                        )
                    }
                }
            }
        }

        // 03 / Notification Sound Studio with Presets Dropdown & Dual Filter Dropdowns
        item(key = "settings_sound_studio", contentType = "section_card") {
            SettingsGlassCard(accentTint = tones.teal) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f).padding(end = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            EditorialEyebrow(index = "03", label = "Audio & Chimes", dotColor = tones.teal)
                            Text(
                                text = "Notification Sound Studio",
                                style = typo.headlineSmall,
                                color = palette.foreground,
                            )
                        }

                        Box {
                            Surface(
                                shape = DawaShapes.pill,
                                color = tones.inset,
                                border = BorderStroke(1.dp, palette.border.copy(alpha = 0.75f)),
                                modifier = Modifier
                                    .height(38.dp)
                                    .clip(DawaShapes.pill)
                                    .clickable { soundPresetsMenuOpen = true },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 13.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = DawaIcons.Sliders,
                                        contentDescription = null,
                                        tint = tones.sapphire,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = "Presets",
                                        style = typo.labelMedium,
                                        color = palette.foreground,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                    Icon(
                                        imageVector = DawaIcons.ChevronDown,
                                        contentDescription = null,
                                        tint = palette.mutedForeground,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }

                            DropdownMenu(
                                expanded = soundPresetsMenuOpen,
                                onDismissRequest = { soundPresetsMenuOpen = false },
                                containerColor = palette.card,
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Recommended Clinical", style = typo.bodySmall) },
                                    leadingIcon = {
                                        Icon(DawaIcons.Bell, null, tint = tones.sapphire, modifier = Modifier.size(16.dp))
                                    },
                                    onClick = {
                                        soundPresetsMenuOpen = false
                                        soundEnabled = true
                                        categorySounds = SoundPrefsReader.DEFAULTS
                                        persistSoundPrefs(true, SoundPrefsReader.DEFAULTS)
                                        viewModel.soundManager.stop()
                                        activePlayingCategory = null
                                        viewModel.showBanner("Restored recommended clinical chimes.")
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Gentle & Minimal", style = typo.bodySmall) },
                                    leadingIcon = {
                                        Icon(DawaIcons.Sparkles, null, tint = tones.sage, modifier = Modifier.size(16.dp))
                                    },
                                    onClick = {
                                        soundPresetsMenuOpen = false
                                        soundEnabled = true
                                        categorySounds = GENTLE_SOUND_PRESET
                                        persistSoundPrefs(true, GENTLE_SOUND_PRESET)
                                        viewModel.soundManager.stop()
                                        activePlayingCategory = null
                                        viewModel.showBanner("Applied Gentle & Minimal chime profile.")
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Mute All Alerts", style = typo.bodySmall) },
                                    leadingIcon = {
                                        Icon(DawaIcons.BellOff, null, tint = palette.mutedForeground, modifier = Modifier.size(16.dp))
                                    },
                                    onClick = {
                                        soundPresetsMenuOpen = false
                                        soundEnabled = false
                                        viewModel.soundManager.stop()
                                        activePlayingCategory = null
                                        persistSoundPrefs(false, categorySounds)
                                        viewModel.showBanner("All notification sounds muted.")
                                    },
                                )
                                HorizontalDivider(color = palette.border.copy(alpha = 0.5f))
                                DropdownMenuItem(
                                    text = { Text("Reset to Defaults", style = typo.bodySmall) },
                                    leadingIcon = {
                                        Icon(DawaIcons.RefreshCw, null, tint = palette.mutedForeground, modifier = Modifier.size(16.dp))
                                    },
                                    onClick = {
                                        soundPresetsMenuOpen = false
                                        soundEnabled = true
                                        categorySounds = SoundPrefsReader.DEFAULTS
                                        persistSoundPrefs(true, SoundPrefsReader.DEFAULTS)
                                        viewModel.soundManager.stop()
                                        activePlayingCategory = null
                                        viewModel.showBanner("Restored recommended notification chimes.")
                                    },
                                )
                            }
                        }
                    }

                    // Master Sound Enable Tray
                    SettingsInsetWell(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 18.dp,
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                SettingsIconTile(
                                    icon = if (soundEnabled) DawaIcons.VolumeUp else DawaIcons.VolumeOff,
                                    accent = if (soundEnabled) tones.sapphire else tones.slate,
                                    size = 36.dp,
                                    iconSize = 16.dp,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Audio Notifications",
                                        style = typo.titleSmall,
                                        color = palette.foreground,
                                    )
                                    Text(
                                        text = if (soundEnabled) "Bundled offline chimes active" else "All reminder chimes muted",
                                        style = typo.bodySmall,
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
                                    colors = SwitchDefaults.colors(checkedTrackColor = tones.sapphire),
                                )
                            }

                            AnimatedVisibility(visible = soundEnabled) {
                                Column {
                                    HorizontalDivider(color = palette.border.copy(alpha = 0.55f))
                                    Column(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = "PREVIEW VOLUME",
                                                style = typo.monoEyebrow.copy(fontSize = 9.sp, color = palette.mutedForeground),
                                            )
                                            Text(
                                                text = "${(soundVolume * 100).toInt()}%",
                                                style = typo.monoSmall.copy(color = palette.foreground),
                                            )
                                        }
                                        Slider(
                                            value = soundVolume,
                                            onValueChange = { soundVolume = it },
                                            valueRange = 0.1f..1.0f,
                                            colors = SliderDefaults.colors(
                                                thumbColor = tones.sapphire,
                                                activeTrackColor = tones.sapphire,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (soundEnabled) {
                        val categoryOptions = remember(categorySounds) {
                            SOUND_CATEGORIES_META.map { cat ->
                                val sId = categorySounds[cat.key] ?: cat.defaultSoundId
                                val sName = SoundPrefsReader.AVAILABLE_SOUNDS.find { it.first == sId }?.second ?: "Custom"
                                DropdownOption(
                                    value = cat.key,
                                    label = "${cat.label} · $sName",
                                    dotColor = cat.accent,
                                )
                            }
                        }
                        EditorialFilterDropdown(
                            options = categoryOptions,
                            selected = selectedSoundCategoryKey,
                            onSelect = { newKey -> selectedSoundCategoryKey = newKey },
                            prefixLabel = "Alert",
                            leadingIcon = DawaIcons.Bell,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        val activeCat = SOUND_CATEGORIES_META.find { it.key == selectedSoundCategoryKey }
                            ?: SOUND_CATEGORIES_META.first()
                        val selectedId = categorySounds[activeCat.key] ?: activeCat.defaultSoundId
                        SoundCategoryDropdownCard(
                            meta = activeCat,
                            selectedSoundId = selectedId,
                            isPlaying = activePlayingCategory == activeCat.key,
                            onSelectSound = { newSoundId ->
                                val updated = categorySounds.toMutableMap().apply { put(activeCat.key, newSoundId) }
                                categorySounds = updated
                                persistSoundPrefs(soundEnabled, updated)
                                if (newSoundId != "silent" && newSoundId != "default") {
                                    activePlayingCategory = activeCat.key
                                    viewModel.soundManager.play(newSoundId, soundVolume)
                                } else {
                                    viewModel.soundManager.stop()
                                    activePlayingCategory = null
                                }
                            },
                            onTogglePreview = {
                                if (activePlayingCategory == activeCat.key) {
                                    viewModel.soundManager.stop()
                                    activePlayingCategory = null
                                } else if (selectedId != "silent" && selectedId != "default") {
                                    activePlayingCategory = activeCat.key
                                    viewModel.soundManager.play(selectedId, soundVolume)
                                }
                            },
                        )

                        HorizontalDivider(color = palette.border.copy(alpha = 0.55f))

                        // Default Snooze Duration
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Default Snooze Duration",
                                style = typo.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.foreground,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                listOf(5, 10, 15, 30, 60).forEach { mins ->
                                    val sel = prefs.defaultSnoozeMinutes == mins
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(36.dp)
                                            .clip(DawaShapes.pill)
                                            .clickable {
                                                scope.launch { viewModel.prefs.setDefaultSnoozeMinutes(mins) }
                                            },
                                        shape = DawaShapes.pill,
                                        color = if (sel) palette.primary else palette.secondary.copy(alpha = 0.6f),
                                        border = BorderStroke(1.dp, if (sel) palette.primary else palette.border.copy(alpha = 0.6f)),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "${mins}m",
                                                style = typo.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = if (sel) Color.White else palette.mutedForeground,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Quiet Hours
                        SettingsInsetWell(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(
                                            text = "Quiet Hours",
                                            style = typo.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = palette.foreground,
                                        )
                                        Text(
                                            text = "${prefs.quietHoursStart} – ${prefs.quietHoursEnd} · Silences wellness & quotes",
                                            style = typo.caption.copy(color = palette.mutedForeground, fontSize = 11.sp),
                                        )
                                    }
                                    Switch(
                                        checked = prefs.quietHoursEnabled,
                                        onCheckedChange = { enabled ->
                                            scope.launch {
                                                viewModel.prefs.setQuietHours(
                                                    enabled = enabled,
                                                    start = prefs.quietHoursStart,
                                                    end = prefs.quietHoursEnd,
                                                    allowCriticalMeds = prefs.quietHoursAllowCriticalMeds,
                                                )
                                            }
                                        },
                                    )
                                }
                                if (prefs.quietHoursEnabled) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        listOf("21:00" to "06:00", "22:00" to "07:00", "23:00" to "07:00").forEach { (st, en) ->
                                            val sel = prefs.quietHoursStart == st && prefs.quietHoursEnd == en
                                            Surface(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(34.dp)
                                                    .clip(DawaShapes.pill)
                                                    .clickable {
                                                        scope.launch {
                                                            viewModel.prefs.setQuietHours(
                                                                enabled = true,
                                                                start = st,
                                                                end = en,
                                                                allowCriticalMeds = prefs.quietHoursAllowCriticalMeds,
                                                            )
                                                        }
                                                    },
                                                shape = DawaShapes.pill,
                                                color = if (sel) palette.primary.copy(alpha = 0.14f) else palette.card,
                                                border = BorderStroke(1.dp, if (sel) palette.primary else palette.border.copy(alpha = 0.6f)),
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Text(
                                                        text = "$st–$en",
                                                        style = typo.caption.copy(
                                                            fontSize = 10.5.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            color = if (sel) palette.primary else palette.mutedForeground,
                                                        ),
                                                        maxLines = 1,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "Allow critical medication alarms",
                                            style = typo.caption.copy(color = palette.foreground, fontSize = 12.sp),
                                            modifier = Modifier.weight(1f),
                                        )
                                        Switch(
                                            checked = prefs.quietHoursAllowCriticalMeds,
                                            onCheckedChange = { allow ->
                                                scope.launch {
                                                    viewModel.prefs.setQuietHours(
                                                        enabled = true,
                                                        start = prefs.quietHoursStart,
                                                        end = prefs.quietHoursEnd,
                                                        allowCriticalMeds = allow,
                                                    )
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 04 / Session, Cloud Sync & Account
        item(key = "settings_account_sync", contentType = "section_card") {
            SettingsGlassCard(accentTint = Color(0xFF6366F1)) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        EditorialEyebrow(index = "04", label = "Session & Sync", dotColor = Color(0xFF6366F1))
                        Text(
                            text = "Account",
                            style = typo.headlineSmall,
                            color = palette.foreground,
                        )
                    }

                    if (isLoggedIn) {
                        SettingsInsetWell(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = 18.dp,
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = profile?.name?.takeIf { it.isNotBlank() } ?: "Signed-In User",
                                            style = typo.titleSmall,
                                            color = palette.foreground,
                                        )
                                        Text(
                                            text = profile?.email ?: "Authenticated with Firebase",
                                            style = typo.bodySmall,
                                            color = palette.mutedForeground,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    EditorialIconActionButton(
                                        icon = DawaIcons.LogOut,
                                        contentDescription = "Sign Out",
                                        onClick = {
                                            viewModel.haptics.impact(HapticImpactStyle.MEDIUM, view)
                                            viewModel.signOut { onNavigate("dashboard") }
                                        },
                                        size = 40.dp,
                                        iconSize = 17.dp,
                                        containerColor = tones.crimson.copy(alpha = 0.10f),
                                        contentColor = tones.crimson,
                                        borderColor = tones.crimson.copy(alpha = 0.30f),
                                    )
                                }

                                HorizontalDivider(color = palette.border.copy(alpha = 0.55f))

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(7.dp)
                                                        .clip(CircleShape)
                                                        .background(if (isOnline) tones.sage else tones.ochre),
                                                )
                                                Text(
                                                    text = "Cloud Sync · ${if (isOnline) "Online" else "Offline"}",
                                                    style = typo.titleSmall,
                                                    color = palette.foreground,
                                                )
                                            }
                                            Text(
                                                text = buildString {
                                                    append(
                                                        prefs.lastSyncTimestamp?.take(16)?.replace("T", " ")
                                                            ?.let { "Last sync: $it UTC" }
                                                            ?: "Waiting for first sync"
                                                    )
                                                    if (pendingOpsCount > 0) append(" · $pendingOpsCount pending")
                                                },
                                                style = typo.bodySmall,
                                                color = palette.mutedForeground,
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = { viewModel.syncNow() },
                                            enabled = isOnline && !isSyncing,
                                            shape = DawaShapes.pill,
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                            modifier = Modifier.height(36.dp),
                                        ) {
                                            Text(
                                                text = if (isSyncing) "Syncing…" else "Sync Now",
                                                style = typo.labelMedium,
                                                maxLines = 1,
                                                softWrap = false,
                                            )
                                        }
                                    }
                                    if (lastSyncError != null) {
                                        Text(
                                            text = lastSyncError.orEmpty(),
                                            style = typo.bodySmall,
                                            color = tones.crimson,
                                        )
                                    }
                                }

                                HorizontalDivider(color = palette.border.copy(alpha = 0.55f))

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    SettingsIconTile(
                                        icon = DawaIcons.Lock,
                                        accent = tones.sapphire,
                                        size = 36.dp,
                                        iconSize = 16.dp,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Remember Account",
                                            style = typo.titleSmall,
                                            color = palette.foreground,
                                        )
                                        Text(
                                            text = "Stay signed in across app restarts",
                                            style = typo.bodySmall,
                                            color = palette.mutedForeground,
                                        )
                                    }
                                    Switch(
                                        checked = prefs.rememberMe,
                                        onCheckedChange = {
                                            viewModel.haptics.selection(view)
                                            viewModel.setRememberMe(it)
                                        },
                                        colors = SwitchDefaults.colors(checkedTrackColor = tones.sapphire),
                                    )
                                }
                            }
                        }
                    } else {
                        EditorialPillButton(
                            text = "Sign In to Dawa Lens",
                            onClick = { onNavigate("auth") },
                            containerColor = tones.sapphire,
                            contentColor = Color.White,
                            trailingChip = {
                                Icon(
                                    imageVector = DawaIcons.ArrowRight,
                                    contentDescription = null,
                                    tint = tones.sapphire,
                                    modifier = Modifier.size(14.dp),
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        // Danger Zone — Quiet Crimson-Rimmed Refractive Card
        item(key = "settings_danger_zone", contentType = "danger_zone") {
            SettingsGlassCard(
                accentTint = tones.crimson,
                rimOverride = tones.crimson,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SettingsIconTile(
                            icon = DawaIcons.Delete,
                            accent = tones.crimson,
                            size = 40.dp,
                            iconSize = 18.dp,
                        )
                        Column {
                            Text(
                                text = "IRREVERSIBLE ACTION",
                                style = typo.monoEyebrow.copy(fontSize = 8.5.sp, color = tones.crimson),
                            )
                            Text(
                                text = "Danger Zone",
                                style = typo.headlineSmall,
                                color = tones.crimson,
                            )
                        }
                    }

                    Text(
                        text = "Deleting your data is permanent. All medications, reminders, dose logs, and profile information stored on this device will be erased.",
                        style = typo.bodySmall.copy(lineHeight = 18.sp),
                        color = palette.mutedForeground,
                    )

                    Button(
                        onClick = { clearDialogOpen = true },
                        shape = DawaShapes.pill,
                        colors = ButtonDefaults.buttonColors(containerColor = tones.crimson),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp),
                    ) {
                        Text("Clear All Data", style = typo.labelLarge, color = Color.White)
                    }
                }
            }
        }

        // Phase 5: Clinical Profile, Encrypted AES-256-GCM Backup & Permanent Account Deletion
        item(key = "settings_profile_backup_delete", contentType = "profile_backup_delete") {
            ProfileBackupAndDeleteSection(
                repository = viewModel.repository,
                onAccountDeleted = { onNavigate("welcome") },
            )
        }

        item(key = "settings_footer", contentType = "footer") {
            Text(
                text = "DAWA LENS · SECURE HEALTH DATA",
                style = typo.monoEyebrow.copy(fontSize = 9.sp),
                color = palette.mutedForeground.copy(alpha = 0.45f),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
            )
        }
    }

    if (showGuidedOemModal) {
        OemNotificationSetupModal(
            reliability = reliability,
            alarmManager = viewModel.alarmManager,
            haptics = viewModel.haptics,
            onComplete = {
                viewModel.alarmManager.markGuidedSetupCompleted()
                viewModel.refreshReliability()
                showGuidedOemModal = false
            },
            onDismissLater = {
                viewModel.alarmManager.snoozeGuidedSetupPrompt()
                viewModel.refreshReliability()
                showGuidedOemModal = false
            },
        )
    }

    if (clearDialogOpen) {
        DawaEditorialDialog(
            onDismissRequest = { clearDialogOpen = false },
            tone = DawaDialogTone.ERROR,
            eyebrow = "CRITICAL ACTION",
            eyebrowIndex = "SYS",
            badgeText = "IRREVERSIBLE",
            icon = DawaIcons.ShieldAlert,
            title = "Delete All Data",
            message = "All medications, reminders, dose logs, wellness entries, and profile information will be permanently deleted from this encrypted SQLCipher database. This cannot be undone.",
            impactItems = listOf(
                "All medications & Med Vault stock",
                "All scheduled alarms & dose logs",
                "Profile & Family Hub records",
            ),
            confirmLabel = "Yes, Delete Everything",
            onConfirm = {
                clearDialogOpen = false
                viewModel.haptics.notify(HapticNotifyType.WARNING, view)
                viewModel.clearAllData { onNavigate("welcome") }
            },
            dismissLabel = "Cancel",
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
            style = DawaTheme.typography.monoEyebrow.copy(fontSize = 8.sp),
            color = Color.White.copy(alpha = 0.62f),
            maxLines = 1,
            softWrap = false,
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
    activeMoodLevel: Int?,
    tones: SettingsTones,
    onToggle: (Boolean) -> Unit,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val moods = remember {
        listOf(
            Triple(1, "Low", Color(0xFFC82847)),
            Triple(2, "Meh", Color(0xFFC97A12)),
            Triple(3, "Okay", Color(0xFF4F46E5)),
            Triple(4, "Good", Color(0xFF0F8A65)),
            Triple(5, "Great", Color(0xFF7C3AED)),
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SettingsIconTile(
                icon = DawaIcons.Sparkles,
                accent = tones.sapphire,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Adaptive Mood Theme",
                    style = typo.titleSmall,
                    color = palette.foreground,
                )
                Text(
                    text = if (prefs.adaptiveMoodEnabled) {
                        "UI colors adapt to your daily mood check-in"
                    } else {
                        "Using standard Dawa Lens palette"
                    },
                    style = typo.bodySmall,
                    color = palette.mutedForeground,
                )
            }
            Switch(
                checked = prefs.adaptiveMoodEnabled,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(checkedTrackColor = tones.sapphire),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            moods.forEach { (level, label, dotColor) ->
                val isActive = prefs.adaptiveMoodEnabled && activeMoodLevel == level
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(DawaShapes.pill)
                        .background(if (isActive) tones.sapphire.copy(alpha = 0.12f) else tones.inset)
                        .border(
                            1.dp,
                            if (isActive) tones.sapphire.copy(alpha = 0.42f) else palette.border.copy(alpha = 0.55f),
                            DawaShapes.pill,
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
                        style = typo.labelSmall.copy(fontSize = 10.sp),
                        color = if (isActive) tones.sapphire else palette.mutedForeground,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReliabilityTelemetryCell(
    title: String,
    value: String,
    dotColor: Color,
    modifier: Modifier = Modifier,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    Column(
        modifier = modifier.padding(horizontal = 12.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Text(
                text = title,
                style = typo.monoEyebrow.copy(fontSize = 8.5.sp),
                color = palette.mutedForeground,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = value,
            style = typo.labelLarge,
            color = palette.foreground,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SoundCategoryDropdownCard(
    meta: SoundCategoryMeta,
    selectedSoundId: String,
    isPlaying: Boolean,
    onSelectSound: (String) -> Unit,
    onTogglePreview: () -> Unit,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val tones = rememberSettingsTones()

    val soundOptions = remember {
        SoundPrefsReader.AVAILABLE_SOUNDS.map { (id, name) ->
            val group = if (id == "default" || id == "silent") "Standard" else "Custom Chimes"
            DropdownOption(
                value = id,
                label = name,
                groupHeader = group,
            )
        }
    }

    SettingsInsetWell(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 18.dp,
        containerColor = if (isPlaying) tones.sapphire.copy(alpha = 0.08f) else tones.inset,
        borderColor = if (isPlaying) tones.sapphire.copy(alpha = 0.42f) else palette.border.copy(alpha = 0.65f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(13.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SettingsIconTile(
                    icon = meta.icon,
                    accent = meta.accent,
                    size = 34.dp,
                    iconSize = 16.dp,
                    cornerRadius = 10.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = meta.label, style = typo.titleSmall, color = palette.foreground)
                    Text(
                        text = meta.description,
                        style = typo.bodySmall,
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
                    EditorialFilterDropdown(
                        options = soundOptions,
                        selected = selectedSoundId,
                        onSelect = onSelectSound,
                        prefixLabel = "Tone",
                        leadingIcon = DawaIcons.MusicNote,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                EditorialIconActionButton(
                    icon = if (isPlaying) DawaIcons.StopSquare else DawaIcons.Play,
                    contentDescription = if (isPlaying) "Stop preview" else "Play preview",
                    enabled = selectedSoundId != "silent" && selectedSoundId != "default",
                    onClick = onTogglePreview,
                    size = 42.dp,
                    iconSize = 17.dp,
                    containerColor = if (isPlaying) tones.sapphire.copy(alpha = 0.14f) else tones.surface,
                    contentColor = tones.sapphire,
                    borderColor = if (isPlaying) tones.sapphire.copy(alpha = 0.40f) else palette.border.copy(alpha = 0.75f),
                )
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
