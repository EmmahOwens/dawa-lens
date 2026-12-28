package com.dawainnovation.lens.feature.clinical

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import android.graphics.PointF
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.dawainnovation.lens.ui.components.DawaDialogTone
import com.dawainnovation.lens.ui.components.DawaEditorialDialog
import com.dawainnovation.lens.ui.components.SuppressWindowScrollbars
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dawainnovation.lens.core.data.cache.MapAssetCache
import com.dawainnovation.lens.core.data.cache.ScreenDataCache
import com.dawainnovation.lens.core.data.model.DoseLog
import com.dawainnovation.lens.core.data.model.Medicine
import com.dawainnovation.lens.core.data.model.Patient
import com.dawainnovation.lens.core.data.model.Reminder
import com.dawainnovation.lens.core.data.model.VitalityDataPoint
import com.dawainnovation.lens.core.data.model.VitalityDoseEntry
import com.dawainnovation.lens.core.data.model.VitalityRequest
import com.dawainnovation.lens.core.data.model.VitalityWellnessEntry
import com.dawainnovation.lens.core.data.model.WellnessLog
import com.dawainnovation.lens.core.data.repository.DawaRepository
import com.dawainnovation.lens.core.data.repository.ScheduleLogic
import com.dawainnovation.lens.core.network.DawaApiService
import com.dawainnovation.lens.core.network.NutritionalGuidanceResponse
import com.dawainnovation.lens.core.network.NutritionalRecommendation
import com.dawainnovation.lens.core.network.NutritionalWarning
import com.dawainnovation.lens.core.search.NativeSearchEngine
import com.dawainnovation.lens.core.util.CareReportDayCadence
import com.dawainnovation.lens.core.util.CareReportMedicationItem
import com.dawainnovation.lens.core.util.CareReportPdfData
import com.dawainnovation.lens.core.util.HapticImpactStyle
import com.dawainnovation.lens.core.util.HapticNotifyType
import com.dawainnovation.lens.core.util.NativeHapticsManager
import com.dawainnovation.lens.core.util.NativeLocationManager
import com.dawainnovation.lens.core.util.NativePdfReportGenerator
import com.dawainnovation.lens.core.util.VitalsLogic
import com.dawainnovation.lens.ui.components.BouncingPillsLoader
import com.dawainnovation.lens.ui.components.ClinicalEcgPulseTrace
import com.dawainnovation.lens.ui.components.ClinicalEcgTelemetryBadge
import com.dawainnovation.lens.ui.components.DawaAssetImage
import com.dawainnovation.lens.ui.components.DawaMarkdownText
import com.dawainnovation.lens.ui.components.DropdownOption
import com.dawainnovation.lens.ui.components.EditorialCard
import com.dawainnovation.lens.ui.components.EditorialEyebrow
import com.dawainnovation.lens.ui.components.EditorialFilterDropdown
import com.dawainnovation.lens.ui.components.EditorialIconActionButton
import com.dawainnovation.lens.ui.components.EditorialPanelCard
import com.dawainnovation.lens.ui.components.EditorialPillButton
import com.dawainnovation.lens.ui.components.EditorialSegmentRail
import com.dawainnovation.lens.ui.components.HairlineFigureKind
import com.dawainnovation.lens.ui.components.InteractiveHairlineFigure
import com.dawainnovation.lens.ui.components.JewelTone
import com.dawainnovation.lens.ui.components.LottieMoji
import com.dawainnovation.lens.ui.components.PageLoader
import com.dawainnovation.lens.ui.components.PillLoaderSize
import com.dawainnovation.lens.ui.components.RiveMoji
import com.dawainnovation.lens.ui.components.ScreenHeroImage
import com.dawainnovation.lens.ui.components.ScreenHeroMetric
import com.dawainnovation.lens.ui.icons.DawaIcons
import com.dawainnovation.lens.ui.theme.DawaMotion
import com.dawainnovation.lens.ui.theme.DawaShapes
import com.dawainnovation.lens.ui.theme.DawaTheme
import com.dawainnovation.lens.ui.theme.LocalIsActiveScreen
import com.dawainnovation.lens.ui.theme.rememberReducedMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// ─── Shared Clinical Insight & Vitality Helpers ───────────────────────────────

private data class ClinicalWellnessInsight(
    val score: Int,
    val status: String, // "improving" | "stable" | "declining"
    val summary: String,
    val keyInsight: String,
    val dosagePatterns: String?,
    val lifestyleAnalysis: String?,
    val recommendation: String?,
    val insights: List<String>,
    val actionItems: List<String>,
    val source: String, // "ai" | "local"
)

private fun buildLocalClinicalAssessment(
    doseLogs: List<DoseLog>,
    wellnessLogs: List<WellnessLog>,
    medicines: List<Medicine>,
    patientName: String = "your profile",
    reminders: List<Reminder> = emptyList(),
): ClinicalWellnessInsight {
    val cutoff = System.currentTimeMillis() - 7L * 86_400_000L
    val recentDoses = doseLogs.filter { l ->
        l.action != "snoozed" && (ScheduleLogic.parseIsoToDate(l.actionTime)?.time ?: 0L) >= cutoff
    }
    val adh = if (recentDoses.isNotEmpty()) {
        (recentDoses.count { it.action == "taken" } * 100) / recentDoses.size
    } else 85

    val symptomLogs = wellnessLogs.filter { it.type != "food" }
    val avgMood = symptomLogs.mapNotNull { it.mood }.takeIf { it.isNotEmpty() }?.average() ?: 3.8
    val avgEnergy = symptomLogs.mapNotNull { it.energy }.takeIf { it.isNotEmpty() }?.average() ?: 3.6
    val score = ((adh * 0.65) + ((avgMood / 5.0) * 100.0 * 0.20) + ((avgEnergy / 5.0) * 100.0 * 0.15))
        .roundToInt()
        .coerceIn(0, 100)

    val status = when {
        score >= 75 -> "improving"
        score >= 50 -> "stable"
        else -> "declining"
    }

    val summary = "Across the past 7 days, **$patientName** recorded **$adh% medication adherence** across **${medicines.size}** active ${if (medicines.size == 1) "medication" else "medications"}, paired with an average mood of **${String.format(Locale.US, "%.1f", avgMood)}/5** and vitality of **${String.format(Locale.US, "%.0f", avgEnergy * 20)}%**."
    val dosagePatterns = if (recentDoses.isEmpty()) {
        "No dose actions recorded in the 7-day window yet. Logging doses as Taken or Skipped enables interval-drift correlation."
    } else {
        val missed = recentDoses.count { it.action == "missed" }
        if (missed == 0) "Zero missed doses recorded over the past 7 days — steady therapeutic plasma coverage."
        else "$missed missed ${if (missed == 1) "interval" else "intervals"} detected this week; tightening alarm lead times can smooth coverage."
    }
    val allSymptoms = symptomLogs.flatMap { it.symptoms.orEmpty() }
    val topSym = allSymptoms.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
    val lifestyle = if (topSym != null) {
        "Most frequently logged body signal: **$topSym**. Track hydration and meal timing relative to dosing windows."
    } else {
        "Mood and energy logs remain balanced with no recurring adverse symptom clusters."
    }

    val patterns = buildList {
        add("7-day adherence sits at **$adh%** (${recentDoses.count { it.action == "taken" }}/${recentDoses.size} logged doses taken).")
        if (symptomLogs.isNotEmpty()) {
            add("Recorded **${symptomLogs.size}** wellness check-ins with average mood **${String.format(Locale.US, "%.1f", avgMood)}/5**.")
        }
        if (medicines.any { m ->
                ScheduleLogic.calculateRefillStatus(m, reminders)?.let { it.isLow || it.isWarning } == true
            }
        ) {
            add("One or more tracked medications in Med Vault are approaching refill threshold.")
        }
    }
    val actions = buildList {
        if (adh < 85) add("Anchor daily doses to a consistent morning or evening meal routine to lift adherence above 85%.")
        else add("Maintain your current dosing cadence and continue logging daily mood and Ugandan meal checks.")
        if (topSym != null) add("Share your **$topSym** symptom log with your pharmacist or clinician at your next review.")
    }

    return ClinicalWellnessInsight(
        score = score,
        status = status,
        summary = summary,
        keyInsight = patterns.first(),
        dosagePatterns = dosagePatterns,
        lifestyleAnalysis = lifestyle,
        recommendation = actions.firstOrNull(),
        insights = patterns,
        actionItems = actions,
        source = "local",
    )
}

