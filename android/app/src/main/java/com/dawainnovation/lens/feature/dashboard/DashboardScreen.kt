package com.dawainnovation.lens.feature.dashboard

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dawainnovation.lens.adherence.NativeAlarmManager
import com.dawainnovation.lens.adherence.SoundPrefsReader
import com.dawainnovation.lens.core.data.model.Patient
import com.dawainnovation.lens.core.data.model.Reminder
import com.dawainnovation.lens.core.data.model.WellnessLog
import com.dawainnovation.lens.core.data.prefs.SpecialDayPrefsMirror
import com.dawainnovation.lens.core.data.repository.DailyTimelineResult
import com.dawainnovation.lens.core.data.repository.DawaRepository
import com.dawainnovation.lens.core.data.repository.ScheduleLogic
import com.dawainnovation.lens.core.util.DeviceCalendarEvent
import com.dawainnovation.lens.core.util.DeviceCalendarReader
import com.dawainnovation.lens.core.util.HapticImpactStyle
import com.dawainnovation.lens.core.util.HapticNotifyType
import com.dawainnovation.lens.core.util.NativeHapticsManager
import com.dawainnovation.lens.core.util.NativeSoundManager
import com.dawainnovation.lens.core.util.SpecialDayAction
import com.dawainnovation.lens.core.util.SpecialDayCategory
import com.dawainnovation.lens.core.util.SpecialDayEvent
import com.dawainnovation.lens.core.util.SpecialDayRegion
import com.dawainnovation.lens.core.util.SpecialDayResolver
import com.dawainnovation.lens.core.util.SpecialDayTone
import com.dawainnovation.lens.ui.components.BatteryOptimizationGateCard
import com.dawainnovation.lens.ui.components.DawaAssetImage
import com.dawainnovation.lens.ui.components.DawaMarkdownText
import com.dawainnovation.lens.ui.components.DropdownOption
import com.dawainnovation.lens.ui.components.EditorialEyebrow
import com.dawainnovation.lens.ui.components.EditorialFilterDropdown
import com.dawainnovation.lens.ui.components.EditorialIconActionButton
import com.dawainnovation.lens.ui.components.EditorialPanelCard
import com.dawainnovation.lens.ui.components.EditorialPillButton
import com.dawainnovation.lens.ui.components.EditorialSectionHeader
import com.dawainnovation.lens.ui.components.JewelTone
import com.dawainnovation.lens.ui.components.LottieMoji
import com.dawainnovation.lens.ui.components.RiveMoji
import com.dawainnovation.lens.ui.components.SpringDoseCheckbox
import com.dawainnovation.lens.ui.icons.DawaIcons
import com.dawainnovation.lens.ui.theme.DawaJewelBrushes
import com.dawainnovation.lens.ui.theme.DawaMotion
import com.dawainnovation.lens.ui.theme.DawaTheme
import com.dawainnovation.lens.ui.theme.rememberReducedMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private val DAILY_QUOTES = listOf(
    "Consistency turns small daily doses into lasting health.",
    "Taking your medicine on time protects both today's energy and tomorrow's recovery.",
    "Every completed dose strengthens your treatment's effectiveness.",
    "Pairing medication with clean water and balanced local meals supports gentler absorption.",
    "Completing full antibiotic and antimalarial courses prevents resistance across your community.",
)

private data class CalmDashboardTones(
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
private fun rememberCalmDashboardTones(): CalmDashboardTones {
    val palette = DawaTheme.palette
    val isDark = palette.isDark
    val hasMood = palette.moodLevel != null
    return remember(isDark, hasMood, palette.background, palette.card, palette.primary) {
        CalmDashboardTones(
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

/**
 * Raised soft-neumorphic ceramic card with a 180-degree refractive lens rim, subtle bevel catchlight,
 * optional corner radial light falloff, and deterministic micro-grain cached in `drawWithCache`.
 */
@Composable
private fun NeuSurfaceCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    cornerRadius: Dp = 24.dp,
    surfaceColor: Color? = null,
    accentTint: Color? = null,
    rimOverride: Color? = null,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = DawaTheme.palette
    val tones = rememberCalmDashboardTones()
    val isDark = palette.isDark
    val fill = surfaceColor ?: tones.surface
    val shape = RoundedCornerShape(cornerRadius)
    val cardModifier = if (onClick != null) {
        val interactionSource = remember { MutableInteractionSource() }
        val pressed by interactionSource.collectIsPressedAsState()
        val scale by animateFloatAsState(
            targetValue = if (pressed) 0.985f else 1f,
            animationSpec = DawaMotion.tactileSpring(),
            label = "neuCardScale",
        )
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
    } else {
        modifier
    }

    Surface(
        modifier = cardModifier,
        shape = shape,
        color = fill,
        contentColor = palette.cardForeground,
        shadowElevation = if (isDark) 0.dp else 3.dp,
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawWithCache {
                    val radiusPx = cornerRadius.toPx()
                    val strokePx = 1.2.dp.toPx()
                    val halfStroke = strokePx / 2f

                    val falloffBrush = accentTint?.let { tint ->
                        Brush.radialGradient(
                            colors = listOf(
                                tint.copy(alpha = if (isDark) 0.08f else 0.045f),
                                Color.Transparent,
                            ),
                            center = Offset(0f, 0f),
                            radius = size.minDimension * 0.9f,
                        )
                    }

                    // 180-degree refractive outer lens rim
                    val rimBrush = if (rimOverride != null) {
                        Brush.verticalGradient(
                            0.0f to rimOverride.copy(alpha = 0.42f),
                            0.28f to rimOverride.copy(alpha = 0.14f),
                            0.50f to rimOverride.copy(alpha = 0.05f),
                            0.72f to rimOverride.copy(alpha = 0.14f),
                            1.0f to rimOverride.copy(alpha = 0.42f),
                        )
                    } else if (isDark) {
                        Brush.verticalGradient(
                            0.0f to Color.White.copy(alpha = 0.24f),
                            0.25f to Color.White.copy(alpha = 0.08f),
                            0.50f to Color.White.copy(alpha = 0.02f),
                            0.75f to Color.White.copy(alpha = 0.06f),
                            1.0f to Color.White.copy(alpha = 0.18f),
                        )
                    } else {
                        Brush.verticalGradient(
                            0.0f to Color.White.copy(alpha = 0.95f),
                            0.24f to Color(0xFF0F172A).copy(alpha = 0.04f),
                            0.50f to Color(0xFF0F172A).copy(alpha = 0.03f),
                            0.80f to Color(0xFF0F172A).copy(alpha = 0.06f),
                            1.0f to Color(0xFF0F172A).copy(alpha = 0.11f),
                        )
                    }

                    // Soft neumorphic inner bevel highlight (top-left light, bottom-right depth)
                    val bevelBrush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (isDark) 0.09f else 0.90f),
                            Color.Transparent,
                            Color.Black.copy(alpha = if (isDark) 0.34f else 0.05f),
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(size.width, size.height),
                    )

                    // Deterministic 36-point micro-grain texture
                    val grainColor = if (isDark) Color.White.copy(alpha = 0.025f) else Color(0xFF0F172A).copy(alpha = 0.020f)
                    val grainPoints = ArrayList<Offset>(36)
                    var seed = 0x2F6E2B1L
                    for (i in 0 until 36) {
                        seed = (seed * 6364136223846793005L + 1442695040888963407L)
                        val rx = ((seed ushr 33) and 0x7FFF).toFloat() / 32767f
                        seed = (seed * 6364136223846793005L + 1442695040888963407L)
                        val ry = ((seed ushr 33) and 0x7FFF).toFloat() / 32767f
                        grainPoints.add(Offset(rx * size.width, ry * size.height))
                    }

                    onDrawWithContent {
                        if (falloffBrush != null) {
                            drawRect(brush = falloffBrush)
                        }
                        drawContent()
                        for (pt in grainPoints) {
                            drawCircle(color = grainColor, radius = 0.85f, center = pt)
                        }
                        drawRoundRect(
                            brush = bevelBrush,
                            topLeft = Offset(strokePx, strokePx),
                            size = Size(
                                (size.width - strokePx * 2f).coerceAtLeast(0f),
                                (size.height - strokePx * 2f).coerceAtLeast(0f),
                            ),
                            cornerRadius = CornerRadius(
                                (radiusPx - strokePx).coerceAtLeast(0f),
                                (radiusPx - strokePx).coerceAtLeast(0f),
                            ),
                            style = Stroke(width = 0.9.dp.toPx()),
                        )
                        drawRoundRect(
                            brush = rimBrush,
                            topLeft = Offset(halfStroke, halfStroke),
                            size = Size(
                                (size.width - strokePx).coerceAtLeast(0f),
                                (size.height - strokePx).coerceAtLeast(0f),
                            ),
                            cornerRadius = CornerRadius(
                                (radiusPx - halfStroke).coerceAtLeast(0f),
                                (radiusPx - halfStroke).coerceAtLeast(0f),
                            ),
                            style = Stroke(width = strokePx),
                        )
                    }
                }
                .padding(contentPadding),
            content = content,
        )
    }
}

/**
 * Recessed soft-neumorphic well with top/left inner shadow gradient and bottom/right catchlight.
 */
@Composable
private fun NeuInsetWell(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 14.dp,
    containerColor: Color? = null,
    borderColor: Color? = null,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = DawaTheme.palette
    val tones = rememberCalmDashboardTones()
    val isDark = palette.isDark
    val fill = containerColor ?: tones.inset
    val stroke = borderColor ?: if (isDark) Color.White.copy(alpha = 0.06f) else Color(0xFF0F172A).copy(alpha = 0.06f)
    val shape = RoundedCornerShape(cornerRadius)

    Box(
        modifier = modifier
            .clip(shape)
            .background(fill)
            .drawWithCache {
                val radiusPx = cornerRadius.toPx()
                val shadowDepth = 5.dp.toPx()
                val shadowColor = Color.Black.copy(alpha = if (isDark) 0.42f else 0.085f)
                val catchlightColor = Color.White.copy(alpha = if (isDark) 0.08f else 0.85f)

                val topShadow = Brush.verticalGradient(
                    colors = listOf(shadowColor, Color.Transparent),
                    startY = 0f,
                    endY = shadowDepth,
                )
                val leftShadow = Brush.horizontalGradient(
                    colors = listOf(shadowColor, Color.Transparent),
                    startX = 0f,
                    endX = shadowDepth,
                )
                val bottomCatch = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, catchlightColor),
                    startY = (size.height - shadowDepth).coerceAtLeast(0f),
                    endY = size.height,
                )
                val strokePx = 1.dp.toPx()
                val half = strokePx / 2f

                onDrawWithContent {
                    drawRect(brush = topShadow, size = Size(size.width, shadowDepth.coerceAtMost(size.height)))
                    drawRect(brush = leftShadow, size = Size(shadowDepth.coerceAtMost(size.width), size.height))
                    drawRect(
                        brush = bottomCatch,
                        topLeft = Offset(0f, (size.height - shadowDepth).coerceAtLeast(0f)),
                        size = Size(size.width, shadowDepth.coerceAtMost(size.height)),
                    )
                    drawContent()
                    drawRoundRect(
                        color = stroke,
                        topLeft = Offset(half, half),
                        size = Size(
                            (size.width - strokePx).coerceAtLeast(0f),
                            (size.height - strokePx).coerceAtLeast(0f),
                        ),
                        cornerRadius = CornerRadius(
                            (radiusPx - half).coerceAtLeast(0f),
                            (radiusPx - half).coerceAtLeast(0f),
                        ),
                        style = Stroke(width = strokePx),
                    )
                }
            },
        contentAlignment = contentAlignment,
        content = content,
    )
}