private fun parseClinicalInsightJson(
    obj: JsonObject,
    fallback: ClinicalWellnessInsight,
): ClinicalWellnessInsight {
    val rawScore = obj["score"]?.jsonPrimitive?.doubleOrNull
        ?: obj["correlationScore"]?.jsonPrimitive?.doubleOrNull
        ?: fallback.score.toDouble()
    val score = rawScore.roundToInt().coerceIn(0, 100)
    val status = obj["status"]?.jsonPrimitive?.content?.lowercase()
        ?.takeIf { it in listOf("improving", "stable", "declining") }
        ?: if (score >= 75) "improving" else if (score >= 50) "stable" else "declining"

    val insightsArr = (obj["insights"] as? JsonArray)
        ?.mapNotNull { runCatching { it.jsonPrimitive.content }.getOrNull()?.takeIf { s -> s.isNotBlank() } }
        .orEmpty()
    val actionsArr = (obj["actionItems"] as? JsonArray)
        ?.mapNotNull { runCatching { it.jsonPrimitive.content }.getOrNull()?.takeIf { s -> s.isNotBlank() } }
        .orEmpty()

    val summary = obj["summary"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: fallback.summary
    val keyInsight = obj["insight"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
        ?: insightsArr.firstOrNull()
        ?: summary
    val recommendation = obj["recommendation"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
        ?: actionsArr.firstOrNull()
        ?: fallback.recommendation

    return ClinicalWellnessInsight(
        score = score,
        status = status,
        summary = summary,
        keyInsight = keyInsight,
        dosagePatterns = obj["dosagePatterns"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: fallback.dosagePatterns,
        lifestyleAnalysis = obj["lifestyleAnalysis"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: fallback.lifestyleAnalysis,
        recommendation = recommendation,
        insights = insightsArr.ifEmpty { fallback.insights },
        actionItems = actionsArr.ifEmpty { fallback.actionItems },
        source = "ai",
    )
}

private fun buildWellnessPayload(
    doseLogs: List<DoseLog>,
    wellnessLogs: List<WellnessLog>,
    medicines: List<Medicine>,
    patientContext: JsonObject? = null,
): JsonObject = buildJsonObject {
    put(
        "doseLogs",
        JsonArray(
            doseLogs.take(70).map { l ->
                buildJsonObject {
                    put("id", l.id)
                    put("medicineName", l.medicineName)
                    put("dose", l.dose)
                    put("scheduledTime", l.scheduledTime)
                    put("actionTime", l.actionTime)
                    put("action", l.action)
                }
            }
        ),
    )
    put(
        "wellnessLogs",
        JsonArray(
            wellnessLogs.take(50).map { w ->
                buildJsonObject {
                    put("id", w.id)
                    put("type", w.type)
                    put("timestamp", w.timestamp)
                    put(
                        "data",
                        buildJsonObject {
                            w.mood?.let { put("mood", it) }
                            w.energy?.let { put("energy", it) }
                            w.symptoms?.let { syms -> put("symptoms", JsonArray(syms.map { JsonPrimitive(it) })) }
                            w.notes?.let { put("meal", it) }
                        },
                    )
                }
            }
        ),
    )
    put(
        "medicines",
        JsonArray(
            medicines.filter { it.isConflict != true }.map { m ->
                buildJsonObject {
                    put("id", m.id)
                    put("name", m.name)
                    put("dosage", m.dosage)
                    m.genericName?.let { put("genericName", it) }
                }
            }
        ),
    )
    if (patientContext != null) {
        put("patientContext", patientContext)
    }
}

private suspend fun computeSevenDayVitality(
    searchEngine: NativeSearchEngine,
    doseLogs: List<DoseLog>,
    wellnessLogs: List<WellnessLog>,
): List<VitalityDataPoint> {
    val dayFmt = SimpleDateFormat("yyyyMMdd", Locale.US)
    val labelFmt = SimpleDateFormat("EEE", Locale.US)
    val dayKeys = mutableListOf<Int>()
    val dayNames = mutableListOf<String>()

    for (offset in 6 downTo 0) {
        val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -offset) }
        dayKeys += dayFmt.format(cal.time).toInt()
        dayNames += labelFmt.format(cal.time)
    }

    val doseEntries = doseLogs.filter { it.action != "snoozed" }.mapNotNull { l ->
        val d = ScheduleLogic.parseIsoToDate(l.actionTime) ?: return@mapNotNull null
        VitalityDoseEntry(dayKey = dayFmt.format(d).toInt(), taken = l.action == "taken")
    }
    val wellEntries = wellnessLogs.mapNotNull { w ->
        val d = ScheduleLogic.parseIsoToDate(w.timestamp) ?: return@mapNotNull null
        VitalityWellnessEntry(
            dayKey = dayFmt.format(d).toInt(),
            ts = d.time.toDouble(),
            mood = w.mood?.toDouble(),
            energy = w.energy?.toDouble(),
        )
    }

    val rustRes = searchEngine.computeVitalitySummary(
        VitalityRequest(dayKeys, dayNames, doseEntries, wellEntries)
    )
    if (rustRes.isNotEmpty()) return rustRes

    return dayNames.mapIndexed { idx, name ->
        val key = dayKeys[idx]
        val dayDoses = doseEntries.filter { it.dayKey == key }
        val adh = if (dayDoses.isNotEmpty()) (dayDoses.count { it.taken } * 100.0) / dayDoses.size else 100.0
        val dayWell = wellEntries.lastOrNull { it.dayKey == key }
        VitalityDataPoint(
            name = name,
            adherence = adh,
            energy = dayWell?.energy?.let { (it.toInt().coerceIn(1, 5)) * 20 },
            mood = dayWell?.mood?.let { (it.toInt().coerceIn(1, 5)) * 20 },
        )
    }
}

// ─── 1. Wellness Hub Screen (`WellnessPage.tsx` + `WellnessInsightCard.tsx` 1:1) ─

private data class SymptomCategorySpec(
    val name: String,
    val icon: ImageVector,
    val options: List<String>,
)

private val SYMPTOM_CATEGORIES = listOf(
    SymptomCategorySpec(
        name = "Physical",
        icon = DawaIcons.Activity,
        options = listOf("Headache", "Stomach Ache", "Nausea", "Dizziness", "Fatigue", "Pain", "Fever"),
    ),
    SymptomCategorySpec(
        name = "Mental",
        icon = DawaIcons.Brain,
        options = listOf("Good Focus", "Relaxed", "Anxious", "Stressed", "Happy", "Irritable"),
    ),
    SymptomCategorySpec(
        name = "Treatment",
        icon = DawaIcons.Bolt,
        options = listOf("Dry Mouth", "Insomnia", "Appetite Change", "Metallic Taste"),
    ),
)

private val MOOD_EMOJIS = listOf(
    Triple(1, "😔", "Low"),
    Triple(2, "😕", "Meh"),
    Triple(3, "😐", "Okay"),
    Triple(4, "🙂", "Good"),
    Triple(5, "🤩", "Great"),
)

private val MOOD_THEME_NAMES = mapOf(
    1 to "Calming Rose",
    2 to "Warm Amber",
    3 to "Balanced Indigo",
    4 to "Fresh Emerald",
    5 to "Radiant Violet",
)

private val UGANDAN_MEAL_FAVORITES = listOf(
    "Matooke & G-nut Sauce",
    "Fish Stew & Kalo",
    "Katogo with Beans",
    "Steamed Luwombo",
    "Mukene & Posho",
    "Nakati & Sweet Potatoes",
    "Nsenene (Grasshoppers)",
    "Roasted Gonja",
)

private data class MealSafetyVerdict(
    val risk: String, // "Safe" | "Medium" | "High"
    val verdict: String,
    val explanation: String,
)

private data class EmotionDayBar(
    val dateKey: String,
    val dayLabel: String,
    val fullDateLabel: String,
    val dateMillis: Long,
    val isToday: Boolean,
    val mood: Float?,
    val energy: Float?,
)

private data class CachedNutritionalGuidanceSnapshot(
    val guidance: NutritionalGuidanceResponse?,
    val timingAdvice: String?,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WellnessScreen(
    repository: DawaRepository,
    searchEngine: NativeSearchEngine,
    apiService: DawaApiService,
    haptics: NativeHapticsManager,
    screenCache: ScreenDataCache? = null,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val scope = rememberCoroutineScope()

    val medicines by repository.scopedMedicines.collectAsStateWithLifecycle()
    val reminders by repository.scopedReminders.collectAsStateWithLifecycle()
    val doseLogs by repository.scopedDoseLogs.collectAsStateWithLifecycle()
    val wellnessLogs by repository.scopedWellnessLogs.collectAsStateWithLifecycle()
    val prefs by repository.prefsFlow.collectAsStateWithLifecycle()
    val isOnline by repository.isOnline.collectAsStateWithLifecycle()

    var activeTab by remember { mutableStateOf("journal") } // "journal" | "food"
    val dayKeyFmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val todayKey = remember { dayKeyFmt.format(Date()) }
    var selectedDateKey by remember { mutableStateOf(todayKey) }

    // 7-day sparkline bars (`useEmotionSparkline` in WellnessPage.tsx)
    val emotionWeek = remember(wellnessLogs, todayKey) {
        val shortDayFmt = SimpleDateFormat("EEE", Locale.US)
        val fullFmt = SimpleDateFormat("EEEE · MMM d, yyyy", Locale.US)
        val rawBars = (6 downTo 0).map { offset ->
            val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -offset) }
            val dKey = dayKeyFmt.format(cal.time)
            val dayEntries = wellnessLogs.filter { l ->
                l.type != "food" && l.type != "vitals" && (ScheduleLogic.parseIsoToDate(l.timestamp)?.let { dayKeyFmt.format(it) } == dKey)
            }
            val mAvg = dayEntries.mapNotNull { it.mood }.takeIf { it.isNotEmpty() }?.average()?.toFloat()
            val eAvg = dayEntries.mapNotNull { it.energy }.takeIf { it.isNotEmpty() }?.average()?.toFloat()
            EmotionDayBar(
                dateKey = dKey,
                dayLabel = shortDayFmt.format(cal.time),
                fullDateLabel = if (dKey == todayKey) "Today · ${SimpleDateFormat("MMM d, yyyy", Locale.US).format(cal.time)}" else fullFmt.format(cal.time),
                dateMillis = cal.timeInMillis,
                isToday = dKey == todayKey,
                mood = mAvg,
                energy = eAvg,
            )
        }
        rawBars
    }

    val selectedDayBar = emotionWeek.find { it.dateKey == selectedDateKey } ?: emotionWeek.last()
    val latestDayLog = remember(wellnessLogs, selectedDateKey) {
        wellnessLogs
            .filter { l -> l.type != "food" && l.type != "vitals" && ScheduleLogic.parseIsoToDate(l.timestamp)?.let { dayKeyFmt.format(it) } == selectedDateKey }
            .maxByOrNull { ScheduleLogic.parseIsoToDate(it.timestamp)?.time ?: 0L }
    }

    var mood by remember { mutableIntStateOf(3) }
    var energy by remember { mutableIntStateOf(3) }
    var symptoms by remember { mutableStateOf<List<String>>(emptyList()) }
    var customSymptomInput by remember { mutableStateOf("") }
    var journalNotes by remember { mutableStateOf("") }
    var reflectionSaving by remember { mutableStateOf(false) }

    LaunchedEffect(latestDayLog, selectedDateKey) {
        if (latestDayLog != null) {
            mood = (latestDayLog.mood ?: 3).coerceIn(1, 5)
            energy = (latestDayLog.energy ?: 3).coerceIn(1, 5)
            symptoms = latestDayLog.symptoms.orEmpty()
            journalNotes = latestDayLog.notes.orEmpty()
        } else {
            mood = 3
            energy = 3
            symptoms = emptyList()
            journalNotes = ""
        }
    }

    // Wellness Insight Card state (seeded synchronously from ScreenDataCache)
    val wellnessInsightKey = remember(prefs.selectedPatientId, wellnessLogs.size, doseLogs.size, medicines.size, isOnline) {
        "wellness_insight|${prefs.selectedPatientId.orEmpty()}|${wellnessLogs.size}|${doseLogs.size}|${medicines.size}|$isOnline"
    }
    var insight by remember(wellnessInsightKey, screenCache) {
        mutableStateOf(screenCache?.get<ClinicalWellnessInsight>(wellnessInsightKey))
    }
    var insightLoading by remember { mutableStateOf(false) }

    suspend fun loadWellnessInsight(force: Boolean = false) {
        if (!force) {
            val cached = screenCache?.get<ClinicalWellnessInsight>(wellnessInsightKey)
            if (cached != null) {
                insight = cached
                return
            }
            if (insight != null) return
        }
        if (wellnessLogs.isEmpty() && doseLogs.isEmpty() && medicines.isEmpty()) return
        insightLoading = true
        val fallback = buildLocalClinicalAssessment(doseLogs, wellnessLogs, medicines, reminders = reminders)
        val fresh = if (isOnline) {
            runCatching {
                val res = apiService.getWellnessInsight(buildWellnessPayload(doseLogs, wellnessLogs, medicines))
                parseClinicalInsightJson(res, fallback)
            }.getOrDefault(fallback)
        } else {
            fallback
        }
        insight = fresh
        screenCache?.put(wellnessInsightKey, fresh)
        insightLoading = false
    }

    LaunchedEffect(wellnessInsightKey) {
        loadWellnessInsight(force = false)
    }

    // Food Log & AI Nutritional Guard state (seeded synchronously from ScreenDataCache)
    val wellnessNutritionKey = remember(prefs.selectedPatientId, medicines, isOnline) {
        "wellness_nutrition|${prefs.selectedPatientId.orEmpty()}|${medicines.joinToString(",") { it.id }}|$isOnline"
    }
    val cachedNutrition = remember(wellnessNutritionKey, screenCache) {
        screenCache?.get<CachedNutritionalGuidanceSnapshot>(wellnessNutritionKey)
    }
    var meal by remember { mutableStateOf("") }
    var mealLoading by remember { mutableStateOf(false) }
    var mealSafety by remember { mutableStateOf<MealSafetyVerdict?>(null) }
    var nutritionalGuidance by remember(wellnessNutritionKey, screenCache) {
        mutableStateOf(cachedNutrition?.guidance)
    }
    var timingAdviceText by remember(wellnessNutritionKey, screenCache) {
        mutableStateOf(cachedNutrition?.timingAdvice)
    }
    var guidanceLoading by remember { mutableStateOf(false) }

    LaunchedEffect(wellnessNutritionKey) {
        if (medicines.isEmpty()) {
            nutritionalGuidance = null
            timingAdviceText = null
            return@LaunchedEffect
        }
        val cached = screenCache?.get<CachedNutritionalGuidanceSnapshot>(wellnessNutritionKey)
        if (cached != null) {
            nutritionalGuidance = cached.guidance
            timingAdviceText = cached.timingAdvice
            guidanceLoading = false
            return@LaunchedEffect
        }
        guidanceLoading = true
        val localRules = FoodDrugCsvEngine.matchForMedicines(
            context,
            medicines.map { "${it.name} ${it.genericName.orEmpty()}".trim() },
            "",
        )
        val offlineFallback = NutritionalGuidanceResponse(
            recommendations = listOf(
                NutritionalRecommendation("Clean Boiled / Filtered Water", "Supports renal clearance and gentle tablet dissolution for ${medicines.first().name}."),
                NutritionalRecommendation("Steamed Matooke, Sweet Potatoes & Greens", "Provides steady potassium, fiber, and gastric protection alongside daily regimens."),
            ),
            warnings = localRules.take(3).map { r ->
                NutritionalWarning(
                    food = "${r.localFood} (${r.severity.uppercase()})",
                    explanation = "${r.risk} — ${r.guidance}",
                )
            },
        )

        val resolvedGuidance = if (isOnline) {
            runCatching {
                val payload = buildJsonObject {
                    put(
                        "medicines",
                        JsonArray(
                            medicines.map { m ->
                                buildJsonObject {
                                    put("id", m.id)
                                    put("name", m.name)
                                    put("dosage", m.dosage)
                                    m.genericName?.let { put("genericName", it) }
                                }
                            }
                        ),
                    )
                }
                apiService.getNutritionalGuidance(payload)
            }.getOrNull()?.takeIf { it.recommendations.isNotEmpty() || it.warnings.isNotEmpty() } ?: offlineFallback
        } else {
            offlineFallback
        }
        val resolvedTiming = if (localRules.any { it.spacingHours > 0 }) {
            localRules.filter { it.spacingHours > 0 }
                .take(2)
                .mapIndexed { idx, r -> "${idx + 1}. Space **${r.drugGeneric}** and **${r.localFood}** by at least **${r.spacingHours} hours**." }
                .joinToString("\n\n")
        } else {
            "1. Take oral medications with a full glass of clean water.\n\n2. Space dairy, iron-rich mukene, or calcium supplements 2 hours apart from antibiotics unless your label states take with food."
        }
        nutritionalGuidance = resolvedGuidance
        timingAdviceText = resolvedTiming
        screenCache?.put(wellnessNutritionKey, CachedNutritionalGuidanceSnapshot(resolvedGuidance, resolvedTiming))
        guidanceLoading = false
    }

    val recentReflections = remember(wellnessLogs) {
        wellnessLogs
            .sortedByDescending { ScheduleLogic.parseIsoToDate(it.timestamp)?.time ?: 0L }
            .take(10)
    }

    var deleteLogCandidate by remember { mutableStateOf<WellnessLog?>(null) }
    if (deleteLogCandidate != null) {
        val target = deleteLogCandidate!!
        DawaEditorialDialog(
            onDismissRequest = { deleteLogCandidate = null },
            tone = DawaDialogTone.DESTRUCTIVE,
            eyebrow = "WELLNESS LOG",
            eyebrowIndex = "01",
            icon = DawaIcons.Trash2,
            title = "Delete Reflection Entry?",
            message = "Remove this wellness entry permanently?",
            confirmLabel = "Delete",
            onConfirm = {
                scope.launch { repository.deleteWellnessLog(target.id) }
                deleteLogCandidate = null
            },
            dismissLabel = "Cancel",
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // 01 / Editorial Split Hero
        item(key = "well_hero", contentType = "hero") {
        ScreenHeroImage(
            indexLabel = "01",
            assetPath = "images/screens/wellness-tracker.webp",
            alt = "Person checking daily wellness on a smartphone with warm morning tea",
            eyebrow = "Daily Check-in · Mind & Body",
            title = "Wellness Hub",
            accentWord = "Hub",
            subtitle = "Sync your mood, energy, symptoms, and daily Ugandan nutrition alongside your treatment.",
        )

        }

        // AI Wellness Insight Card (`WellnessInsightCard.tsx` 1:1)
        if (insightLoading) {
            item(key = "well_insight_loading", contentType = "loading") {
            EditorialCard {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ClinicalEcgTelemetryBadge(
                        label = "Streaming Vitality Telemetry",
                        active = true,
                        accentColor = palette.primary,
                    )
                    PageLoader(inline = true, label = "Synthesizing wellness intelligence...")
                }
            }
            }
        } else if (insight != null) {
            item(key = "well_insight_card", contentType = "insight") {
            WellnessInsightComposableCard(
                insight = insight!!,
                onRefresh = {
                    haptics.selection(view)
                    scope.launch { loadWellnessInsight(force = true) }
                },
            )
            }
        }

        // Segmented Pill Switcher: Journal | Vitals | Food Log
        item(key = "well_tabs", contentType = "tabs") {
        EditorialSegmentRail(
            options = listOf("journal" to "Journal", "vitals" to "Vitals", "food" to "Food Log"),
            selected = activeTab,
            onSelect = {
                haptics.selection(view)
                activeTab = it
            },
        )
        }

        if (activeTab == "journal") {
            // 02 / Daily Vibe Card
            item(key = "well_daily_vibe", contentType = "journal_card") {
            EditorialCard {
                Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            EditorialEyebrow(
                                index = "02",
                                label = "Daily Vibe",
                                dotColor = if (prefs.adaptiveMoodEnabled) palette.primary else palette.success,
                            )
                            Text(
                                text = selectedDayBar.fullDateLabel,
                                style = typo.caption.copy(color = palette.mutedForeground),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Surface(
                            shape = DawaShapes.pill,
                            color = if (latestDayLog != null) palette.primary.copy(alpha = 0.10f) else palette.secondary,
                            border = BorderStroke(
                                1.dp,
                                if (latestDayLog != null) palette.primary.copy(alpha = 0.25f) else palette.border,
                            ),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                if (latestDayLog != null) {
                                    Icon(DawaIcons.CheckCircle, contentDescription = null, tint = palette.primary, modifier = Modifier.size(11.dp))
                                }
                                Text(
                                    text = if (latestDayLog != null) "RECORDED" else "CHECK-IN",
                                    style = typo.monoEyebrow.copy(
                                        fontSize = 9.5.sp,
                                        color = if (latestDayLog != null) palette.primary else palette.mutedForeground,
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }

                    // Vitality Level (20% - 100%)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            Text("VITALITY LEVEL", style = typo.monoEyebrow.copy(fontSize = 10.sp, color = palette.mutedForeground))
                            Text(
                                text = "${energy * 20}%",
                                style = typo.metricNumeral.copy(fontSize = 28.sp, fontWeight = FontWeight.Light, color = palette.foreground),
                            )
                        }
                        Slider(
                            value = energy.toFloat(),
                            onValueChange = { energy = it.roundToInt().coerceIn(1, 5) },
                            valueRange = 1f..5f,
                            steps = 3,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Icon(DawaIcons.Bolt, contentDescription = null, tint = palette.mutedForeground.copy(alpha = 0.45f), modifier = Modifier.size(12.dp))
                            Icon(DawaIcons.Bolt, contentDescription = null, tint = palette.primary, modifier = Modifier.size(12.dp))
                        }
                    }

                    // Current Mood (5 Animated Lottie Emojis)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "CURRENT MOOD",
                            style = typo.monoEyebrow.copy(fontSize = 10.sp, color = palette.mutedForeground),
                            maxLines = 1,
                            softWrap = false,
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MOOD_EMOJIS.forEach { (lvl, emoji, label) ->
                                val isSel = mood == lvl
                                val bg = when {
                                    isSel && prefs.adaptiveMoodEnabled -> palette.primary
                                    isSel -> palette.foreground
                                    else -> palette.secondary.copy(alpha = 0.55f)
                                }
                                val fg = when {
                                    isSel && prefs.adaptiveMoodEnabled -> Color.White
                                    isSel -> palette.background
                                    else -> palette.foreground
                                }
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable {
                                            haptics.selection(view)
                                            mood = lvl
                                        },
                                    shape = RoundedCornerShape(16.dp),
                                    color = bg,
                                    border = BorderStroke(1.dp, if (isSel) bg else palette.border.copy(alpha = 0.75f)),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        LottieMoji(emoji = emoji, size = 30.dp, active = isSel)
                                        Text(
                                            text = label,
                                            style = typo.caption.copy(
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = fg,
                                            ),
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            }

            // 03 / Body Scan (3 Symptom Categories + Save Daily Reflection)
            item(key = "well_body_scan", contentType = "journal_card") {
            EditorialCard {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        EditorialEyebrow(
                            index = "03",
                            label = "Body Scan",
                            dotColor = palette.primary,
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                        )
                        if (symptoms.isNotEmpty()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Surface(
                                    shape = DawaShapes.pill,
                                    color = palette.primary.copy(alpha = 0.12f),
                                ) {
                                    Text(
                                        text = "${symptoms.size}",
                                        style = typo.metricNumeral.copy(
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = palette.primary,
                                        ),
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                    )
                                }
                                EditorialIconActionButton(
                                    icon = DawaIcons.Trash2,
                                    contentDescription = "Clear all ${symptoms.size} symptoms",
                                    onClick = { symptoms = emptyList() },
                                    size = 38.dp,
                                    iconSize = 16.dp,
                                    containerColor = palette.destructive.copy(alpha = 0.10f),
                                    contentColor = palette.destructive,
                                    borderColor = palette.destructive.copy(alpha = 0.28f),
                                )
                            }
                        }
                    }

                    val symptomOptions = remember(symptoms) {
                        listOf(
                            DropdownOption(
                                value = "",
                                label = if (symptoms.isEmpty()) "Select physical, mental, or treatment signal..." else "${symptoms.size} active — tap to toggle",
                            )
                        ) + SYMPTOM_CATEGORIES.flatMap { cat ->
                            cat.options.map { opt ->
                                val picked = symptoms.any { it.equals(opt, ignoreCase = true) }
                                DropdownOption(
                                    value = opt,
                                    label = if (picked) "✓ $opt" else opt,
                                    groupHeader = cat.name,
                                )
                            }
                        }
                    }
                    EditorialFilterDropdown(
                        options = symptomOptions,
                        selected = "",
                        onSelect = { opt ->
                            if (opt.isNotBlank()) {
                                haptics.selection(view)
                                val picked = symptoms.any { it.equals(opt, ignoreCase = true) }
                                symptoms = if (picked) {
                                    symptoms.filterNot { it.equals(opt, ignoreCase = true) }
                                } else {
                                    symptoms + opt
                                }
                            }
                        },
                        prefixLabel = "Signals",
                        leadingIcon = DawaIcons.Activity,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (symptoms.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            symptoms.forEach { opt ->
                                Surface(
                                    shape = DawaShapes.pill,
                                    color = palette.primary,
                                    border = BorderStroke(1.dp, palette.primary),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = opt,
                                            style = typo.caption.copy(
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color.White,
                                            ),
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .clickable {
                                                    haptics.selection(view)
                                                    symptoms = symptoms.filterNot { it.equals(opt, ignoreCase = true) }
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = DawaIcons.ClosePlain,
                                                contentDescription = "Remove $opt",
                                                tint = Color.White.copy(alpha = 0.9f),
                                                modifier = Modifier.size(12.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Custom Symptom Adder + Free-text Personal Journal Note
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = customSymptomInput,
                            onValueChange = { customSymptomInput = it },
                            label = { Text("Custom symptom") },
                            placeholder = { Text("e.g. Ankle swelling") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedButton(
                            onClick = {
                                val clean = customSymptomInput.trim()
                                if (clean.isNotEmpty() && symptoms.none { it.equals(clean, true) }) {
                                    symptoms = symptoms + clean
                                }
                                customSymptomInput = ""
                            },
                            shape = DawaShapes.pill,
                        ) { Text("+ Add") }
                    }
                    OutlinedTextField(
                        value = journalNotes,
                        onValueChange = { journalNotes = it },
                        label = { Text("Personal Journal Note (optional)") },
                        placeholder = { Text("Side effects, sleep quality, or questions for your doctor...") },
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Button(
                        onClick = {
                            haptics.impact(HapticImpactStyle.MEDIUM, view)
                            reflectionSaving = true
                            scope.launch {
                                val reflectionObj = if (isOnline) {
                                    runCatching {
                                        val req = buildJsonObject {
                                            put("mood", mood)
                                            put("energy", energy)
                                            put("symptoms", JsonArray(symptoms.map { JsonPrimitive(it) }))
                                            put(
                                                "medicines",
                                                JsonArray(
                                                    medicines.map { m ->
                                                        buildJsonObject {
                                                            put("name", m.name)
                                                            put("dosage", m.dosage)
                                                        }
                                                    }
                                                ),
                                            )
                                        }
                                        apiService.getEmotionReflection(req)
                                    }.getOrNull()
                                } else null

                                val finalReflection = reflectionObj?.takeIf { it.reflection.isNotBlank() }
                                val cleanNotes = journalNotes.trim().ifBlank { null }
                                val dataJson = buildJsonObject {
                                    put("mood", mood)
                                    put("energy", energy)
                                    put("symptoms", JsonArray(symptoms.map { JsonPrimitive(it) }))
                                    cleanNotes?.let { put("notes", it) }
                                    if (finalReflection != null) {
                                        put(
                                            "aiReflection",
                                            buildJsonObject {
                                                put("reflection", finalReflection.reflection)
                                                put("affirmation", finalReflection.affirmation)
                                                put("tip", finalReflection.tip)
                                            },
                                        )
                                    }
                                }

                                val ts = if (selectedDayBar.isToday) {
                                    ScheduleLogic.nowIso()
                                } else {
                                    SimpleDateFormat("yyyy-MM-dd'T'12:00:00.000'Z'", Locale.US).format(Date(selectedDayBar.dateMillis))
                                }

                                repository.addWellnessLog(
                                    WellnessLog(
                                        id = "",
                                        type = "symptom",
                                        timestamp = ts,
                                        mood = mood,
                                        energy = energy,
                                        symptoms = symptoms,
                                        notes = cleanNotes,
                                        data = dataJson,
                                    )
                                )
                                haptics.notify(HapticNotifyType.SUCCESS, view)
                                reflectionSaving = false
                            }
                        },
                        enabled = !reflectionSaving,
                        shape = DawaShapes.pill,
                        colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                    ) {
                        Icon(DawaIcons.CheckCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = when {
                                reflectionSaving -> "Generating Reflection…"
                                latestDayLog != null -> "Update Daily Reflection"
                                else -> "Save Daily Reflection"
                            },
                            style = typo.labelLarge.copy(color = Color.White, fontWeight = FontWeight.SemiBold),
                        )
                    }
                }
            }
            }
        } else if (activeTab == "vitals") {
            item(key = "well_vitals_tab", contentType = "vitals_tab") {
                VitalsTabContent(
                    wellnessLogs = wellnessLogs,
                    onSaveVitals = { log -> repository.addWellnessLog(log) },
                    onDeleteLog = { id -> repository.deleteWellnessLog(id) },
                )
            }
        } else {
            // TAB 2: FOOD LOG (`02 / Plate Analysis` + Ugandan Favorites + Safety Check + Record Meal + AI Nutritional Guard)
            item(key = "well_food_tab", contentType = "food_tab") {
            Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
            EditorialCard {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    EditorialEyebrow(index = "02", label = "Plate Analysis", dotColor = palette.warning)

                    OutlinedTextField(
                        value = meal,
                        onValueChange = { meal = it },
                        placeholder = { Text("What's on your plate? (e.g. Matooke & G-nut sauce, Mukene, chai...)") },
                        minLines = 3,
                        maxLines = 5,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    val mealOptions = remember {
                        listOf(DropdownOption(value = "", label = "Choose a Ugandan staple...")) +
                            UGANDAN_MEAL_FAVORITES.map { preset -> DropdownOption(value = preset, label = preset) }
                    }
                    EditorialFilterDropdown(
                        options = mealOptions,
                        selected = if (UGANDAN_MEAL_FAVORITES.contains(meal)) meal else "",
                        onSelect = { preset ->
                            if (preset.isNotBlank()) {
                                haptics.selection(view)
                                meal = preset
                            }
                        },
                        prefixLabel = "Local Meal",
                        leadingIcon = DawaIcons.Utensils,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = {
                                if (meal.isBlank()) return@Button
                                haptics.impact(HapticImpactStyle.MEDIUM, view)
                                scope.launch {
                                    repository.addWellnessLog(
                                        WellnessLog(
                                            id = "",
                                            type = "food",
                                            timestamp = ScheduleLogic.nowIso(),
                                            notes = meal.trim(),
                                            data = buildJsonObject {
                                                put("meal", meal.trim())
                                                mealSafety?.let { ms ->
                                                    put(
                                                        "safety",
                                                        buildJsonObject {
                                                            put("risk", ms.risk)
                                                            put("verdict", ms.verdict)
                                                            put("explanation", ms.explanation)
                                                        },
                                                    )
                                                }
                                            },
                                        )
                                    )
                                    meal = ""
                                    mealSafety = null
                                }
                            },
                            enabled = !mealLoading && meal.isNotBlank(),
                            shape = DawaShapes.pill,
                            colors = ButtonDefaults.buttonColors(containerColor = palette.warning),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                        ) {
                            Text("Record Meal", style = typo.labelLarge.copy(color = Color.White, fontWeight = FontWeight.SemiBold))
                        }

                        EditorialIconActionButton(
                            icon = DawaIcons.ShieldCheck,
                            contentDescription = "Check Meal Safety",
                            enabled = !mealLoading && meal.isNotBlank(),
                            size = 46.dp,
                            iconSize = 20.dp,
                            containerColor = palette.warning.copy(alpha = 0.12f),
                            contentColor = palette.warning,
                            borderColor = palette.warning.copy(alpha = 0.35f),
                            onClick = {
                                if (meal.isBlank()) return@EditorialIconActionButton
                                haptics.impact(HapticImpactStyle.LIGHT, view)
                                mealLoading = true
                                scope.launch {
                                    val offlineRules = FoodDrugCsvEngine.matchForMedicines(
                                        context,
                                        medicines.map { "${it.name} ${it.genericName.orEmpty()}".trim() },
                                        meal,
                                    )
                                    val fallbackVerdict = if (offlineRules.isEmpty()) {
                                        MealSafetyVerdict(
                                            risk = "Safe",
                                            verdict = "Compatible with Active Regimen",
                                            explanation = "No known adverse food-drug conflict detected between '$meal' and your ${medicines.size} active medications.",
                                        )
                                    } else {
                                        val top = offlineRules.first()
                                        val r = if (top.severity.lowercase() in listOf("critical", "high")) "High" else "Medium"
                                        MealSafetyVerdict(
                                            risk = r,
                                            verdict = "${top.localFood} × ${top.drugGeneric}",
                                            explanation = "${top.risk} ${top.guidance}",
                                        )
                                    }

                                    mealSafety = if (isOnline && medicines.isNotEmpty()) {
                                        runCatching {
                                            val payload = buildJsonObject {
                                                put("mealDescription", meal)
                                                put(
                                                    "medicines",
                                                    JsonArray(
                                                        medicines.map { m ->
                                                            buildJsonObject {
                                                                put("name", m.name)
                                                                put("dosage", m.dosage)
                                                                m.genericName?.let { put("genericName", it) }
                                                            }
                                                        }
                                                    ),
                                                )
                                            }
                                            val res = apiService.checkMealSafety(payload)
                                            MealSafetyVerdict(
                                                risk = res["risk"]?.jsonPrimitive?.content ?: fallbackVerdict.risk,
                                                verdict = res["verdict"]?.jsonPrimitive?.content ?: fallbackVerdict.verdict,
                                                explanation = res["explanation"]?.jsonPrimitive?.content ?: fallbackVerdict.explanation,
                                            )
                                        }.getOrDefault(fallbackVerdict)
                                    } else {
                                        fallbackVerdict
                                    }
                                    mealLoading = false
                                }
                            },
                        )
                    }

                    if (mealLoading) {
                        PageLoader(inline = true, label = "Analyzing meal against active prescriptions...")
                    }

                    // AI Meal Verdict Card
                    mealSafety?.let { ms ->
                        val vColor = when (ms.risk) {
                            "Safe" -> palette.success
                            "Medium" -> palette.warning
                            else -> palette.destructive
                        }
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = vColor.copy(alpha = 0.08f),
                            border = BorderStroke(1.5.dp, vColor.copy(alpha = 0.28f)),
                        ) {
                            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(vColor),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = if (ms.risk == "Safe") DawaIcons.ShieldCheck else DawaIcons.AlertTriangle,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                    Column {
                                        Text("AI VERDICT", style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = palette.mutedForeground))
                                        Text(ms.verdict, style = typo.titleMedium.copy(fontWeight = FontWeight.Bold))
                                    }
                                }
                                DawaMarkdownText(
                                    markdown = ms.explanation,
                                    textColor = palette.foreground,
                                    fontSize = 12.8.sp,
                                    lineHeight = 19.sp,
                                )
                            }
                        }
                    }

                    // AI Nutritional Guard
                    if (guidanceLoading || nutritionalGuidance != null) {
                        HorizontalDivider(color = palette.border.copy(alpha = 0.55f))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(DawaIcons.ShieldCheck, contentDescription = null, tint = palette.warning, modifier = Modifier.size(15.dp))
                            Text(
                                text = "AI NUTRITIONAL GUARD",
                                style = typo.monoEyebrow.copy(color = palette.warning, fontWeight = FontWeight.Bold, fontSize = 10.sp),
                            )
                        }

                        if (guidanceLoading) {
                            BouncingPillsLoader(size = PillLoaderSize.SM)
                        } else {
                            nutritionalGuidance?.recommendations?.forEach { rec ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = palette.success.copy(alpha = 0.07f),
                                    border = BorderStroke(1.dp, palette.success.copy(alpha = 0.18f)),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        Icon(DawaIcons.Utensils, contentDescription = null, tint = palette.success, modifier = Modifier.size(15.dp))
                                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text(rec.food, style = typo.caption.copy(fontWeight = FontWeight.Bold, color = palette.foreground))
                                            DawaMarkdownText(
                                                markdown = rec.benefit,
                                                textColor = palette.mutedForeground,
                                                fontSize = 11.8.sp,
                                                lineHeight = 17.sp,
                                            )
                                        }
                                    }
                                }
                            }

                            nutritionalGuidance?.warnings?.forEach { warn ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = palette.destructive.copy(alpha = 0.06f),
                                    border = BorderStroke(1.dp, palette.destructive.copy(alpha = 0.18f)),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        Icon(DawaIcons.AlertTriangle, contentDescription = null, tint = palette.destructive, modifier = Modifier.size(15.dp))
                                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            if (warn.food.isNotBlank()) {
                                                Text(
                                                    text = warn.food.uppercase(),
                                                    style = typo.monoEyebrow.copy(color = palette.destructive, fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                                                )
                                            }
                                            DawaMarkdownText(
                                                markdown = warn.explanation,
                                                textColor = palette.mutedForeground,
                                                fontSize = 11.8.sp,
                                                lineHeight = 17.sp,
                                            )
                                        }
                                    }
                                }
                            }

                            if (!timingAdviceText.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = palette.secondary.copy(alpha = 0.5f),
                                    border = BorderStroke(1.dp, palette.border),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        Icon(DawaIcons.Coffee, contentDescription = null, tint = palette.mutedForeground, modifier = Modifier.size(15.dp))
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(
                                                text = "ADMINISTRATION & TIMING ADVICE",
                                                style = typo.monoEyebrow.copy(fontSize = 9.sp, color = palette.mutedForeground),
                                            )
                                            DawaMarkdownText(
                                                markdown = timingAdviceText!!,
                                                textColor = palette.mutedForeground,
                                                fontSize = 11.8.sp,
                                                lineHeight = 17.sp,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            }
            }
        }

        // 7-Day Emotion Trend Capsule & Stem Graph (`WellnessPage.tsx` lines 1005-1121 1:1)
        item(key = "well_sparkline", contentType = "sparkline") {
        EditorialCard {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFF3B82F6)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(DawaIcons.TrendingUp, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                        }
                        Text(
                            text = "7-DAY TREND",
                            style = typo.monoEyebrow.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = palette.mutedForeground),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color(0xFF52D696)))
                            Text("MOOD", style = typo.monoEyebrow.copy(fontSize = 9.sp, color = palette.mutedForeground), maxLines = 1, softWrap = false)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color(0xFF3B82F6)))
                            Text("ENERGY", style = typo.monoEyebrow.copy(fontSize = 9.sp, color = palette.mutedForeground), maxLines = 1, softWrap = false)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    emotionWeek.forEach { bar ->
                        val isSel = bar.dateKey == selectedDateKey
                        val hasData = bar.mood != null || bar.energy != null
                        val moodDp = ((bar.mood ?: 0f) / 5f * 54f).coerceAtLeast(if (bar.mood != null) 24f else 0f).dp
                        val energyDp = ((bar.energy ?: 0f) / 5f * 40f).coerceAtLeast(if (bar.energy != null) 14f else 0f).dp

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isSel) palette.primary.copy(alpha = 0.10f) else Color.Transparent)
                                .border(
                                    width = if (isSel) 1.5.dp else 0.dp,
                                    color = if (isSel) palette.primary else Color.Transparent,
                                    shape = RoundedCornerShape(14.dp),
                                )
                                .clickable {
                                    haptics.selection(view)
                                    selectedDateKey = bar.dateKey
                                }
                                .padding(vertical = 8.dp, horizontal = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(96.dp),
                                contentAlignment = Alignment.BottomCenter,
                            ) {
                                if (hasData) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Bottom,
                                    ) {
                                        if (bar.mood != null) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(0.76f)
                                                    .height(moodDp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(Color(0xFF52D696)),
                                            )
                                        }
                                        if (bar.energy != null) {
                                            Box(
                                                modifier = Modifier
                                                    .width(3.5.dp)
                                                    .height(energyDp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFF3B82F6)),
                                            )
                                        }
                                    }
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(0.6f)
                                            .height(3.dp)
                                            .clip(CircleShape)
                                            .background(if (isSel) palette.primary else palette.border),
                                    )
                                }
                            }

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = bar.dayLabel.uppercase(),
                                    style = typo.monoEyebrow.copy(
                                        fontSize = 9.5.sp,
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSel) palette.primary else palette.mutedForeground,
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                                if (bar.isToday) {
                                    Text(
                                        text = "NOW",
                                        style = typo.monoEyebrow.copy(fontSize = 7.5.sp, color = palette.primary),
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

        // Recent Reflections Feed (`WellnessPage.tsx` lines 1124-1274 1:1)
        item(key = "well_reflections_hdr", contentType = "section_header") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Recent Reflections",
                style = typo.titleMedium.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
            )
            Text(
                text = "LAST 10",
                style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = palette.mutedForeground),
                maxLines = 1,
                softWrap = false,
            )
        }

        }

        if (recentReflections.isEmpty()) {
            item(key = "well_reflections_empty", contentType = "empty") {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = palette.secondary.copy(alpha = 0.3f),
                border = BorderStroke(1.dp, palette.border),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(DawaIcons.Heart, contentDescription = null, tint = palette.mutedForeground.copy(alpha = 0.45f), modifier = Modifier.size(28.dp))
                    Text("Your wellness journey starts here", style = typo.titleSmall.copy(color = palette.mutedForeground))
                    Text("LOG YOUR FIRST VIBE OR MEAL", style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = palette.mutedForeground.copy(alpha = 0.7f)))
                }
            }
            }
        } else {
            items(
                items = recentReflections,
                key = { it.id },
                contentType = { "reflection_card" },
            ) { log ->
                WellnessReflectionFeedItem(
                    log = log,
                    onDelete = { deleteLogCandidate = log },
                )
            }
        }
    }
}

@Composable
private fun WellnessInsightComposableCard(
    insight: ClinicalWellnessInsight,
    onRefresh: () -> Unit,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography

    val (statusLabel, statusColor, statusIcon) = when (insight.status) {
        "improving" -> Triple("Improving", palette.success, DawaIcons.TrendingUp)
        "declining" -> Triple("Declining", palette.destructive, DawaIcons.TrendingUp)
        else -> Triple("Stable", palette.warning, DawaIcons.Activity)
    }

    val animProgress by animateFloatAsState(
        targetValue = (insight.score / 100f).coerceIn(0f, 1f),
        animationSpec = DawaMotion.editorialTween(700),
        label = "healthScoreBar",
    )

    EditorialCard(cornerRadius = 20.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(palette.primary.copy(alpha = 0.10f))
                            .border(1.dp, palette.primary.copy(alpha = 0.22f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(DawaIcons.Brain, contentDescription = null, tint = palette.primary, modifier = Modifier.size(20.dp))
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Wellness Intelligence",
                            style = typo.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Surface(
                            shape = DawaShapes.pill,
                            color = statusColor.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, statusColor.copy(alpha = 0.25f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(statusIcon, contentDescription = null, tint = statusColor, modifier = Modifier.size(11.dp))
                                Text(
                                    text = statusLabel.uppercase(),
                                    style = typo.monoEyebrow.copy(fontSize = 9.sp, color = statusColor, fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    EditorialIconActionButton(
                        icon = DawaIcons.RefreshCw,
                        contentDescription = "Refresh wellness insight",
                        onClick = onRefresh,
                        size = 40.dp,
                        iconSize = 17.dp,
                    )
                    Column(horizontalAlignment = Alignment.End) {
                        Text("SCORE", style = typo.monoEyebrow.copy(fontSize = 8.5.sp, color = palette.mutedForeground), maxLines = 1, softWrap = false)
                        Text(
                            text = buildAnnotatedString {
                                withStyle(SpanStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, color = palette.primary)) {
                                    append("${insight.score}")
                                }
                                withStyle(SpanStyle(fontSize = 11.5.sp, color = palette.mutedForeground)) {
                                    append("/100")
                                }
                            },
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            // Score progress bar
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(palette.muted),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animProgress)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(statusColor),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("POOR", style = typo.monoEyebrow.copy(fontSize = 8.5.sp, color = palette.mutedForeground.copy(alpha = 0.6f)))
                    Text("EXCELLENT", style = typo.monoEyebrow.copy(fontSize = 8.5.sp, color = palette.mutedForeground.copy(alpha = 0.6f)))
                }
            }

            if (insight.summary.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(15.dp),
                    color = palette.primary.copy(alpha = 0.06f),
                    border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.14f)),
                ) {
                    Column(modifier = Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("SUMMARY", style = typo.monoEyebrow.copy(fontSize = 9.sp, color = palette.primary))
                        DawaMarkdownText(
                            markdown = insight.summary,
                            textColor = palette.foreground,
                            fontSize = 12.5.sp,
                            lineHeight = 18.5.sp,
                        )
                    }
                }
            }

            if (insight.keyInsight.isNotBlank() && insight.keyInsight != insight.summary) {
                Surface(
                    shape = RoundedCornerShape(15.dp),
                    color = palette.secondary.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, palette.border),
                ) {
                    Column(modifier = Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("KEY INSIGHT", style = typo.monoEyebrow.copy(fontSize = 9.sp, color = palette.mutedForeground))
                        DawaMarkdownText(
                            markdown = insight.keyInsight,
                            textColor = palette.foreground,
                            fontSize = 12.5.sp,
                            lineHeight = 18.5.sp,
                        )
                    }
                }
            }

            if (!insight.lifestyleAnalysis.isNullOrBlank()) {
                DawaMarkdownText(
                    markdown = insight.lifestyleAnalysis,
                    textColor = palette.mutedForeground,
                    fontSize = 11.8.sp,
                    lineHeight = 17.sp,
                )
            }

            if (!insight.recommendation.isNullOrBlank()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(palette.warning.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(DawaIcons.Bolt, contentDescription = null, tint = palette.warning, modifier = Modifier.size(11.dp))
                    }
                    DawaMarkdownText(
                        markdown = insight.recommendation,
                        textColor = palette.mutedForeground,
                        fontSize = 12.sp,
                        lineHeight = 17.5.sp,
                    )
                }
            }

            HorizontalDivider(color = palette.border.copy(alpha = 0.5f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(DawaIcons.Info, contentDescription = null, tint = palette.mutedForeground, modifier = Modifier.size(11.dp))
                    Text(
                        text = "Personalized for your treatment",
                        style = typo.caption.copy(fontSize = 10.5.sp, color = palette.mutedForeground),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    repeat(3) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(palette.primary.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(DawaIcons.Heart, contentDescription = null, tint = palette.primary, modifier = Modifier.size(9.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WellnessReflectionFeedItem(
    log: WellnessLog,
    onDelete: () -> Unit,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography

    val logMood = log.mood ?: log.data?.get("mood")?.jsonPrimitive?.intOrNull
    val logEnergy = log.energy ?: log.data?.get("energy")?.jsonPrimitive?.intOrNull
    val logSymptoms = log.symptoms ?: (log.data?.get("symptoms") as? JsonArray)?.mapNotNull { it.jsonPrimitive.content }
    val mealText = log.data?.get("meal")?.jsonPrimitive?.content ?: log.notes.orEmpty()
    val aiRefObj = log.data?.get("aiReflection") as? JsonObject
    val refText = aiRefObj?.get("reflection")?.jsonPrimitive?.content
    val refAffirm = aiRefObj?.get("affirmation")?.jsonPrimitive?.content
    val refTip = aiRefObj?.get("tip")?.jsonPrimitive?.content

    val moodEmoji = when (logMood) {
        5 -> "🤩"
        4 -> "🙂"
        3 -> "😐"
        2 -> "😕"
        1 -> "😔"
        else -> null
    }
    val tsLabel = remember(log.timestamp) {
        ScheduleLogic.parseIsoToDate(log.timestamp)?.let {
            SimpleDateFormat("MMM d • h:mm a", Locale.US).format(it)
        } ?: log.timestamp.take(16)
    }

    EditorialCard(contentPadding = PaddingValues(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(
                            if (log.type == "food") palette.warning.copy(alpha = 0.12f)
                            else palette.success.copy(alpha = 0.12f)
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        log.type == "food" -> Icon(DawaIcons.Utensils, contentDescription = null, tint = palette.warning, modifier = Modifier.size(20.dp))
                        moodEmoji != null -> LottieMoji(emoji = moodEmoji, size = 26.dp, active = true)
                        else -> Icon(DawaIcons.Bolt, contentDescription = null, tint = palette.success, modifier = Modifier.size(20.dp))
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = if (log.type == "food") "NUTRITIONAL LOG" else "VITALITY CHECK",
                                style = typo.monoEyebrow.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = palette.foreground),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = tsLabel.uppercase(),
                                style = typo.monoEyebrow.copy(fontSize = 8.5.sp, color = palette.mutedForeground),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        EditorialIconActionButton(
                            icon = DawaIcons.Trash2,
                            contentDescription = "Delete reflection",
                            onClick = onDelete,
                            size = 38.dp,
                            iconSize = 16.dp,
                            containerColor = palette.secondary.copy(alpha = 0.65f),
                            contentColor = palette.mutedForeground,
                        )
                    }

                    val desc = when {
                        log.type == "food" -> mealText.ifBlank { "Logged a meal" }
                        !logSymptoms.isNullOrEmpty() -> "Feeling: ${logSymptoms.joinToString(", ")}"
                        logMood != null -> "Mood: ${if (logMood >= 4) "Positive" else if (logMood <= 2) "Low" else "Steady"}"
                        else -> log.notes ?: "Logged a check-in"
                    }
                    Text(desc, style = typo.caption.copy(color = palette.mutedForeground, fontWeight = FontWeight.SemiBold))

                    if (log.type != "food" && (logMood != null || logEnergy != null)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 3.dp)) {
                            if (logMood != null) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("MOOD", style = typo.monoEyebrow.copy(fontSize = 8.5.sp, color = palette.mutedForeground))
                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        (1..5).forEach { n ->
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .clip(RoundedCornerShape(2.dp))
                                                    .background(if (n <= logMood) palette.success else palette.muted),
                                            )
                                        }
                                    }
                                }
                            }
                            if (logEnergy != null) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("ENERGY", style = typo.monoEyebrow.copy(fontSize = 8.5.sp, color = palette.mutedForeground))
                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        (1..5).forEach { n ->
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .clip(RoundedCornerShape(2.dp))
                                                    .background(if (n <= logEnergy) palette.primary else palette.muted),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Embedded AI Reflection Card (`WellnessPage.tsx` lines 1233-1268 1:1)
            if (!refText.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = palette.primary.copy(alpha = 0.05f),
                    border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.16f)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(DawaIcons.Sparkles, contentDescription = null, tint = palette.primary, modifier = Modifier.size(13.dp))
                            Text("AI REFLECTION", style = typo.monoEyebrow.copy(fontSize = 9.sp, color = palette.primary, fontWeight = FontWeight.Bold))
                        }
                        Text(refText, style = typo.caption.copy(color = palette.foreground, lineHeight = 18.sp))

                        if (!refAffirm.isNullOrBlank()) {
                            Surface(
                                shape = DawaShapes.pill,
                                color = palette.success.copy(alpha = 0.10f),
                                border = BorderStroke(1.dp, palette.success.copy(alpha = 0.22f)),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    RiveMoji(emoji = "✨", size = 14.dp)
                                    Text(
                                        text = refAffirm,
                                        style = typo.caption.copy(
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontStyle = FontStyle.Italic,
                                            color = palette.success,
                                        ),
                                    )
                                }
                            }
                        }

                        if (!refTip.isNullOrBlank()) {
                            HorizontalDivider(color = palette.primary.copy(alpha = 0.12f))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Icon(DawaIcons.Bolt, contentDescription = null, tint = palette.warning, modifier = Modifier.size(12.dp))
                                Text(refTip, style = typo.caption.copy(fontSize = 11.sp, color = palette.mutedForeground))
                            }
                        }
                    }
                }
            }
        }
    }
}

// ─── 2. Vitality Trends 2D Interactive Chart (`VitalityTrends2D.tsx` 1:1) ─────

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VitalityTrendsCanvasCard(
    points: List<VitalityDataPoint>,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val density = LocalDensity.current

    var showAdherence by remember { mutableStateOf(true) }
    var showEnergy by remember { mutableStateOf(true) }
    var showMood by remember { mutableStateOf(true) }
    var scrubbedIndex by remember(points) { mutableStateOf<Int?>(null) }

    val blue = Color(0xFF3B82F6)
    val emerald = Color(0xFF10B981)
    val violet = Color(0xFFA855F7)

    val isNoData = remember(points) {
        points.isEmpty() || points.all { it.energy == null && it.mood == null && it.adherence == 100.0 }
    }

    val infinite = rememberInfiniteTransition(label = "vitalityTodayPulse")
    val pulseFrac by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "vitalityPulseFrac",
    )

    fun normalizeStarRating(raw: Int?): Int? {
        if (raw == null) return null
        val stars = if (raw > 5) (raw / 20.0).roundToInt() else raw
        return stars.coerceIn(1, 5)
    }

    fun buildSmoothSpline(pts: List<Offset>): Path {
        val p = Path()
        if (pts.isEmpty()) return p
        p.moveTo(pts.first().x, pts.first().y)
        for (i in 0 until pts.size - 1) {
            val curr = pts[i]
            val next = pts[i + 1]
            val dx = (next.x - curr.x) * 0.40f
            p.cubicTo(curr.x + dx, curr.y, next.x - dx, next.y, next.x, next.y)
        }
        return p
    }

    fun buildSmoothArea(pts: List<Offset>, bottomY: Float): Path {
        val p = buildSmoothSpline(pts)
        if (pts.isEmpty()) return p
        p.lineTo(pts.last().x, bottomY)
        p.lineTo(pts.first().x, bottomY)
        p.close()
        return p
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = palette.card,
        border = BorderStroke(1.dp, palette.border),
        shadowElevation = if (palette.isDark) 0.dp else 1.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header (`VitalityTrends2D.tsx` lines 144-151 1:1)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = DawaIcons.TrendingUp,
                        contentDescription = null,
                        tint = palette.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Vitality Trends",
                        style = typo.body.copy(
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.foreground,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    ClinicalEcgPulseTrace(
                        width = 36.dp,
                        height = 13.dp,
                        active = true,
                        accentColor = palette.primary,
                    )
                }
                Surface(
                    shape = DawaShapes.pill,
                    color = palette.muted.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, palette.border),
                ) {
                    Text(
                        text = "7D",
                        style = typo.monoEyebrow.copy(
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.mutedForeground,
                        ),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                    )
                }
            }

            // Dual Y-Axis + Interactive Spline Area Canvas + Glass Tooltip
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(196.dp),
            ) {
                val leftAxisW = 34.dp
                val rightAxisW = 28.dp
                val chartTopPad = 12.dp
                val chartBottomPad = 24.dp
                val plotWidthDp = (maxWidth - leftAxisW - rightAxisW).coerceAtLeast(80.dp)
                val plotHeightDp = (maxHeight - chartTopPad - chartBottomPad).coerceAtLeast(80.dp)

                // Left Y-Axis (100% .. 0%)
                Column(
                    modifier = Modifier
                        .width(leftAxisW)
                        .fillMaxHeight()
                        .padding(top = chartTopPad - 5.dp, bottom = chartBottomPad - 5.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End,
                ) {
                    listOf("100%", "75%", "50%", "25%", "0%").forEach { lbl ->
                        Text(
                            text = lbl,
                            style = typo.monoEyebrow.copy(
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.mutedForeground.copy(alpha = 0.72f),
                            ),
                            modifier = Modifier.padding(end = 6.dp),
                        )
                    }
                }

                // Right Y-Axis (5★ .. 1★)
                Column(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .width(rightAxisW)
                        .fillMaxHeight()
                        .padding(top = chartTopPad - 5.dp, bottom = chartBottomPad - 5.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.Start,
                ) {
                    listOf("5★", "4★", "3★", "2★", "1★").forEach { lbl ->
                        Text(
                            text = lbl,
                            style = typo.monoEyebrow.copy(
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.mutedForeground.copy(alpha = 0.72f),
                            ),
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                }

                // Main Plot Canvas + X-Axis Labels
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = leftAxisW, end = rightAxisW),
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(chartTopPad + plotHeightDp)
                            .pointerInput(points) {
                                detectTapGestures(
                                    onTap = { offset ->
                                        if (points.size > 1) {
                                            val step = size.width / (points.size - 1).toFloat()
                                            val idx = ((offset.x / step).roundToInt()).coerceIn(0, points.lastIndex)
                                            scrubbedIndex = if (scrubbedIndex == idx) null else idx
                                        }
                                    }
                                )
                            }
                            .pointerInput(points) {
                                detectHorizontalDragGestures(
                                    onDragEnd = { },
                                    onHorizontalDrag = { change, _ ->
                                        change.consume()
                                        if (points.size > 1) {
                                            val step = size.width / (points.size - 1).toFloat()
                                            scrubbedIndex = ((change.position.x / step).roundToInt()).coerceIn(0, points.lastIndex)
                                        }
                                    },
                                )
                            },
                    ) {
                        val topPx = chartTopPad.toPx()
                        val plotH = (size.height - topPx).coerceAtLeast(1f)
                        val bottomY = topPx + plotH
                        val w = size.width
                        val totalIntervals = (points.size - 1).coerceAtLeast(1)
                        val stepX = w / totalIntervals.toFloat()

                        fun adhY(valPct: Double): Float {
                            val clamped = valPct.toFloat().coerceIn(0f, 100f)
                            return bottomY - (clamped / 100f) * plotH
                        }

                        fun starY(stars: Int): Float {
                            val clamped = stars.coerceIn(1, 5)
                            return bottomY - ((clamped - 1) / 4f) * plotH
                        }

                        val dashGrid = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 6.dp.toPx()), 0f)
                        val gridColor = if (palette.isDark) Color.White.copy(alpha = 0.10f) else palette.border.copy(alpha = 0.55f)

                        // Dashed Horizontal Grid Lines (0%, 25%, 50%, 75%, 100%)
                        listOf(0.0, 25.0, 50.0, 75.0, 100.0).forEach { pct ->
                            val gy = adhY(pct)
                            drawLine(
                                color = gridColor,
                                start = Offset(0f, gy),
                                end = Offset(w, gy),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = dashGrid,
                            )
                        }

                        if (points.isEmpty()) return@Canvas

                        val adhPts = points.mapIndexed { i, pt -> Offset(i * stepX, adhY(pt.adherence)) }
                        val energyPts = points.mapIndexedNotNull { i, pt ->
                            normalizeStarRating(pt.energy)?.let { st -> Offset(i * stepX, starY(st)) }
                        }
                        val moodPts = points.mapIndexedNotNull { i, pt ->
                            normalizeStarRating(pt.mood)?.let { st -> Offset(i * stepX, starY(st)) }
                        }

                        // Gradient Area Fills
                        if (showAdherence && adhPts.size >= 2) {
                            drawPath(
                                path = buildSmoothArea(adhPts, bottomY),
                                brush = Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0.0f to blue.copy(alpha = 0.34f),
                                        0.62f to blue.copy(alpha = 0.08f),
                                        1.0f to Color.Transparent,
                                    ),
                                    startY = topPx,
                                    endY = bottomY,
                                ),
                            )
                        }
                        if (showEnergy && energyPts.size >= 2) {
                            drawPath(
                                path = buildSmoothArea(energyPts, bottomY),
                                brush = Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0.0f to emerald.copy(alpha = 0.28f),
                                        0.62f to emerald.copy(alpha = 0.06f),
                                        1.0f to Color.Transparent,
                                    ),
                                    startY = topPx,
                                    endY = bottomY,
                                ),
                            )
                        }
                        if (showMood && moodPts.size >= 2) {
                            drawPath(
                                path = buildSmoothArea(moodPts, bottomY),
                                brush = Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0.0f to violet.copy(alpha = 0.28f),
                                        0.62f to violet.copy(alpha = 0.06f),
                                        1.0f to Color.Transparent,
                                    ),
                                    startY = topPx,
                                    endY = bottomY,
                                ),
                            )
                        }

                        // Active Scrub Snap Crosshair Line
                        scrubbedIndex?.let { sIdx ->
                            val sx = sIdx * stepX
                            drawLine(
                                color = if (palette.isDark) Color.White.copy(alpha = 0.32f) else palette.primary.copy(alpha = 0.50f),
                                start = Offset(sx, topPx - 4.dp.toPx()),
                                end = Offset(sx, bottomY + 4.dp.toPx()),
                                strokeWidth = 1.5.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()), 0f),
                            )
                        }

                        // Glowing Smooth Cubic Spline Curves
                        if (showAdherence && adhPts.isNotEmpty()) {
                            val sp = buildSmoothSpline(adhPts)
                            drawPath(sp, color = blue.copy(alpha = 0.24f), style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                            drawPath(sp, color = blue, style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                        if (showEnergy && energyPts.isNotEmpty()) {
                            val sp = buildSmoothSpline(energyPts)
                            drawPath(sp, color = emerald.copy(alpha = 0.22f), style = Stroke(width = 5.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                            drawPath(sp, color = emerald, style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                        if (showMood && moodPts.isNotEmpty()) {
                            val sp = buildSmoothSpline(moodPts)
                            drawPath(sp, color = violet.copy(alpha = 0.22f), style = Stroke(width = 5.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                            drawPath(sp, color = violet, style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }

                        // Ringed Data Nodes + Today Pulsing Beacon
                        points.forEachIndexed { idx, day ->
                            val cx = idx * stepX
                            val isScrubbed = scrubbedIndex == idx
                            val isToday = idx == points.lastIndex
                            val dotRadius = if (isScrubbed) 5.5.dp.toPx() else 3.4.dp.toPx()
                            val dotStroke = if (isScrubbed) 2.4.dp.toPx() else 1.6.dp.toPx()
                            val pulseR = (3.5.dp.toPx() + 6.5.dp.toPx() * pulseFrac)
                            val pulseAlpha = (1f - pulseFrac) * 0.55f

                            if (showAdherence) {
                                val cy = adhY(day.adherence)
                                if (isToday) {
                                    drawCircle(blue.copy(alpha = pulseAlpha), radius = pulseR, center = Offset(cx, cy))
                                }
                                drawCircle(palette.card, radius = dotRadius, center = Offset(cx, cy))
                                drawCircle(blue, radius = dotRadius, center = Offset(cx, cy), style = Stroke(width = dotStroke))
                            }
                            normalizeStarRating(day.energy)?.let { st ->
                                if (showEnergy) {
                                    val cy = starY(st)
                                    if (isToday) {
                                        drawCircle(emerald.copy(alpha = pulseAlpha), radius = pulseR, center = Offset(cx, cy))
                                    }
                                    drawCircle(palette.card, radius = dotRadius, center = Offset(cx, cy))
                                    drawCircle(emerald, radius = dotRadius, center = Offset(cx, cy), style = Stroke(width = dotStroke))
                                }
                            }
                            normalizeStarRating(day.mood)?.let { st ->
                                if (showMood) {
                                    val cy = starY(st)
                                    if (isToday) {
                                        drawCircle(violet.copy(alpha = pulseAlpha), radius = pulseR, center = Offset(cx, cy))
                                    }
                                    drawCircle(palette.card, radius = dotRadius, center = Offset(cx, cy))
                                    drawCircle(violet, radius = dotRadius, center = Offset(cx, cy), style = Stroke(width = dotStroke))
                                }
                            }
                        }
                    }

                    // Bottom X-Axis Day Labels
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        points.forEachIndexed { idx, pt ->
                            val isToday = idx == points.lastIndex
                            val isScrubbed = scrubbedIndex == idx
                            val shortName = pt.name.split(" ").getOrNull(1) ?: pt.name
                            Text(
                                text = shortName,
                                style = typo.monoEyebrow.copy(
                                    fontSize = 9.sp,
                                    fontWeight = when {
                                        isToday -> FontWeight.Black
                                        isScrubbed -> FontWeight.Bold
                                        else -> FontWeight.SemiBold
                                    },
                                    color = when {
                                        isToday -> palette.primary
                                        isScrubbed -> palette.foreground
                                        else -> palette.mutedForeground
                                    },
                                ),
                            )
                        }
                    }
                }

                // No Activity Data Overlay (`VitalityTrends2D.tsx` lines 154-164 1:1)
                if (isNoData) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.muted.copy(alpha = if (palette.isDark) 0.55f else 0.72f))
                            .border(1.dp, palette.border, RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = DawaIcons.Activity,
                                contentDescription = null,
                                tint = palette.mutedForeground.copy(alpha = 0.55f),
                                modifier = Modifier.size(22.dp),
                            )
                            Text(
                                text = "NO ACTIVITY DATA YET",
                                style = typo.monoEyebrow.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = palette.mutedForeground),
                            )
                            Text(
                                text = "Log your wellness in the Wellness Hub",
                                style = typo.caption.copy(fontSize = 10.5.sp, color = palette.mutedForeground.copy(alpha = 0.75f)),
                            )
                        }
                    }
                }

                // Floating Frosted Glass Tooltip Card (`VitalityTrends2D.tsx` lines 505-561 1:1)
                val activeDay = scrubbedIndex?.let { points.getOrNull(it) }
                if (activeDay != null && scrubbedIndex != null && points.size > 1) {
                    val sIdx = scrubbedIndex!!
                    val frac = sIdx.toFloat() / (points.size - 1).toFloat()
                    val cardWidth = 142.dp
                    val rawOffsetDp = leftAxisW + (plotWidthDp * frac) - (cardWidth / 2)
                    val clampedOffsetX = rawOffsetDp.coerceIn(4.dp, (maxWidth - cardWidth - 4.dp).coerceAtLeast(4.dp))

                    Surface(
                        modifier = Modifier
                            .width(cardWidth)
                            .offset(x = clampedOffsetX, y = 4.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = if (palette.isDark) Color(0xF20F1629) else palette.card.copy(alpha = 0.96f),
                        border = BorderStroke(
                            1.dp,
                            if (palette.isDark) Color.White.copy(alpha = 0.16f) else palette.border,
                        ),
                        shadowElevation = 8.dp,
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = activeDay.name.uppercase(),
                                style = typo.monoEyebrow.copy(
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.Black,
                                    color = palette.mutedForeground,
                                ),
                            )
                            HorizontalDivider(color = palette.border.copy(alpha = 0.55f))
                            if (showAdherence) {
                                VitalityTooltipMetricRow("Adherence", "${activeDay.adherence.roundToInt()}%", blue)
                            }
                            normalizeStarRating(activeDay.energy)?.let { st ->
                                if (showEnergy) {
                                    VitalityTooltipMetricRow("Energy", "$st/5", emerald)
                                }
                            }
                            normalizeStarRating(activeDay.mood)?.let { st ->
                                if (showMood) {
                                    VitalityTooltipMetricRow("Mood", "$st/5", violet)
                                }
                            }
                        }
                    }
                }
            }

            // Interactive Toggleable Legend Pills (`VitalityTrends2D.tsx` lines 565-601 1:1)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                VitalityLegendTogglePill(
                    label = "Adherence",
                    color = blue,
                    active = showAdherence,
                    onClick = { showAdherence = !showAdherence },
                )
                VitalityLegendTogglePill(
                    label = "Energy",
                    color = emerald,
                    active = showEnergy,
                    onClick = { showEnergy = !showEnergy },
                )
                VitalityLegendTogglePill(
                    label = "Mood",
                    color = violet,
                    active = showMood,
                    onClick = { showMood = !showMood },
                )
            }
        }
    }
}