@Composable
private fun NeuIconWell(
    icon: ImageVector,
    accent: Color,
    size: Dp = 42.dp,
    iconSize: Dp = 19.dp,
    cornerRadius: Dp = 14.dp,
    contentDescription: String? = null,
) {
    val isDark = DawaTheme.palette.isDark
    NeuInsetWell(
        modifier = Modifier.size(size),
        cornerRadius = cornerRadius,
        containerColor = accent.copy(alpha = if (isDark) 0.16f else 0.10f),
        borderColor = accent.copy(alpha = if (isDark) 0.24f else 0.16f),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = accent,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
fun DashboardScreen(
    repository: DawaRepository,
    alarmManager: NativeAlarmManager,
    haptics: NativeHapticsManager,
    soundManager: NativeSoundManager,
    onNavigate: (String) -> Unit,
    onOpenDawaGpt: (String?) -> Unit,
    onOpenPharmacies: () -> Unit,
) {
    val context = LocalContext.current
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val tones = rememberCalmDashboardTones()
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    val userProfile by repository.userProfile.collectAsStateWithLifecycle()
    val prefs by repository.prefsFlow.collectAsStateWithLifecycle()
    val todayMoodLevel by repository.todayMoodLevel.collectAsStateWithLifecycle()
    val patients by repository.patients.collectAsStateWithLifecycle()
    val medicines by repository.scopedMedicines.collectAsStateWithLifecycle()
    val reminders by repository.scopedReminders.collectAsStateWithLifecycle()
    val doseLogs by repository.scopedDoseLogs.collectAsStateWithLifecycle()
    val smartSuggestion by repository.smartScheduleSuggestion.collectAsStateWithLifecycle()

    val todayKey = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    val formattedToday = remember { SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date()) }
    val greeting = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 0..4 -> "Good late night"
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..20 -> "Good evening"
            else -> "Good night"
        }
    }

    val activePatient = remember(prefs.selectedPatientId, patients) {
        patients.find { it.id == prefs.selectedPatientId }
    }
    val displayFirstName = remember(activePatient, userProfile) {
        (activePatient?.name ?: userProfile?.name ?: "there")
            .trim()
            .split(" ")
            .firstOrNull()
            ?.ifBlank { "there" } ?: "there"
    }

    // Compute chronological daily timeline slots with dynamic shifts & log matching (matches Web timelineSchedule.ts)
    val timeline = remember(reminders, doseLogs, todayKey) {
        ScheduleLogic.computeDailyTimelineSlots(reminders, doseLogs)
    }

    val expectedDosesToday = timeline.slots.size
    val takenToday = remember(timeline) {
        timeline.slots.count { it.log?.action == "taken" }
    }

    val adherencePercent = remember(doseLogs, expectedDosesToday, takenToday) {
        val sevenDaysAgo = System.currentTimeMillis() - 7L * 86_400_000L
        val recent = doseLogs.filter {
            it.action != "snoozed" && (ScheduleLogic.parseIsoToDate(it.actionTime)?.time ?: 0L) >= sevenDaysAgo
        }
        if (recent.isNotEmpty()) {
            val takenCount = recent.count { it.action == "taken" }
            ((takenCount * 100.0) / recent.size).toInt().coerceIn(0, 100)
        } else if (expectedDosesToday > 0) {
            ((takenToday * 100.0) / expectedDosesToday).toInt().coerceIn(0, 100)
        } else {
            0
        }
    }

    val nextDosePair = remember(reminders, doseLogs) {
        ScheduleLogic.calculateNextDose(reminders, doseLogs)?.let { info ->
            info.reminder to info.scheduledAt.time
        }
    }

    val refillWarnings = remember(medicines, reminders) {
        medicines.mapNotNull { m ->
            val st = ScheduleLogic.calculateRefillStatus(m, reminders) ?: return@mapNotNull null
            if (st.isOutOfStock || st.isLow || st.isWarning) m to st else null
        }
    }

    val specialDayRegion = remember(prefs.specialDayRegion) {
        SpecialDayRegion.fromCode(prefs.specialDayRegion)
    }
    val localCalendarEvents by produceState(
        initialValue = emptyList<DeviceCalendarEvent>(),
        key1 = prefs.specialDayGreetingsEnabled,
        key2 = prefs.specialDayCalendarSyncEnabled,
        key3 = todayKey,
    ) {
        value = if (prefs.specialDayGreetingsEnabled && prefs.specialDayCalendarSyncEnabled) {
            withContext(Dispatchers.IO) {
                DeviceCalendarReader.readUpcomingSpecialEvents(context, daysAhead = 6)
            }
        } else {
            emptyList()
        }
    }
    val todaySpecialDay = remember(
        prefs.specialDayGreetingsEnabled,
        specialDayRegion,
        userProfile?.name,
        userProfile?.dateOfBirth,
        userProfile?.conditions,
        patients,
        medicines,
        localCalendarEvents,
        todayKey,
    ) {
        if (!prefs.specialDayGreetingsEnabled) null
        else SpecialDayResolver.resolveForDate(
            dateMillis = System.currentTimeMillis(),
            userFirstName = userProfile?.name,
            userDateOfBirth = userProfile?.dateOfBirth,
            patients = patients,
            conditions = userProfile?.conditions.orEmpty(),
            medicines = medicines,
            region = specialDayRegion,
            calendarEvents = localCalendarEvents,
        )
    }
    val holidayRefillAdvisory = remember(
        prefs.specialDayGreetingsEnabled,
        specialDayRegion,
        medicines,
        reminders,
        localCalendarEvents,
        todayKey,
    ) {
        if (!prefs.specialDayGreetingsEnabled) null
        else SpecialDayResolver.computeHolidayRefillAdvisory(
            nowMillis = System.currentTimeMillis(),
            medicines = medicines,
            reminders = reminders,
            region = specialDayRegion,
            calendarEvents = localCalendarEvents,
        )
    }
    var specialDayDismissed by remember(todayKey) {
        mutableStateOf(SpecialDayPrefsMirror.isDismissedForDay(context, todayKey))
    }
    val activeBannerSpecialDay = if (specialDayDismissed) null else todaySpecialDay
    val currentYear = remember(todayKey) { Calendar.getInstance().get(Calendar.YEAR) }
    var showBirthdayDialog by remember(todaySpecialDay?.id, currentYear) {
        mutableStateOf(
            todaySpecialDay?.category == SpecialDayCategory.USER_BIRTHDAY &&
                !SpecialDayPrefsMirror.hasShownBirthdayDialogForYear(context, currentYear),
        )
    }
    val handleSpecialDayAction: (SpecialDayEvent) -> Unit = { event ->
        when (event.action) {
            SpecialDayAction.REFILL_CHECK -> onOpenPharmacies()
            SpecialDayAction.INTERACTION_CHECK -> onOpenDawaGpt(event.actionPrompt)
            SpecialDayAction.TRAVEL_CHECK -> onNavigate("travel")
            SpecialDayAction.ANNUAL_CHECKIN -> onNavigate("settings")
            SpecialDayAction.FAMILY_BIRTHDAY -> onNavigate("family")
            SpecialDayAction.NONE -> Unit
        }
    }
    val specialDayAccent = remember(todaySpecialDay?.tone, tones) {
        when (todaySpecialDay?.tone) {
            SpecialDayTone.GOLD -> tones.ochre
            SpecialDayTone.CRIMSON -> tones.crimson
            SpecialDayTone.SAPPHIRE -> tones.sapphire
            SpecialDayTone.EMERALD -> tones.sage
            SpecialDayTone.AMBER -> tones.ochre
            null -> tones.sapphire
        }
    }

    val totalUnitsInVault = remember(medicines) {
        medicines.sumOf { (it.currentQuantity ?: 0.0).toInt() }
    }

    val sevenDayConsistency = remember(doseLogs, todayKey) {
        calculateSevenDayConsistency(doseLogs)
    }

    val successStreak = remember(doseLogs, todayKey) {
        calculateSuccessStreak(doseLogs)
    }

    val nextDoseLabel = remember(nextDosePair) {
        nextDosePair?.second?.let { millis ->
            "Next: ${formatDateAwareTime(millis)}"
        } ?: if (expectedDosesToday > 0 && takenToday >= expectedDosesToday) {
            "All doses logged"
        } else {
            "No upcoming doses"
        }
    }

    val moodLabel = remember(todayMoodLevel) {
        when (todayMoodLevel) {
            5 -> "Feeling great"
            4 -> "Feeling good"
            3 -> "Steady mood"
            2 -> "Low energy"
            1 -> "Rough day"
            else -> "Mood & Diet"
        }
    }

    // Celebration overlay when 100% of today's doses are completed
    var lastCelebratedDay by rememberSaveable { mutableStateOf("") }
    var showCelebration by remember { mutableStateOf(false) }
    LaunchedEffect(takenToday, expectedDosesToday) {
        if (expectedDosesToday > 0 && takenToday >= expectedDosesToday && lastCelebratedDay != todayKey) {
            lastCelebratedDay = todayKey
            showCelebration = true
            haptics.notify(HapticNotifyType.SUCCESS, view)
            soundManager.play(SoundPrefsReader.DEFAULTS["taken"] ?: "mixkit_positive_notification_951")
        }
    }

    if (showCelebration) {
        AlertDialog(
            onDismissRequest = { showCelebration = false },
            icon = { RiveMoji(emoji = "🏆", size = 56.dp) },
            title = { Text("Perfect Day!", style = typo.displaySmall) },
            text = {
                Text(
                    "You've taken all $expectedDosesToday scheduled medications for today. Keep up the great clinical consistency!",
                    style = typo.body,
                )
            },
            confirmButton = {
                TextButton(onClick = { showCelebration = false }) {
                    Text("Celebrate")
                }
            },
        )
    }

    if (showBirthdayDialog && todaySpecialDay != null) {
        AlertDialog(
            onDismissRequest = {
                SpecialDayPrefsMirror.markBirthdayDialogShownForYear(context, currentYear)
                showBirthdayDialog = false
            },
            icon = { RiveMoji(emoji = "🎂", size = 56.dp) },
            title = { Text("${todaySpecialDay.shortGreeting}!", style = typo.displaySmall) },
            text = {
                Text(
                    todaySpecialDay.bannerMessage,
                    style = typo.body,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        SpecialDayPrefsMirror.markBirthdayDialogShownForYear(context, currentYear)
                        showBirthdayDialog = false
                        onNavigate("settings")
                    },
                ) {
                    Text("Annual Check-In")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        SpecialDayPrefsMirror.markBirthdayDialogShownForYear(context, currentYear)
                        showBirthdayDialog = false
                    },
                ) {
                    Text("Thanks!")
                }
            },
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(tones.canvas),
        contentPadding = PaddingValues(
            start = 18.dp,
            end = 18.dp,
            top = 14.dp,
            bottom = 106.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // 00 / Editorial Greeting Header + Raised Neumorphic Profile Button
        item(key = "header", contentType = "header") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    EditorialEyebrow(
                        label = if (todaySpecialDay != null) {
                            "${todaySpecialDay.emoji} ${todaySpecialDay.shortGreeting} · $formattedToday"
                        } else {
                            "$greeting · $formattedToday"
                        },
                        dotColor = if (todaySpecialDay != null) specialDayAccent else tones.sapphire,
                        modifier = Modifier.padding(bottom = 5.dp),
                    )
                    Text(
                        text = buildAnnotatedString {
                            append("Hi, ")
                            withStyle(
                                SpanStyle(
                                    fontFamily = typo.serifAccent.fontFamily,
                                    fontStyle = typo.serifAccent.fontStyle,
                                    color = palette.mutedForeground,
                                )
                            ) {
                                append("$displayFirstName.")
                            }
                        },
                        style = typo.displayLarge.copy(
                            fontSize = 34.sp,
                            letterSpacing = (-0.9).sp,
                            color = palette.foreground,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (prefs.selectedPatientId != null) {
                    NeuSurfaceCard(
                        modifier = Modifier.size(46.dp),
                        onClick = { scope.launch { repository.setSelectedPatient(null) } },
                        cornerRadius = 23.dp,
                        rimOverride = tones.sapphire,
                        contentPadding = PaddingValues(0.dp),
                    ) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = DawaIcons.Swap,
                                contentDescription = "Return to your profile",
                                tint = tones.sapphire,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                } else {
                    NeuSurfaceCard(
                        modifier = Modifier.size(46.dp),
                        onClick = { onNavigate("settings") },
                        cornerRadius = 23.dp,
                        rimOverride = tones.sapphire.copy(alpha = 0.55f),
                        contentPadding = PaddingValues(0.dp),
                    ) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = displayFirstName.first().uppercase(),
                                style = typo.body.copy(
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = tones.sapphire,
                                ),
                            )
                        }
                    }
                }
            }

            if (patients.isNotEmpty()) {
                FamilyStatusDotsRow(
                    patients = patients,
                    selectedId = prefs.selectedPatientId,
                    onSelect = { id -> scope.launch { repository.setSelectedPatient(id) } },
                )
            }
        }
        }

        // Non-blocking Alarm & OEM Battery Readiness Card
        item(key = "battery_gate", contentType = "battery_gate") {
            BatteryOptimizationGateCard(alarmManager = alarmManager)
        }

        // 01 / Signature Hero Status Card with 104dp Calibrated Orbital Dial & 3-Col Telemetry Strip
        item(key = "status_hero", contentType = "status_hero") {
        StatusHeroCard(
            nextDosePair = nextDosePair,
            takenToday = takenToday,
            totalToday = expectedDosesToday,
            adherencePercent = adherencePercent,
            totalUnitsInVault = totalUnitsInVault,
            activeMedsCount = medicines.size,
            onNextDoseClick = { onNavigate("reminders") },
            onProgressClick = { onNavigate("history") },
        )
        }

        // Smart Schedule Suggestion Banner (when 3 consecutive doses shifted >5m)
        if (smartSuggestion != null) {
        item(key = "smart_suggestion", contentType = "smart_suggestion") {
        AnimatedVisibility(visible = smartSuggestion != null) {
            val sug = smartSuggestion ?: return@AnimatedVisibility
            NeuSurfaceCard(
                accentTint = tones.sapphire,
                rimOverride = tones.sapphire,
                cornerRadius = 24.dp,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        NeuIconWell(
                            icon = DawaIcons.TimeCircle,
                            accent = tones.sapphire,
                            size = 42.dp,
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "SMART ADJUSTMENT",
                                style = typo.monoEyebrow.copy(fontSize = 9.sp, color = tones.sapphire),
                            )
                            Text(
                                text = "Shift ${sug.medicineName} schedule?",
                                style = typo.body.copy(fontWeight = FontWeight.Medium, fontSize = 15.sp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        EditorialIconActionButton(
                            icon = DawaIcons.CloseSquare,
                            contentDescription = "Dismiss suggestion",
                            onClick = repository::dismissSmartSuggestion,
                            size = 38.dp,
                            iconSize = 16.dp,
                            containerColor = tones.inset,
                            contentColor = palette.mutedForeground,
                            borderColor = palette.border.copy(alpha = 0.65f),
                        )
                    }
                    val dir = if (sug.avgOffsetMinutes > 0) "later" else "earlier"
                    Text(
                        text = "You've taken ${sug.medicineName} ~${abs(sug.avgOffsetMinutes)}m $dir 3 times in a row. Move your schedule to ${sug.suggestedTimeStr}?",
                        style = typo.caption.copy(color = palette.mutedForeground, lineHeight = 18.sp),
                    )
                    EditorialPillButton(
                        text = "Apply ${sug.suggestedTimeStr}",
                        onClick = {
                            scope.launch {
                                reminders.find { it.id == sug.reminderId }?.let {
                                    repository.updateReminder(it.copy(time = sug.suggestedTimeStr))
                                }
                                repository.dismissSmartSuggestion()
                            }
                        },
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
        }

        // DawaGPT Clinical Coach Card
        item(key = "dawagpt_coach", contentType = "dawagpt_coach") {
        NeuSurfaceCard(
            onClick = {
                onOpenDawaGpt("Review my 7-day medication adherence ($adherencePercent%) and suggest gentle ways to stay consistent.")
            },
            accentTint = tones.sapphire,
            cornerRadius = 24.dp,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                NeuIconWell(
                    icon = DawaIcons.Sparkles,
                    accent = tones.sapphire,
                    size = 44.dp,
                    iconSize = 20.dp,
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "DAWAGPT COACH · $adherencePercent% 7D",
                        style = typo.monoEyebrow.copy(fontSize = 9.sp, color = tones.sapphire),
                    )
                    val quoteIdx = remember { Calendar.getInstance().get(Calendar.DAY_OF_YEAR) % DAILY_QUOTES.size }
                    DawaMarkdownText(
                        markdown = DAILY_QUOTES[quoteIdx],
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp,
                        color = palette.foreground,
                    )
                    Text(
                        text = "Ask in English, Luganda, or Swahili",
                        style = typo.caption.copy(color = palette.mutedForeground, fontSize = 11.5.sp),
                    )
                }
                NeuInsetWell(
                    modifier = Modifier.size(34.dp),
                    cornerRadius = 17.dp,
                ) {
                    Icon(
                        imageVector = DawaIcons.ArrowRight,
                        contentDescription = "Open DawaGPT",
                        tint = tones.sapphire,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
        }

        // Pre-Holiday Refill & Pharmacy Closure Advisory (3–5 days ahead)
        holidayRefillAdvisory?.let { adv ->
            item(key = "holiday_refill", contentType = "holiday_refill") {
            NeuSurfaceCard(
                rimOverride = tones.ochre,
                accentTint = tones.ochre,
                cornerRadius = 22.dp,
                contentPadding = PaddingValues(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    NeuIconWell(
                        icon = DawaIcons.Calendar,
                        accent = tones.ochre,
                        size = 42.dp,
                        iconSize = 18.dp,
                        cornerRadius = 13.dp,
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "${adv.holidayEmoji} ${adv.holidayTitle.uppercase(Locale.ROOT)} IN ${adv.daysUntilHoliday}D",
                            style = typo.monoEyebrow.copy(fontSize = 9.sp, color = tones.ochre),
                        )
                        Text(
                            text = "Refill before holiday closures: ${adv.affectedMedicines.take(2).joinToString(", ")}${if (adv.affectedMedicines.size > 2) " +${adv.affectedMedicines.size - 2}" else ""}",
                            style = typo.caption.copy(color = palette.foreground, lineHeight = 17.sp),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    NeuInsetWell(
                        modifier = Modifier
                            .height(34.dp)
                            .clickable { onOpenPharmacies() },
                        cornerRadius = 17.dp,
                        containerColor = tones.ochre.copy(alpha = if (palette.isDark) 0.18f else 0.12f),
                        borderColor = tones.ochre.copy(alpha = 0.35f),
                    ) {
                        Text(
                            text = "Refill",
                            style = typo.caption.copy(fontWeight = FontWeight.SemiBold, color = tones.ochre),
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                    }
                }
            }
            }
        }

        // 02 / Critical Stock & Refill Alerts
        if (refillWarnings.isNotEmpty()) {
            item(key = "refill_warnings", contentType = "refill_warnings") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                EditorialSectionHeader(
                    index = "02",
                    label = "Attention Required",
                    title = "Refill",
                    accent = "alerts",
                )
                refillWarnings.forEach { (med, status) ->
                    val isCrit = status.isOutOfStock || status.isLow
                    val toneColor = if (isCrit) tones.crimson else tones.ochre
                    NeuSurfaceCard(
                        rimOverride = toneColor,
                        accentTint = toneColor,
                        cornerRadius = 22.dp,
                        contentPadding = PaddingValues(15.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f).padding(end = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                NeuIconWell(
                                    icon = DawaIcons.Danger,
                                    accent = toneColor,
                                    size = 40.dp,
                                    iconSize = 18.dp,
                                    cornerRadius = 13.dp,
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = med.name,
                                        style = typo.body.copy(fontWeight = FontWeight.Medium, fontSize = 15.sp),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = if (status.isOutOfStock) {
                                            "Out of stock"
                                        } else {
                                            "~${status.daysRemaining}d remaining · ${med.currentQuantity?.toInt() ?: 0} ${med.unit ?: "units"}"
                                        },
                                        style = typo.caption.copy(color = palette.mutedForeground),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Surface(
                                modifier = Modifier
                                    .height(38.dp)
                                    .clip(CircleShape)
                                    .clickable { onNavigate("medvault") },
                                shape = CircleShape,
                                color = toneColor,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Text(
                                        text = "Refill",
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                    Icon(
                                        imageVector = DawaIcons.ArrowRight,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            }
        }

        // 03 / Daily Timeline
        item(key = "daily_timeline", contentType = "daily_timeline") {
        DailyTimelineSection(
            timeline = timeline,
            tones = tones,
            onAction = { rem, scheduledIso, action ->
                haptics.impact(if (action == "taken") HapticImpactStyle.MEDIUM else HapticImpactStyle.LIGHT, view)
                soundManager.play(
                    SoundPrefsReader.DEFAULTS[action] ?: "mixkit_positive_notification_951"
                )
                scope.launch {
                    repository.logDose(
                        reminderId = rem.id,
                        medicineName = rem.medicineName,
                        dose = rem.dose,
                        scheduledTime = scheduledIso,
                        action = action,
                        patientId = rem.patientId,
                    )
                }
            },
            onSnooze = { rem ->
                haptics.impact(HapticImpactStyle.LIGHT, view)
                scope.launch {
                    repository.snoozeReminder(rem, rem.snoozeMinutes ?: prefs.defaultSnoozeMinutes)
                }
            },
            onUndoLog = { logId ->
                haptics.impact(HapticImpactStyle.LIGHT, view)
                scope.launch {
                    repository.deleteDoseLog(logId)
                }
            },
            onTakeLate = { rem, missedLogId, scheduledIso ->
                haptics.impact(HapticImpactStyle.MEDIUM, view)
                soundManager.play(SoundPrefsReader.DEFAULTS["taken"] ?: "mixkit_positive_notification_951")
                scope.launch {
                    repository.recoverMissedDose(rem, missedLogId, scheduledIso)
                }
            },
            onAddReminder = { onNavigate("add_reminder") },
        )
        }

        // 04 / Tactile Neumorphic Mood Check-In
        item(key = "mood_checkin", contentType = "mood_checkin") {
        QuickMoodCheckinCard(
            activeMood = todayMoodLevel,
            tones = tones,
            onMoodSelect = { moodLevel ->
                haptics.selection(view)
                scope.launch {
                    repository.addWellnessLog(
                        WellnessLog(
                            id = "",
                            type = "symptom",
                            timestamp = ScheduleLogic.nowIso(),
                            mood = moodLevel,
                            energy = moodLevel,
                            symptoms = emptyList(),
                        )
                    )
                }
            },
            onOpenWellness = { onNavigate("wellness") },
        )
        }

        // 05 / Clinical Suite — Asymmetric Editorial + Soft Neumorphic Bento Grid
        item(key = "clinical_suite", contentType = "clinical_suite") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            EditorialSectionHeader(
                index = "03",
                label = "Clinical Suite",
                title = "Tools &",
                accent = "services",
            )

            // Row 1 — Spotlight Optical Quick Scan with precision viewfinder brackets
            EditorialPanelCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        haptics.impact(HapticImpactStyle.MEDIUM, view)
                        onNavigate("scan")
                    },
                tone = JewelTone.ADAPTIVE_HERO,
                cornerRadius = 26.dp,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .drawWithCache {
                            val bracketLen = 18.dp.toPx()
                            val strokeW = 1.5.dp.toPx()
                            val padX = 2.dp.toPx()
                            val padY = 2.dp.toPx()
                            val bracketColor = Color.White.copy(alpha = 0.16f)
                            onDrawBehind {
                                val right = size.width - padX
                                val bottom = size.height - padY
                                // Subtle optical viewfinder corners framing the hero instrument
                                drawLine(bracketColor, Offset(right - bracketLen, padY), Offset(right, padY), strokeW, StrokeCap.Round)
                                drawLine(bracketColor, Offset(right, padY), Offset(right, padY + bracketLen), strokeW, StrokeCap.Round)
                                drawLine(bracketColor, Offset(padX, bottom - bracketLen), Offset(padX, bottom), strokeW, StrokeCap.Round)
                                drawLine(bracketColor, Offset(padX, bottom), Offset(padX + bracketLen, bottom), strokeW, StrokeCap.Round)
                            }
                        },
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(DawaIcons.Scan, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
                            }
                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(
                                        imageVector = DawaIcons.Sparkles,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(11.dp),
                                    )
                                    Text(
                                        text = "OPTICAL AI",
                                        style = typo.monoEyebrow.copy(color = Color.White, fontSize = 9.sp),
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = "01 // RECOGNITION",
                                    style = typo.monoEyebrow.copy(color = Color.White.copy(alpha = 0.72f), fontSize = 9.sp),
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = buildAnnotatedString {
                                        append("Quick ")
                                        withStyle(
                                            SpanStyle(
                                                fontFamily = typo.serifAccent.fontFamily,
                                                fontStyle = typo.serifAccent.fontStyle,
                                                color = Color(0xFFBAE6FD),
                                            )
                                        ) {
                                            append("Scan")
                                        }
                                    },
                                    style = typo.displayMedium.copy(color = Color.White),
                                )
                                Text(
                                    text = "Identify loose pills, blister strips, and prescriptions instantly",
                                    style = typo.caption.copy(color = Color.White.copy(alpha = 0.78f)),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Color.White),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(DawaIcons.ArrowRight, contentDescription = null, tint = tones.sapphire, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            // Row 2 — Asymmetric Tall Adherence Ring (left) + Stacked Med Vault & Medications (right)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(216.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BentoAdherenceRingTile(
                    adherencePercent = sevenDayConsistency,
                    streakDays = successStreak,
                    accent = tones.sage,
                    onClick = { onNavigate("history") },
                    modifier = Modifier
                        .weight(1.18f)
                        .fillMaxHeight(),
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    BentoMedVaultCompactTile(
                        totalUnits = totalUnitsInVault,
                        hasRefillWarning = refillWarnings.isNotEmpty(),
                        hasCriticalWarning = refillWarnings.any { it.second.isOutOfStock || it.second.isLow },
                        activeMedsCount = medicines.size,
                        tones = tones,
                        onClick = { onNavigate("medvault") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )
                    BentoCompactCabinetTile(
                        activeMedsCount = medicines.size,
                        accent = tones.sapphire,
                        onClick = { onNavigate("medications") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )
                }
            }

            // Row 3 — Full-Width Featured Family Hub Tile with Live Avatar Stack
            BentoFamilyHubTile(
                patients = patients,
                tones = tones,
                onClick = { onNavigate("family") },
            )

            // Row 4 — Asymmetric 58 / 42 Split: Reminders (with live progress bar) + Wellness
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BentoRemindersTile(
                    takenToday = takenToday,
                    totalToday = expectedDosesToday,
                    nextDoseLabel = nextDoseLabel,
                    tones = tones,
                    onClick = { onNavigate("reminders") },
                    modifier = Modifier
                        .weight(1.32f)
                        .fillMaxHeight(),
                )
                BentoWellnessTile(
                    moodLabel = moodLabel,
                    accent = tones.crimson,
                    onClick = { onNavigate("wellness") },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }

            // Row 5 — Asymmetric 44 / 56 Split: Travel Shield + NDA Pharmacies Map
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(118.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BentoFeatureTile(
                    icon = DawaIcons.Discovery,
                    accent = tones.slate,
                    title = "Travel Shield",
                    subtitle = "Timezone Math",
                    badge = "100+",
                    onClick = { onNavigate("travel") },
                    modifier = Modifier
                        .weight(0.95f)
                        .fillMaxHeight(),
                )
                BentoFeatureTile(
                    icon = DawaIcons.Location,
                    accent = tones.teal,
                    title = "NDA Pharmacies",
                    subtitle = "3,800+ Verified nearby",
                    badge = "MAP",
                    onClick = onOpenPharmacies,
                    modifier = Modifier
                        .weight(1.22f)
                        .fillMaxHeight(),
                )
            }

            // Row 6 — Full-Width Utility Card: Safety Check
            NeuSurfaceCard(
                onClick = { onNavigate("interactions") },
                accentTint = tones.ochre,
                cornerRadius = 22.dp,
                contentPadding = PaddingValues(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    NeuIconWell(
                        icon = DawaIcons.ShieldDone,
                        accent = tones.ochre,
                        size = 42.dp,
                        iconSize = 19.dp,
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Safety Check",
                            style = typo.body.copy(fontWeight = FontWeight.Medium, fontSize = 15.sp),
                        )
                        Text(
                            text = "Rx Interactions & Ugandan Diet Matrix",
                            style = typo.caption.copy(color = palette.mutedForeground),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    NeuInsetWell(
                        cornerRadius = 999.dp,
                        containerColor = tones.ochre.copy(alpha = if (palette.isDark) 0.14f else 0.10f),
                        borderColor = tones.ochre.copy(alpha = 0.30f),
                    ) {
                        Text(
                            text = "REVIEW",
                            style = typo.monoEyebrow.copy(color = tones.ochre, fontSize = 9.sp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            // Row 7 — Full-Width Utility Card: Medical Reports + Sparkline
            NeuSurfaceCard(
                onClick = { onNavigate("report") },
                accentTint = tones.sapphire,
                cornerRadius = 22.dp,
                contentPadding = PaddingValues(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    NeuIconWell(
                        icon = DawaIcons.Document,
                        accent = tones.sapphire,
                        size = 42.dp,
                        iconSize = 19.dp,
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Medical Reports",
                            style = typo.body.copy(fontWeight = FontWeight.Medium, fontSize = 15.sp),
                        )
                        Text(
                            text = "Doctor-Ready PDF Export & Analytics",
                            style = typo.caption.copy(color = palette.mutedForeground),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Canvas(modifier = Modifier.width(48.dp).height(20.dp)) {
                        val p = Path().apply {
                            moveTo(0f, size.height * 0.8f)
                            cubicTo(size.width * 0.25f, size.height * 0.8f, size.width * 0.35f, size.height * 0.25f, size.width * 0.55f, size.height * 0.5f)
                            cubicTo(size.width * 0.75f, size.height * 0.75f, size.width * 0.85f, size.height * 0.15f, size.width, size.height * 0.15f)
                        }
                        drawPath(p, color = tones.sapphire, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
                    }
                    NeuInsetWell(
                        modifier = Modifier.size(36.dp),
                        cornerRadius = 18.dp,
                        containerColor = tones.sapphire,
                        borderColor = tones.sapphire,
                    ) {
                        Icon(
                            imageVector = DawaIcons.ArrowRight,
                            contentDescription = "Open Medical Reports",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
        }

        // 06 / Wellness Pulse — Personalized Editorial Quote & 7-Day Telemetry Banner
        item(key = "wellness_pulse", contentType = "wellness_pulse") {
        WellnessPulseBanner(
            userFirstName = displayFirstName,
            sevenDayConsistency = sevenDayConsistency,
            successStreak = successStreak,
            tones = tones,
            haptics = haptics,
            specialDay = activeBannerSpecialDay,
            specialDayAccent = specialDayAccent,
            onDismissSpecialDay = {
                SpecialDayPrefsMirror.markDismissedForDay(context, todayKey)
                specialDayDismissed = true
            },
            onSpecialDayAction = handleSpecialDayAction,
            onOpenReport = { onNavigate("report") },
        )
        }

        // 07 / Discover & Learn — Interactive Feature Slideshow Banner
        item(key = "discover_slideshow", contentType = "discover_slideshow") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            EditorialSectionHeader(
                index = "05",
                label = "Clinical Notes",
                title = "Discover &",
                accent = "learn",
            )
            DiscoverFeatureSlideshow(
                tones = tones,
                haptics = haptics,
                onNavigate = onNavigate,
            )
        }
        }

        // 07 / Clinical Disclaimer Footer (Recessed Neumorphic Well)
        item(key = "disclaimer", contentType = "disclaimer") {
        NeuInsetWell(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 20.dp,
            contentAlignment = Alignment.CenterStart,
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    imageVector = DawaIcons.InfoCircle,
                    contentDescription = null,
                    tint = palette.mutedForeground,
                    modifier = Modifier.size(16.dp).padding(top = 1.dp),
                )
                Text(
                    text = "Dawa Lens provides educational medication tracking and safety insights, not medical diagnosis. Always consult a licensed pharmacist or clinician before changing a prescription.",
                    style = typo.caption.copy(
                        color = palette.mutedForeground,
                        fontSize = 11.5.sp,
                        lineHeight = 16.5.sp,
                    ),
                )
            }
        }
        }
    }
}

@Composable
private fun StatusHeroCard(
    nextDosePair: Pair<Reminder, Long>?,
    takenToday: Int,
    totalToday: Int,
    adherencePercent: Int,
    totalUnitsInVault: Int,
    activeMedsCount: Int,
    onNextDoseClick: () -> Unit,
    onProgressClick: () -> Unit,
) {
    val typo = DawaTheme.typography
    val isComplete = totalToday > 0 && takenToday >= totalToday
    val progressRatio = if (totalToday > 0) (takenToday.toFloat() / totalToday.toFloat()).coerceIn(0f, 1f) else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = progressRatio,
        animationSpec = DawaMotion.editorialTween(650),
        label = "heroRing",
    )

    EditorialPanelCard(
        modifier = Modifier.fillMaxWidth(),
        tone = if (isComplete) JewelTone.EMERALD else JewelTone.ADAPTIVE_HERO,
        cornerRadius = 28.dp,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
            // Top Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EditorialEyebrow(
                    index = "01",
                    label = if (isComplete) "Regimen Completed" else "Daily Regimen",
                    dotColor = if (isComplete) Color(0xFF34D399) else Color(0xFF38BDF8),
                    onDark = true,
                )
                if (totalToday > 0) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = DawaIcons.TickSquare,
                                contentDescription = null,
                                tint = if (isComplete) Color(0xFF6EE7B7) else Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = "$takenToday / $totalToday DOSES",
                                style = typo.monoEyebrow.copy(
                                    color = if (isComplete) Color(0xFF6EE7B7) else Color.White.copy(alpha = 0.88f),
                                    fontSize = 9.sp,
                                ),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }

            // Middle Split: Countdown + 104dp Calibrated Orbital Adherence Dial
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onNextDoseClick),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = DawaIcons.TimeCircle,
                            contentDescription = null,
                            tint = if (isComplete) Color(0xFF34D399) else Color(0xFF38BDF8),
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = if (isComplete) "Daily Target Achieved" else "Next Scheduled Dose",
                            style = typo.caption.copy(color = Color.White.copy(alpha = 0.68f)),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    if (nextDosePair != null && !isComplete) {
                        val (rem, triggerMs) = nextDosePair
                        val diffMins = ((triggerMs - System.currentTimeMillis()) / 60_000L).coerceAtLeast(1L)
                        val timeUntil = if (diffMins >= 60) "${diffMins / 60}h ${diffMins % 60}m" else "in ${diffMins}m"
                        val nextTimeLabel = remember(triggerMs) {
                            formatDateAwareTime(triggerMs)
                        }
                        Text(
                            text = timeUntil,
                            style = typo.displayLarge.copy(
                                fontSize = 44.sp,
                                lineHeight = 46.sp,
                                fontWeight = FontWeight.Light,
                                letterSpacing = (-1.6).sp,
                                fontFeatureSettings = "tnum",
                                color = Color.White,
                            ),
                            maxLines = 1,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${rem.medicineName} · $nextTimeLabel",
                            style = typo.body.copy(fontSize = 14.sp, color = Color.White.copy(alpha = 0.82f)),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        Text(
                            text = buildAnnotatedString {
                                append(if (isComplete) "Regimen " else "All ")
                                withStyle(
                                    SpanStyle(
                                        fontFamily = typo.serifAccent.fontFamily,
                                        fontStyle = typo.serifAccent.fontStyle,
                                        color = if (isComplete) Color(0xFF6EE7B7) else Color.White.copy(alpha = 0.72f),
                                    )
                                ) {
                                    append(if (isComplete) "complete." else "clear.")
                                }
                            },
                            style = typo.displayLarge.copy(fontSize = 34.sp, color = Color.White),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (isComplete) "100% adherence logged for today's doses." else "No remaining doses scheduled today.",
                            style = typo.caption.copy(color = Color.White.copy(alpha = 0.72f)),
                        )
                    }
                }

                Spacer(Modifier.width(14.dp))

                // 104dp Calibrated Orbital Adherence Dial with 24 Watchmaker Ticks
                Box(
                    modifier = Modifier
                        .size(104.dp)
                        .clickable(onClick = onProgressClick),
                    contentAlignment = Alignment.Center,
                ) {
                    val ringStroke = if (isComplete) Color(0xFF34D399) else Color(0xFF38BDF8)
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val discRadius = size.minDimension / 2f
                        // Recessed translucent inner dial disc
                        drawCircle(
                            color = Color.Black.copy(alpha = 0.22f),
                            radius = discRadius,
                            center = Offset(cx, cy),
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = 0.12f),
                            radius = discRadius - 0.5.dp.toPx(),
                            center = Offset(cx, cy),
                            style = Stroke(width = 1.dp.toPx()),
                        )
                        // 24 subtle radial watchmaker calibration ticks
                        val tickOuter = discRadius - 4.dp.toPx()
                        val tickInnerMajor = tickOuter - 4.dp.toPx()
                        val tickInnerMinor = tickOuter - 2.2.dp.toPx()
                        for (i in 0 until 24) {
                            val angle = (i * 15.0 * PI) / 180.0
                            val isMajor = i % 6 == 0
                            val inner = if (isMajor) tickInnerMajor else tickInnerMinor
                            drawLine(
                                color = Color.White.copy(alpha = if (isMajor) 0.36f else 0.16f),
                                start = Offset(
                                    cx + (cos(angle) * inner).toFloat(),
                                    cy + (sin(angle) * inner).toFloat(),
                                ),
                                end = Offset(
                                    cx + (cos(angle) * tickOuter).toFloat(),
                                    cy + (sin(angle) * tickOuter).toFloat(),
                                ),
                                strokeWidth = (if (isMajor) 1.3.dp else 0.9.dp).toPx(),
                                cap = StrokeCap.Round,
                            )
                        }
                        val sw = 5.dp.toPx()
                        val arcDiameter = size.minDimension - 22.dp.toPx()
                        val arcSize = Size(arcDiameter, arcDiameter)
                        val topLeft = Offset(cx - arcDiameter / 2f, cy - arcDiameter / 2f)
                        drawArc(
                            color = Color.White.copy(alpha = 0.14f),
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = sw),
                        )
                        drawArc(
                            color = ringStroke,
                            startAngle = -90f,
                            sweepAngle = 360f * animatedProgress,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = sw, cap = StrokeCap.Round),
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "${(progressRatio * 100).toInt()}%",
                            style = typo.metricNumeral.copy(fontSize = 20.sp, color = Color.White),
                            maxLines = 1,
                            softWrap = false,
                        )
                        Text(
                            text = "TODAY",
                            style = typo.monoEyebrow.copy(fontSize = 7.5.sp, color = Color.White.copy(alpha = 0.6f)),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            // Bottom Strip: 3-Column Frosted Telemetry Snapshot
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HeroTelemetryCell(
                        label = "7D ADHERENCE",
                        value = "$adherencePercent%",
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(28.dp)
                            .background(Color.White.copy(alpha = 0.14f)),
                    )
                    HeroTelemetryCell(
                        label = "VAULT UNITS",
                        value = "$totalUnitsInVault",
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(28.dp)
                            .background(Color.White.copy(alpha = 0.14f)),
                    )
                    HeroTelemetryCell(
                        label = "ACTIVE MEDS",
                        value = "$activeMedsCount",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroTelemetryCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val typo = DawaTheme.typography
    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = value,
            style = typo.metricNumeral.copy(
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White,
            ),
            maxLines = 1,
            softWrap = false,
        )
        Text(
            text = label,
            style = typo.monoEyebrow.copy(
                fontSize = 7.5.sp,
                color = Color.White.copy(alpha = 0.58f),
            ),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun FamilyStatusDotsRow(
    patients: List<Patient>,
    selectedId: String?,
    onSelect: (String?) -> Unit,
) {
    val palette = DawaTheme.palette
    val options = remember(patients, palette.primary) {
        listOf(
            DropdownOption<String?>(
                value = null,
                label = "You (Personal)",
                dotColor = palette.primary,
            )
        ) + patients.map { p ->
            DropdownOption<String?>(
                value = p.id,
                label = p.name,
                dotColor = DawaJewelBrushes.accentForKey(p.color),
            )
        }
    }
    EditorialFilterDropdown(
        options = options,
        selected = selectedId,
        onSelect = onSelect,
        prefixLabel = "Viewing",
        leadingIcon = DawaIcons.Users,
        modifier = Modifier.fillMaxWidth(),
    )
}

private fun formatDateAwareTime(millis: Long): String {
    val target = Date(millis)
    val now = Date()
    val timeStr = SimpleDateFormat("HH:mm", Locale.US).format(target)
    if (ScheduleLogic.isSameLocalDay(target, now)) return "Today · $timeStr"
    val tmr = java.util.Calendar.getInstance().apply {
        time = now
        add(java.util.Calendar.DAY_OF_YEAR, 1)
    }.time
    if (ScheduleLogic.isSameLocalDay(target, tmr)) return "Tomorrow · $timeStr"
    val dayStr = SimpleDateFormat("EEE, MMM d", Locale.US).format(target)
    return "$dayStr · $timeStr"
}

@Composable
private fun DailyTimelineSection(
    timeline: DailyTimelineResult,
    tones: CalmDashboardTones,
    onAction: (Reminder, String, String) -> Unit,
    onSnooze: (Reminder) -> Unit = {},
    onUndoLog: (String) -> Unit = {},
    onTakeLate: (Reminder, String, String) -> Unit = { _, _, _ -> },
    onAddReminder: () -> Unit,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        EditorialSectionHeader(
            index = "02",
            label = "Today's Regimen",
            title = "Daily",
            accent = "timeline",
            action = {
                NeuSurfaceCard(
                    modifier = Modifier.size(42.dp),
                    onClick = onAddReminder,
                    cornerRadius = 21.dp,
                    rimOverride = tones.sapphire.copy(alpha = 0.45f),
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = DawaIcons.Plus,
                            contentDescription = "Add Reminder",
                            tint = tones.sapphire,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            },
        )

        if (timeline.slots.isEmpty()) {
            NeuSurfaceCard(cornerRadius = 22.dp, contentPadding = PaddingValues(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    NeuIconWell(
                        icon = DawaIcons.TimeCircle,
                        accent = tones.slate,
                        size = 46.dp,
                        iconSize = 21.dp,
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "No schedules for today",
                            style = typo.body.copy(fontWeight = FontWeight.Medium),
                        )
                        Text(
                            text = "Tap + to set up exact medication reminders.",
                            style = typo.caption.copy(color = palette.mutedForeground),
                        )
                    }
                }
            }
        } else {
            val todayRef = remember { Date() }
            timeline.slots.forEach { entry ->
                val rem = entry.reminder
                val slotTime = entry.displayTime
                val loggedAction = if (entry.isActioned) entry.log?.action else null
                val isNextDose = !entry.isActioned && entry == timeline.overallNextSlot
                val isActionable = !entry.isActioned && (timeline.activeSlotPerReminder[rem.id] == entry || isNextDose)
                val accent = DawaJewelBrushes.accentForKey(rem.color)
                val dayBadgeLabel = if (!ScheduleLogic.isSameLocalDay(entry.scheduledDate, todayRef)) {
                    val tmr = java.util.Calendar.getInstance().apply {
                        time = todayRef
                        add(java.util.Calendar.DAY_OF_YEAR, 1)
                    }.time
                    if (ScheduleLogic.isSameLocalDay(entry.scheduledDate, tmr)) "TOMORROW"
                    else SimpleDateFormat("EEE d", Locale.US).format(entry.scheduledDate).uppercase(Locale.US)
                } else null

                NeuSurfaceCard(
                    cornerRadius = 22.dp,
                    accentTint = if (isActionable) accent else null,
                    contentPadding = PaddingValues(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                NeuInsetWell(
                                    cornerRadius = 12.dp,
                                    containerColor = accent.copy(alpha = if (palette.isDark) 0.16f else 0.09f),
                                    borderColor = accent.copy(alpha = if (palette.isDark) 0.25f else 0.18f),
                                ) {
                                    Text(
                                        text = slotTime,
                                        style = typo.monoEyebrow.copy(
                                            color = accent,
                                            fontSize = 11.5.sp,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                                if (dayBadgeLabel != null) {
                                    Text(
                                        text = dayBadgeLabel,
                                        style = typo.monoEyebrow.copy(
                                            color = tones.sapphire,
                                            fontSize = 8.sp,
                                        ),
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                                if (entry.offsetMinutes != 0) {
                                    val shiftLabel = "${if (entry.offsetMinutes > 0) "+" else ""}${entry.offsetMinutes}m"
                                    Text(
                                        text = shiftLabel,
                                        style = typo.monoEyebrow.copy(
                                            color = palette.mutedForeground,
                                            fontSize = 8.sp,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = rem.medicineName,
                                        style = typo.body.copy(fontWeight = FontWeight.Medium, fontSize = 15.5.sp),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (isNextDose) {
                                        Surface(
                                            shape = CircleShape,
                                            color = tones.sapphire,
                                        ) {
                                            Text(
                                                text = "NEXT",
                                                style = typo.monoEyebrow.copy(color = Color.White, fontSize = 7.5.sp),
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                maxLines = 1,
                                                softWrap = false,
                                            )
                                        }
                                    }
                                }
                                if (rem.dose.isNotBlank()) {
                                    Text(
                                        text = rem.dose,
                                        style = typo.caption.copy(color = palette.mutedForeground),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        if (loggedAction != null) {
                            val badgeTone = when (loggedAction) {
                                "taken" -> tones.sage
                                "missed" -> tones.crimson
                                else -> tones.slate
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (loggedAction == "missed" && entry.log != null) {
                                    Surface(
                                        modifier = Modifier
                                            .height(32.dp)
                                            .clip(CircleShape)
                                            .clickable { onTakeLate(rem, entry.log.id, entry.scheduledISO) },
                                        shape = CircleShape,
                                        color = tones.sapphire,
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(horizontal = 10.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = "Take Late",
                                                color = Color.White,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                softWrap = false,
                                            )
                                        }
                                    }
                                } else if (loggedAction in listOf("taken", "skipped") && entry.log != null) {
                                    NeuInsetWell(
                                        modifier = Modifier
                                            .height(32.dp)
                                            .clickable { onUndoLog(entry.log.id) },
                                        cornerRadius = 16.dp,
                                    ) {
                                        Text(
                                            text = "Undo",
                                            style = typo.caption.copy(
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = tones.slate,
                                            ),
                                            modifier = Modifier.padding(horizontal = 10.dp),
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }
                                NeuInsetWell(
                                    cornerRadius = 999.dp,
                                    containerColor = badgeTone.copy(alpha = if (palette.isDark) 0.16f else 0.10f),
                                    borderColor = badgeTone.copy(alpha = 0.28f),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        if (loggedAction == "taken") {
                                            SpringDoseCheckbox(
                                                checked = true,
                                                onCheckedChange = null,
                                                size = 16.dp,
                                                accentColor = badgeTone,
                                            )
                                        }
                                        Text(
                                            text = loggedAction.uppercase(),
                                            style = typo.monoEyebrow.copy(color = badgeTone, fontSize = 9.sp),
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }
                            }
                        } else if (isActionable) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                SpringDoseCheckbox(
                                    checked = false,
                                    onCheckedChange = { onAction(rem, entry.scheduledISO, "taken") },
                                    size = 24.dp,
                                    accentColor = tones.sage,
                                )
                                NeuInsetWell(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clickable { onSnooze(rem) },
                                    cornerRadius = 18.dp,
                                ) {
                                    Icon(
                                        imageVector = DawaIcons.Clock,
                                        contentDescription = "Snooze dose",
                                        tint = tones.sapphire,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                                NeuInsetWell(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clickable { onAction(rem, entry.scheduledISO, "skipped") },
                                    cornerRadius = 18.dp,
                                ) {
                                    Icon(
                                        imageVector = DawaIcons.CloseSquare,
                                        contentDescription = "Skip dose",
                                        tint = tones.slate,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                                Surface(
                                    modifier = Modifier
                                        .height(38.dp)
                                        .clip(CircleShape)
                                        .clickable { onAction(rem, entry.scheduledISO, "taken") },
                                    shape = CircleShape,
                                    color = tones.sapphire,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 13.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Icon(
                                            imageVector = DawaIcons.TickSquare,
                                            contentDescription = "Take",
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            text = "Take",
                                            color = Color.White,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }
                            }
                        } else {
                            NeuInsetWell(cornerRadius = 999.dp) {
                                Text(
                                    text = "UPCOMING",
                                    style = typo.monoEyebrow.copy(color = palette.mutedForeground, fontSize = 8.5.sp),
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickMoodCheckinCard(
    activeMood: Int?,
    tones: CalmDashboardTones,
    onMoodSelect: (Int) -> Unit,
    onOpenWellness: () -> Unit,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val moods = listOf(
        1 to ("😔" to "Low"),
        2 to ("😕" to "Meh"),
        3 to ("😐" to "Okay"),
        4 to ("🙂" to "Good"),
        5 to ("🤩" to "Great"),
    )

    NeuSurfaceCard(cornerRadius = 24.dp, contentPadding = PaddingValues(18.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f).padding(end = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "DAILY CHECK-IN",
                        style = typo.monoEyebrow.copy(fontSize = 9.sp, color = tones.sapphire),
                    )
                    Text(
                        text = "How are you feeling?",
                        style = typo.body.copy(fontSize = 16.sp, fontWeight = FontWeight.Medium),
                    )
                }
                NeuInsetWell(
                    modifier = Modifier
                        .size(38.dp)
                        .clickable(onClick = onOpenWellness),
                    cornerRadius = 19.dp,
                ) {
                    Icon(
                        imageVector = DawaIcons.ArrowRight,
                        contentDescription = "Open Wellness Journal",
                        tint = tones.sapphire,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            // Recessed Neumorphic Mood Tray
            NeuInsetWell(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 18.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    moods.forEach { (level, pair) ->
                        val (emoji, label) = pair
                        val selected = activeMood == level
                        val pillModifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .then(
                                if (selected) {
                                    Modifier
                                        .background(tones.surface)
                                        .border(1.dp, tones.sapphire.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                } else {
                                    Modifier
                                }
                            )
                            .clickable { onMoodSelect(level) }
                            .padding(vertical = 8.dp)

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = pillModifier,
                        ) {
                            LottieMoji(emoji = emoji, size = 38.dp, active = selected)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = label,
                                style = typo.caption.copy(
                                    fontSize = 11.sp,
                                    color = if (selected) tones.sapphire else palette.mutedForeground,
                                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                                ),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BentoAdherenceRingTile(
    adherencePercent: Int,
    streakDays: Int,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val reducedMotion = rememberReducedMotion()
    val animatedProgress by animateFloatAsState(
        targetValue = (adherencePercent / 100f).coerceIn(0f, 1f),
        animationSpec = if (reducedMotion) tween(0) else DawaMotion.editorialTween(620),
        label = "bento_adherence_ring",
    )
    NeuSurfaceCard(
        modifier = modifier,
        onClick = onClick,
        accentTint = accent,
        cornerRadius = 24.dp,
        contentPadding = PaddingValues(16.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NeuIconWell(
                    icon = DawaIcons.Activity,
                    accent = accent,
                    size = 38.dp,
                    iconSize = 18.dp,
                    cornerRadius = 12.dp,
                )
                NeuInsetWell(
                    cornerRadius = 999.dp,
                    containerColor = accent.copy(alpha = if (palette.isDark) 0.14f else 0.08f),
                    borderColor = accent.copy(alpha = 0.22f),
                ) {
                    Text(
                        text = "7D",
                        style = typo.monoEyebrow.copy(color = accent, fontSize = 8.5.sp),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier.size(60.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val strokeW = 5.dp.toPx()
                            val inset = strokeW / 2f + 2.dp.toPx()
                            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                            val arcTopLeft = Offset(inset, inset)
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val tickOuter = size.width / 2f - 0.5.dp.toPx()
                            val tickInner = tickOuter - 3.dp.toPx()

                            for (t in 0 until 12) {
                                val rad = ((t * 30.0) - 90.0) * (PI / 180.0)
                                drawLine(
                                    color = palette.foreground.copy(alpha = if (t % 3 == 0) 0.22f else 0.09f),
                                    start = Offset(center.x + cos(rad).toFloat() * tickInner, center.y + sin(rad).toFloat() * tickInner),
                                    end = Offset(center.x + cos(rad).toFloat() * tickOuter, center.y + sin(rad).toFloat() * tickOuter),
                                    strokeWidth = 1.dp.toPx(),
                                    cap = StrokeCap.Round,
                                )
                            }

                            drawArc(
                                color = palette.foreground.copy(alpha = if (palette.isDark) 0.12f else 0.08f),
                                startAngle = -90f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = arcTopLeft,
                                size = arcSize,
                                style = Stroke(width = strokeW, cap = StrokeCap.Round),
                            )
                            drawArc(
                                color = accent,
                                startAngle = -90f,
                                sweepAngle = 360f * animatedProgress,
                                useCenter = false,
                                topLeft = arcTopLeft,
                                size = arcSize,
                                style = Stroke(width = strokeW, cap = StrokeCap.Round),
                            )
                        }
                        Text(
                            text = "$adherencePercent%",
                            style = typo.metricNumeral.copy(
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.foreground,
                            ),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (adherencePercent >= 85) "Steady" else if (adherencePercent >= 60) "Building" else "Focus",
                            style = typo.body.copy(
                                fontSize = 16.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.foreground,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "$streakDays ${if (streakDays == 1) "day" else "days"} streak",
                            style = typo.caption.copy(color = palette.mutedForeground, fontSize = 11.5.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "ADHERENCE",
                        style = typo.monoEyebrow.copy(fontSize = 9.sp, color = accent),
                        maxLines = 1,
                        softWrap = false,
                    )
                    Icon(
                        imageVector = DawaIcons.ChevronRight,
                        contentDescription = null,
                        tint = palette.mutedForeground.copy(alpha = 0.6f),
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun BentoMedVaultCompactTile(
    totalUnits: Int,
    hasRefillWarning: Boolean,
    hasCriticalWarning: Boolean,
    activeMedsCount: Int,
    tones: CalmDashboardTones,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val accent = when {
        hasCriticalWarning -> tones.crimson
        hasRefillWarning -> tones.ochre
        else -> tones.teal
    }
    val stockFill = when {
        totalUnits <= 0 -> 0f
        activeMedsCount <= 0 -> 0.5f
        else -> (totalUnits / (activeMedsCount * 30f)).coerceIn(0.12f, 1f)
    }

    NeuSurfaceCard(
        modifier = modifier,
        onClick = onClick,
        accentTint = accent,
        cornerRadius = 22.dp,
        contentPadding = PaddingValues(13.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NeuIconWell(
                    icon = DawaIcons.Buy,
                    accent = accent,
                    size = 32.dp,
                    iconSize = 15.dp,
                    cornerRadius = 10.dp,
                )
                NeuInsetWell(
                    cornerRadius = 999.dp,
                    containerColor = accent.copy(alpha = if (palette.isDark) 0.14f else 0.08f),
                    borderColor = accent.copy(alpha = 0.22f),
                ) {
                    Text(
                        text = if (hasRefillWarning) "LOW" else "NDA",
                        style = typo.monoEyebrow.copy(color = accent, fontSize = 8.sp),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "$totalUnits",
                        style = typo.metricNumeral.copy(
                            fontSize = 20.sp,
                            lineHeight = 22.sp,
                            fontWeight = FontWeight.Light,
                            color = palette.foreground,
                        ),
                        maxLines = 1,
                        softWrap = false,
                    )
                    Text(
                        text = "units",
                        style = typo.caption.copy(color = palette.mutedForeground, fontSize = 10.5.sp),
                        modifier = Modifier.padding(bottom = 1.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(palette.foreground.copy(alpha = if (palette.isDark) 0.12f else 0.08f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(stockFill)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(accent),
                    )
                }
            }
        }
    }
}

@Composable
private fun BentoCompactCabinetTile(
    activeMedsCount: Int,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    NeuSurfaceCard(
        modifier = modifier,
        onClick = onClick,
        accentTint = accent,
        cornerRadius = 22.dp,
        contentPadding = PaddingValues(13.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NeuIconWell(
                    icon = DawaIcons.Pill,
                    accent = accent,
                    size = 32.dp,
                    iconSize = 15.dp,
                    cornerRadius = 10.dp,
                )
                Icon(
                    imageVector = DawaIcons.ChevronRight,
                    contentDescription = null,
                    tint = palette.mutedForeground.copy(alpha = 0.55f),
                    modifier = Modifier.size(14.dp),
                )
            }
            Column {
                Text(
                    text = "Medications",
                    style = typo.body.copy(fontWeight = FontWeight.Medium, fontSize = 13.5.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "$activeMedsCount in cabinet",
                    style = typo.caption.copy(color = palette.mutedForeground, fontSize = 11.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun BentoFamilyHubTile(
    patients: List<Patient>,
    tones: CalmDashboardTones,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    NeuSurfaceCard(
        modifier = modifier.fillMaxWidth(),
        onClick = onClick,
        accentTint = tones.sapphire,
        cornerRadius = 24.dp,
        contentPadding = PaddingValues(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f).padding(end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                NeuIconWell(
                    icon = DawaIcons.Users,
                    accent = tones.sapphire,
                    size = 42.dp,
                    iconSize = 19.dp,
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(tones.sage),
                        )
                        Text(
                            text = "CIRCLE OF CARE",
                            style = typo.monoEyebrow.copy(fontSize = 8.5.sp, color = tones.sage),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    Text(
                        text = "Family Hub",
                        style = typo.body.copy(fontWeight = FontWeight.Medium, fontSize = 15.5.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (patients.isEmpty()) {
                            "Add children or elders to track"
                        } else {
                            "${patients.size} ${if (patients.size == 1) "profile" else "profiles"} · Manage dependents"
                        },
                        style = typo.caption.copy(color = palette.mutedForeground, fontSize = 11.5.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (patients.isEmpty()) {
                NeuInsetWell(
                    modifier = Modifier.size(38.dp),
                    cornerRadius = 19.dp,
                    containerColor = tones.sapphire.copy(alpha = if (palette.isDark) 0.16f else 0.10f),
                    borderColor = tones.sapphire.copy(alpha = 0.28f),
                ) {
                    Icon(
                        imageVector = DawaIcons.AddUser,
                        contentDescription = "Add family member",
                        tint = tones.sapphire,
                        modifier = Modifier.size(17.dp),
                    )
                }
            } else {
                val visible = patients.take(3)
                val overflowCount = (patients.size - visible.size).coerceAtLeast(0)
                val avatarColors = listOf(tones.sapphire, tones.teal, tones.sage)
                val totalSlots = visible.size + if (overflowCount > 0) 1 else 0
                val stackWidth = (28 + (totalSlots - 1) * 20).dp
                Box(modifier = Modifier.width(stackWidth).height(32.dp), contentAlignment = Alignment.CenterStart) {
                    visible.forEachIndexed { idx, patient ->
                        val initial = patient.name.trim().firstOrNull()?.uppercase() ?: "?"
                        Box(
                            modifier = Modifier
                                .offset(x = (idx * 20).dp)
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(avatarColors[idx % avatarColors.size])
                                .border(2.dp, tones.surface, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = initial,
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    if (overflowCount > 0) {
                        Box(
                            modifier = Modifier
                                .offset(x = (visible.size * 20).dp)
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(tones.inset)
                                .border(2.dp, tones.surface, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "+$overflowCount",
                                color = palette.foreground,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BentoRemindersTile(
    takenToday: Int,
    totalToday: Int,
    nextDoseLabel: String,
    tones: CalmDashboardTones,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val doneRatio = if (totalToday > 0) (takenToday.toFloat() / totalToday.toFloat()).coerceIn(0f, 1f) else 0f
    val accent = if (totalToday > 0 && takenToday >= totalToday) tones.sage else tones.sapphire

    NeuSurfaceCard(
        modifier = modifier,
        onClick = onClick,
        accentTint = accent,
        cornerRadius = 22.dp,
        contentPadding = PaddingValues(15.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NeuIconWell(
                    icon = DawaIcons.Notification,
                    accent = accent,
                    size = 36.dp,
                    iconSize = 17.dp,
                    cornerRadius = 11.dp,
                )
                NeuInsetWell(
                    cornerRadius = 999.dp,
                    containerColor = accent.copy(alpha = if (palette.isDark) 0.14f else 0.08f),
                    borderColor = accent.copy(alpha = 0.22f),
                ) {
                    Text(
                        text = "$takenToday/$totalToday",
                        style = typo.monoEyebrow.copy(color = accent, fontSize = 9.sp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Column {
                    Text(
                        text = "Reminders",
                        style = typo.body.copy(fontWeight = FontWeight.Medium, fontSize = 14.5.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = nextDoseLabel,
                        style = typo.caption.copy(color = palette.mutedForeground, fontSize = 11.5.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(palette.foreground.copy(alpha = if (palette.isDark) 0.12f else 0.08f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(doneRatio)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(accent),
                    )
                }
            }
        }
    }
}

@Composable
private fun BentoWellnessTile(
    moodLabel: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    NeuSurfaceCard(
        modifier = modifier,
        onClick = onClick,
        accentTint = accent,
        cornerRadius = 22.dp,
        contentPadding = PaddingValues(15.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                NeuIconWell(
                    icon = DawaIcons.Heart,
                    accent = accent,
                    size = 36.dp,
                    iconSize = 17.dp,
                    cornerRadius = 11.dp,
                )
                Icon(
                    imageVector = DawaIcons.ChevronRight,
                    contentDescription = null,
                    tint = palette.mutedForeground.copy(alpha = 0.55f),
                    modifier = Modifier.size(14.dp).padding(top = 2.dp),
                )
            }
            Column {
                Text(
                    text = "Wellness",
                    style = typo.body.copy(fontWeight = FontWeight.Medium, fontSize = 14.5.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = moodLabel,
                    style = typo.caption.copy(color = palette.mutedForeground, fontSize = 11.5.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun BentoFeatureTile(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: String? = null,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    NeuSurfaceCard(
        modifier = modifier,
        onClick = onClick,
        accentTint = accent,
        cornerRadius = 22.dp,
        contentPadding = PaddingValues(15.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NeuIconWell(
                    icon = icon,
                    accent = accent,
                    size = 36.dp,
                    iconSize = 17.dp,
                    cornerRadius = 11.dp,
                )
                if (badge != null) {
                    NeuInsetWell(
                        cornerRadius = 999.dp,
                        containerColor = accent.copy(alpha = if (palette.isDark) 0.14f else 0.08f),
                        borderColor = accent.copy(alpha = 0.22f),
                    ) {
                        Text(
                            text = badge,
                            style = typo.monoEyebrow.copy(color = accent, fontSize = 8.sp),
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                } else {
                    Icon(
                        imageVector = DawaIcons.ChevronRight,
                        contentDescription = null,
                        tint = palette.mutedForeground.copy(alpha = 0.55f),
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
            Column {
                Text(
                    text = title,
                    style = typo.body.copy(fontWeight = FontWeight.Medium, fontSize = 14.sp),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = typo.caption.copy(color = palette.mutedForeground, fontSize = 11.5.sp),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun WellnessPulseBanner(
    userFirstName: String,
    sevenDayConsistency: Int,
    successStreak: Int,
    tones: CalmDashboardTones,
    haptics: NativeHapticsManager,
    specialDay: SpecialDayEvent? = null,
    specialDayAccent: Color = tones.sage,
    onDismissSpecialDay: () -> Unit = {},
    onSpecialDayAction: (SpecialDayEvent) -> Unit = {},
    onOpenReport: () -> Unit,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val context = LocalContext.current
    val view = LocalView.current
    val reducedMotion = rememberReducedMotion()
    val effectiveAccent = if (specialDay != null) specialDayAccent else tones.sage

    var quote by remember(userFirstName) {
        mutableStateOf(WellnessPulseQuoteStore.getSessionQuote(context, userFirstName))
    }
    var spinCount by remember { mutableStateOf(0) }
    val spinDegrees by animateFloatAsState(
        targetValue = spinCount * 180f,
        animationSpec = if (reducedMotion) tween(0) else DawaMotion.editorialTween(420),
        label = "pulse_swap_spin",
    )

    NeuSurfaceCard(
        accentTint = effectiveAccent,
        rimOverride = effectiveAccent.copy(alpha = 0.44f),
        cornerRadius = 26.dp,
        contentPadding = PaddingValues(20.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawWithCache {
                    val washBrush = Brush.radialGradient(
                        colors = listOf(
                            effectiveAccent.copy(alpha = if (palette.isDark) 0.16f else 0.11f),
                            tones.teal.copy(alpha = if (palette.isDark) 0.06f else 0.04f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.88f, size.height * 0.12f),
                        radius = size.maxDimension * 0.85f,
                    )
                    onDrawBehind {
                        drawRect(brush = washBrush)
                    }
                },
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EditorialEyebrow(
                    index = "04",
                    label = if (specialDay != null) "${specialDay.emoji} ${specialDay.title}" else "Wellness Pulse",
                    dotColor = effectiveAccent,
                )
                if (specialDay != null) {
                    NeuInsetWell(
                        modifier = Modifier
                            .size(34.dp)
                            .clickable {
                                haptics.selection(view)
                                onDismissSpecialDay()
                            },
                        cornerRadius = 17.dp,
                        containerColor = effectiveAccent.copy(alpha = if (palette.isDark) 0.14f else 0.10f),
                        borderColor = effectiveAccent.copy(alpha = 0.28f),
                    ) {
                        Icon(
                            imageVector = DawaIcons.CloseSquare,
                            contentDescription = "Dismiss special day greeting",
                            tint = effectiveAccent,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                } else {
                    NeuInsetWell(
                        modifier = Modifier
                            .size(36.dp)
                            .clickable {
                                haptics.selection(view)
                                spinCount++
                                quote = WellnessPulseQuoteStore.advanceQuote(context, userFirstName)
                            },
                        cornerRadius = 18.dp,
                        containerColor = tones.sage.copy(alpha = if (palette.isDark) 0.14f else 0.10f),
                        borderColor = tones.sage.copy(alpha = 0.28f),
                    ) {
                        Icon(
                            imageVector = DawaIcons.Swap,
                            contentDescription = "Next wellness quote",
                            tint = tones.sage,
                            modifier = Modifier
                                .size(16.dp)
                                .graphicsLayer { rotationZ = spinDegrees },
                        )
                    }
                }
            }

            if (specialDay != null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = specialDay.shortGreeting,
                        style = typo.displayMedium.copy(
                            fontFamily = typo.serifAccent.fontFamily,
                            fontStyle = typo.serifAccent.fontStyle,
                            fontSize = 25.sp,
                            lineHeight = 30.sp,
                            color = palette.foreground,
                        ),
                    )
                    Text(
                        text = specialDay.bannerMessage,
                        style = typo.body.copy(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            color = palette.mutedForeground,
                        ),
                    )
                    specialDay.secondaryTag?.let { tag ->
                        Text(
                            text = "Also today: $tag",
                            style = typo.caption.copy(color = effectiveAccent),
                        )
                    }
                }
            } else {
                Text(
                    text = "\u201C$quote\u201D",
                    style = typo.displayMedium.copy(
                        fontFamily = typo.serifAccent.fontFamily,
                        fontStyle = typo.serifAccent.fontStyle,
                        fontSize = 23.sp,
                        lineHeight = 29.sp,
                        color = palette.foreground,
                    ),
                )
            }

            NeuInsetWell(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 18.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "7-DAY CONSISTENCY",
                            style = typo.monoEyebrow.copy(fontSize = 8.5.sp, color = palette.mutedForeground),
                            maxLines = 1,
                            softWrap = false,
                        )
                        Text(
                            text = "$sevenDayConsistency%",
                            style = typo.metricNumeral.copy(
                                fontSize = 22.sp,
                                lineHeight = 24.sp,
                                fontWeight = FontWeight.Medium,
                                color = tones.sage,
                            ),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(32.dp)
                            .background(palette.border.copy(alpha = 0.7f)),
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "SUCCESS STREAK",
                            style = typo.monoEyebrow.copy(fontSize = 8.5.sp, color = palette.mutedForeground),
                            maxLines = 1,
                            softWrap = false,
                        )
                        Text(
                            text = "$successStreak ${if (successStreak == 1) "day" else "days"}",
                            style = typo.metricNumeral.copy(
                                fontSize = 22.sp,
                                lineHeight = 24.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.foreground,
                            ),
                        )
                    }
                }
            }

            if (specialDay != null && specialDay.actionLabel != null && specialDay.action != SpecialDayAction.NONE) {
                EditorialPillButton(
                    text = specialDay.actionLabel,
                    onClick = { onSpecialDayAction(specialDay) },
                    containerColor = effectiveAccent,
                    contentColor = Color.White,
                    trailingChip = {
                        Icon(
                            imageVector = DawaIcons.ArrowRight,
                            contentDescription = null,
                            tint = effectiveAccent,
                            modifier = Modifier.size(14.dp),
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                EditorialPillButton(
                    text = "Detailed Report",
                    onClick = onOpenReport,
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

private data class DiscoverSlide(
    val eyebrow: String,
    val titlePrefix: String,
    val titleAccent: String,
    val description: String,
    val cta: String,
    val route: String,
    val assetPath: String,
    val icon: ImageVector,
    val accent: Color,
)

@Composable
private fun DiscoverFeatureSlideshow(
    tones: CalmDashboardTones,
    haptics: NativeHapticsManager,
    onNavigate: (String) -> Unit,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val reducedMotion = rememberReducedMotion()

    val slides = remember(tones) {
        listOf(
            DiscoverSlide(
                eyebrow = "01 / FEATURED CAPABILITY",
                titlePrefix = "Identify any pill in ",
                titleAccent = "seconds",
                description = "Snap loose tablets, blister strips, or prescriptions to auto-fill dosage details instantly.",
                cta = "Open Scan",
                route = "scan",
                assetPath = "file:///android_asset/images/onboarding/step-2-scan.webp",
                icon = DawaIcons.Scan,
                accent = tones.sapphire,
            ),
            DiscoverSlide(
                eyebrow = "02 / HEALTH DISCOVERY",
                titlePrefix = "Timing shapes ",
                titleAccent = "absorption",
                description = "Pairing doses with clean water and steady local meal windows eases stomach upset and boosts efficacy.",
                cta = "Safety Check",
                route = "interactions",
                assetPath = "file:///android_asset/images/screens/interactions-safety.webp",
                icon = DawaIcons.Sparkles,
                accent = tones.sage,
            ),
            DiscoverSlide(
                eyebrow = "03 / FEATURED CAPABILITY",
                titlePrefix = "Care for your whole ",
                titleAccent = "household",
                description = "Switch effortlessly between children, elders, and your own schedule with separate alerts.",
                cta = "Open Family",
                route = "family",
                assetPath = "file:///android_asset/images/screens/family-hub.webp",
                icon = DawaIcons.Users,
                accent = tones.sapphire,
            ),
            DiscoverSlide(
                eyebrow = "04 / FEATURED CAPABILITY",
                titlePrefix = "Never run dry ",
                titleAccent = "unexpectedly",
                description = "Live consumption math alerts you days ahead and maps 3,800+ NDA-licensed pharmacies.",
                cta = "Open Vault",
                route = "medvault",
                assetPath = "file:///android_asset/images/screens/med-vault.webp",
                icon = DawaIcons.Buy,
                accent = tones.teal,
            ),
            DiscoverSlide(
                eyebrow = "05 / FEATURED CAPABILITY",
                titlePrefix = "Track mood, sleep & ",
                titleAccent = "vitality",
                description = "Log daily energy, symptoms, and local diet patterns so clinicians see the complete trend.",
                cta = "Open Wellness",
                route = "wellness",
                assetPath = "file:///android_asset/images/screens/wellness-tracker.webp",
                icon = DawaIcons.Heart,
                accent = tones.crimson,
            ),
            DiscoverSlide(
                eyebrow = "06 / HEALTH DISCOVERY",
                titlePrefix = "Cross timezones ",
                titleAccent = "safely",
                description = "Automatic schedule shift math and 100+ country drug customs guidance keep trips smooth.",
                cta = "Open Travel",
                route = "travel",
                assetPath = "file:///android_asset/images/screens/travel-companion.webp",
                icon = DawaIcons.Discovery,
                accent = tones.ochre,
            ),
        )
    }

    val pagerState = rememberPagerState(pageCount = { slides.size })
    val isDragged by pagerState.interactionSource.collectIsDraggedAsState()
    val slideProgress = remember { Animatable(0f) }

    LaunchedEffect(pagerState.currentPage, isDragged, reducedMotion) {
        slideProgress.snapTo(0f)
        if (reducedMotion || isDragged) {
            slideProgress.snapTo(1f)
            return@LaunchedEffect
        }
        slideProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 6000, easing = LinearEasing),
        )
        val nextPage = (pagerState.currentPage + 1) % slides.size
        pagerState.animateScrollToPage(nextPage)
    }

    val activeSlide = slides[pagerState.currentPage]

    NeuSurfaceCard(
        cornerRadius = 26.dp,
        accentTint = activeSlide.accent,
        contentPadding = PaddingValues(0.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth(),
            ) { page ->
                val slide = slides[page]
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Top Editorial Visual Banner with edge-blend scrim
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(152.dp),
                    ) {
                        DawaAssetImage(
                            assetPath = slide.assetPath,
                            contentDescription = "${slide.titlePrefix}${slide.titleAccent}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .drawWithCache {
                                    val scrim = Brush.verticalGradient(
                                        0f to Color.Black.copy(alpha = 0.28f),
                                        0.48f to Color.Transparent,
                                        1f to tones.surface,
                                    )
                                    onDrawBehind {
                                        drawRect(brush = scrim)
                                    }
                                },
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(tones.surface.copy(alpha = 0.90f))
                                    .border(1.dp, slide.accent.copy(alpha = 0.30f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = slide.icon,
                                    contentDescription = null,
                                    tint = slide.accent,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.42f))
                                    .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = "0${page + 1} / 0${slides.size}",
                                    style = typo.monoEyebrow.copy(color = Color.White, fontSize = 8.5.sp),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }

                    // Editorial Copy & CTA Body
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        EditorialEyebrow(
                            label = slide.eyebrow,
                            dotColor = slide.accent,
                        )
                        Text(
                            text = buildAnnotatedString {
                                append(slide.titlePrefix)
                                withStyle(
                                    SpanStyle(
                                        fontFamily = typo.serifAccent.fontFamily,
                                        fontStyle = typo.serifAccent.fontStyle,
                                        color = slide.accent,
                                    )
                                ) {
                                    append(slide.titleAccent)
                                }
                            },
                            style = typo.displaySmall.copy(
                                fontSize = 22.sp,
                                lineHeight = 27.sp,
                                color = palette.foreground,
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = slide.description,
                            style = typo.caption.copy(
                                color = palette.mutedForeground,
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp,
                            ),
                            minLines = 2,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(2.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            EditorialPillButton(
                                text = slide.cta,
                                onClick = {
                                    haptics.impact(HapticImpactStyle.LIGHT, view)
                                    onNavigate(slide.route)
                                },
                                containerColor = slide.accent,
                                contentColor = Color.White,
                                trailingChip = {
                                    Icon(
                                        imageVector = DawaIcons.ArrowRight,
                                        contentDescription = null,
                                        tint = slide.accent,
                                        modifier = Modifier.size(13.dp),
                                    )
                                },
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                NeuInsetWell(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clickable {
                                            haptics.selection(view)
                                            scope.launch {
                                                val prev = (pagerState.currentPage - 1 + slides.size) % slides.size
                                                pagerState.animateScrollToPage(prev)
                                            }
                                        },
                                    cornerRadius = 18.dp,
                                ) {
                                    Icon(
                                        imageVector = DawaIcons.ChevronLeft,
                                        contentDescription = "Previous slide",
                                        tint = palette.foreground,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                                NeuInsetWell(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clickable {
                                            haptics.selection(view)
                                            scope.launch {
                                                val next = (pagerState.currentPage + 1) % slides.size
                                                pagerState.animateScrollToPage(next)
                                            }
                                        },
                                    cornerRadius = 18.dp,
                                ) {
                                    Icon(
                                        imageVector = DawaIcons.ChevronRight,
                                        contentDescription = "Next slide",
                                        tint = palette.foreground,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Segmented Hairline Progress Rail
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                slides.forEachIndexed { index, slide ->
                    val isActive = index == pagerState.currentPage
                    val isPast = index < pagerState.currentPage
                    val trackColor = palette.foreground.copy(alpha = if (palette.isDark) 0.14f else 0.10f)
                    Box(
                        modifier = Modifier
                            .weight(if (isActive) 2.2f else 1f)
                            .height(14.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                haptics.selection(view)
                                scope.launch { pagerState.animateScrollToPage(index) }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.5.dp),
                        ) {
                            val radius = CornerRadius(size.height / 2f, size.height / 2f)
                            drawRoundRect(color = trackColor, cornerRadius = radius)
                            val fillFraction = when {
                                isActive -> slideProgress.value.coerceIn(0f, 1f)
                                isPast -> 1f
                                else -> 0f
                            }
                            if (fillFraction > 0f) {
                                drawRoundRect(
                                    color = if (isActive) activeSlide.accent else slide.accent.copy(alpha = 0.45f),
                                    size = Size(size.width * fillFraction, size.height),
                                    cornerRadius = radius,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