@Composable
private fun VitalityTooltipMetricRow(
    label: String,
    value: String,
    dotColor: Color,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f).padding(end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Text(
                text = label,
                style = typo.caption.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.mutedForeground,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = value,
            style = typo.metricNumeral.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = palette.foreground,
            ),
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun VitalityLegendTogglePill(
    label: String,
    color: Color,
    active: Boolean,
    onClick: () -> Unit,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    Surface(
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = if (active) color.copy(alpha = 0.11f) else palette.muted.copy(alpha = 0.40f),
        border = BorderStroke(1.dp, if (active) color.copy(alpha = 0.32f) else Color.Transparent),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (active) color else palette.mutedForeground.copy(alpha = 0.45f)),
            )
            Text(
                text = label.uppercase(),
                style = typo.monoEyebrow.copy(
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (active) color else palette.mutedForeground.copy(alpha = 0.55f),
                ),
            )
        }
    }
}

// ─── 3. Travel Companion Screen (`TravelCompanionPage.tsx` + `TravelMap.tsx` + `draDatabase.ts` 1:1) ─

private data class TravelEquivalentPair(
    val original: String,
    val equivalent: String,
)

private data class TravelDossierResult(
    val destinationLabel: String,
    val equivalents: List<TravelEquivalentPair>,
    val timezoneAdvice: String,
    val customsNotes: String,
    val healthRisks: List<String>,
    val ambulanceNumber: String,
    val ambulanceService: String,
    val draAuthority: String,
    val draNumber: String,
    val draWebsite: String?,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TravelCompanionScreen(
    repository: DawaRepository,
    apiService: DawaApiService,
    locationManager: NativeLocationManager,
    haptics: NativeHapticsManager,
    screenCache: ScreenDataCache? = null,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val scope = rememberCoroutineScope()

    val medicines by repository.scopedMedicines.collectAsStateWithLifecycle()
    val reminders by repository.scopedReminders.collectAsStateWithLifecycle()
    val userProfile by repository.userProfile.collectAsStateWithLifecycle()
    val isOnline by repository.isOnline.collectAsStateWithLifecycle()

    var originLng by remember { mutableStateOf(32.5825) }
    var originLat by remember { mutableStateOf(0.3476) }
    var originCountry by remember { mutableStateOf("UGANDA") }

    // Passively resolve GPS origin if permission was already granted
    LaunchedEffect(Unit) {
        val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (hasFine || hasCoarse) {
            locationManager.getCurrentLocation()?.let { fix ->
                originLat = fix.latitude
                originLng = fix.longitude
                fix.countryName?.takeIf { it.isNotBlank() }?.let { originCountry = it.uppercase() }
            }
        }
    }

    val initialDestination = remember(screenCache) {
        screenCache?.get<String>("travel_last_dest").orEmpty()
    }
    var destination by remember { mutableStateOf(initialDestination) }
    var loading by remember { mutableStateOf(false) }
    var isFlightAnimating by remember { mutableStateOf(false) }
    var advice by remember(screenCache) {
        val cached = if (initialDestination.isNotBlank()) {
            val key = "travel_dossier|${initialDestination.trim().lowercase(Locale.US)}|${medicines.size}|${reminders.size}"
            screenCache?.get<TravelDossierResult>(key)
        } else {
            null
        }
        mutableStateOf(cached)
    }

    val resolvedSpec by produceState(
        initialValue = if (TravelDraRegistry.isLoaded()) {
            TravelDraRegistry.resolveCountrySpec(context, destination)
        } else {
            null
        },
        key1 = destination,
    ) {
        value = withContext(Dispatchers.IO) {
            TravelDraRegistry.resolveCountrySpec(context, destination)
        }
    }
    var geocodedCoords by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    val staticCoords by produceState(
        initialValue = if (TravelDraRegistry.isLoaded()) {
            TravelDraRegistry.resolveCoordinatesStatic(context, destination)
        } else {
            null
        },
        key1 = destination,
    ) {
        value = withContext(Dispatchers.IO) {
            TravelDraRegistry.resolveCoordinatesStatic(context, destination)
        }
    }
    LaunchedEffect(destination, staticCoords, isOnline) {
        val clean = destination.trim()
        if (clean.length < 3 || staticCoords != null || !isOnline) {
            geocodedCoords = null
            return@LaunchedEffect
        }
        delay(450L)
        geocodedCoords = TravelDraRegistry.geocodeFallbackOnline(clean)
    }
    val destCoords: Pair<Double, Double>? = staticCoords ?: geocodedCoords

    fun buildOfflineTravelDossier(destInput: String): TravelDossierResult {
        val cleanDest = destInput.trim()
        val spec = TravelDraRegistry.resolveCountrySpec(context, cleanDest)
        val staticDra = TravelDraRegistry.lookupDra(context, cleanDest) ?: spec?.dra
        val countryKey = spec?.key ?: TravelDraRegistry.normalizeCountryKey(context, cleanDest)
        val displayDest = spec?.displayName ?: cleanDest
        val homeOffsetHrs = TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 3_600_000.0
        val targetOffsetHrs = spec?.utcOffsetHours ?: homeOffsetHrs
        val diff = targetOffsetHrs - homeOffsetHrs

        val shiftedSchedules = reminders.filter { it.enabled }.take(4).joinToString("\n") { rem ->
            val converted = ScheduleLogic.parseReminderTimes(rem.time).joinToString(", ") { slot ->
                val parts = slot.split(":")
                val h = parts.getOrNull(0)?.toIntOrNull() ?: 8
                val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
                val shiftedMins = (((h * 60 + m + (diff * 60).roundToInt()) % 1440) + 1440) % 1440
                String.format(Locale.US, "%02d:%02d", shiftedMins / 60, shiftedMins % 60)
            }
            "- **${rem.medicineName}**: Home `${rem.time}` → Destination local **`$converted`**"
        }

        val tzText = buildString {
            if (spec?.utcOffsetHours == null) {
                append("**Verify Local Time Upon Arrival**: Confirm the local time difference in **$displayDest** before shifting dose alarms.\n\n")
                append("Keep strict-interval medicines spaced consistently by elapsed hours and carry all travel doses in cabin hand luggage.")
            } else if (kotlin.math.abs(diff) <= 0.25) {
                append("**No Timezone Drift Detected** (${spec.timezoneLabel ?: "Local Time"}). Continue taking your medications at your exact usual clock times.")
            } else {
                val dir = if (diff > 0) "ahead of" else "behind"
                append("**Timezone Shift: ${String.format(Locale.US, "%+.1f", diff)} hours** (${spec.timezoneLabel ?: "Destination"} is ${kotlin.math.abs(diff)} hrs $dir your home clock).\n\n")
                append("For time-critical medicines (antibiotics, antiretrovirals, anticoagulants, insulin), shift gradually by **1–2 hours per day** rather than double-dosing.")
                if (shiftedSchedules.isNotBlank()) {
                    append("\n\n**Equivalent Destination Clock Times:**\n$shiftedSchedules")
                }
            }
        }

        val equivalents = medicines.map { med ->
            TravelEquivalentPair(
                original = med.name,
                equivalent = TravelDraRegistry.resolveLocalEquivalent(context, med, countryKey, spec?.region),
            )
        }

        return TravelDossierResult(
            destinationLabel = displayDest,
            equivalents = equivalents,
            timezoneAdvice = tzText,
            customsNotes = TravelDraRegistry.buildCustomsNotes(displayDest, spec, staticDra, medicines),
            healthRisks = TravelDraRegistry.buildHealthRisks(displayDest, spec?.region),
            ambulanceNumber = staticDra?.ambulance ?: "112 / 999",
            ambulanceService = staticDra?.ambulanceService ?: "National Emergency & Ambulance ($displayDest)",
            draAuthority = staticDra?.authority ?: "National Medicines Regulatory Authority ($displayDest)",
            draNumber = staticDra?.number ?: "Consult Ministry of Health / Customs Desk",
            draWebsite = staticDra?.website,
        )
    }

    fun analyzeDestination(targetDest: String = destination) {
        val cleanDest = targetDest.trim()
        if (cleanDest.isEmpty()) return
        destination = cleanDest
        screenCache?.put("travel_last_dest", cleanDest)
        val cacheKey = "travel_dossier|${cleanDest.lowercase(Locale.US)}|${medicines.size}|${reminders.size}"
        val cached = screenCache?.get<TravelDossierResult>(cacheKey)
        haptics.impact(HapticImpactStyle.MEDIUM, view)
        isFlightAnimating = true
        if (cached != null) {
            advice = cached
            loading = false
            return
        }
        loading = true
        scope.launch {
            val spec = withContext(Dispatchers.IO) { TravelDraRegistry.resolveCountrySpec(context, cleanDest) }
            val staticDra = withContext(Dispatchers.IO) { TravelDraRegistry.lookupDra(context, cleanDest) } ?: spec?.dra
            val countryKey = withContext(Dispatchers.IO) { spec?.key ?: TravelDraRegistry.normalizeCountryKey(context, cleanDest) }
            val offlineBase = withContext(Dispatchers.Default) { buildOfflineTravelDossier(cleanDest) }

            val result = if (isOnline && medicines.isNotEmpty()) {
                runCatching {
                    val payload = buildJsonObject {
                        put("destination", cleanDest)
                        put("currentCity", originCountry)
                        put("homeTimezone", TimeZone.getDefault().id)
                        put(
                            "medicines",
                            JsonArray(
                                medicines.map { m ->
                                    buildJsonObject {
                                        put("id", m.id)
                                        put("name", m.name)
                                        put("dosage", m.dosage)
                                        m.genericName?.let { put("genericName", it) }
                                    }
                                }
                            ),
                        )
                    }
                    val res = apiService.getTravelAdvice(payload)
                    val rawEqs = (res["equivalents"] as? JsonArray)?.mapNotNull { el ->
                        runCatching {
                            val o = el.jsonObject
                            val orig = o["original"]?.jsonPrimitive?.content
                                ?: o["medicine"]?.jsonPrimitive?.content
                                ?: o["name"]?.jsonPrimitive?.content
                                ?: return@runCatching null
                            val eq = o["equivalent"]?.jsonPrimitive?.content
                                ?: o["localEquivalent"]?.jsonPrimitive?.content
                                ?: o["brand"]?.jsonPrimitive?.content
                                ?: return@runCatching null
                            TravelEquivalentPair(orig, eq)
                        }.getOrNull()
                    }.orEmpty()

                    // Guarantee 100% coverage across user's cabinet medicines (TravelCompanionPage.tsx lines 135-166)
                    val normalizedEqs = medicines.map { med ->
                        val hit = rawEqs.firstOrNull {
                            it.original.contains(med.name, ignoreCase = true) ||
                                med.name.contains(it.original, ignoreCase = true)
                        }
                        if (hit != null && !hit.equivalent.equals("Ask local pharmacist", ignoreCase = true)) {
                            TravelEquivalentPair(med.name, hit.equivalent)
                        } else {
                            TravelEquivalentPair(
                                med.name,
                                TravelDraRegistry.resolveLocalEquivalent(context, med, countryKey, spec?.region),
                            )
                        }
                    }

                    // Prioritize verified draDatabase.ts entries first, fall back to AI emergencyContacts if needed
                    var resolvedAmbNumber = offlineBase.ambulanceNumber
                    var resolvedAmbService = offlineBase.ambulanceService
                    var resolvedDraAuthority = offlineBase.draAuthority
                    var resolvedDraNumber = offlineBase.draNumber
                    var resolvedDraWebsite = offlineBase.draWebsite

                    if (staticDra == null) {
                        val rawContacts = (res["emergencyContacts"] as? JsonArray).orEmpty()
                        rawContacts.forEach { el ->
                            runCatching {
                                val c = el.jsonObject
                                val cType = c["type"]?.jsonPrimitive?.content.orEmpty()
                                val cSvc = c["service"]?.jsonPrimitive?.content.orEmpty()
                                val cNum = c["number"]?.jsonPrimitive?.content.orEmpty()
                                val cWeb = c["website"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                                if (cType == "drug_authority" && cNum.isNotBlank()) {
                                    if (cSvc.isNotBlank()) resolvedDraAuthority = cSvc
                                    resolvedDraNumber = cNum
                                    if (cWeb != null) resolvedDraWebsite = cWeb
                                } else if ((cType == "ambulance" || Regex("ambulance|emergency|ems", RegexOption.IGNORE_CASE).containsMatchIn(cSvc)) && cNum.isNotBlank()) {
                                    resolvedAmbNumber = cNum
                                    if (cSvc.isNotBlank()) resolvedAmbService = cSvc
                                }
                            }
                        }
                    }

                    val tz = res["timezoneAdvice"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: offlineBase.timezoneAdvice
                    val customs = res["customsNotes"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: offlineBase.customsNotes
                    val risks = when (val hr = res["healthRisks"]) {
                        is JsonArray -> hr.mapNotNull { it.jsonPrimitive.content.takeIf { s -> s.isNotBlank() } }
                        is JsonPrimitive -> hr.content.takeIf { it.isNotBlank() }?.let { listOf(it) }.orEmpty()
                        else -> emptyList()
                    }.ifEmpty { offlineBase.healthRisks }

                    offlineBase.copy(
                        equivalents = normalizedEqs.ifEmpty { rawEqs },
                        timezoneAdvice = tz,
                        customsNotes = customs,
                        healthRisks = risks,
                        ambulanceNumber = resolvedAmbNumber,
                        ambulanceService = resolvedAmbService,
                        draAuthority = resolvedDraAuthority,
                        draNumber = resolvedDraNumber,
                        draWebsite = resolvedDraWebsite,
                    )
                }.getOrDefault(offlineBase)
            } else {
                offlineBase
            }
            advice = result
            screenCache?.put(cacheKey, result)
            loading = false
        }
    }

    val eastAfricaCorridor = remember { listOf("Kenya", "Tanzania", "Rwanda", "South Sudan", "DR Congo", "Burundi") }
    val southernPanAfricaCorridor = remember {
        listOf("Angola", "Malawi", "Zambia", "Zimbabwe", "Mozambique", "South Africa", "Nigeria", "Ghana", "Ethiopia", "Egypt")
    }
    val globalCorridors = remember { listOf("United Kingdom", "United Arab Emirates", "United States", "India", "Canada", "Germany") }
    val corridorDropdownOptions = remember(eastAfricaCorridor, southernPanAfricaCorridor, globalCorridors) {
        eastAfricaCorridor.map { c ->
            DropdownOption(value = c, label = c, groupHeader = "East Africa Corridor")
        } + southernPanAfricaCorridor.map { c ->
            DropdownOption(value = c, label = c, groupHeader = "Southern & Pan-Africa")
        } + globalCorridors.map { c ->
            DropdownOption(value = c, label = c, groupHeader = "Popular Global Corridors")
        }
    }
    val issuedDateLabel = remember { SimpleDateFormat("MMM dd, yyyy", Locale.US).format(Date()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // 01 / Unified Editorial Split Hero
        item(key = "travel_hero", contentType = "hero") {
            ScreenHeroImage(
                indexLabel = "01",
                assetPath = "images/screens/travel-companion.webp",
                alt = "Passport, travel medicine kit, and flight route illustration",
                eyebrow = "Global Health Intelligence · Travel Companion",
                title = "Cross-border medication readiness",
                accentWord = "readiness",
                subtitle = "Check local equivalents, customs rules, and time-zone dosing adjustments before you depart.",
                metrics = listOf(
                    ScreenHeroMetric("Origin", originCountry),
                    ScreenHeroMetric("Cabinet Meds", "${medicines.size}"),
                ),
            )
        }

        // Interactive World Flight Corridor Map (`TravelMap.tsx` 1:1: Online OpenFreeMap + Plane on Arc + Offline Low-Detail Reserve)
        item(key = "travel_map", contentType = "map") {
            TravelWorldMapView(
                originLng = originLng,
                originLat = originLat,
                destLngLat = destCoords,
                destinationLabel = resolvedSpec?.displayName ?: destination.trim(),
                isOnline = isOnline,
                isAnimating = isFlightAnimating,
            )
        }

        // 02 / Destination Corridor Input & Presets Card
        item(key = "travel_input", contentType = "input_card") {
            EditorialCard {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    EditorialEyebrow(index = "02", label = "Destination Corridor", dotColor = palette.primary)

                    OutlinedTextField(
                        value = destination,
                        onValueChange = {
                            destination = it
                            if (it.isBlank()) isFlightAnimating = false
                        },
                        placeholder = { Text("Enter country (e.g. Kenya, Rwanda, United Kingdom...)") },
                        leadingIcon = { Icon(DawaIcons.Globe, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            if (destination.isNotBlank()) {
                                IconButton(
                                    onClick = {
                                        destination = ""
                                        isFlightAnimating = false
                                    }
                                ) {
                                    Icon(DawaIcons.ClosePlain, contentDescription = "Clear", modifier = Modifier.size(15.dp))
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    EditorialFilterDropdown(
                        options = corridorDropdownOptions,
                        selected = corridorDropdownOptions.firstOrNull { it.value.equals(destination, ignoreCase = true) }?.value
                            ?: eastAfricaCorridor.first(),
                        onSelect = { country -> analyzeDestination(country) },
                        prefixLabel = "Quick Corridor",
                        leadingIcon = DawaIcons.Plane,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    EditorialPillButton(
                        text = if (loading) "Checking destination regulations..." else "Analyze Trip & Dosing Drift",
                        enabled = !loading && destination.isNotBlank(),
                        onClick = { analyzeDestination(destination) },
                        modifier = Modifier.fillMaxWidth(),
                        trailingChip = {
                            Icon(DawaIcons.ArrowRight, contentDescription = null, tint = palette.primary, modifier = Modifier.size(15.dp))
                        },
                    )
                }
            }
        }

        // Main Results Area
        when {
            loading -> {
                item(key = "travel_loading", contentType = "loading") {
                    EditorialCard(contentPadding = PaddingValues(32.dp)) {
                        PageLoader(inline = true, label = "Checking destination medication regulations...")
                    }
                }
            }
            advice != null -> {
                val dos = advice!!

                // Deep Aviation Indigo Clinical Boarding Pass (`TravelCompanionPage.tsx` lines 328-387 1:1)
                item(key = "travel_boarding_pass", contentType = "boarding_pass") {
                    EditorialPanelCard(
                        tone = JewelTone.INDIGO,
                        cornerRadius = 26.dp,
                        contentPadding = PaddingValues(0.dp),
                    ) {
                        Column {
                            Column(
                                modifier = Modifier.padding(22.dp),
                                verticalArrangement = Arrangement.spacedBy(20.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                        Text("PASSENGER", style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = Color.White.copy(alpha = 0.52f)), maxLines = 1, softWrap = false)
                                        Text(
                                            text = userProfile?.name?.takeIf { it.isNotBlank() } ?: "Member",
                                            style = typo.titleMedium.copy(color = Color.White, fontWeight = FontWeight.Medium),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Surface(
                                        shape = DawaShapes.pill,
                                        color = Color.White.copy(alpha = 0.10f),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                                    ) {
                                        Text(
                                            text = "VERIFIED",
                                            style = typo.monoEyebrow.copy(color = Color(0xFF6EE7B7), fontSize = 9.sp),
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("FROM", style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = Color.White.copy(alpha = 0.45f)))
                                        Text(
                                            text = originCountry,
                                            style = typo.displayMedium.copy(fontSize = 26.sp, fontWeight = FontWeight.Light, color = Color.White),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }

                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.padding(horizontal = 10.dp),
                                    ) {
                                        Icon(DawaIcons.Plane, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.height(3.dp))
                                        Text("DIRECT", style = typo.monoEyebrow.copy(fontSize = 8.5.sp, color = Color.White.copy(alpha = 0.50f)))
                                    }

                                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                        Text("TO", style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = Color.White.copy(alpha = 0.45f)))
                                        Text(
                                            text = dos.destinationLabel.uppercase(),
                                            style = typo.displayMedium.copy(fontSize = 26.sp, fontWeight = FontWeight.Light, color = Color(0xFF7DD3FC)),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.End,
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(color = Color.White.copy(alpha = 0.15f))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color.White.copy(alpha = 0.04f))
                                    .padding(horizontal = 22.dp, vertical = 13.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text("ISSUED", style = typo.monoEyebrow.copy(fontSize = 8.5.sp, color = Color.White.copy(alpha = 0.45f)), maxLines = 1, softWrap = false)
                                    Text(
                                        text = issuedDateLabel,
                                        style = typo.caption.copy(color = Color.White.copy(alpha = 0.9f), fontWeight = FontWeight.Medium),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    text = "TRAVEL DOSSIER",
                                    style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = Color.White.copy(alpha = 0.62f)),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }

                // Local Pharmacy Equivalents
                if (dos.equivalents.isNotEmpty()) {
                    item(key = "travel_eq_hdr", contentType = "section_header") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(DawaIcons.Pill, contentDescription = null, tint = palette.primary, modifier = Modifier.size(15.dp))
                            Text(
                                text = "LOCAL PHARMACY EQUIVALENTS",
                                style = typo.monoEyebrow.copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = palette.mutedForeground),
                            )
                        }
                    }

                    itemsIndexed(
                        items = dos.equivalents,
                        key = { idx, eq -> "travel_eq_${idx}_${eq.original}" },
                        contentType = { _, _ -> "travel_eq" },
                    ) { _, eq ->
                        EditorialCard(cornerRadius = 18.dp, contentPadding = PaddingValues(18.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text("YOUR MED:", style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = palette.mutedForeground))
                                    Text(eq.original, style = typo.caption.copy(color = palette.mutedForeground, fontWeight = FontWeight.Medium))
                                }
                                Text(eq.equivalent, style = typo.titleMedium.copy(fontWeight = FontWeight.Bold, color = palette.foreground))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .background(palette.primary.copy(alpha = 0.10f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(DawaIcons.CheckCircle, contentDescription = null, tint = palette.primary, modifier = Modifier.size(13.dp))
                                    }
                                    Text(
                                        text = "ASK IN ${dos.destinationLabel.uppercase()}",
                                        style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = palette.mutedForeground),
                                    )
                                }
                            }
                        }
                    }
                }

                // Timezone Dosing Strategy
                item(key = "travel_tz", contentType = "advice_card") {
                    EditorialCard(cornerRadius = 18.dp) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(palette.primary.copy(alpha = 0.10f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(DawaIcons.Globe, contentDescription = null, tint = palette.primary, modifier = Modifier.size(19.dp))
                            }
                            Text(
                                text = "TIMEZONE DOSING STRATEGY",
                                style = typo.monoEyebrow.copy(color = palette.primary, fontWeight = FontWeight.SemiBold, fontSize = 10.5.sp),
                            )
                            DawaMarkdownText(
                                markdown = dos.timezoneAdvice,
                                textColor = palette.foreground,
                                fontSize = 13.sp,
                                lineHeight = 20.sp,
                            )
                        }
                    }
                }

                // Customs & Legal Notes
                item(key = "travel_customs", contentType = "advice_card") {
                    EditorialCard(cornerRadius = 18.dp) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(palette.warning.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(DawaIcons.ShieldAlert, contentDescription = null, tint = palette.warning, modifier = Modifier.size(19.dp))
                            }
                            Text(
                                text = "CUSTOMS & LEGAL NOTES",
                                style = typo.monoEyebrow.copy(color = palette.warning, fontWeight = FontWeight.SemiBold, fontSize = 10.5.sp),
                            )
                            DawaMarkdownText(
                                markdown = dos.customsNotes,
                                textColor = palette.foreground,
                                fontSize = 13.sp,
                                lineHeight = 20.sp,
                            )
                        }
                    }
                }

                // Destination Health Risks
                if (dos.healthRisks.isNotEmpty()) {
                    item(key = "travel_risks", contentType = "risks_card") {
                        EditorialCard(cornerRadius = 18.dp) {
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(11.dp))
                                            .background(palette.destructive.copy(alpha = 0.10f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(DawaIcons.Activity, contentDescription = null, tint = palette.destructive, modifier = Modifier.size(19.dp))
                                    }
                                    Column {
                                        Text(
                                            text = "DESTINATION HEALTH RISKS",
                                            style = typo.monoEyebrow.copy(color = palette.destructive, fontWeight = FontWeight.SemiBold, fontSize = 10.5.sp),
                                        )
                                        Text("STAY VIGILANT", style = typo.monoEyebrow.copy(fontSize = 9.sp, color = palette.mutedForeground))
                                    }
                                }

                                dos.healthRisks.forEach { risk ->
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = palette.secondary.copy(alpha = 0.45f),
                                        border = BorderStroke(1.dp, palette.border),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(14.dp),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.Top,
                                        ) {
                                            Icon(DawaIcons.AlertTriangle, contentDescription = null, tint = palette.destructive, modifier = Modifier.size(16.dp))
                                            DawaMarkdownText(
                                                markdown = risk,
                                                textColor = palette.foreground,
                                                fontSize = 12.8.sp,
                                                lineHeight = 19.sp,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Important Contacts: Ambulance / EMS + Drug Regulatory Authority (`draDatabase.ts` 1:1)
                item(key = "travel_contacts", contentType = "contacts_card") {
                    EditorialCard(cornerRadius = 18.dp, contentPadding = PaddingValues(0.dp)) {
                        Column {
                            Row(
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(11.dp))
                                        .background(palette.primary.copy(alpha = 0.10f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(DawaIcons.Phone, contentDescription = null, tint = palette.primary, modifier = Modifier.size(18.dp))
                                }
                                Column {
                                    Text("IMPORTANT CONTACTS", style = typo.monoEyebrow.copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = palette.foreground))
                                    Text("SAVE BEFORE YOU TRAVEL", style = typo.monoEyebrow.copy(fontSize = 9.sp, color = palette.mutedForeground))
                                }
                            }
                            HorizontalDivider(color = palette.border)

                            // Ambulance / EMS
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(palette.destructive.copy(alpha = 0.03f))
                                    .clickable {
                                        val firstDial = dos.ambulanceNumber.substringBefore("/").trim().filter { it.isDigit() || it == '+' }
                                        if (firstDial.isNotEmpty()) {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(Intent.ACTION_DIAL, Uri.parse("tel:$firstDial")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                )
                                            }
                                        }
                                    }
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(palette.destructive.copy(alpha = 0.15f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(DawaIcons.Siren, contentDescription = null, tint = palette.destructive, modifier = Modifier.size(14.dp))
                                    }
                                    Text("AMBULANCE / EMS", style = typo.monoEyebrow.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = palette.destructive))
                                }
                                Text(dos.ambulanceNumber, style = typo.displaySmall.copy(fontWeight = FontWeight.Bold, color = palette.foreground))
                                Text(dos.ambulanceService, style = typo.caption.copy(color = palette.mutedForeground))
                            }

                            HorizontalDivider(color = palette.border)

                            // Drug Regulatory Authority
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(palette.primary.copy(alpha = 0.03f))
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(palette.primary.copy(alpha = 0.15f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(DawaIcons.ShieldCheck, contentDescription = null, tint = palette.primary, modifier = Modifier.size(14.dp))
                                    }
                                    Text("DRUG REGULATORY AUTHORITY", style = typo.monoEyebrow.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = palette.primary))
                                }
                                Text(
                                    text = dos.draNumber,
                                    style = typo.headlineSmall.copy(fontWeight = FontWeight.Bold, color = palette.foreground),
                                    modifier = Modifier.clickable {
                                        val dial = dos.draNumber.substringBefore("/").filter { it.isDigit() || it == '+' }
                                        if (dial.isNotEmpty()) {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(Intent.ACTION_DIAL, Uri.parse("tel:$dial")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                )
                                            }
                                        }
                                    },
                                )
                                Text(dos.draAuthority, style = typo.caption.copy(color = palette.mutedForeground))
                                if (!dos.draWebsite.isNullOrBlank()) {
                                    Text(
                                        text = dos.draWebsite.removePrefix("https://").removePrefix("http://").removePrefix("www."),
                                        style = typo.caption.copy(
                                            color = palette.primary,
                                            fontWeight = FontWeight.SemiBold,
                                            textDecoration = TextDecoration.Underline,
                                        ),
                                        modifier = Modifier.clickable {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(Intent.ACTION_VIEW, Uri.parse(dos.draWebsite)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                )
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                // Phase 5: DST-Aware Timezone Dose Shift Calculator & Airport Customs Letter PDF
                item(key = "travel_tz_shift", contentType = "tz_shift") {
                    TravelTimezoneShiftCard(
                        destination = destination,
                        customsNotes = dos.customsNotes,
                        reminders = reminders,
                        medicines = medicines,
                        patientName = userProfile?.name?.takeIf { it.isNotBlank() } ?: "Traveler",
                        onUpdateReminder = { updated -> repository.updateReminder(updated) },
                    )
                }
            }
            else -> {
                // Empty Ready State (`TravelCompanionPage.tsx` lines 570-597)
                item(key = "travel_empty", contentType = "empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(palette.muted),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (medicines.isEmpty()) DawaIcons.Pill else DawaIcons.Plane,
                                contentDescription = null,
                                tint = palette.mutedForeground,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                        if (medicines.isEmpty()) {
                            Text("No Medications Found", style = typo.titleSmall.copy(fontWeight = FontWeight.Bold))
                            Text(
                                text = "Add medications to your cabinet for personalized pharmacy equivalents, or enter a destination above for travel health advisories.",
                                style = typo.caption.copy(color = palette.mutedForeground),
                                textAlign = TextAlign.Center,
                            )
                        } else {
                            Text(
                                text = "READY FOR YOUR NEXT ADVENTURE?\nENTER A DESTINATION TO GENERATE YOUR HEALTH PASS.",
                                style = typo.monoEyebrow.copy(fontSize = 10.sp, color = palette.mutedForeground),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }

        item(key = "travel_spacer", contentType = "spacer") {
            Spacer(Modifier.height(96.dp))
        }
    }
}

/**
 * MapLibre GL World Flight Corridor Map (`src/components/travel/TravelMap.tsx` 1:1):
 * - Online: Uses `https://tiles.openfreemap.org/styles/positron` (with OpenStreetMap raster backup)
 *   exactly matching `TravelMap.tsx` line 153 (`PRIMARY_STYLE`).
 * - Offline ONLY: Reserves bundled `assets/maps/worldLand.json` low-detail 177-country polygons
 *   for offline use and displays the amber `Offline Map` pill.
 * - Renders the curved great-circle `#007AFF` solid + dashed flight arc, `#007AFF` origin pin,
 *   `#FF3B30` destination pin, and a tangent-rotated aircraft jet sprite with contrail gliding
 *   along the arc.
 */
@Composable
private fun TravelWorldMapView(
    originLng: Double,
    originLat: Double,
    destLngLat: Pair<Double, Double>?,
    destinationLabel: String,
    isOnline: Boolean,
    isAnimating: Boolean,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography

    // Defer native MapView allocation past the 180ms page-enter transition for jank-free navigation
    var mountMap by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        delay(180L)
        mountMap = true
    }

    val planeBitmap = remember(density) { buildTravelJetBitmap(with(density) { 34.dp.toPx() }.roundToInt().coerceAtLeast(48)) }
    var offlineWorldStyleJson by remember { mutableStateOf<String?>(null) }
    var mapInstance by remember { mutableStateOf<MapLibreMap?>(null) }
    var styleReady by remember { mutableStateOf(false) }
    // 0 = Online OpenFreeMap Positron (`PRIMARY_STYLE`), 1 = Online OSM Raster Backup, 2 = Offline `worldLand.json`
    var activeStyleTier by remember(isOnline) { mutableIntStateOf(if (isOnline) 0 else 2) }

    LaunchedEffect(isOnline, activeStyleTier) {
        if ((isOnline && activeStyleTier != 2) || offlineWorldStyleJson != null) return@LaunchedEffect
        val landRaw = MapAssetCache.getWorldLandJson(context) ?: return@LaunchedEffect
        offlineWorldStyleJson = withContext(Dispatchers.Default) {
            """
            {
              "version": 8,
              "sources": {
                "world-land": {
                  "type": "geojson",
                  "data": $landRaw
                }
              },
              "layers": [
                {
                  "id": "world-bg",
                  "type": "background",
                  "paint": { "background-color": "#0d1527" }
                },
                {
                  "id": "world-land-fill",
                  "type": "fill",
                  "source": "world-land",
                  "paint": { "fill-color": "#1e293b", "fill-opacity": 0.96 }
                },
                {
                  "id": "world-land-borders",
                  "type": "line",
                  "source": "world-land",
                  "paint": { "line-color": "#3b82f6", "line-width": 0.8, "line-opacity": 0.55 }
                }
              ]
            }
            """.trimIndent()
        }
    }

    val osmBackupStyleJson = remember {
        """
        {
          "version": 8,
          "sources": {
            "osm-tiles": {
              "type": "raster",
              "tiles": ["https://tile.openstreetmap.org/{z}/{x}/{y}.png"],
              "tileSize": 256,
              "attribution": "© OpenStreetMap contributors",
              "maxzoom": 19
            }
          },
          "layers": [
            {
              "id": "osm-backup-layer",
              "type": "raster",
              "source": "osm-tiles",
              "minzoom": 0,
              "maxzoom": 22
            }
          ]
        }
        """.trimIndent()
    }

    val arcCoords = remember(originLng, originLat, destLngLat) {
        if (destLngLat == null) emptyList()
        else buildFlightArcCoords(originLng, originLat, destLngLat.first, destLngLat.second, steps = 100)
    }

    val isActiveScreen = LocalIsActiveScreen.current
    val flightCycle = if (destLngLat != null && isActiveScreen) {
        val infinite = rememberInfiniteTransition(label = "planeFlight")
        val cycle by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1.12f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = if (isAnimating) 1600 else 2600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "flightProgress",
        )
        cycle
    } else {
        0f
    }

    val mapView = remember(mountMap) {
        if (!mountMap) null
        else {
            MapLibre.getInstance(context)
            MapView(context).apply { onCreate(null) }
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val mv = mapView ?: return@DisposableEffect onDispose {}
        var destroyed = false
        val failListener = MapView.OnDidFailLoadingMapListener {
            // Automatic fallback cascade: OpenFreeMap Vector -> OSM Raster -> Offline worldLand.json
            if (activeStyleTier == 0) {
                activeStyleTier = 1
            } else if (activeStyleTier == 1) {
                activeStyleTier = 2
            }
        }
        mv.addOnDidFailLoadingMapListener(failListener)

        val observer = LifecycleEventObserver { _, event ->
            if (destroyed) return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_START -> mv.onStart()
                Lifecycle.Event.ON_RESUME -> mv.onResume()
                Lifecycle.Event.ON_PAUSE -> mv.onPause()
                Lifecycle.Event.ON_STOP -> mv.onStop()
                Lifecycle.Event.ON_DESTROY -> {
                    destroyed = true
                    mv.onDestroy()
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            mv.removeOnDidFailLoadingMapListener(failListener)
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (!destroyed) {
                destroyed = true
                runCatching { mv.onDestroy() }
            }
        }
    }

    // Apply Online OpenFreeMap Positron (or OSM backup / Offline worldLand.json when offline)
    LaunchedEffect(mapInstance, activeStyleTier, offlineWorldStyleJson) {
        val map = mapInstance ?: return@LaunchedEffect
        val styleBuilder = when (activeStyleTier) {
            0 -> Style.Builder().fromUri("https://tiles.openfreemap.org/styles/positron")
            1 -> Style.Builder().fromJson(osmBackupStyleJson)
            else -> {
                val json = offlineWorldStyleJson ?: return@LaunchedEffect
                Style.Builder().fromJson(json)
            }
        }

        styleReady = false
        map.uiSettings.isAttributionEnabled = false
        map.uiSettings.isLogoEnabled = false
        map.uiSettings.isRotateGesturesEnabled = false
        map.uiSettings.isTiltGesturesEnabled = false

        map.setStyle(styleBuilder) { style ->
            runCatching { style.addImage("dawa-plane-jet", planeBitmap) }

            style.addSource(GeoJsonSource("flight-arc-src", """{"type":"FeatureCollection","features":[]}"""))
            style.addSource(GeoJsonSource("flight-origin-src", """{"type":"FeatureCollection","features":[]}"""))
            style.addSource(GeoJsonSource("flight-dest-src", """{"type":"FeatureCollection","features":[]}"""))
            style.addSource(GeoJsonSource("flight-plane-src", """{"type":"FeatureCollection","features":[]}"""))

            // Soft outer glow + dashed under-arc + solid core arc (`TravelMap.tsx` lines 230-256)
            style.addLayer(
                LineLayer("flight-arc-glow", "flight-arc-src").withProperties(
                    PropertyFactory.lineColor(AndroidColor.parseColor("#38BDF8")),
                    PropertyFactory.lineWidth(6f),
                    PropertyFactory.lineOpacity(0.20f),
                )
            )
            style.addLayer(
                LineLayer("flight-arc-dashes", "flight-arc-src").withProperties(
                    PropertyFactory.lineColor(AndroidColor.parseColor("#007AFF")),
                    PropertyFactory.lineWidth(2f),
                    PropertyFactory.lineDasharray(arrayOf(4f, 4f)),
                    PropertyFactory.lineOpacity(0.50f),
                )
            )
            style.addLayer(
                LineLayer("flight-arc-solid", "flight-arc-src").withProperties(
                    PropertyFactory.lineColor(AndroidColor.parseColor("#007AFF")),
                    PropertyFactory.lineWidth(2.6f),
                    PropertyFactory.lineOpacity(0.92f),
                )
            )

            // Blue Origin Pin (`#007AFF`)
            style.addLayer(
                CircleLayer("flight-origin-halo", "flight-origin-src").withProperties(
                    PropertyFactory.circleRadius(10f),
                    PropertyFactory.circleColor(AndroidColor.parseColor("#007AFF")),
                    PropertyFactory.circleOpacity(0.28f),
                )
            )
            style.addLayer(
                CircleLayer("flight-origin-core", "flight-origin-src").withProperties(
                    PropertyFactory.circleRadius(5.8f),
                    PropertyFactory.circleColor(AndroidColor.parseColor("#007AFF")),
                    PropertyFactory.circleStrokeWidth(2.6f),
                    PropertyFactory.circleStrokeColor(AndroidColor.WHITE),
                )
            )

            // Red Destination Pin (`#FF3B30` matching `TravelMap.tsx` line 844)
            style.addLayer(
                CircleLayer("flight-dest-halo", "flight-dest-src").withProperties(
                    PropertyFactory.circleRadius(12f),
                    PropertyFactory.circleColor(AndroidColor.parseColor("#FF3B30")),
                    PropertyFactory.circleOpacity(0.25f),
                )
            )
            style.addLayer(
                CircleLayer("flight-dest-core", "flight-dest-src").withProperties(
                    PropertyFactory.circleRadius(6.8f),
                    PropertyFactory.circleColor(AndroidColor.parseColor("#FF3B30")),
                    PropertyFactory.circleStrokeWidth(2.8f),
                    PropertyFactory.circleStrokeColor(AndroidColor.WHITE),
                )
            )

            // Rotated Airplane Jet Icon on the Flight Arc (`TravelMap.tsx` lines 337-422 & 862-915)
            style.addLayer(
                SymbolLayer("flight-plane-symbol", "flight-plane-src").withProperties(
                    PropertyFactory.iconImage("dawa-plane-jet"),
                    PropertyFactory.iconSize(1.0f),
                    PropertyFactory.iconRotate(Expression.get("bearing")),
                    PropertyFactory.iconOpacity(Expression.get("opacity")),
                    PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_VIEWPORT),
                    PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.iconIgnorePlacement(true),
                )
            )

            if (destLngLat == null) {
                map.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(originLat, originLng), 2.3))
            }
            styleReady = true
        }
    }

    // Update flight arc, origin/destination pins, and camera fitBounds when destination changes
    LaunchedEffect(styleReady, originLng, originLat, destLngLat, arcCoords) {
        if (!styleReady) return@LaunchedEffect
        val map = mapInstance ?: return@LaunchedEffect
        val style = map.style ?: return@LaunchedEffect

        val originFeature = JSONObject()
            .put("type", "Feature")
            .put("properties", JSONObject())
            .put("geometry", JSONObject().put("type", "Point").put("coordinates", JSONArray().put(originLng).put(originLat)))
        style.getSourceAs<GeoJsonSource>("flight-origin-src")
            ?.setGeoJson(JSONObject().put("type", "FeatureCollection").put("features", JSONArray().put(originFeature)).toString())

        if (arcCoords.isNotEmpty() && destLngLat != null) {
            val destFeature = JSONObject()
                .put("type", "Feature")
                .put("properties", JSONObject())
                .put("geometry", JSONObject().put("type", "Point").put("coordinates", JSONArray().put(destLngLat.first).put(destLngLat.second)))
            style.getSourceAs<GeoJsonSource>("flight-dest-src")
                ?.setGeoJson(JSONObject().put("type", "FeatureCollection").put("features", JSONArray().put(destFeature)).toString())

            val lineCoords = JSONArray()
            arcCoords.forEach { (lng, lat) ->
                lineCoords.put(JSONArray().put(lng).put(lat))
            }
            val arcFeature = JSONObject()
                .put("type", "Feature")
                .put("properties", JSONObject())
                .put("geometry", JSONObject().put("type", "LineString").put("coordinates", lineCoords))
            style.getSourceAs<GeoJsonSource>("flight-arc-src")
                ?.setGeoJson(JSONObject().put("type", "FeatureCollection").put("features", JSONArray().put(arcFeature)).toString())

            runCatching {
                val boundsBuilder = LatLngBounds.Builder()
                    .include(LatLng(originLat, originLng))
                    .include(LatLng(destLngLat.second, destLngLat.first))
                arcCoords.forEach { (lng, lat) ->
                    boundsBuilder.include(LatLng(lat.coerceIn(-82.0, 82.0), lng.coerceIn(-179.0, 179.0)))
                }
                map.easeCamera(CameraUpdateFactory.newLatLngBounds(boundsBuilder.build(), 64), 1300)
            }
        } else {
            style.getSourceAs<GeoJsonSource>("flight-dest-src")
                ?.setGeoJson("""{"type":"FeatureCollection","features":[]}""")
            style.getSourceAs<GeoJsonSource>("flight-arc-src")
                ?.setGeoJson("""{"type":"FeatureCollection","features":[]}""")
            style.getSourceAs<GeoJsonSource>("flight-plane-src")
                ?.setGeoJson("""{"type":"FeatureCollection","features":[]}""")
            map.easeCamera(CameraUpdateFactory.newLatLngZoom(LatLng(originLat, originLng), 2.3), 1000)
        }
    }

    // Update animated airplane position + instantaneous tangent bearing along the flight arc
    LaunchedEffect(styleReady, arcCoords, flightCycle) {
        if (!styleReady || arcCoords.size < 2) return@LaunchedEffect
        val map = mapInstance ?: return@LaunchedEffect
        val style = map.style ?: return@LaunchedEffect

        if (flightCycle > 1.0f) {
            // Brief touchdown pause before next takeoff (`TravelMap.tsx` lines 905-910)
            style.getSourceAs<GeoJsonSource>("flight-plane-src")
                ?.setGeoJson("""{"type":"FeatureCollection","features":[]}""")
            return@LaunchedEffect
        }

        val t = flightCycle.coerceIn(0f, 1f)
        val total = arcCoords.size - 1
        val rawIdx = t * total
        val idx = rawIdx.toInt().coerceIn(0, total - 1)
        val subT = (rawIdx - idx).coerceIn(0f, 1f)
        val p1 = arcCoords[idx]
        val p2 = arcCoords[idx + 1]
        val pLng = p1.first + (p2.first - p1.first) * subT
        val pLat = p1.second + (p2.second - p1.second) * subT

        // Central-difference screen-space tangent bearing (`TravelMap.tsx` lines 314-329)
        val s1Idx = (idx - 1).coerceAtLeast(0)
        val s2Idx = (idx + 2).coerceAtMost(total)
        val bearingDeg = runCatching {
            val pt1: PointF = map.projection.toScreenLocation(LatLng(arcCoords[s1Idx].second, arcCoords[s1Idx].first))
            val pt2: PointF = map.projection.toScreenLocation(LatLng(arcCoords[s2Idx].second, arcCoords[s2Idx].first))
            val dx = pt2.x - pt1.x
            val dy = pt2.y - pt1.y
            if (kotlin.math.abs(dx) > 0.01f || kotlin.math.abs(dy) > 0.01f) {
                (atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI).toFloat()
            } else 0f
        }.getOrDefault(0f)

        val opacity = when {
            t < 0.08f -> (t / 0.08f).coerceIn(0.15f, 1f)
            t > 0.92f -> ((1f - t) / 0.08f).coerceIn(0.15f, 1f)
            else -> 1f
        }

        val planeFeat = JSONObject()
            .put("type", "Feature")
            .put(
                "properties",
                JSONObject()
                    .put("bearing", bearingDeg)
                    .put("opacity", opacity),
            )
            .put("geometry", JSONObject().put("type", "Point").put("coordinates", JSONArray().put(pLng).put(pLat)))
        style.getSourceAs<GeoJsonSource>("flight-plane-src")
            ?.setGeoJson(JSONObject().put("type", "FeatureCollection").put("features", JSONArray().put(planeFeat)).toString())
    }

    val usingOfflineMap = activeStyleTier == 2

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(272.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(if (usingOfflineMap) Color(0xFF0D1527) else palette.muted)
            .border(1.dp, palette.primary.copy(alpha = 0.18f), RoundedCornerShape(24.dp)),
    ) {
        if (mapView != null) {
            AndroidView(
                factory = {
                    mapView.getMapAsync { map ->
                        mapInstance = map
                    }
                    mapView
                },
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (!styleReady) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.background.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = DawaShapes.pill,
                    color = palette.card.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, palette.border),
                    shadowElevation = 4.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Icon(DawaIcons.Globe, contentDescription = null, tint = palette.primary, modifier = Modifier.size(14.dp))
                        Text(
                            text = "Loading global map...",
                            style = typo.caption.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = palette.mutedForeground),
                        )
                    }
                }
            }
        }

        // Top-left Origin Label (`TravelMap.tsx` lines 973-977)
        Surface(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp),
            shape = DawaShapes.pill,
            color = palette.card.copy(alpha = 0.86f),
            border = BorderStroke(1.dp, palette.border),
            shadowElevation = 2.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                RiveMoji(emoji = "📍", size = 12.dp)
                Text(
                    text = "Current Location",
                    style = typo.caption.copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = palette.mutedForeground),
                )
            }
        }

        // Top-right Offline Map Badge OR En Route Badge (`TravelMap.tsx` lines 980-985 & 1005-1019)
        if (usingOfflineMap) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp),
                shape = DawaShapes.pill,
                color = palette.card.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.35f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(DawaIcons.Globe, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(11.dp))
                    Text(
                        text = "OFFLINE MAP",
                        style = typo.monoEyebrow.copy(fontSize = 9.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFF59E0B)),
                    )
                }
            }
        } else if (isAnimating || destLngLat != null) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp),
                shape = DawaShapes.pill,
                color = palette.card.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.25f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(DawaIcons.Plane, contentDescription = null, tint = palette.primary, modifier = Modifier.size(11.5.dp))
                    Text(
                        text = "EN ROUTE",
                        style = typo.monoEyebrow.copy(fontSize = 9.sp, fontWeight = FontWeight.SemiBold, color = palette.primary),
                    )
                }
            }
        }

        // Bottom-right Destination Pill (`TravelMap.tsx` lines 989-1002)
        if (destinationLabel.isNotBlank() && destLngLat != null) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(12.dp),
                shape = DawaShapes.pill,
                color = palette.primary,
                shadowElevation = 4.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    RiveMoji(emoji = "✈️", size = 14.dp)
                    Text(
                        text = destinationLabel,
                        style = typo.caption.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.primaryForeground,
                        ),
                    )
                }
            }
        }
    }
}

/**
 * Renders the exact `TravelMap.tsx` jet aircraft silhouette (`#007AFF` fill, `#FFFFFF` outline)
 * + glowing cyan jet contrail onto a high-DPI `Bitmap` pointing East (`+X`, `0°` screen bearing).
 */
private fun buildTravelJetBitmap(sizePx: Int): Bitmap {
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)
    val scale = sizePx / 32f

    // 1. Glowing cyan jet contrail behind tail (`x: 1..11, y: 16`)
    val contrailPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        shader = android.graphics.LinearGradient(
            1f * scale,
            16f * scale,
            12f * scale,
            16f * scale,
            intArrayOf(
                AndroidColor.TRANSPARENT,
                AndroidColor.argb(190, 0, 198, 255),
                AndroidColor.argb(245, 255, 255, 255),
            ),
            floatArrayOf(0f, 0.58f, 1f),
            android.graphics.Shader.TileMode.CLAMP,
        )
        style = AndroidPaint.Style.FILL
    }
    canvas.drawRoundRect(
        1f * scale,
        14.1f * scale,
        12.5f * scale,
        17.9f * scale,
        3f * scale,
        3f * scale,
        contrailPaint,
    )

    // 2. Jet silhouette shifted by (+6, +4) inside 32x32 frame so contrail + fuselage fit cleanly
    fun sx(x: Float) = (x + 6f) * scale
    fun sy(y: Float) = (y + 4f) * scale

    val jetPath = AndroidPath().apply {
        moveTo(sx(22f), sy(12f))
        cubicTo(sx(22f), sy(12f), sx(18.5f), sy(10.2f), sx(14f), sy(10.5f))
        lineTo(sx(9.5f), sy(3.5f))
        lineTo(sx(7.3f), sy(5.6f))
        lineTo(sx(10.8f), sy(11.2f))
        lineTo(sx(4.5f), sy(10.8f))
        lineTo(sx(3.0f), sy(8.4f))
        lineTo(sx(1.4f), sy(9.2f))
        lineTo(sx(2.4f), sy(12f))
        lineTo(sx(1.4f), sy(14.8f))
        lineTo(sx(3.0f), sy(15.6f))
        lineTo(sx(4.5f), sy(13.2f))
        lineTo(sx(10.8f), sy(12.8f))
        lineTo(sx(7.3f), sy(18.4f))
        lineTo(sx(9.5f), sy(20.5f))
        lineTo(sx(14f), sy(13.5f))
        cubicTo(sx(18.5f), sy(13.8f), sx(22f), sy(12f), sx(22f), sy(12f))
        close()
    }

    // Drop-shadow halo
    val haloPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.argb(95, 0, 122, 255)
        style = AndroidPaint.Style.STROKE
        strokeWidth = 3.2f * scale
        strokeJoin = AndroidPaint.Join.ROUND
        strokeCap = AndroidPaint.Cap.ROUND
    }
    canvas.drawPath(jetPath, haloPaint)

    // Primary `#007AFF` aircraft fill
    val fillPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#007AFF")
        style = AndroidPaint.Style.FILL
    }
    canvas.drawPath(jetPath, fillPaint)

    // Crisp `#FFFFFF` fuselage & wing stroke
    val strokePaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = AndroidPaint.Style.STROKE
        strokeWidth = 1.15f * scale
        strokeJoin = AndroidPaint.Join.ROUND
        strokeCap = AndroidPaint.Cap.ROUND
    }
    canvas.drawPath(jetPath, strokePaint)

    return bmp
}

private fun buildFlightArcCoords(
    fromLng: Double,
    fromLat: Double,
    toLng: Double,
    toLat: Double,
    steps: Int = 80,
): List<Pair<Double, Double>> {
    val out = ArrayList<Pair<Double, Double>>(steps + 1)
    for (i in 0..steps) {
        val t = i.toDouble() / steps.toDouble()
        val lng = fromLng + (toLng - fromLng) * t
        val lat = (fromLat + (toLat - fromLat) * t + sin(PI * t) * 10.5).coerceIn(-82.0, 82.0)
        out += lng to lat
    }
    return out
}

// ─── 4. Care Report Screen (`ReportPage.tsx` 1:1) ─────────────────────────────

private data class EmotionalWellnessSummary(
    val avgMood: Double,
    val avgEnergy: Double,
    val daysWithData: Int,
    val moodLabel: String,
    val topSymptoms: List<Pair<String, Int>>,
)

private fun dossierTierColor(score: Number): Color {
    val v = score.toDouble()
    return when {
        v >= 85.0 -> Color(0xFF34D399)
        v >= 65.0 -> Color(0xFFFBBF24)
        else -> Color(0xFFFB7185)
    }
}

private fun dossierRefCode(patientName: String, adherenceScore: Int, logCount: Int): String {
    var hash = 0
    val str = "$patientName-$adherenceScore-$logCount"
    for (ch in str) {
        hash = (hash shl 5) - hash + ch.code
    }
    val raw = kotlin.math.abs(hash.toLong()).toString(36).uppercase(Locale.US).take(6).padEnd(6, 'X')
    return "DL-$raw"
}

@Composable
private fun EditorialCareDossierPreviewModal(
    data: CareReportPdfData,
    exportingPdf: Boolean,
    onDismiss: () -> Unit,
    onDownloadPdf: () -> Unit,
    onShareSummary: () -> Unit,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography

    val clampedScore = data.adherenceScore.coerceIn(0, 100)
    val isOptimal = clampedScore >= 80
    val mastheadBg = if (isOptimal) Color(0xFF061C17) else Color(0xFF071426)
    val ringAccent = when {
        isOptimal -> Color(0xFF34D399)
        clampedScore >= 50 -> Color(0xFF38BDF8)
        else -> Color(0xFFFBBF24)
    }
    val adherenceColor = when {
        isOptimal -> Color(0xFF059669)
        clampedScore >= 50 -> Color(0xFF0066CC)
        else -> Color(0xFFD97706)
    }
    val adherenceTint = when {
        isOptimal -> Color(0xFFECFDF5)
        clampedScore >= 50 -> Color(0xFFEFF6FF)
        else -> Color(0xFFFFFBEB)
    }
    val adherenceBorder = when {
        isOptimal -> Color(0xFFA7F3D0)
        clampedScore >= 50 -> Color(0xFFBFDBFE)
        else -> Color(0xFFFDE68A)
    }
    val adherenceLabel = when {
        isOptimal -> "OPTIMAL"
        clampedScore >= 50 -> "MODERATE"
        else -> "NEEDS FOCUS"
    }

    val paperBg = Color(0xFFF7F5F0)
    val paperBorder = Color(0xFFE5E2DC)
    val inkDark = Color(0xFF0B1220)
    val inkBody = Color(0xFF334155)
    val inkMuted = Color(0xFF64748B)
    val stageBg = if (palette.isDark) Color(0xFF0D1117) else Color(0xFFECEAE4)
    val normalizedRef = if (data.refCode.startsWith("DL-")) data.refCode else "DL-${data.refCode}"

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        SuppressWindowScrollbars()
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.90f),
            shape = RoundedCornerShape(24.dp),
            color = stageBg,
            border = BorderStroke(1.dp, if (palette.isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top Chrome Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (palette.isDark) Color(0xFF0B1220).copy(alpha = 0.92f) else Color.White.copy(alpha = 0.92f))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "01 / DOSSIER PREVIEW",
                            style = typo.monoEyebrow.copy(fontSize = 9.sp, color = palette.mutedForeground),
                            maxLines = 1,
                        )
                        Text(
                            text = "$normalizedRef · A4 · 2 PAGES",
                            style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = palette.foreground, fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            modifier = Modifier
                                .height(38.dp)
                                .clip(DawaShapes.pill)
                                .clickable(enabled = !exportingPdf) { onDownloadPdf() },
                            shape = DawaShapes.pill,
                            color = if (palette.isDark) Color.White else inkDark,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (exportingPdf) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(13.dp),
                                        strokeWidth = 2.dp,
                                        color = if (palette.isDark) inkDark else Color.White,
                                    )
                                } else {
                                    Icon(
                                        DawaIcons.Download,
                                        contentDescription = null,
                                        tint = if (palette.isDark) inkDark else Color.White,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                                Text(
                                    text = "PDF",
                                    style = typo.caption.copy(
                                        color = if (palette.isDark) inkDark else Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.5.sp,
                                    ),
                                )
                            }
                        }
                        EditorialIconActionButton(
                            icon = DawaIcons.Share2,
                            contentDescription = "Share summary",
                            onClick = onShareSummary,
                            size = 38.dp,
                            iconSize = 16.dp,
                        )
                        EditorialIconActionButton(
                            icon = DawaIcons.ClosePlain,
                            contentDescription = "Close preview",
                            onClick = onDismiss,
                            size = 38.dp,
                            iconSize = 16.dp,
                        )
                    }
                }
                HorizontalDivider(color = if (palette.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.08f))

                // Warm Gallery Stage with 2 Folio Sheets
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    // ─── PAGE 1 SHEET ───
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, paperBorder),
                        shadowElevation = 6.dp,
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                // Dark Inset Folio Masthead
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(mastheadBg)
                                        .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
                                        .padding(16.dp),
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.weight(1f).padding(end = 6.dp),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(6.dp)
                                                        .clip(CircleShape)
                                                        .background(ringAccent),
                                                )
                                                Text(
                                                    text = "01 / CLINICAL DOSSIER",
                                                    style = typo.monoEyebrow.copy(fontSize = 8.sp, color = Color.White.copy(alpha = 0.78f)),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            Surface(
                                                shape = DawaShapes.pill,
                                                color = Color.White.copy(alpha = 0.08f),
                                                border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.18f)),
                                            ) {
                                                Text(
                                                    text = normalizedRef,
                                                    style = typo.monoEyebrow.copy(fontSize = 7.5.sp, color = Color.White.copy(alpha = 0.92f)),
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                )
                                            }
                                        }
                                        HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f).padding(end = 12.dp),
                                                verticalArrangement = Arrangement.spacedBy(5.dp),
                                            ) {
                                                Text(
                                                    text = buildAnnotatedString {
                                                        withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.Medium)) {
                                                            append("Clinical Care\n")
                                                        }
                                                        withStyle(
                                                            typo.serifAccent.toSpanStyle().copy(
                                                                color = Color.White.copy(alpha = 0.72f),
                                                                fontSize = 26.sp,
                                                            )
                                                        ) {
                                                            append("Dossier")
                                                        }
                                                    },
                                                    fontSize = 22.sp,
                                                    lineHeight = 24.sp,
                                                )
                                                Text(
                                                    text = data.patientName,
                                                    style = typo.body.copy(color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = "${data.patientGender} · ${data.patientAge}",
                                                    style = typo.caption.copy(color = Color.White.copy(alpha = 0.70f), fontSize = 10.5.sp),
                                                )
                                                Text(
                                                    text = "WINDOW: ${data.periodLabel}",
                                                    style = typo.monoEyebrow.copy(fontSize = 7.5.sp, color = Color.White.copy(alpha = 0.58f)),
                                                )
                                            }
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Box(
                                                    modifier = Modifier.size(72.dp),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                                        val stroke = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round)
                                                        drawCircle(
                                                            color = Color.White.copy(alpha = 0.14f),
                                                            style = stroke,
                                                        )
                                                        drawArc(
                                                            color = ringAccent,
                                                            startAngle = -90f,
                                                            sweepAngle = 360f * (clampedScore / 100f),
                                                            useCenter = false,
                                                            style = stroke,
                                                        )
                                                    }
                                                    Text(
                                                        text = "$clampedScore%",
                                                        style = typo.body.copy(
                                                            color = Color.White,
                                                            fontSize = 16.sp,
                                                            fontWeight = FontWeight.Normal,
                                                            fontFeatureSettings = "tnum",
                                                        ),
                                                    )
                                                }
                                                Surface(
                                                    shape = DawaShapes.pill,
                                                    color = Color.White.copy(alpha = 0.08f),
                                                    border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.18f)),
                                                ) {
                                                    Text(
                                                        text = adherenceLabel,
                                                        style = typo.monoEyebrow.copy(fontSize = 7.sp, color = ringAccent),
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // 01 / 7-Day Cadence Strip
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    color = paperBg,
                                    border = BorderStroke(1.dp, paperBorder),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text("01 / 7-DAY CADENCE", style = typo.monoEyebrow.copy(fontSize = 8.sp, color = inkMuted))
                                            Text(
                                                text = "${data.logsLast7Count} (7d) · ${data.totalDoseLogs} total",
                                                style = typo.monoEyebrow.copy(fontSize = 8.sp, color = inkDark),
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            data.dailyCadence.takeLast(7).forEach { day ->
                                                val isTaken = day.state == "taken"
                                                val isMissed = day.state == "missed"
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                                ) {
                                                    Text(
                                                        text = day.dayShort.take(2).uppercase(Locale.US),
                                                        style = typo.monoEyebrow.copy(fontSize = 7.sp, color = inkMuted),
                                                    )
                                                    Box(
                                                        modifier = Modifier
                                                            .size(30.dp)
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .background(
                                                                when {
                                                                    isTaken -> Color(0xFF059669)
                                                                    isMissed -> Color(0xFFFEF3C7)
                                                                    else -> Color.White
                                                                }
                                                            )
                                                            .border(
                                                                0.8.dp,
                                                                when {
                                                                    isTaken -> Color(0xFF047857)
                                                                    isMissed -> Color(0xFFF59E0B)
                                                                    else -> paperBorder
                                                                },
                                                                RoundedCornerShape(8.dp),
                                                            ),
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        Text(
                                                            text = day.dateNum,
                                                            style = typo.caption.copy(
                                                                fontSize = 10.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                fontFeatureSettings = "tnum",
                                                                color = when {
                                                                    isTaken -> Color.White
                                                                    isMissed -> Color(0xFF92400E)
                                                                    else -> Color(0xFF94A3B8)
                                                                },
                                                            ),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // 02 —— Executive Assessment
                                if (!data.summary.isNullOrBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(paperBg)
                                            .border(1.dp, paperBorder, RoundedCornerShape(12.dp))
                                            .drawWithCache {
                                                onDrawBehind {
                                                    drawRect(
                                                        color = adherenceColor,
                                                        size = Size(3.dp.toPx(), size.height),
                                                    )
                                                }
                                            },
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(start = 15.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Text(
                                                text = "02 —— EXECUTIVE ASSESSMENT",
                                                style = typo.monoEyebrow.copy(fontSize = 8.sp, color = inkMuted),
                                            )
                                            DawaMarkdownText(
                                                markdown = data.summary,
                                                textColor = inkBody,
                                                fontSize = 11.5.sp,
                                            )
                                        }
                                    }
                                }

                                // 03 —— Medication Regimen
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text("03 —— MEDICATION REGIMEN", style = typo.monoEyebrow.copy(fontSize = 8.sp, color = inkMuted))
                                        Surface(
                                            shape = DawaShapes.pill,
                                            color = adherenceTint,
                                            border = BorderStroke(0.8.dp, adherenceBorder),
                                        ) {
                                            Text(
                                                text = "${data.medications.size} ACTIVE",
                                                style = typo.monoEyebrow.copy(fontSize = 7.sp, color = adherenceColor),
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                    HorizontalDivider(color = paperBorder)
                                    if (data.medications.isEmpty()) {
                                        Text(
                                            text = "No active medication logs recorded in the past 7 days.",
                                            style = typo.caption.copy(color = inkMuted, fontSize = 11.sp),
                                            modifier = Modifier.padding(vertical = 8.dp),
                                        )
                                    } else {
                                        data.medications.take(6).forEachIndexed { idx, m ->
                                            Surface(
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(10.dp),
                                                color = Color.White,
                                                border = BorderStroke(1.dp, paperBorder),
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                ) {
                                                    Row(
                                                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                        verticalAlignment = Alignment.Top,
                                                    ) {
                                                        Text(
                                                            text = String.format(Locale.US, "%02d", idx + 1),
                                                            style = typo.monoEyebrow.copy(fontSize = 8.sp, color = Color(0xFF94A3B8)),
                                                            modifier = Modifier.padding(top = 2.dp),
                                                        )
                                                        Column {
                                                            Text(
                                                                text = m.name,
                                                                style = typo.bodySmall.copy(color = inkDark, fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp),
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                            )
                                                            val sub = buildString {
                                                                append(m.genericName?.takeIf { it.isNotBlank() } ?: "Prescribed therapy")
                                                                if (m.count7d > 0) append(" · ${m.count7d}x (7d)")
                                                            }
                                                            Text(
                                                                text = sub,
                                                                style = typo.caption.copy(color = inkMuted, fontSize = 9.5.sp),
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                            )
                                                        }
                                                    }
                                                    Surface(
                                                        shape = DawaShapes.pill,
                                                        color = paperBg,
                                                        border = BorderStroke(0.8.dp, paperBorder),
                                                    ) {
                                                        Text(
                                                            text = m.dosage.ifBlank { "Standard" },
                                                            style = typo.monoEyebrow.copy(fontSize = 8.sp, color = inkDark),
                                                            maxLines = 1,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    if (!data.dosagePatterns.isNullOrBlank()) {
                                        Surface(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(10.dp),
                                            color = Color.White,
                                            border = BorderStroke(1.dp, paperBorder),
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(11.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Text("TIMING & DOSAGE PATTERNS", style = typo.monoEyebrow.copy(fontSize = 7.5.sp, color = inkMuted))
                                                DawaMarkdownText(markdown = data.dosagePatterns, textColor = inkBody, fontSize = 10.5.sp)
                                            }
                                        }
                                    }
                                }
                            }

                            // Page 1 Running Footer
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(paperBg)
                                    .border(BorderStroke(0.5.dp, paperBorder))
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("DAWA LENS · $normalizedRef", style = typo.monoEyebrow.copy(fontSize = 7.5.sp, color = inkMuted))
                                Text("PAGE 01 / 02", style = typo.monoEyebrow.copy(fontSize = 7.5.sp, color = inkDark, fontWeight = FontWeight.SemiBold))
                            }
                        }
                    }

                    // ─── PAGE 2 SHEET ───
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, paperBorder),
                        shadowElevation = 6.dp,
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                // Page 2 Running Header
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("02 / OUTCOMES & ACTION PLAN", style = typo.monoEyebrow.copy(fontSize = 8.sp, color = inkMuted))
                                    Text(normalizedRef, style = typo.monoEyebrow.copy(fontSize = 7.5.sp, color = inkDark))
                                }
                                HorizontalDivider(color = paperBorder)

                                // 04 —— Patient-Reported Outcomes (2x2 on narrow mobile screens)
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("04 —— PATIENT-REPORTED OUTCOMES", style = typo.monoEyebrow.copy(fontSize = 8.sp, color = inkMuted))
                                    val stats = listOf(
                                        Triple("AVG MOOD", data.avgMood?.let { String.format(Locale.US, "%.1f/5", it) } ?: "—", data.moodLabel to Color(0xFF059669)),
                                        Triple("AVG ENERGY", data.avgEnergy?.let { String.format(Locale.US, "%.1f/5", it) } ?: "—", data.energyLabel to Color(0xFFD97706)),
                                        Triple("DAYS TRACKED", "${data.daysTracked}/7", "Consistency" to Color(0xFF0066CC)),
                                        Triple("CHECK-INS", "${data.wellnessEntryCount}", "Last 7 Days" to inkDark),
                                    )
                                    stats.chunked(2).forEach { rowItems ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            rowItems.forEach { (label, value, meta) ->
                                                Column(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(paperBg)
                                                        .border(1.dp, paperBorder, RoundedCornerShape(12.dp)),
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(2.dp)
                                                            .background(meta.second),
                                                    )
                                                    Column(
                                                        modifier = Modifier.padding(11.dp),
                                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                                    ) {
                                                        Text(label, style = typo.monoEyebrow.copy(fontSize = 7.sp, color = inkMuted))
                                                        Text(
                                                            text = value,
                                                            style = typo.headlineSmall.copy(
                                                                color = inkDark,
                                                                fontWeight = FontWeight.Light,
                                                                fontFeatureSettings = "tnum",
                                                                fontSize = 21.sp,
                                                            ),
                                                        )
                                                        Surface(
                                                            shape = DawaShapes.pill,
                                                            color = Color.White,
                                                            border = BorderStroke(0.6.dp, paperBorder),
                                                        ) {
                                                            Text(
                                                                text = meta.first.uppercase(Locale.US),
                                                                style = typo.monoEyebrow.copy(fontSize = 6.5.sp, color = inkBody),
                                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    if (data.topSymptoms.isNotEmpty()) {
                                        Surface(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(12.dp),
                                            color = Color.White,
                                            border = BorderStroke(1.dp, paperBorder),
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(11.dp),
                                                verticalArrangement = Arrangement.spacedBy(7.dp),
                                            ) {
                                                Text("PRIMARY SYMPTOM FREQUENCY", style = typo.monoEyebrow.copy(fontSize = 7.5.sp, color = inkMuted))
                                                FlowRow(
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    data.topSymptoms.take(6).forEach { (sym, cnt) ->
                                                        Surface(
                                                            shape = DawaShapes.pill,
                                                            color = paperBg,
                                                            border = BorderStroke(0.8.dp, paperBorder),
                                                        ) {
                                                            Text(
                                                                text = "$sym  ${cnt}x",
                                                                style = typo.caption.copy(
                                                                    color = inkDark,
                                                                    fontSize = 10.sp,
                                                                    fontWeight = FontWeight.Medium,
                                                                    fontFeatureSettings = "tnum",
                                                                ),
                                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    if (!data.lifestyleAnalysis.isNullOrBlank()) {
                                        Surface(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(12.dp),
                                            color = Color.White,
                                            border = BorderStroke(1.dp, paperBorder),
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(11.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Text("LIFESTYLE & ENVIRONMENT", style = typo.monoEyebrow.copy(fontSize = 7.5.sp, color = inkMuted))
                                                DawaMarkdownText(markdown = data.lifestyleAnalysis, textColor = inkBody, fontSize = 10.5.sp)
                                            }
                                        }
                                    }
                                }

                                // 05 —— Observed Clinical Patterns
                                if (data.insights.isNotEmpty()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("05 —— OBSERVED CLINICAL PATTERNS", style = typo.monoEyebrow.copy(fontSize = 8.sp, color = inkMuted))
                                        HorizontalDivider(color = paperBorder)
                                        data.insights.take(4).forEachIndexed { idx, insight ->
                                            Surface(
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(10.dp),
                                                color = paperBg,
                                                border = BorderStroke(1.dp, paperBorder),
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(10.dp),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalAlignment = Alignment.Top,
                                                ) {
                                                    Surface(
                                                        shape = RoundedCornerShape(4.dp),
                                                        color = Color.White,
                                                        border = BorderStroke(0.6.dp, paperBorder),
                                                    ) {
                                                        Text(
                                                            text = String.format(Locale.US, "%02d", idx + 1),
                                                            style = typo.monoEyebrow.copy(fontSize = 7.5.sp, color = inkDark),
                                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                                        )
                                                    }
                                                    DawaMarkdownText(
                                                        markdown = insight,
                                                        textColor = inkBody,
                                                        fontSize = 10.5.sp,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // 06 —— Priority Clinical Action Plan
                                if (data.actionItems.isNotEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color(0xFFFAF7F0))
                                            .border(1.dp, Color(0xFFE7D7B1), RoundedCornerShape(12.dp))
                                            .drawWithCache {
                                                onDrawBehind {
                                                    drawRect(
                                                        color = Color(0xFFD97706),
                                                        size = Size(3.dp.toPx(), size.height),
                                                    )
                                                }
                                            },
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(start = 15.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                                            verticalArrangement = Arrangement.spacedBy(9.dp),
                                        ) {
                                            Text(
                                                text = "06 —— PRIORITY CLINICAL ACTION PLAN",
                                                style = typo.monoEyebrow.copy(fontSize = 8.sp, color = Color(0xFF92400E)),
                                            )
                                            data.actionItems.take(3).forEachIndexed { idx, act ->
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                                                    verticalAlignment = Alignment.Top,
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(20.dp)
                                                            .clip(CircleShape)
                                                            .background(inkDark),
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        Text(
                                                            text = String.format(Locale.US, "%02d", idx + 1),
                                                            style = typo.monoEyebrow.copy(fontSize = 7.sp, color = Color.White),
                                                        )
                                                    }
                                                    DawaMarkdownText(
                                                        markdown = act,
                                                        textColor = inkDark,
                                                        fontSize = 11.sp,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Compliance & Confidentiality Footer
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(paperBg)
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                Surface(
                                    shape = DawaShapes.pill,
                                    color = Color.White,
                                    border = BorderStroke(0.8.dp, paperBorder),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFF059669)),
                                        )
                                        Text("CONFIDENTIAL PATIENT SUMMARY", style = typo.monoEyebrow.copy(fontSize = 7.sp, color = inkDark))
                                    }
                                }
                                Text(
                                    text = "Generated by the Dawa Lens AI clinical engine from self-reported dosage logs and patient-reported wellness entries. Always consult a licensed healthcare provider before adjusting any prescribed medication regimen.",
                                    style = typo.caption.copy(color = inkMuted, fontSize = 9.sp, lineHeight = 13.sp),
                                )
                                HorizontalDivider(color = paperBorder)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text("DAWA LENS · REF: $normalizedRef", style = typo.monoEyebrow.copy(fontSize = 7.5.sp, color = inkMuted))
                                    Text("PAGE 02 / 02", style = typo.monoEyebrow.copy(fontSize = 7.5.sp, color = inkDark, fontWeight = FontWeight.SemiBold))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdherenceChronoRingCanvas(
    score: Int,
    days: List<VitalityDataPoint>,
    patientName: String,
    modifier: Modifier = Modifier,
) {
    val typo = DawaTheme.typography
    val reducedMotion = rememberReducedMotion()
    val clamped = score.coerceIn(0, 100)
    val accentColor = dossierTierColor(clamped)
    val startColor = when {
        clamped >= 85 -> Color(0xFF6EE7B7)
        clamped >= 65 -> Color(0xFFFDE68A)
        else -> Color(0xFFFDA4AF)
    }
    val endColor = when {
        clamped >= 85 -> Color(0xFF0D9488)
        clamped >= 65 -> Color(0xFFD97706)
        else -> Color(0xFFE11D48)
    }

    val progress = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(clamped, reducedMotion) {
        if (reducedMotion) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 1150, easing = DawaMotion.EditorialOut),
            )
        }
    }

    val displayedScore = (clamped * progress.value).roundToInt()

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier.size(192.dp),
            contentAlignment = Alignment.Center,
        ) {
            Spacer(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val radius = size.minDimension * 0.39f
                        val innerTickR = radius + 12.dp.toPx()
                        val outerTickR = radius + 19.dp.toPx()
                        val arcTopLeft = Offset(cx - radius, cy - radius)
                        val arcSize = Size(radius * 2f, radius * 2f)
                        val trackStroke = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round)
                        val progStroke = Stroke(width = 8.5.dp.toPx(), cap = StrokeCap.Round)
                        val glowStroke = Stroke(width = 14.dp.toPx(), cap = StrokeCap.Round)
                        val bezelStroke = Stroke(
                            width = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 10f), 0f),
                        )
                        val sweepBrush = Brush.sweepGradient(
                            0f to startColor,
                            0.55f to accentColor,
                            1f to endColor,
                            center = Offset(cx, cy),
                        )
                        val tickPoints = days.take(7).mapIndexed { idx, dp ->
                            val angleRad = ((-90.0 + idx * (360.0 / 7.0)) * PI / 180.0)
                            val c = cos(angleRad).toFloat()
                            val s = sin(angleRad).toFloat()
                            Triple(
                                Offset(cx + innerTickR * c, cy + innerTickR * s),
                                Offset(cx + outerTickR * c, cy + outerTickR * s),
                                dossierTierColor(dp.adherence),
                            )
                        }
                        onDrawBehind {
                            // Outer subtle compass bezel
                            drawCircle(
                                color = Color.White.copy(alpha = 0.09f),
                                radius = radius + 15.5.dp.toPx(),
                                center = Offset(cx, cy),
                                style = bezelStroke,
                            )
                            // 7 radial day-status notches
                            tickPoints.forEach { (p1, p2, col) ->
                                drawLine(
                                    color = col.copy(alpha = 0.92f),
                                    start = p1,
                                    end = p2,
                                    strokeWidth = 3.dp.toPx(),
                                    cap = StrokeCap.Round,
                                )
                            }
                            // Inner dark glass disc & track
                            drawCircle(
                                color = Color.White.copy(alpha = 0.04f),
                                radius = radius,
                                center = Offset(cx, cy),
                            )
                            drawCircle(
                                color = Color.White.copy(alpha = 0.13f),
                                radius = radius,
                                center = Offset(cx, cy),
                                style = trackStroke,
                            )
                            val sweep = (clamped / 100f) * 360f * progress.value
                            if (sweep > 0.5f) {
                                drawArc(
                                    color = accentColor.copy(alpha = 0.22f),
                                    startAngle = -90f,
                                    sweepAngle = sweep,
                                    useCenter = false,
                                    topLeft = arcTopLeft,
                                    size = arcSize,
                                    style = glowStroke,
                                )
                                drawArc(
                                    brush = sweepBrush,
                                    startAngle = -90f,
                                    sweepAngle = sweep,
                                    useCenter = false,
                                    topLeft = arcTopLeft,
                                    size = arcSize,
                                    style = progStroke,
                                )
                            }
                        }
                    },
            )

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "7-DAY SCORE",
                    style = typo.monoEyebrow.copy(
                        fontSize = 8.5.sp,
                        letterSpacing = 1.6.sp,
                        color = Color.White.copy(alpha = 0.58f),
                    ),
                )
                Text(
                    text = buildAnnotatedString {
                        withStyle(
                            SpanStyle(
                                fontSize = 46.sp,
                                fontWeight = FontWeight.Light,
                                color = Color.White,
                            )
                        ) {
                            append("$displayedScore")
                        }
                        withStyle(
                            SpanStyle(
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Light,
                                color = Color.White.copy(alpha = 0.55f),
                            )
                        ) {
                            append("%")
                        }
                    },
                    style = typo.metricNumeral,
                )
                Spacer(Modifier.height(4.dp))
                Surface(
                    shape = DawaShapes.pill,
                    color = accentColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.42f)),
                ) {
                    Text(
                        text = when {
                            clamped >= 85 -> "OPTIMAL"
                            clamped >= 65 -> "STEADY"
                            else -> "NEEDS FOCUS"
                        },
                        style = typo.monoEyebrow.copy(fontSize = 8.5.sp, color = accentColor),
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                    )
                }
            }
        }

        Text(
            text = patientName.uppercase(Locale.US),
            style = typo.monoEyebrow.copy(
                fontSize = 9.sp,
                letterSpacing = 1.6.sp,
                color = Color.White.copy(alpha = 0.56f),
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportScreen(
    repository: DawaRepository,
    searchEngine: NativeSearchEngine,
    apiService: DawaApiService,
    pdfGenerator: NativePdfReportGenerator,
    haptics: NativeHapticsManager,
    screenCache: ScreenDataCache? = null,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val scope = rememberCoroutineScope()
    val reducedMotion = rememberReducedMotion()

    val userProfile by repository.userProfile.collectAsStateWithLifecycle()
    val patients by repository.patients.collectAsStateWithLifecycle()
    val prefs by repository.prefsFlow.collectAsStateWithLifecycle()
    val medicines by repository.scopedMedicines.collectAsStateWithLifecycle()
    val reminders by repository.scopedReminders.collectAsStateWithLifecycle()
    val doseLogs by repository.scopedDoseLogs.collectAsStateWithLifecycle()
    val wellnessLogs by repository.scopedWellnessLogs.collectAsStateWithLifecycle()
    val isOnline by repository.isOnline.collectAsStateWithLifecycle()
    var periodDays by remember { mutableIntStateOf(7) }

    val activePatient: Patient? = remember(prefs.selectedPatientId, patients) {
        patients.find { it.id == prefs.selectedPatientId }
    }
    val patientName = activePatient?.name ?: userProfile?.name?.takeIf { it.isNotBlank() } ?: "Primary Patient"
    val patientAge = activePatient?.age?.let { "$it yrs" }
        ?: userProfile?.dateOfBirth?.takeIf { it.length >= 10 }?.let { dobStr ->
            runCatching {
                val dobFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                val dob = dobFmt.parse(dobStr.take(10)) ?: return@runCatching null
                val birthCal = Calendar.getInstance().apply { time = dob }
                val todayCal = Calendar.getInstance()
                var years = todayCal.get(Calendar.YEAR) - birthCal.get(Calendar.YEAR)
                if (todayCal.get(Calendar.DAY_OF_YEAR) < birthCal.get(Calendar.DAY_OF_YEAR)) years--
                if (years >= 0) "$years yrs" else null
            }.getOrNull()
        }
        ?: "Adult"
    val patientGender = (activePatient?.gender ?: userProfile?.gender)?.replaceFirstChar { it.uppercase() } ?: "N/A"

    val vitalityCacheKey = remember(prefs.selectedPatientId, doseLogs.size, wellnessLogs.size) {
        "report_vitality|${prefs.selectedPatientId.orEmpty()}|${doseLogs.size}|${wellnessLogs.size}"
    }
    var vitalityPoints by remember(vitalityCacheKey, screenCache) {
        mutableStateOf(screenCache?.get<List<VitalityDataPoint>>(vitalityCacheKey).orEmpty())
    }
    LaunchedEffect(vitalityCacheKey) {
        val cached = screenCache?.get<List<VitalityDataPoint>>(vitalityCacheKey)
        if (cached != null) {
            vitalityPoints = cached
            return@LaunchedEffect
        }
        val computed = computeSevenDayVitality(searchEngine, doseLogs, wellnessLogs)
        vitalityPoints = computed
        screenCache?.put(vitalityCacheKey, computed)
    }

    val adherenceScore = remember(vitalityPoints, periodDays, doseLogs) {
        if (periodDays == 7) {
            if (vitalityPoints.isEmpty()) 0 else vitalityPoints.map { it.adherence }.average().roundToInt()
        } else {
            val cutoff = System.currentTimeMillis() - periodDays.toLong() * 86_400_000L
            val windowLogs = doseLogs.filter { l ->
                (ScheduleLogic.parseIsoToDate(l.scheduledTime.ifBlank { l.actionTime })?.time ?: 0L) >= cutoff
            }
            val taken = windowLogs.count { it.action == "taken" }
            val scored = windowLogs.count { it.action == "taken" || it.action == "missed" || it.action == "skipped" }
            if (scored > 0) ((taken.toDouble() / scored) * 100.0).roundToInt() else 0
        }
    }
    val isOptimal = adherenceScore >= 85
    val refCode = remember(patientName, adherenceScore, doseLogs.size) {
        dossierRefCode(patientName, adherenceScore, doseLogs.size)
    }
    val dateRangeLabel = remember {
        val fmt = SimpleDateFormat("MMM d", Locale.US)
        val end = Date()
        val start = Date(end.time - 6L * 86_400_000L)
        "${fmt.format(start)} – ${fmt.format(end)}".uppercase(Locale.US)
    }
    val doseStatsCacheKey = remember(prefs.selectedPatientId, doseLogs.size) {
        "report_dose_stats|${prefs.selectedPatientId.orEmpty()}|${doseLogs.size}"
    }
    val sevenDayDoseStats by produceState(
        initialValue = screenCache?.get<Pair<Int, Int>>(doseStatsCacheKey) ?: (0 to 0),
        key1 = doseStatsCacheKey,
        key2 = doseLogs,
    ) {
        val cached = screenCache?.get<Pair<Int, Int>>(doseStatsCacheKey)
        if (cached != null) {
            value = cached
            return@produceState
        }
        val computed = withContext(Dispatchers.Default) {
            val cutoff = System.currentTimeMillis() - 7L * 86_400_000L
            val recent = doseLogs.filter { l ->
                (ScheduleLogic.parseIsoToDate(l.scheduledTime.ifBlank { l.actionTime })?.time ?: 0L) >= cutoff
            }
            recent.count { it.action == "taken" } to recent.size
        }
        screenCache?.put(doseStatsCacheKey, computed)
        value = computed
    }
    var selectedDayIdx by remember { mutableIntStateOf(6) }
    val clampedDayIdx = selectedDayIdx.coerceIn(0, (vitalityPoints.size - 1).coerceAtLeast(0))
    val selectedDay = vitalityPoints.getOrNull(clampedDayIdx)

    val emotionalCacheKey = remember(prefs.selectedPatientId, wellnessLogs.size) {
        "report_emotional|${prefs.selectedPatientId.orEmpty()}|${wellnessLogs.size}"
    }
    val emotionalStatsState by produceState<EmotionalWellnessSummary?>(
        initialValue = screenCache?.get<EmotionalWellnessSummary>(emotionalCacheKey),
        key1 = emotionalCacheKey,
        key2 = wellnessLogs,
    ) {
        val cached = screenCache?.get<EmotionalWellnessSummary>(emotionalCacheKey)
        if (cached != null) {
            value = cached
            return@produceState
        }
        val computed = withContext(Dispatchers.Default) {
            val cutoff = System.currentTimeMillis() - 7L * 86_400_000L
            val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val recentSym = wellnessLogs.filter { l ->
                l.type != "food" && (ScheduleLogic.parseIsoToDate(l.timestamp)?.time ?: 0L) >= cutoff
            }
            if (recentSym.isEmpty()) null
            else {
                val daysCount = recentSym.mapNotNull { ScheduleLogic.parseIsoToDate(it.timestamp)?.let { d -> dayFmt.format(d) } }.distinct().size
                val mAvg = recentSym.mapNotNull { it.mood }.takeIf { it.isNotEmpty() }?.average() ?: 3.5
                val eAvg = recentSym.mapNotNull { it.energy }.takeIf { it.isNotEmpty() }?.average() ?: 3.5
                val symCounts = recentSym.flatMap { it.symptoms.orEmpty() }
                    .groupingBy { it }
                    .eachCount()
                    .entries
                    .sortedByDescending { it.value }
                    .take(4)
                    .map { it.key to it.value }
                val label = when {
                    mAvg >= 3.5 -> "Positive"
                    mAvg >= 2.5 -> "Neutral"
                    else -> "Low"
                }
                EmotionalWellnessSummary(mAvg, eAvg, daysCount, label, symCounts)
            }
        }
        if (computed != null) {
            screenCache?.put(emotionalCacheKey, computed)
        }
        value = computed
    }
    val emotionalStats = emotionalStatsState

    val assessmentCacheKey = remember(prefs.selectedPatientId, doseLogs.size, medicines.size, isOnline) {
        "report_assessment|${prefs.selectedPatientId.orEmpty()}|${doseLogs.size}|${medicines.size}|$isOnline"
    }
    var clinicalAssessment by remember(assessmentCacheKey, screenCache) {
        mutableStateOf(screenCache?.get<ClinicalWellnessInsight>(assessmentCacheKey))
    }
    var assessmentLoading by remember { mutableStateOf(false) }
    var exportingPdf by remember { mutableStateOf(false) }
    var showPreviewDialog by remember { mutableStateOf(false) }

    val heroReveal = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(reducedMotion) {
        if (reducedMotion) heroReveal.snapTo(1f)
        else heroReveal.animateTo(1f, tween(620, easing = DawaMotion.EditorialOut))
    }

    suspend fun loadClinicalAssessment(force: Boolean = false) {
        if (!force) {
            val cached = screenCache?.get<ClinicalWellnessInsight>(assessmentCacheKey)
            if (cached != null) {
                clinicalAssessment = cached
                return
            }
            if (clinicalAssessment != null) return
        }
        if (doseLogs.isEmpty() && medicines.isEmpty()) return
        assessmentLoading = true
        val fallback = buildLocalClinicalAssessment(doseLogs, wellnessLogs, medicines, patientName, reminders)
        val fresh = if (isOnline) {
            runCatching {
                val patientCtx = buildJsonObject {
                    put("name", patientName)
                    activePatient?.age?.let { put("age", it) }
                    (activePatient?.gender ?: userProfile?.gender)?.let { put("gender", it) }
                    put("type", activePatient?.type ?: "self")
                    val conds = activePatient?.conditions ?: userProfile?.conditions.orEmpty()
                    val algs = activePatient?.allergies ?: userProfile?.allergies.orEmpty()
                    put("conditions", JsonArray(conds.map { JsonPrimitive(it) }))
                    put("allergies", JsonArray(algs.map { JsonPrimitive(it) }))
                }
                val res = apiService.getWellnessInsight(buildWellnessPayload(doseLogs, wellnessLogs, medicines, patientCtx))
                parseClinicalInsightJson(res, fallback)
            }.getOrDefault(fallback)
        } else {
            fallback
        }
        clinicalAssessment = fresh
        screenCache?.put(assessmentCacheKey, fresh)
        assessmentLoading = false
    }

    LaunchedEffect(assessmentCacheKey) {
        loadClinicalAssessment(force = false)
    }

    // Build full CareReportPdfData lazily only when user opens Preview or exports PDF
    fun buildReportPdfData(): CareReportPdfData {
        val dayKeyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val dayShortFmt = SimpleDateFormat("EEE", Locale.US)
        val dateNumFmt = SimpleDateFormat("d", Locale.US)
        val genFmt = SimpleDateFormat("MMM d, yyyy", Locale.US)
        val now = Date()
        val last7Dates = (6 downTo 0).map { offset ->
            Date(now.time - offset * 86_400_000L)
        }
        val dayKeys = last7Dates.map { dayKeyFmt.format(it) }.toSet()

        val logsLast7 = doseLogs.filter { l ->
            val d = ScheduleLogic.parseIsoToDate(l.scheduledTime.ifBlank { l.actionTime })
            d != null && dayKeyFmt.format(d) in dayKeys
        }

        val cadence = last7Dates.map { day ->
            val key = dayKeyFmt.format(day)
            val dLogs = logsLast7.filter { l ->
                val d = ScheduleLogic.parseIsoToDate(l.scheduledTime.ifBlank { l.actionTime })
                d != null && dayKeyFmt.format(d) == key
            }
            val hasTaken = dLogs.any { it.action != "skipped" && it.action != "missed" }
            val hasMissed = dLogs.any { it.action == "skipped" || it.action == "missed" }
            val state = when {
                dLogs.isEmpty() -> "empty"
                hasTaken -> "taken"
                hasMissed -> "missed"
                else -> "empty"
            }
            CareReportDayCadence(
                dayShort = dayShortFmt.format(day),
                dateNum = dateNumFmt.format(day),
                state = state,
            )
        }

        val countsByMed = logsLast7.groupingBy { it.medicineName.lowercase(Locale.US).trim() }.eachCount()
        val loggedNames = countsByMed.keys
        val medItems = medicines.filter { it.name.lowercase(Locale.US).trim() in loggedNames }
            .ifEmpty { medicines }
            .map { m ->
                CareReportMedicationItem(
                    name = m.name,
                    genericName = m.genericName,
                    dosage = m.dosage.ifBlank { "Standard" },
                    count7d = countsByMed[m.name.lowercase(Locale.US).trim()] ?: 0,
                )
            }
            .ifEmpty {
                logsLast7.distinctBy { it.medicineName.lowercase(Locale.US).trim() }.map { l ->
                    CareReportMedicationItem(
                        name = l.medicineName,
                        genericName = null,
                        dosage = l.dose.ifBlank { "Standard" },
                        count7d = countsByMed[l.medicineName.lowercase(Locale.US).trim()] ?: 0,
                    )
                }
            }

        val recentWellnessCount = wellnessLogs.count { l ->
            l.type != "food" && (ScheduleLogic.parseIsoToDate(l.timestamp)?.let { dayKeyFmt.format(it) in dayKeys } == true)
        }
        val energyLbl = when {
            emotionalStats == null -> "No Data"
            emotionalStats.avgEnergy >= 3.5 -> "High"
            emotionalStats.avgEnergy >= 2.5 -> "Moderate"
            else -> "Low"
        }

        val cutoffWindow = System.currentTimeMillis() - periodDays.toLong() * 86_400_000L
        val vitSum = VitalsLogic.summarizeWindow(wellnessLogs, cutoffWindow) { ts ->
            ScheduleLogic.parseIsoToDate(ts)?.time ?: 0L
        }
        val vitLines = buildList {
            if (vitSum.avgSystolic != null && vitSum.avgDiastolic != null) {
                add("Average Blood Pressure: ${vitSum.avgSystolic}/${vitSum.avgDiastolic} mmHg")
            }
            vitSum.avgGlucoseMmol?.let { add("Average Blood Glucose: $it mmol/L") }
            vitSum.avgHeartRate?.let { add("Average Heart Rate: $it bpm") }
            vitSum.latestWeightKg?.let { add("Latest Weight: $it kg${vitSum.latestBmi?.let { b -> " (BMI $b)" }.orEmpty()}") }
            if (vitSum.count > 0) add("Total Vitals Readings in ${periodDays}D window: ${vitSum.count}")
        }

        return CareReportPdfData(
            refCode = refCode,
            generatedDate = genFmt.format(now),
            periodLabel = if (periodDays == 7) dateRangeLabel else "LAST $periodDays DAYS",
            patientName = patientName,
            patientAge = patientAge,
            patientGender = patientGender,
            adherenceScore = adherenceScore,
            logsLast7Count = logsLast7.size,
            totalDoseLogs = doseLogs.size,
            dailyCadence = cadence,
            summary = clinicalAssessment?.summary,
            dosagePatterns = clinicalAssessment?.dosagePatterns,
            lifestyleAnalysis = clinicalAssessment?.lifestyleAnalysis,
            insights = clinicalAssessment?.insights.orEmpty(),
            actionItems = clinicalAssessment?.actionItems.orEmpty(),
            medications = medItems,
            avgMood = emotionalStats?.avgMood,
            avgEnergy = emotionalStats?.avgEnergy,
            moodLabel = emotionalStats?.moodLabel ?: "No Data",
            energyLabel = energyLbl,
            daysTracked = emotionalStats?.daysWithData ?: 0,
            wellnessEntryCount = recentWellnessCount,
            topSymptoms = emotionalStats?.topSymptoms.orEmpty(),
            periodDays = periodDays,
            vitalsSummaryLines = vitLines,
        )
    }

    fun exportAndSharePdf() {
        if (exportingPdf) return
        haptics.impact(HapticImpactStyle.MEDIUM, view)
        exportingPdf = true
        scope.launch {
            val safeName = patientName.replace(Regex("[^A-Za-z0-9]"), "_")
            val data = withContext(Dispatchers.Default) { buildReportPdfData() }
            val pdfUri = pdfGenerator.generateEditorialCareReport(
                data = data,
                fileNamePrefix = "DawaLens_Report_$safeName",
            )
            exportingPdf = false
            if (pdfUri != null) {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/pdf"
                    putExtra(Intent.EXTRA_STREAM, pdfUri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(
                    Intent.createChooser(shareIntent, "Share Clinical PDF Report").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    fun shareTextSummary() {
        haptics.selection(view)
        val summaryText = buildString {
            appendLine("Clinical Care Dossier ($refCode) — $patientName")
            appendLine("Date: ${SimpleDateFormat("MMMM d, yyyy", Locale.US).format(Date())}")
            appendLine("7-Day Adherence Score: $adherenceScore%")
            appendLine()
            clinicalAssessment?.let { ca ->
                appendLine("Summary: ${ca.summary.replace(Regex("[*#]"), "")}")
                appendLine()
                appendLine("Action Items:")
                ca.actionItems.forEach { appendLine("- ${it.replace(Regex("[*#]"), "")}") }
            }
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Care Report - $patientName")
            putExtra(Intent.EXTRA_TEXT, summaryText)
        }
        context.startActivity(Intent.createChooser(intent, "Share Care Report").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    // Editorial 2-Page Clinical Dossier Preview Modal (1:1 parity with PDF & Web MedicalReportContent)
    if (showPreviewDialog) {
        val previewData = remember(
            refCode,
            dateRangeLabel,
            patientName,
            patientAge,
            patientGender,
            adherenceScore,
            doseLogs,
            medicines,
            wellnessLogs,
            emotionalStats,
            clinicalAssessment,
        ) {
            buildReportPdfData()
        }
        EditorialCareDossierPreviewModal(
            data = previewData,
            exportingPdf = exportingPdf,
            onDismiss = { showPreviewDialog = false },
            onDownloadPdf = { exportAndSharePdf() },
            onShareSummary = { shareTextSummary() },
        )
    }

    val heroBaseColor = if (isOptimal) Color(0xFF061C17) else Color(0xFF071426)
    val heroBorderColor = if (isOptimal) Color(0xFF6EE7B7).copy(alpha = 0.25f) else Color(0xFF93C5FD).copy(alpha = 0.24f)
    val heroTierDot = dossierTierColor(adherenceScore)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // ─── 01 / Cinematic Inset Clinical Dossier Hero Stage ───
        item(key = "rep_01_hero", contentType = "hero") {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(heroBaseColor)
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        0f to Color.White.copy(alpha = 0.34f),
                        0.28f to heroBorderColor,
                        0.72f to heroBorderColor.copy(alpha = 0.14f),
                        1f to Color.White.copy(alpha = 0.22f),
                    ),
                    shape = RoundedCornerShape(28.dp),
                ),
        ) {
            // Atmospheric photograph + directional scrim + cached micro-grain
            DawaAssetImage(
                assetPath = "images/screens/care-report.webp",
                contentDescription = "Clinical care report background",
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = 0.30f },
            )
            Spacer(
                modifier = Modifier
                    .matchParentSize()
                    .drawWithCache {
                        val hScrim = Brush.horizontalGradient(
                            0f to heroBaseColor.copy(alpha = 0.96f),
                            0.55f to heroBaseColor.copy(alpha = 0.78f),
                            1f to heroBaseColor.copy(alpha = 0.90f),
                        )
                        val vScrim = Brush.verticalGradient(
                            0f to heroBaseColor.copy(alpha = 0.50f),
                            0.45f to Color.Transparent,
                            1f to heroBaseColor.copy(alpha = 0.97f),
                        )
                        val grainPoints = List(160) { i ->
                            Offset(
                                x = ((i * 73) % 997) / 997f * size.width,
                                y = ((i * 151) % 991) / 991f * size.height,
                            )
                        }
                        onDrawBehind {
                            drawRect(brush = hScrim)
                            drawRect(brush = vScrim)
                            grainPoints.forEach { pt ->
                                drawCircle(Color.White.copy(alpha = 0.036f), radius = 1f, center = pt)
                            }
                        }
                    },
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
                    .graphicsLayer {
                        alpha = heroReveal.value
                        translationY = (1f - heroReveal.value) * 18f
                    },
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                // Top architectural folio bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(heroTierDot),
                        )
                        Text(
                            text = "01 / CLINICAL DOSSIER",
                            style = typo.monoEyebrow.copy(
                                fontSize = 9.5.sp,
                                color = Color.White.copy(alpha = 0.80f),
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Surface(
                        shape = DawaShapes.pill,
                        color = Color.White.copy(alpha = 0.07f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                DawaIcons.ShieldCheck,
                                contentDescription = null,
                                tint = heroTierDot,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = refCode,
                                style = typo.monoEyebrow.copy(fontSize = 8.5.sp, color = Color.White.copy(alpha = 0.90f)),
                            )
                        }
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.12f))

                // Headline + Subtitle
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = buildAnnotatedString {
                            withStyle(SpanStyle(color = Color.White)) {
                                append("Clinical Care\n")
                            }
                            withStyle(
                                typo.serifAccent.toSpanStyle().copy(
                                    color = Color.White.copy(alpha = 0.70f),
                                    fontSize = 40.sp,
                                )
                            ) {
                                append("Dossier.")
                            }
                        },
                        style = typo.displayLarge.copy(fontSize = 36.sp, lineHeight = 36.sp),
                    )
                    Text(
                        text = when {
                            adherenceScore >= 90 -> "Seven-day summary for $patientName ($patientAge · $patientGender) — exceptional consistency, physician ready."
                            adherenceScore >= 70 -> "Seven-day summary for $patientName ($patientAge · $patientGender) — steady adherence with key intervals below."
                            else -> "Seven-day summary for $patientName ($patientAge · $patientGender) — review missed windows and action items below."
                        },
                        style = typo.bodySmall.copy(
                            color = Color.White.copy(alpha = 0.75f),
                            lineHeight = 19.sp,
                        ),
                    )
                }

                // Period Selector (7D / 14D / 30D / 90D)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                ) {
                    listOf(7, 14, 30, 90).forEach { days ->
                        val active = periodDays == days
                        Surface(
                            shape = DawaShapes.pill,
                            color = if (active) Color.White else Color.White.copy(alpha = 0.10f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = if (active) 0.9f else 0.22f)),
                            modifier = Modifier.clickable { periodDays = days },
                        ) {
                            Text(
                                text = "${days}D",
                                style = typo.labelSmall.copy(
                                    color = if (active) heroBaseColor else Color.White.copy(alpha = 0.85f),
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            )
                        }
                    }
                }

                // Centered Orbital Clinical Adherence Chrono-Ring
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    AdherenceChronoRingCanvas(
                        score = adherenceScore,
                        days = vitalityPoints,
                        patientName = patientName,
                    )
                }

                // Action Row: Primary Specular Pill + Liquid-Glass Secondary Controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    EditorialPillButton(
                        text = if (exportingPdf) "Preparing PDF…" else "Export PDF",
                        enabled = !exportingPdf,
                        onClick = { exportAndSharePdf() },
                        containerColor = Color.White,
                        contentColor = heroBaseColor,
                        modifier = Modifier.weight(1f),
                        trailingChip = {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(heroBaseColor),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    DawaIcons.Download,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        },
                    )
                    Surface(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .clickable { showPreviewDialog = true },
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                DawaIcons.Eye,
                                contentDescription = "Preview Report",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Surface(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .clickable { shareTextSummary() },
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                DawaIcons.Share2,
                                contentDescription = "Share Summary",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.12f))

                // 2x2 Clinical Telemetry Strip
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("7-DAY SCORE", style = typo.monoEyebrow.copy(fontSize = 8.5.sp, color = Color.White.copy(alpha = 0.50f)))
                            Text("$adherenceScore%", style = typo.metricNumeral.copy(fontSize = 22.sp, color = Color.White))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("ACTIVE REGIMEN", style = typo.monoEyebrow.copy(fontSize = 8.5.sp, color = Color.White.copy(alpha = 0.50f)))
                            Text(
                                "${medicines.size} ${if (medicines.size == 1) "med" else "meds"}",
                                style = typo.metricNumeral.copy(fontSize = 22.sp, color = Color.White),
                            )
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("DOSES LOGGED", style = typo.monoEyebrow.copy(fontSize = 8.5.sp, color = Color.White.copy(alpha = 0.50f)))
                            Text(
                                "${sevenDayDoseStats.first}/${sevenDayDoseStats.second}",
                                style = typo.metricNumeral.copy(fontSize = 22.sp, color = Color.White),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("WELLNESS DAYS", style = typo.monoEyebrow.copy(fontSize = 8.5.sp, color = Color.White.copy(alpha = 0.50f)))
                            Text(
                                "${emotionalStats?.daysWithData ?: 0}/7",
                                style = typo.metricNumeral.copy(fontSize = 22.sp, color = Color.White),
                            )
                        }
                    }
                }
            }
        }

        }

        // ─── 02 / Vitality & Adherence Telemetry Chapter ───
        item(key = "rep_02_vitality", contentType = "chapter") {
        EditorialCard {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        EditorialEyebrow(
                            index = "02",
                            label = "Vitality & Adherence",
                            dotColor = palette.primary,
                        )
                        Text(
                            text = buildAnnotatedString {
                                append("Seven-Day ")
                                withStyle(typo.serifAccent.toSpanStyle().copy(fontSize = 27.sp, color = palette.mutedForeground)) {
                                    append("Rhythm.")
                                }
                            },
                            style = typo.displayMedium,
                            color = palette.foreground,
                        )
                    }
                    ClinicalEcgTelemetryBadge(
                        label = "LIVE",
                        accentColor = palette.success,
                    )
                }

                if (vitalityPoints.isNotEmpty()) {
                    // Interactive 7-Day Adherence Pulse Strip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        vitalityPoints.forEachIndexed { idx, dp ->
                            val isSelected = idx == clampedDayIdx
                            val pct = dp.adherence.roundToInt().coerceIn(0, 100)
                            val barColor = dossierTierColor(pct)
                            val dayParts = dp.name.split(" ")
                            val shortDay = dayParts.firstOrNull()?.take(3) ?: dp.name.take(3)
                            val numDay = dayParts.getOrNull(1).orEmpty()

                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        haptics.selection(view)
                                        selectedDayIdx = idx
                                    },
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) palette.primary.copy(alpha = 0.09f) else palette.secondary.copy(alpha = 0.40f),
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) palette.primary.copy(alpha = 0.55f) else palette.border,
                                ),
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 2.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = "$pct%",
                                        style = typo.monoEyebrow.copy(fontSize = 8.5.sp, color = palette.foreground),
                                        maxLines = 1,
                                    )
                                    Box(
                                        modifier = Modifier
                                            .width(7.dp)
                                            .height(48.dp)
                                            .clip(CircleShape)
                                            .background(palette.border.copy(alpha = 0.65f)),
                                        contentAlignment = Alignment.BottomCenter,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .fillMaxHeight((pct / 100f).coerceAtLeast(0.08f))
                                                .clip(CircleShape)
                                                .background(barColor),
                                        )
                                    }
                                    Text(
                                        text = shortDay.uppercase(Locale.US),
                                        style = typo.monoEyebrow.copy(fontSize = 8.sp, color = palette.mutedForeground),
                                        maxLines = 1,
                                    )
                                    if (numDay.isNotBlank()) {
                                        Text(
                                            text = numDay,
                                            style = typo.caption.copy(fontSize = 9.sp, color = palette.mutedForeground.copy(alpha = 0.72f)),
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    selectedDay?.let { sd ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = palette.secondary.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, palette.border),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(dossierTierColor(sd.adherence)),
                                    )
                                    Text(
                                        text = sd.name.uppercase(Locale.US),
                                        style = typo.monoEyebrow.copy(fontSize = 9.sp, color = palette.foreground),
                                    )
                                }
                                Text(
                                    text = buildString {
                                        append("${sd.adherence.roundToInt()}%")
                                        append(" · Mood ${sd.mood?.let { String.format(Locale.US, "%.1f", it / 20.0) } ?: "—"}")
                                        append(" · Energy ${sd.energy?.let { "$it%" } ?: "—"}")
                                    },
                                    style = typo.caption.copy(color = palette.mutedForeground, fontWeight = FontWeight.Medium),
                                )
                            }
                        }
                    }
                }
            }
        }

        }

        if (vitalityPoints.isNotEmpty()) {
            item(key = "rep_02_chart", contentType = "chart") {
            VitalityTrendsCanvasCard(points = vitalityPoints)
            }
        }

        // ─── 03A / Active Regimen & Stock Ledger ───
        item(key = "rep_03a_regimen", contentType = "chapter") {
        EditorialCard {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        EditorialEyebrow(
                            index = "03A",
                            label = "Active Regimen",
                            dotColor = palette.primary,
                        )
                        Text(
                            text = buildAnnotatedString {
                                append("Medication ")
                                withStyle(typo.serifAccent.toSpanStyle().copy(fontSize = 25.sp, color = palette.mutedForeground)) {
                                    append("Ledger.")
                                }
                            },
                            style = typo.displayMedium.copy(fontSize = 24.sp),
                            color = palette.foreground,
                        )
                    }
                    Surface(
                        shape = DawaShapes.pill,
                        color = palette.secondary,
                        border = BorderStroke(1.dp, palette.border),
                    ) {
                        Text(
                            text = "${medicines.size} ACTIVE",
                            style = typo.monoEyebrow.copy(fontSize = 9.sp, color = palette.mutedForeground),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }

                if (medicines.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = palette.secondary.copy(alpha = 0.30f),
                        border = BorderStroke(1.dp, palette.border),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 22.dp, horizontal = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            InteractiveHairlineFigure(
                                kind = HairlineFigureKind.CAPSULE,
                                size = 76.dp,
                                accentColor = palette.primary,
                            )
                            Text(
                                text = "No active prescriptions recorded",
                                style = typo.titleSmall.copy(color = palette.foreground),
                            )
                            Text(
                                text = "Add medications in Med Vault to include dosage and stock telemetry in your dossier.",
                                style = typo.caption.copy(color = palette.mutedForeground),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                } else {
                    HorizontalDivider(color = palette.border)
                    medicines.forEachIndexed { idx, med ->
                        val qty = med.currentQuantity
                        val refill = ScheduleLogic.calculateRefillStatus(med, reminders)
                        val badgeColor = when {
                            refill?.isOutOfStock == true || refill?.isLow == true -> palette.destructive
                            refill?.isWarning == true -> palette.warning
                            qty != null -> palette.success
                            else -> palette.mutedForeground
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = String.format(Locale.US, "%02d", idx + 1),
                                style = typo.monoEyebrow.copy(fontSize = 10.sp, color = palette.mutedForeground.copy(alpha = 0.72f)),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = med.name,
                                    style = typo.titleSmall.copy(color = palette.foreground, fontWeight = FontWeight.Medium),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = buildString {
                                        append(med.dosage.ifBlank { "Standard dose" })
                                        med.frequencyPerDay?.let { f ->
                                            append(" · ${if (f % 1.0 == 0.0) f.toInt() else f}× daily")
                                        }
                                    },
                                    style = typo.caption.copy(color = palette.mutedForeground),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Surface(
                                shape = DawaShapes.pill,
                                color = badgeColor.copy(alpha = 0.11f),
                                border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.28f)),
                            ) {
                                Text(
                                    text = if (qty != null) "${qty.toInt()} ${med.unit ?: "units"}" else "LOGGED",
                                    style = typo.monoEyebrow.copy(fontSize = 8.5.sp, color = badgeColor),
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                )
                            }
                        }
                        if (idx < medicines.lastIndex) {
                            HorizontalDivider(color = palette.border.copy(alpha = 0.70f))
                        }
                    }
                    HorizontalDivider(color = palette.border)
                }
            }
        }

        }

        // ─── 03B / Emotional Wellness & Symptom Signature ───
        item(key = "rep_03b_emotional", contentType = "chapter") {
        EditorialCard {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        EditorialEyebrow(
                            index = "03B",
                            label = "Emotional Vitality",
                            dotColor = Color(0xFFF43F5E),
                        )
                        Text(
                            text = buildAnnotatedString {
                                append("Wellness ")
                                withStyle(typo.serifAccent.toSpanStyle().copy(fontSize = 25.sp, color = palette.mutedForeground)) {
                                    append("Signal.")
                                }
                            },
                            style = typo.displayMedium.copy(fontSize = 24.sp),
                            color = palette.foreground,
                        )
                    }
                    emotionalStats?.let { es ->
                        val moodTone = when (es.moodLabel) {
                            "Positive" -> palette.success
                            "Neutral" -> palette.warning
                            else -> palette.destructive
                        }
                        Surface(
                            shape = DawaShapes.pill,
                            color = moodTone.copy(alpha = 0.12f),
                        ) {
                            Text(
                                text = es.moodLabel.uppercase(Locale.US),
                                style = typo.monoEyebrow.copy(color = moodTone, fontSize = 9.sp, fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                            )
                        }
                    }
                }

                if (emotionalStats != null) {
                    val es = emotionalStats
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp),
                            color = palette.secondary.copy(alpha = 0.5f),
                            border = BorderStroke(1.dp, palette.border),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(DawaIcons.Heart, contentDescription = null, tint = palette.success, modifier = Modifier.size(13.dp))
                                    Text("AVG MOOD", style = typo.monoEyebrow.copy(fontSize = 9.sp, color = palette.mutedForeground))
                                }
                                Text(
                                    text = buildAnnotatedString {
                                        withStyle(SpanStyle(fontSize = 26.sp, fontWeight = FontWeight.Light, color = palette.foreground)) {
                                            append(String.format(Locale.US, "%.1f", es.avgMood))
                                        }
                                        withStyle(SpanStyle(fontSize = 12.sp, color = palette.mutedForeground)) {
                                            append(" / 5")
                                        }
                                    },
                                    style = typo.metricNumeral,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    (1..5).forEach { n ->
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(4.dp)
                                                .clip(CircleShape)
                                                .background(if (n <= es.avgMood.roundToInt()) palette.success else palette.border),
                                        )
                                    }
                                }
                            }
                        }

                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp),
                            color = palette.secondary.copy(alpha = 0.5f),
                            border = BorderStroke(1.dp, palette.border),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(DawaIcons.Bolt, contentDescription = null, tint = palette.primary, modifier = Modifier.size(13.dp))
                                    Text("AVG ENERGY", style = typo.monoEyebrow.copy(fontSize = 9.sp, color = palette.mutedForeground))
                                }
                                Text(
                                    text = buildAnnotatedString {
                                        withStyle(SpanStyle(fontSize = 26.sp, fontWeight = FontWeight.Light, color = palette.foreground)) {
                                            append(String.format(Locale.US, "%.1f", es.avgEnergy))
                                        }
                                        withStyle(SpanStyle(fontSize = 12.sp, color = palette.mutedForeground)) {
                                            append(" / 5")
                                        }
                                    },
                                    style = typo.metricNumeral,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    (1..5).forEach { n ->
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(4.dp)
                                                .clip(CircleShape)
                                                .background(if (n <= es.avgEnergy.roundToInt()) palette.primary else palette.border),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Hairline consistency meter
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = palette.secondary.copy(alpha = 0.4f),
                        border = BorderStroke(1.dp, palette.border),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(DawaIcons.Brain, contentDescription = null, tint = palette.mutedForeground, modifier = Modifier.size(14.dp))
                                    Text("Logging Consistency", style = typo.caption.copy(color = palette.mutedForeground, fontWeight = FontWeight.Medium))
                                }
                                Text(
                                    "${es.daysWithData} / 7 DAYS",
                                    style = typo.monoEyebrow.copy(fontSize = 9.sp, color = palette.foreground),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(CircleShape)
                                    .background(palette.border.copy(alpha = 0.7f)),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth((es.daysWithData / 7f).coerceIn(0f, 1f))
                                        .fillMaxHeight()
                                        .clip(CircleShape)
                                        .background(palette.primary),
                                )
                            }
                        }
                    }

                    if (es.topSymptoms.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("MOST REPORTED SYMPTOMS", style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = palette.mutedForeground))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                es.topSymptoms.forEach { (sym, count) ->
                                    Surface(
                                        shape = DawaShapes.pill,
                                        color = palette.secondary,
                                        border = BorderStroke(1.dp, palette.border),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Text(sym, style = typo.caption.copy(fontWeight = FontWeight.SemiBold, color = palette.foreground))
                                            Text("${count}×", style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = palette.mutedForeground))
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = palette.secondary.copy(alpha = 0.30f),
                        border = BorderStroke(1.dp, palette.border),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 22.dp, horizontal = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(DawaIcons.Heart, contentDescription = null, tint = Color(0xFFF43F5E), modifier = Modifier.size(22.dp))
                            Text("No wellness check-ins yet", style = typo.titleSmall.copy(color = palette.foreground))
                            Text(
                                "Log daily mood, energy, or symptoms in Wellness Hub to correlate treatment feel.",
                                style = typo.caption.copy(color = palette.mutedForeground),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }

        }

        // ─── 04 / Physician Intelligence — Clinical Briefing ───
        item(key = "rep_04_clinical", contentType = "chapter") {
        EditorialCard {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            EditorialEyebrow(
                                index = "04",
                                label = "Clinical Intelligence",
                                dotColor = palette.primary,
                            )
                        }
                        Text(
                            text = buildAnnotatedString {
                                append("Physician ")
                                withStyle(typo.serifAccent.toSpanStyle().copy(fontSize = 27.sp, color = palette.mutedForeground)) {
                                    append("Briefing.")
                                }
                            },
                            style = typo.displayMedium,
                            color = palette.foreground,
                        )
                    }
                    EditorialIconActionButton(
                        icon = DawaIcons.RefreshCw,
                        contentDescription = "Refresh clinical assessment",
                        enabled = !assessmentLoading,
                        onClick = {
                            haptics.selection(view)
                            scope.launch { loadClinicalAssessment(force = true) }
                        },
                        size = 42.dp,
                        iconSize = 17.dp,
                    )
                }

                when {
                    assessmentLoading -> {
                        PageLoader(inline = true, label = "Synthesizing Clinical Dossier...")
                    }
                    clinicalAssessment != null -> {
                        val ca = clinicalAssessment!!
                        // Left-accented Executive Summary callout
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = palette.secondary.copy(alpha = 0.42f),
                            border = BorderStroke(1.dp, palette.border),
                        ) {
                            Row(modifier = Modifier.fillMaxWidth()) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .fillMaxHeight()
                                        .background(palette.primary),
                                )
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = "EXECUTIVE SUMMARY",
                                        style = typo.monoEyebrow.copy(fontSize = 9.sp, color = palette.primary),
                                    )
                                    DawaMarkdownText(
                                        markdown = ca.summary,
                                        textColor = palette.foreground,
                                        fontSize = 13.5.sp,
                                        lineHeight = 20.sp,
                                    )
                                }
                            }
                        }

                        if (!ca.dosagePatterns.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = palette.card,
                                border = BorderStroke(1.dp, palette.border),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text("DOSAGE PATTERNS", style = typo.monoEyebrow.copy(fontSize = 9.sp, color = palette.mutedForeground))
                                    DawaMarkdownText(
                                        markdown = ca.dosagePatterns,
                                        textColor = palette.foreground.copy(alpha = 0.90f),
                                        fontSize = 12.5.sp,
                                        lineHeight = 18.5.sp,
                                    )
                                }
                            }
                        }

                        if (!ca.lifestyleAnalysis.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = palette.card,
                                border = BorderStroke(1.dp, palette.border),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text("LIFESTYLE & SYMPTOMS", style = typo.monoEyebrow.copy(fontSize = 9.sp, color = palette.mutedForeground))
                                    DawaMarkdownText(
                                        markdown = ca.lifestyleAnalysis,
                                        textColor = palette.foreground.copy(alpha = 0.90f),
                                        fontSize = 12.5.sp,
                                        lineHeight = 18.5.sp,
                                    )
                                }
                            }
                        }

                        if (ca.insights.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("OBSERVED PATTERNS", style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = palette.mutedForeground))
                                HorizontalDivider(color = palette.border)
                                ca.insights.forEachIndexed { idx, pattern ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(palette.primary.copy(alpha = 0.11f))
                                                .border(1.dp, palette.primary.copy(alpha = 0.25f), CircleShape),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = String.format(Locale.US, "%02d", idx + 1),
                                                style = typo.monoEyebrow.copy(fontSize = 9.sp, color = palette.primary),
                                            )
                                        }
                                        Box(modifier = Modifier.weight(1f)) {
                                            DawaMarkdownText(
                                                markdown = pattern,
                                                textColor = palette.foreground,
                                                fontSize = 12.5.sp,
                                                lineHeight = 18.5.sp,
                                            )
                                        }
                                    }
                                    if (idx < ca.insights.lastIndex) {
                                        HorizontalDivider(color = palette.border.copy(alpha = 0.7f))
                                    }
                                }
                                HorizontalDivider(color = palette.border)
                            }
                        }

                        if (ca.actionItems.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(DawaIcons.Activity, contentDescription = null, tint = palette.warning, modifier = Modifier.size(13.dp))
                                    Text("SUGGESTED ACTION ITEMS", style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = palette.warning, fontWeight = FontWeight.Bold))
                                }
                                ca.actionItems.forEach { act ->
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = palette.warning.copy(alpha = 0.07f),
                                        border = BorderStroke(1.dp, palette.warning.copy(alpha = 0.24f)),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(14.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Box(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                                DawaMarkdownText(
                                                    markdown = act,
                                                    textColor = palette.foreground,
                                                    fontSize = 12.5.sp,
                                                    lineHeight = 18.5.sp,
                                                )
                                            }
                                            Icon(DawaIcons.ArrowRight, contentDescription = null, tint = palette.warning, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = palette.secondary.copy(alpha = 0.35f),
                            border = BorderStroke(1.dp, palette.border),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(DawaIcons.Info, contentDescription = null, tint = palette.mutedForeground, modifier = Modifier.size(28.dp))
                                Text(
                                    text = if (doseLogs.isNotEmpty() || medicines.isNotEmpty()) {
                                        "TAP GENERATE TO SYNTHESIZE CLINICAL BRIEFING"
                                    } else {
                                        "NO MEDICATION OR DOSE DATA AVAILABLE YET"
                                    },
                                    style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = palette.mutedForeground),
                                    textAlign = TextAlign.Center,
                                )
                                if (doseLogs.isNotEmpty() || medicines.isNotEmpty()) {
                                    OutlinedButton(
                                        onClick = { scope.launch { loadClinicalAssessment(force = true) } },
                                        shape = DawaShapes.pill,
                                        modifier = Modifier.height(44.dp),
                                    ) {
                                        Icon(DawaIcons.Sparkles, contentDescription = null, tint = palette.primary, modifier = Modifier.size(13.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "Generate Clinical Briefing",
                                            style = typo.caption.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }
}
