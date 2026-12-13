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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.dawainnovation.lens.core.data.model.DoseLog
import com.dawainnovation.lens.core.data.model.Medicine
import com.dawainnovation.lens.core.data.model.Patient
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
import com.dawainnovation.lens.core.util.HapticImpactStyle
import com.dawainnovation.lens.core.util.HapticNotifyType
import com.dawainnovation.lens.core.util.NativeHapticsManager
import com.dawainnovation.lens.core.util.NativeLocationManager
import com.dawainnovation.lens.core.util.NativePdfReportGenerator
import com.dawainnovation.lens.ui.components.BouncingPillsLoader
import com.dawainnovation.lens.ui.components.ClinicalEcgPulseTrace
import com.dawainnovation.lens.ui.components.ClinicalEcgTelemetryBadge
import com.dawainnovation.lens.ui.components.DawaMarkdownText
import com.dawainnovation.lens.ui.components.DropdownOption
import com.dawainnovation.lens.ui.components.EditorialCard
import com.dawainnovation.lens.ui.components.EditorialEyebrow
import com.dawainnovation.lens.ui.components.EditorialFilterDropdown
import com.dawainnovation.lens.ui.components.EditorialIconActionButton
import com.dawainnovation.lens.ui.components.EditorialPanelCard
import com.dawainnovation.lens.ui.components.EditorialPillButton
import com.dawainnovation.lens.ui.components.EditorialSegmentRail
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
import kotlinx.coroutines.Dispatchers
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
        if (medicines.any { (it.currentQuantity ?: 99.0) <= 5.0 }) {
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WellnessScreen(
    repository: DawaRepository,
    searchEngine: NativeSearchEngine,
    apiService: DawaApiService,
    haptics: NativeHapticsManager,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val scope = rememberCoroutineScope()

    val medicines by repository.scopedMedicines.collectAsState()
    val doseLogs by repository.scopedDoseLogs.collectAsState()
    val wellnessLogs by repository.scopedWellnessLogs.collectAsState()
    val prefs by repository.prefsFlow.collectAsState()
    val isOnline by repository.isOnline.collectAsState()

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
                l.type != "food" && (ScheduleLogic.parseIsoToDate(l.timestamp)?.let { dayKeyFmt.format(it) } == dKey)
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
        val anyReal = rawBars.any { it.mood != null || it.energy != null }
        if (!anyReal && rawBars.size == 7) {
            rawBars.mapIndexed { idx, b ->
                when (idx) {
                    0 -> b.copy(mood = 4.2f, energy = 3.5f)
                    1 -> b.copy(mood = 4.5f, energy = 4.0f)
                    else -> b
                }
            }
        } else rawBars
    }

    val selectedDayBar = emotionWeek.find { it.dateKey == selectedDateKey } ?: emotionWeek.last()
    val latestDayLog = remember(wellnessLogs, selectedDateKey) {
        wellnessLogs
            .filter { l -> l.type != "food" && ScheduleLogic.parseIsoToDate(l.timestamp)?.let { dayKeyFmt.format(it) } == selectedDateKey }
            .maxByOrNull { ScheduleLogic.parseIsoToDate(it.timestamp)?.time ?: 0L }
    }

    var mood by remember { mutableIntStateOf(3) }
    var energy by remember { mutableIntStateOf(3) }
    var symptoms by remember { mutableStateOf<List<String>>(emptyList()) }
    var reflectionSaving by remember { mutableStateOf(false) }

    LaunchedEffect(latestDayLog, selectedDateKey) {
        if (latestDayLog != null) {
            mood = (latestDayLog.mood ?: 3).coerceIn(1, 5)
            energy = (latestDayLog.energy ?: 3).coerceIn(1, 5)
            symptoms = latestDayLog.symptoms.orEmpty()
        } else {
            mood = prefs.activeMoodLevel?.coerceIn(1, 5) ?: 3
            energy = 3
            symptoms = emptyList()
        }
    }

    // Wellness Insight Card state
    var insight by remember { mutableStateOf<ClinicalWellnessInsight?>(null) }
    var insightLoading by remember { mutableStateOf(false) }

    suspend fun loadWellnessInsight(force: Boolean = false) {
        if (!force && insight != null) return
        if (wellnessLogs.isEmpty() && doseLogs.isEmpty() && medicines.isEmpty()) return
        insightLoading = true
        val fallback = buildLocalClinicalAssessment(doseLogs, wellnessLogs, medicines)
        insight = if (isOnline) {
            runCatching {
                val res = apiService.getWellnessInsight(buildWellnessPayload(doseLogs, wellnessLogs, medicines))
                parseClinicalInsightJson(res, fallback)
            }.getOrDefault(fallback)
        } else {
            fallback
        }
        insightLoading = false
    }

    LaunchedEffect(wellnessLogs.size, doseLogs.size, medicines.size, isOnline) {
        loadWellnessInsight(force = false)
    }

    // Food Log & AI Nutritional Guard state
    var meal by remember { mutableStateOf("") }
    var mealLoading by remember { mutableStateOf(false) }
    var mealSafety by remember { mutableStateOf<MealSafetyVerdict?>(null) }
    var nutritionalGuidance by remember { mutableStateOf<NutritionalGuidanceResponse?>(null) }
    var timingAdviceText by remember { mutableStateOf<String?>(null) }
    var guidanceLoading by remember { mutableStateOf(false) }

    LaunchedEffect(medicines, isOnline) {
        if (medicines.isEmpty()) {
            nutritionalGuidance = null
            timingAdviceText = null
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

        if (isOnline) {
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
            }.onSuccess { res ->
                nutritionalGuidance = if (res.recommendations.isNotEmpty() || res.warnings.isNotEmpty()) res else offlineFallback
            }.onFailure {
                nutritionalGuidance = offlineFallback
            }
        } else {
            nutritionalGuidance = offlineFallback
        }
        timingAdviceText = if (localRules.any { it.spacingHours > 0 }) {
            localRules.filter { it.spacingHours > 0 }
                .take(2)
                .mapIndexed { idx, r -> "${idx + 1}. Space **${r.drugGeneric}** and **${r.localFood}** by at least **${r.spacingHours} hours**." }
                .joinToString("\n\n")
        } else {
            "1. Take oral medications with a full glass of clean water.\n\n2. Space dairy, iron-rich mukene, or calcium supplements 2 hours apart from antibiotics unless your label states take with food."
        }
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
        AlertDialog(
            onDismissRequest = { deleteLogCandidate = null },
            title = { Text("Delete Reflection Entry?", style = typo.headlineSmall) },
            text = { Text("Remove this wellness entry permanently?", style = typo.bodySmall.copy(color = palette.mutedForeground)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch { repository.deleteWellnessLog(target.id) }
                        deleteLogCandidate = null
                    },
                ) { Text("Delete", color = palette.destructive) }
            },
            dismissButton = {
                TextButton(onClick = { deleteLogCandidate = null }) { Text("Cancel") }
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // 01 / Editorial Split Hero
        ScreenHeroImage(
            indexLabel = "01",
            assetPath = "images/screens/wellness-tracker.webp",
            alt = "Person checking daily wellness on a smartphone with warm morning tea",
            eyebrow = "Daily Check-in · Mind & Body",
            title = "Wellness Hub",
            accentWord = "Hub",
            subtitle = "Sync your mood, energy, symptoms, and daily Ugandan nutrition alongside your treatment.",
        )

        // AI Wellness Insight Card (`WellnessInsightCard.tsx` 1:1)
        if (insightLoading) {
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
        } else if (insight != null) {
            WellnessInsightComposableCard(
                insight = insight!!,
                onRefresh = {
                    haptics.selection(view)
                    scope.launch { loadWellnessInsight(force = true) }
                },
            )
        }

        // Segmented Pill Switcher: Daily Journal | Food Log
        EditorialSegmentRail(
            options = listOf("journal" to "Daily Journal", "food" to "Food Log"),
            selected = activeTab,
            onSelect = {
                haptics.selection(view)
                activeTab = it
            },
        )

        if (activeTab == "journal") {
            // 02 / Daily Vibe Card
            EditorialCard {
                Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            EditorialEyebrow(
                                index = "02",
                                label = "Daily Vibe",
                                dotColor = if (prefs.adaptiveMoodEnabled) palette.primary else palette.success,
                            )
                            Text(
                                text = selectedDayBar.fullDateLabel,
                                style = typo.caption.copy(color = palette.mutedForeground),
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("CURRENT MOOD", style = typo.monoEyebrow.copy(fontSize = 10.sp, color = palette.mutedForeground))
                            if (prefs.adaptiveMoodEnabled) {
                                Surface(
                                    shape = DawaShapes.pill,
                                    color = palette.primary.copy(alpha = 0.10f),
                                    border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.22f)),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(palette.primary),
                                        )
                                        Text(
                                            text = MOOD_THEME_NAMES[mood] ?: "Clinical Sapphire",
                                            style = typo.monoEyebrow.copy(color = palette.primary, fontSize = 9.sp),
                                        )
                                    }
                                }
                            }
                        }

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

            // 03 / Body Scan (3 Symptom Categories + Save Daily Reflection)
            EditorialCard {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        EditorialEyebrow(index = "03", label = "Body Scan", dotColor = palette.primary)
                        if (symptoms.isNotEmpty()) {
                            Text(
                                text = "Clear all (${symptoms.size})",
                                style = typo.caption.copy(color = palette.destructive, fontWeight = FontWeight.Bold),
                                modifier = Modifier.clickable { symptoms = emptyList() },
                            )
                        }
                    }

                    SYMPTOM_CATEGORIES.forEach { cat ->
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(cat.icon, contentDescription = null, tint = palette.mutedForeground, modifier = Modifier.size(14.dp))
                                Text(
                                    text = cat.name.uppercase(),
                                    style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = palette.mutedForeground),
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                cat.options.forEach { opt ->
                                    val picked = symptoms.any { it.equals(opt, ignoreCase = true) }
                                    Surface(
                                        modifier = Modifier.clickable {
                                            haptics.selection(view)
                                            symptoms = if (picked) {
                                                symptoms.filterNot { it.equals(opt, ignoreCase = true) }
                                            } else {
                                                symptoms + opt
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (picked) palette.primary else palette.card,
                                        border = BorderStroke(1.dp, if (picked) palette.primary else palette.border),
                                    ) {
                                        Text(
                                            text = opt,
                                            style = typo.caption.copy(
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (picked) Color.White else palette.mutedForeground,
                                            ),
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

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
                                val dataJson = buildJsonObject {
                                    put("mood", mood)
                                    put("energy", energy)
                                    put("symptoms", JsonArray(symptoms.map { JsonPrimitive(it) }))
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
        } else {
            // TAB 2: FOOD LOG (`02 / Plate Analysis` + Ugandan Favorites + Safety Check + Record Meal + AI Nutritional Guard)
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

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "UGANDAN & LOCAL FAVORITES",
                            style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = palette.mutedForeground),
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            UGANDAN_MEAL_FAVORITES.forEach { preset ->
                                Surface(
                                    modifier = Modifier.clickable {
                                        haptics.selection(view)
                                        meal = preset
                                    },
                                    shape = DawaShapes.pill,
                                    color = palette.secondary.copy(alpha = 0.7f),
                                    border = BorderStroke(1.dp, palette.border),
                                ) {
                                    Text(
                                        text = preset,
                                        style = typo.caption.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = palette.foreground),
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = {
                                if (meal.isBlank()) return@OutlinedButton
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
                            enabled = !mealLoading && meal.isNotBlank(),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, palette.warning.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                        ) {
                            Icon(DawaIcons.ShieldCheck, contentDescription = null, tint = palette.warning, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("SAFETY CHECK", style = typo.monoEyebrow.copy(color = palette.warning, fontWeight = FontWeight.Bold, fontSize = 10.sp))
                        }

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
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.warning),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                        ) {
                            Text("RECORD MEAL", style = typo.monoEyebrow.copy(color = Color.White, fontWeight = FontWeight.Bold, fontSize = 10.sp))
                        }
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

        // 7-Day Emotion Trend Capsule & Stem Graph (`WellnessPage.tsx` lines 1005-1121 1:1)
        EditorialCard {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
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
                            text = "7-DAY EMOTION TREND",
                            style = typo.monoEyebrow.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = palette.mutedForeground),
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color(0xFF52D696)))
                            Text("MOOD", style = typo.monoEyebrow.copy(fontSize = 9.sp, color = palette.mutedForeground))
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color(0xFF3B82F6)))
                            Text("ENERGY", style = typo.monoEyebrow.copy(fontSize = 9.sp, color = palette.mutedForeground))
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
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
                                .padding(vertical = 8.dp, horizontal = 4.dp),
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
                                )
                                if (bar.isToday) {
                                    Text(
                                        text = "TODAY",
                                        style = typo.monoEyebrow.copy(fontSize = 7.5.sp, color = palette.primary),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Recent Reflections Feed (`WellnessPage.tsx` lines 1124-1274 1:1)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Recent Reflections", style = typo.titleMedium.copy(fontWeight = FontWeight.Bold))
            Text("LAST 10 ENTRIES", style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = palette.mutedForeground))
        }

        if (recentReflections.isEmpty()) {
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
        } else {
            recentReflections.forEach { log ->
                WellnessReflectionFeedItem(
                    log = log,
                    onDelete = { deleteLogCandidate = log },
                )
            }
        }

        Spacer(Modifier.height(96.dp))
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
                    modifier = Modifier.weight(1f),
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("Wellness Intelligence", style = typo.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                            if (insight.source == "local") {
                                Surface(
                                    shape = DawaShapes.pill,
                                    color = palette.secondary,
                                    border = BorderStroke(1.dp, palette.border),
                                ) {
                                    Text(
                                        text = "LOCAL",
                                        style = typo.monoEyebrow.copy(fontSize = 8.5.sp, color = palette.mutedForeground),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                    )
                                }
                            }
                        }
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
                                )
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(onClick = onRefresh, modifier = Modifier.size(32.dp)) {
                        Icon(DawaIcons.RefreshCw, contentDescription = "Refresh", tint = palette.mutedForeground, modifier = Modifier.size(15.dp))
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("HEALTH SCORE", style = typo.monoEyebrow.copy(fontSize = 8.5.sp, color = palette.mutedForeground))
                        Text(
                            text = buildAnnotatedString {
                                withStyle(SpanStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, color = palette.primary)) {
                                    append("${insight.score}")
                                }
                                withStyle(SpanStyle(fontSize = 11.5.sp, color = palette.mutedForeground)) {
                                    append("/100")
                                }
                            },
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
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Icon(DawaIcons.Info, contentDescription = null, tint = palette.mutedForeground, modifier = Modifier.size(11.dp))
                    Text("Personalized for your treatment", style = typo.caption.copy(fontSize = 10.5.sp, color = palette.mutedForeground))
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
                        Text(
                            text = if (log.type == "food") "NUTRITIONAL LOG" else "VITALITY CHECK",
                            style = typo.monoEyebrow.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = palette.foreground),
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(shape = RoundedCornerShape(6.dp), color = palette.secondary) {
                                Text(
                                    text = tsLabel.uppercase(),
                                    style = typo.monoEyebrow.copy(fontSize = 8.5.sp, color = palette.mutedForeground),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                            Icon(
                                imageVector = DawaIcons.Trash2,
                                contentDescription = "Delete",
                                tint = palette.mutedForeground,
                                modifier = Modifier
                                    .size(14.dp)
                                    .clickable(onClick = onDelete),
                            )
                        }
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
                        text = "7-DAY SNAPSHOT",
                        style = typo.monoEyebrow.copy(
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.mutedForeground,
                        ),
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
            )
        }
        Text(
            text = value,
            style = typo.metricNumeral.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = palette.foreground,
            ),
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
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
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

// ─── 3. Travel Companion Screen (`TravelCompanionPage.tsx` + `TravelMap.tsx` 1:1) ─

private data class DraCountrySpec(
    val key: String,
    val displayName: String,
    val lng: Double,
    val lat: Double,
    val utcOffsetHours: Double,
    val tzLabel: String,
    val authority: String,
    val draPhone: String,
    val draWebsite: String?,
    val ambulance: String,
    val ambulanceService: String,
    val customsNotes: String,
    val healthRisks: List<String>,
)

private val GLOBAL_COUNTRY_SPECS: List<DraCountrySpec> = listOf(
    DraCountrySpec(
        key = "uganda", displayName = "Uganda", lng = 32.5825, lat = 0.3476, utcOffsetHours = 3.0, tzLabel = "EAT (UTC+3)",
        authority = "National Drug Authority (NDA)", draPhone = "0800 101 999", draWebsite = "https://www.nda.or.ug",
        ambulance = "112 / 999", ambulanceService = "National Emergency & Ambulance Service",
        customsNotes = "Carry prescriptions and original **National Drug Authority (NDA)** or pharmacy-labeled packaging for all personal medications.",
        healthRisks = listOf("**Malaria Endemic Zone**: Ensure uninterrupted antimalarial prophylaxis or rapid diagnostic access.", "**Tropical Storage**: Keep medicines below 25°C away from direct equatorial heat."),
    ),
    DraCountrySpec(
        key = "kenya", displayName = "Kenya", lng = 36.8219, lat = -1.2921, utcOffsetHours = 3.0, tzLabel = "EAT (UTC+3)",
        authority = "Pharmacy & Poisons Board (PPB)", draPhone = "+254 709 770 100", draWebsite = "https://pharmacyboardkenya.org",
        ambulance = "999 / 112", ambulanceService = "National Emergency / Red Cross Eplus (1199)",
        customsNotes = "**Kenya Pharmacy and Poisons Board (PPB)** requires a valid doctor's prescription for prescription-only medicines (POM) and permits up to a 90-day personal supply in original packaging.",
        healthRisks = listOf("**Yellow Fever Certificate**: Required at border/airport entry when arriving from Uganda or endemic neighbours.", "**Altitude & Climate**: Nairobi is cooler, while Mombasa/coastal corridors have higher malaria transmission."),
    ),
    DraCountrySpec(
        key = "tanzania", displayName = "Tanzania", lng = 39.2083, lat = -6.7924, utcOffsetHours = 3.0, tzLabel = "EAT (UTC+3)",
        authority = "Tanzania Medicines & Medical Devices Authority (TMDA)", draPhone = "0800 110 084", draWebsite = "https://www.tmda.go.tz",
        ambulance = "114 / 115", ambulanceService = "Emergency Medical Services (EMS)",
        customsNotes = "**TMDA** regulations require original labeled packaging and a physician's note for personal medications entering mainland Tanzania or Zanzibar.",
        healthRisks = listOf("**Yellow Fever Vaccination Card**: Strictly verified at Dar es Salaam, Kilimanjaro, Zanzibar, and Mutukula border posts.", "**Heat & Humidity**: Store blister packs in dry pouches along coastal corridors."),
    ),
    DraCountrySpec(
        key = "rwanda", displayName = "Rwanda", lng = 30.0619, lat = -1.9441, utcOffsetHours = 2.0, tzLabel = "CAT (UTC+2)",
        authority = "Rwanda Food & Drugs Authority (Rwanda FDA)", draPhone = "9707", draWebsite = "https://www.rwandafda.gov.rw",
        ambulance = "912", ambulanceService = "SAMU Rwanda Medical Emergency",
        customsNotes = "**Rwanda FDA** inspects controlled substances closely at Kigali International Airport and Gatuna/Cyanika borders. **Plastic bags are strictly prohibited** at customs — pack medicines in paper or reusable zip pouches.",
        healthRisks = listOf("**1-Hour Timezone Shift**: Rwanda operates on CAT (UTC+2), 1 hour behind Uganda/Kenya EAT.", "**Controlled Analgesics**: Carry a signed prescriber note for any sedatives or strong painkillers."),
    ),
    DraCountrySpec(
        key = "southsudan", displayName = "South Sudan", lng = 31.5713, lat = 4.8594, utcOffsetHours = 2.0, tzLabel = "CAT (UTC+2)",
        authority = "South Sudan Drug & Food Control Authority (DFCA)", draPhone = "+211 912 325 224", draWebsite = "https://moh.gov.ss",
        ambulance = "999 / 112", ambulanceService = "South Sudan Red Cross / National EMS",
        customsNotes = "Carry a **complete supply of essential chronic medications** for your entire stay plus a 7-day buffer, as specialized pharmacy stock outside Juba can be limited.",
        healthRisks = listOf("**High Heat Exposure**: Ambient temperatures in Juba routinely exceed 35°C; protect insulin, biologics, and softgels.", "**Malaria & Water Hygiene**: Use only sealed bottled or boiled water when taking oral doses."),
    ),
    DraCountrySpec(
        key = "drcongo", displayName = "DR Congo", lng = 15.2663, lat = -4.4419, utcOffsetHours = 1.0, tzLabel = "WAT/CAT (UTC+1/+2)",
        authority = "Autorité Congolaise de Réglementation Pharmaceutique (ACOREP)", draPhone = "+243 840 456 525", draWebsite = "https://acorep.gouv.cd",
        ambulance = "112", ambulanceService = "Services d'Urgences Médicales",
        customsNotes = "Ensure your **Yellow Fever vaccination certificate** and original signed prescriptions (preferably with French/English INN generic names) are readily accessible at border entry.",
        healthRisks = listOf("**Counterfeit Vigilance**: Purchase replacement medications only from licensed urban pharmacies.", "**Vector-Borne Protection**: Maintain strict malaria and waterborne illness precautions."),
    ),
    DraCountrySpec(
        key = "burundi", displayName = "Burundi", lng = 29.3644, lat = -3.3731, utcOffsetHours = 2.0, tzLabel = "CAT (UTC+2)",
        authority = "Autorité Burundaise de Régulation des Médicaments (ABREMA)", draPhone = "+257 22 24 97 39", draWebsite = "https://abrema.gov.bi",
        ambulance = "112 / 118", ambulanceService = "Secours Médicaux d'Urgence",
        customsNotes = "Keep all personal medications in original blister strips with your doctor's prescription.",
        healthRisks = listOf("**Malaria Vigilance**: High year-round transmission around Bujumbura and Lake Tanganyika.", "**French Nomenclature**: Pharmacies commonly dispense under French/WHO INN generic names."),
    ),
    DraCountrySpec(
        key = "uk", displayName = "United Kingdom", lng = -0.1276, lat = 51.5072, utcOffsetHours = 0.0, tzLabel = "GMT/BST (UTC+0/+1)",
        authority = "Medicines & Healthcare products Regulatory Agency (MHRA)", draPhone = "+44 20 3080 6000", draWebsite = "https://www.gov.uk/mhra",
        ambulance = "999 / 112", ambulanceService = "NHS Emergency Ambulance (999 / Non-emergency 111)",
        customsNotes = "**UK Border Force** allows up to a 3-month personal supply in original packaging inside hand luggage. Controlled drugs (opioids, benzodiazepines, stimulants) require a signed prescriber letter detailing dates and daily dosage.",
        healthRisks = listOf("**Prescription Refills**: UK pharmacies cannot dispense foreign prescriptions directly; contact NHS 111 or a private GP if you run short.", "**3-Hour Time Drift**: Shift narrow-window medications gradually by 1–1.5 hours per day."),
    ),
    DraCountrySpec(
        key = "uae", displayName = "United Arab Emirates", lng = 55.2708, lat = 25.2048, utcOffsetHours = 4.0, tzLabel = "GST (UTC+4)",
        authority = "Ministry of Health & Prevention (MOHAP)", draPhone = "800 111 11", draWebsite = "https://mohap.gov.ae",
        ambulance = "998 / 112", ambulanceService = "National Ambulance / Dubai Corporation for Ambulance Services",
        customsNotes = "**Zero-Tolerance Controlled Drug Policy**: UAE MOHAP strictly regulates codeine, tramadol, pregabalin, diazepam, sleeping aids, and certain antidepressants. **Prior online MOHAP electronic permit approval** and an authenticated prescription are mandatory before flying.",
        healthRisks = listOf("**Extreme Ambient Heat**: Never leave medications inside parked vehicles or checked luggage exposed to tarmac heat.", "**Customs Verification**: Check every combination cold/pain tablet for hidden codeine or pseudoephedrine."),
    ),
    DraCountrySpec(
        key = "usa", displayName = "United States", lng = -77.0369, lat = 38.9072, utcOffsetHours = -5.0, tzLabel = "EST/PST (UTC-5 to UTC-8)",
        authority = "U.S. Food & Drug Administration (FDA)", draPhone = "1-888-463-6332", draWebsite = "https://www.fda.gov",
        ambulance = "911", ambulanceService = "Emergency Medical Services (911 EMS)",
        customsNotes = "**U.S. FDA & CBP** require personal medications (up to a 90-day supply) to be in original pharmacy-labeled containers showing the patient's full name, accompanied by an English prescription.",
        healthRisks = listOf("**8–11 Hour Timezone Shift**: Large trans-Atlantic shift — adjust chronic twice-daily or insulin schedules with gradual 2-hour steps.", "**USAN Generic Naming**: Note that Paracetamol is sold as **Acetaminophen (Tylenol)** and Salbutamol as **Albuterol**."),
    ),
    DraCountrySpec(
        key = "india", displayName = "India", lng = 77.2090, lat = 28.6139, utcOffsetHours = 5.5, tzLabel = "IST (UTC+5:30)",
        authority = "Central Drugs Standard Control Organisation (CDSCO)", draPhone = "1800 11 1454", draWebsite = "https://cdsco.gov.in",
        ambulance = "108 / 112", ambulanceService = "National Ambulance Service (108)",
        customsNotes = "Carry your valid signed prescription and Yellow Fever vaccination card (mandatory for travelers arriving from Africa within 6 days).",
        healthRisks = listOf("**Mandatory Yellow Fever Card**: Arriving from East Africa without a valid Yellow Fever certificate (>10 days old) results in airport quarantine.", "**Food & Water Safety**: Use sealed bottled water for all oral medication dosing."),
    ),
    DraCountrySpec(
        key = "southafrica", displayName = "South Africa", lng = 28.0473, lat = -26.2041, utcOffsetHours = 2.0, tzLabel = "SAST (UTC+2)",
        authority = "South African Health Products Regulatory Authority (SAHPRA)", draPhone = "+27 12 501 0300", draWebsite = "https://www.sahpra.org.za",
        ambulance = "10177 / 112", ambulanceService = "National Emergency Medical Services",
        customsNotes = "**SAHPRA** permits travelers to bring up to a 30–90 day personal prescription supply in original labeled containers with a signed medical script.",
        healthRisks = listOf("**Yellow Fever Entry Rule**: Travelers arriving from Uganda, Kenya, or Tanzania must present a valid Yellow Fever certificate.", "**1-Hour Time Difference**: SAST is UTC+2 (1 hour behind EAT)."),
    ),
    DraCountrySpec(
        key = "canada", displayName = "Canada", lng = -75.6972, lat = 45.4215, utcOffsetHours = -5.0, tzLabel = "EST/PST (UTC-5 to UTC-8)",
        authority = "Health Canada", draPhone = "1-866-225-0709", draWebsite = "https://www.canada.ca/en/health-canada.html",
        ambulance = "911", ambulanceService = "Paramedic / Emergency Medical Services (911)",
        customsNotes = "**Health Canada** permits visitors to bring a single course of treatment or up to a 90-day supply in original pharmacy-dispensed packaging.",
        healthRisks = listOf("**USAN/INN Naming**: Canadian pharmacies recognize both INN and USAN names (commonly **Acetaminophen / Tylenol** and **Salbutamol**).", "**Long-Haul Time Drift**: Keep medications in your carry-on cabin bag and maintain clock-elapsed intervals during transit."),
    ),
    DraCountrySpec(
        key = "nigeria", displayName = "Nigeria", lng = 7.4951, lat = 9.0579, utcOffsetHours = 1.0, tzLabel = "WAT (UTC+1)",
        authority = "NAFDAC Nigeria", draPhone = "0700 162 3322", draWebsite = "https://www.nafdac.gov.ng",
        ambulance = "112", ambulanceService = "National Emergency Medical Service (NEMSAS)",
        customsNotes = "**NAFDAC** requires personal prescription medications to be carried in original labeled containers with a physician's prescription.",
        healthRisks = listOf("**Verify NAFDAC Reg. No.**: Only purchase replacement medicines from registered pharmacies displaying NAFDAC verification.", "**Yellow Fever & Malaria**: Carry your Yellow Card and maintain mosquito protection."),
    ),
    DraCountrySpec(
        key = "ghana", displayName = "Ghana", lng = -0.1870, lat = 5.6037, utcOffsetHours = 0.0, tzLabel = "GMT (UTC+0)",
        authority = "Food & Drugs Authority Ghana (FDA)", draPhone = "0800 151 000", draWebsite = "https://fdaghana.gov.gh",
        ambulance = "193 / 112", ambulanceService = "National Ambulance Service (NAS)",
        customsNotes = "**FDA Ghana** requires travelers carrying prescription or controlled medicines to present a valid doctor's letter and original packaging.",
        healthRisks = listOf("**3-Hour Shift from EAT**: Ghana runs on GMT (UTC+0).", "**Malaria & Heat**: Store medications in a cool dry carry pouch."),
    ),
    DraCountrySpec(
        key = "ethiopia", displayName = "Ethiopia", lng = 38.7578, lat = 8.9806, utcOffsetHours = 3.0, tzLabel = "EAT (UTC+3)",
        authority = "Ethiopian Food & Drug Authority (EFDA)", draPhone = "8482", draWebsite = "https://www.efda.gov.et",
        ambulance = "907 / 911", ambulanceService = "Ethiopian Red Cross Ambulance",
        customsNotes = "Carry original prescriptions and labeled boxes when transiting or entering via Bole International Airport.",
        healthRisks = listOf("**High Altitude (2,355m)**: Addis Ababa's altitude can accentuate dizziness or dehydration on antihypertensives or diuretics."),
    ),
    DraCountrySpec(
        key = "egypt", displayName = "Egypt", lng = 31.2357, lat = 30.0444, utcOffsetHours = 2.0, tzLabel = "EET (UTC+2)",
        authority = "Egyptian Drug Authority (EDA)", draPhone = "15301", draWebsite = "https://www.edaegypt.gov.eg",
        ambulance = "123", ambulanceService = "Egyptian Ambulance Organization (EAO)",
        customsNotes = "**Strict Controlled Drug Rules**: Egypt strictly prohibits bringing tramadol, codeine-containing painkillers, or unapproved psychotropics without an official stamped medical report.",
        healthRisks = listOf("**Controlled Analgesic Screening**: Airport customs screen painkillers closely; carry full English medical documentation."),
    ),
    DraCountrySpec(
        key = "germany", displayName = "Germany", lng = 13.4050, lat = 52.5200, utcOffsetHours = 1.0, tzLabel = "CET (UTC+1)",
        authority = "Federal Institute for Drugs & Medical Devices (BfArM)", draPhone = "+49 228 99307 0", draWebsite = "https://www.bfarm.de",
        ambulance = "112", ambulanceService = "Rettungsdienst / Notarzt (112)",
        customsNotes = "Schengen customs allow up to a 3-month personal supply in original packaging accompanied by an English doctor's certificate.",
        healthRisks = listOf("**Pharmacy Dispensing**: German *Apotheken* require an EU prescription for prescription-only refills."),
    ),
    DraCountrySpec(
        key = "france", displayName = "France", lng = 2.3522, lat = 48.8566, utcOffsetHours = 1.0, tzLabel = "CET (UTC+1)",
        authority = "Agence Nationale de Sécurité du Médicament (ANSM)", draPhone = "+33 1 55 87 30 00", draWebsite = "https://ansm.sante.fr",
        ambulance = "15 / 112", ambulanceService = "SAMU (15) / European Emergency (112)",
        customsNotes = "Personal supply up to 3 months permitted with a signed prescription; controlled psychotropics require an original prescriber certificate.",
        healthRisks = listOf("**French Brand Equivalents**: Paracetamol is commonly dispensed as **Doliprane** or **Dafalgan**."),
    ),
    DraCountrySpec(
        key = "china", displayName = "China", lng = 116.4074, lat = 39.9042, utcOffsetHours = 8.0, tzLabel = "CST (UTC+8)",
        authority = "National Medical Products Administration (NMPA)", draPhone = "12315", draWebsite = "https://www.nmpa.gov.cn",
        ambulance = "120", ambulanceService = "National Emergency Medical Center (120)",
        customsNotes = "Carry original labeled packaging and an English/Chinese generic INN list signed by your physician for customs inspection.",
        healthRisks = listOf("**5-Hour Eastward Shift**: Plan gradual dose shifts for chronic daily regimens."),
    ),
    DraCountrySpec(
        key = "japan", displayName = "Japan", lng = 139.6917, lat = 35.6895, utcOffsetHours = 9.0, tzLabel = "JST (UTC+9)",
        authority = "Pharmaceuticals & Medical Devices Agency (PMDA)", draPhone = "+81 3 3506 9457", draWebsite = "https://www.pmda.go.jp",
        ambulance = "119", ambulanceService = "Kyūkyū Emergency Medical Service (119)",
        customsNotes = "**Strict Import Rules (Yunyu Kakunin-sho)**: Japan strictly prohibits pseudoephedrine (found in many cold tablets), codeine, and amphetamine stimulants. Standard prescriptions up to a 1-month supply are allowed in original bottles.",
        healthRisks = listOf("**6-Hour Timezone Shift**: Space twice-daily doses by elapsed hours during transit."),
    ),
    DraCountrySpec(
        key = "australia", displayName = "Australia", lng = 149.1300, lat = -35.2809, utcOffsetHours = 10.0, tzLabel = "AEST (UTC+10)",
        authority = "Therapeutic Goods Administration (TGA)", draPhone = "1800 020 653", draWebsite = "https://www.tga.gov.au",
        ambulance = "000 / 112", ambulanceService = "Emergency Ambulance (Triple Zero 000)",
        customsNotes = "**Australian Border Force & TGA** require you to declare all prescription medicines on your Incoming Passenger Card and carry an English doctor's letter (up to 3 months' supply).",
        healthRisks = listOf("**Mandatory Customs Declaration**: Always tick 'Yes' on medicinal goods declaration if carrying prescriptions."),
    ),
)

private val COUNTRY_ALIASES = mapOf(
    "nairobi" to "kenya", "mombasa" to "kenya",
    "daressalaam" to "tanzania", "zanzibar" to "tanzania", "arusha" to "tanzania",
    "kigali" to "rwanda",
    "juba" to "southsudan",
    "drc" to "drcongo", "congo" to "drcongo", "kinshasa" to "drcongo", "goma" to "drcongo",
    "bujumbura" to "burundi",
    "kampala" to "uganda", "entebbe" to "uganda",
    "unitedkingdom" to "uk", "britain" to "uk", "england" to "uk", "london" to "uk",
    "unitedarabemirates" to "uae", "dubai" to "uae", "abudhabi" to "uae", "emirates" to "uae",
    "unitedstates" to "usa", "america" to "usa", "us" to "usa", "newyork" to "usa", "washington" to "usa",
    "johannesburg" to "southafrica", "capetown" to "southafrica",
    "newdelhi" to "india", "mumbai" to "india",
    "toronto" to "canada", "ottawa" to "canada",
    "lagos" to "nigeria", "abuja" to "nigeria",
    "accra" to "ghana",
    "addisababa" to "ethiopia",
    "cairo" to "egypt",
    "berlin" to "germany", "frankfurt" to "germany",
    "paris" to "france",
    "beijing" to "china", "shanghai" to "china",
    "tokyo" to "japan",
    "sydney" to "australia", "melbourne" to "australia",
)

private fun resolveCountrySpec(rawDestination: String): DraCountrySpec? {
    val clean = rawDestination.lowercase().replace(Regex("[^a-z]"), "")
    if (clean.isBlank()) return null
    GLOBAL_COUNTRY_SPECS.firstOrNull { it.key == clean }?.let { return it }
    COUNTRY_ALIASES[clean]?.let { target ->
        GLOBAL_COUNTRY_SPECS.firstOrNull { it.key == target }?.let { return it }
    }
    return GLOBAL_COUNTRY_SPECS
        .sortedByDescending { it.key.length }
        .firstOrNull { it.key.length >= 4 && (clean.contains(it.key) || it.key.contains(clean)) }
}

private fun resolveLocalPharmacyEquivalent(med: Medicine, countryKey: String): String {
    val probe = "${med.name} ${med.genericName.orEmpty()}".lowercase()
    val usesUsan = countryKey in setOf("usa", "canada", "japan")
    return when {
        listOf("paracetamol", "acetaminophen", "panadol", "cetamol", "kamadol", "tylenol").any { probe.contains(it) } -> when (countryKey) {
            "usa", "canada" -> "Tylenol / Acetaminophen 500mg"
            "france" -> "Doliprane / Efferalgan (Paracetamol)"
            "india" -> "Dolo-650 / Crocin (Paracetamol)"
            "southafrica" -> "Panado (Paracetamol)"
            "uae" -> "Panadol / Adol (Paracetamol)"
            else -> "Panadol / WHO INN Paracetamol"
        }
        listOf("ibuprofen", "brufen", "nurofen", "advil").any { probe.contains(it) } -> when (countryKey) {
            "usa", "canada" -> "Advil / Motrin (Ibuprofen)"
            "uk", "australia", "kenya", "southafrica" -> "Nurofen / Brufen (Ibuprofen)"
            else -> "Brufen / Ibuprofen (INN)"
        }
        listOf("coartem", "artemether", "lumefantrine", "lonart").any { probe.contains(it) } -> when (countryKey) {
            "usa", "uk", "canada", "germany", "france" -> "Coartem / Riamet (Artemether-Lumefantrine — specialist travel pharmacy)"
            else -> "Coartem / Lonart (Artemether-Lumefantrine 20/120mg or 80/480mg)"
        }
        listOf("amoxicillin", "amoxil", "augmentin").any { probe.contains(it) } ->
            if (probe.contains("augmentin") || probe.contains("clavulan")) "Augmentin (Amoxicillin-Clavulanate)"
            else "Amoxil / Amoxicillin (Prescription Required)"
        listOf("salbutamol", "albuterol", "ventolin").any { probe.contains(it) } ->
            if (usesUsan) "Ventolin / ProAir (Albuterol Sulfate Inhaler)"
            else "Ventolin (Salbutamol 100mcg Inhaler)"
        listOf("metformin", "glucophage").any { probe.contains(it) } ->
            "Glucophage / Metformin HCl"
        listOf("amlodipine", "norvasc").any { probe.contains(it) } ->
            "Norvasc / Amlodipine Besylate"
        listOf("omeprazole", "losec", "prilosec").any { probe.contains(it) } ->
            if (usesUsan) "Prilosec (Omeprazole)" else "Losec / Omeprazole"
        listOf("cetirizine", "zyrtec").any { probe.contains(it) } ->
            "Zyrtec / Cetirizine 10mg"
        else -> {
            val gen = med.genericName?.takeIf { it.isNotBlank() }
            if (gen != null) "$gen (Ask pharmacist by WHO INN generic name)"
            else "${med.name} (Request active generic INN equivalent)"
        }
    }
}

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
) {
    val context = LocalContext.current
    val view = LocalView.current
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val scope = rememberCoroutineScope()

    val medicines by repository.scopedMedicines.collectAsState()
    val reminders by repository.scopedReminders.collectAsState()
    val userProfile by repository.userProfile.collectAsState()
    val isOnline by repository.isOnline.collectAsState()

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

    var destination by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var isFlightAnimating by remember { mutableStateOf(false) }
    var advice by remember { mutableStateOf<TravelDossierResult?>(null) }

    val resolvedSpec = remember(destination) { resolveCountrySpec(destination) }
    val destCoords: Pair<Double, Double>? = resolvedSpec?.let { it.lng to it.lat }

    fun buildOfflineTravelDossier(destInput: String): TravelDossierResult {
        val spec = resolveCountrySpec(destInput)
        val countryKey = spec?.key ?: destInput.lowercase()
        val homeOffsetHrs = TimeZone.getDefault().rawOffset / 3_600_000.0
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
            if (kotlin.math.abs(diff) < 0.25) {
                append("**No Timezone Drift Detected** (${spec?.tzLabel ?: "Local Time"}). Continue taking your medications at your exact usual clock times.")
            } else {
                val dir = if (diff > 0) "ahead of" else "behind"
                append("**Timezone Shift: ${String.format(Locale.US, "%+.1f", diff)} hours** (${spec?.tzLabel ?: "Destination"} is ${kotlin.math.abs(diff)} hrs $dir your home clock).\n\n")
                append("For time-critical medicines (antibiotics, antiretrovirals, anticoagulants, insulin), shift gradually by **1–2 hours per day** rather than double-dosing.")
                if (shiftedSchedules.isNotBlank()) {
                    append("\n\n**Equivalent Destination Clock Times:**\n$shiftedSchedules")
                }
            }
        }

        val equivalents = medicines.map { med ->
            TravelEquivalentPair(
                original = med.name,
                equivalent = resolveLocalPharmacyEquivalent(med, countryKey),
            )
        }

        return TravelDossierResult(
            destinationLabel = spec?.displayName ?: destInput.trim(),
            equivalents = equivalents,
            timezoneAdvice = tzText,
            customsNotes = spec?.customsNotes
                ?: "Keep all prescription medicines in **original pharmacy-labeled containers** inside your carry-on luggage, accompanied by a signed physician prescription listing generic WHO INN names.",
            healthRisks = spec?.healthRisks ?: listOf(
                "**Carry Extra Buffer Stock**: Pack at least 5–7 extra days of chronic medication in your cabin bag.",
                "**Hydration & Storage**: Protect tablets from heat and humidity during transit and take oral doses with sealed bottled water.",
            ),
            ambulanceNumber = spec?.ambulance ?: "112 / 911",
            ambulanceService = spec?.ambulanceService ?: "National Emergency Medical Dispatch",
            draAuthority = spec?.authority ?: "National Medicines Regulatory Authority",
            draNumber = spec?.draPhone ?: "Consult local hospital pharmacy",
            draWebsite = spec?.draWebsite,
        )
    }

    fun analyzeDestination(targetDest: String = destination) {
        val cleanDest = targetDest.trim()
        if (cleanDest.isEmpty()) return
        destination = cleanDest
        haptics.impact(HapticImpactStyle.MEDIUM, view)
        loading = true
        isFlightAnimating = true
        scope.launch {
            val offlineBase = buildOfflineTravelDossier(cleanDest)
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
                            TravelEquivalentPair(med.name, resolveLocalPharmacyEquivalent(med, resolveCountrySpec(cleanDest)?.key ?: ""))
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
                    )
                }.getOrDefault(offlineBase)
            } else {
                offlineBase
            }
            advice = result
            loading = false
        }
    }

    val eastAfricaCorridor = remember { listOf("Kenya", "Tanzania", "Rwanda", "South Sudan", "DR Congo", "Burundi") }
    val globalCorridors = remember { listOf("United Kingdom", "United Arab Emirates", "United States", "India", "South Africa", "Canada") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // 01 / Unified Editorial Split Hero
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

        // Interactive World Flight Corridor Map (`TravelMap.tsx` 1:1: Online OpenFreeMap + Plane on Arc + Offline Low-Detail Reserve)
        TravelWorldMapView(
            originLng = originLng,
            originLat = originLat,
            destLngLat = destCoords,
            destinationLabel = resolvedSpec?.displayName ?: destination.trim(),
            isOnline = isOnline,
            isAnimating = isFlightAnimating,
        )

        // 02 / Destination Corridor Input & Presets Card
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

                // Compact Corridor Dropdown + Wrapped Top Neighbors (eliminates horizontal scrollbars!)
                val corridorDropdownOptions = remember(eastAfricaCorridor, globalCorridors) {
                    eastAfricaCorridor.map { c ->
                        DropdownOption(value = c, label = c, groupHeader = "East Africa Corridor")
                    } + globalCorridors.map { c ->
                        DropdownOption(value = c, label = c, groupHeader = "Popular Global Corridors")
                    }
                }

                EditorialFilterDropdown(
                    options = corridorDropdownOptions,
                    selected = corridorDropdownOptions.firstOrNull { it.value.equals(destination, ignoreCase = true) }?.value
                        ?: eastAfricaCorridor.first(),
                    onSelect = { country -> analyzeDestination(country) },
                    prefixLabel = "Quick Corridor",
                    leadingIcon = DawaIcons.Plane,
                    modifier = Modifier.fillMaxWidth(),
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    listOf("Kenya", "Rwanda", "Tanzania", "United Kingdom", "United Arab Emirates").forEach { country ->
                        val active = destination.equals(country, ignoreCase = true)
                        Surface(
                            modifier = Modifier.clickable { analyzeDestination(country) },
                            shape = DawaShapes.pill,
                            color = if (active) palette.primary else palette.secondary.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, if (active) palette.primary else palette.border),
                        ) {
                            Text(
                                text = if (country == "United Arab Emirates") "UAE" else if (country == "United Kingdom") "UK" else country,
                                style = typo.caption.copy(
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (active) Color.White else palette.foreground,
                                ),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }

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

        // Main Results Area
        when {
            loading -> {
                EditorialCard(contentPadding = PaddingValues(32.dp)) {
                    PageLoader(inline = true, label = "Checking destination medication regulations...")
                }
            }
            advice != null -> {
                val dos = advice!!

                // Deep Aviation Indigo Clinical Boarding Pass (`TravelCompanionPage.tsx` lines 328-387 1:1)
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
                                Column {
                                    Text("PASSENGER", style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = Color.White.copy(alpha = 0.52f)))
                                    Text(
                                        text = userProfile?.name?.takeIf { it.isNotBlank() } ?: "Member",
                                        style = typo.titleMedium.copy(color = Color.White, fontWeight = FontWeight.Medium),
                                    )
                                }
                                Surface(
                                    shape = DawaShapes.pill,
                                    color = Color.White.copy(alpha = 0.10f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                                ) {
                                    Text(
                                        text = "VERIFIED ITINERARY",
                                        style = typo.monoEyebrow.copy(color = Color(0xFF6EE7B7), fontSize = 9.sp),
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
                            Column {
                                Text("ISSUED", style = typo.monoEyebrow.copy(fontSize = 8.5.sp, color = Color.White.copy(alpha = 0.45f)))
                                Text(
                                    text = SimpleDateFormat("MMM dd, yyyy", Locale.US).format(Date()),
                                    style = typo.caption.copy(color = Color.White.copy(alpha = 0.9f), fontWeight = FontWeight.Medium),
                                )
                            }
                            Text("CLINICAL TRAVEL DOSSIER", style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = Color.White.copy(alpha = 0.62f)))
                        }
                    }
                }

                // Local Pharmacy Equivalents
                if (dos.equivalents.isNotEmpty()) {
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

                    dos.equivalents.forEach { eq ->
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

                // Customs & Legal Notes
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

                // Destination Health Risks
                if (dos.healthRisks.isNotEmpty()) {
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

                // Important Contacts: Ambulance / EMS + Drug Regulatory Authority (`draDatabase.ts` 1:1)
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
            else -> {
                // Empty Ready State (`TravelCompanionPage.tsx` lines 570-597)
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

        Spacer(Modifier.height(96.dp))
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

    remember { MapLibre.getInstance(context) }

    val planeBitmap = remember(density) { buildTravelJetBitmap(with(density) { 34.dp.toPx() }.roundToInt().coerceAtLeast(48)) }
    var offlineWorldStyleJson by remember { mutableStateOf<String?>(null) }
    var mapInstance by remember { mutableStateOf<MapLibreMap?>(null) }
    var styleReady by remember { mutableStateOf(false) }
    // 0 = Online OpenFreeMap Positron (`PRIMARY_STYLE`), 1 = Online OSM Raster Backup, 2 = Offline `worldLand.json`
    var activeStyleTier by remember(isOnline) { mutableIntStateOf(if (isOnline) 0 else 2) }

    LaunchedEffect(Unit) {
        offlineWorldStyleJson = withContext(Dispatchers.IO) {
            runCatching {
                val landRaw = context.assets.open("maps/worldLand.json").bufferedReader().use { it.readText() }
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
            }.getOrNull()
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

    val infinite = rememberInfiniteTransition(label = "planeFlight")
    val flightCycle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isAnimating) 1600 else 2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "flightProgress",
    )

    val mapView = remember {
        MapView(context).apply { onCreate(null) }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val failListener = MapView.OnDidFailLoadingMapListener {
            // Automatic fallback cascade: OpenFreeMap Vector -> OSM Raster -> Offline worldLand.json
            if (activeStyleTier == 0) {
                activeStyleTier = 1
            } else if (activeStyleTier == 1) {
                activeStyleTier = 2
            }
        }
        mapView.addOnDidFailLoadingMapListener(failListener)

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                Lifecycle.Event.ON_DESTROY -> mapView.onDestroy()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            mapView.removeOnDidFailLoadingMapListener(failListener)
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDestroy()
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
        AndroidView(
            factory = {
                mapView.getMapAsync { map ->
                    mapInstance = map
                }
                mapView
            },
            modifier = Modifier.fillMaxSize(),
        )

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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportScreen(
    repository: DawaRepository,
    searchEngine: NativeSearchEngine,
    apiService: DawaApiService,
    pdfGenerator: NativePdfReportGenerator,
    haptics: NativeHapticsManager,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val scope = rememberCoroutineScope()

    val userProfile by repository.userProfile.collectAsState()
    val patients by repository.patients.collectAsState()
    val prefs by repository.prefsFlow.collectAsState()
    val medicines by repository.scopedMedicines.collectAsState()
    val reminders by repository.scopedReminders.collectAsState()
    val doseLogs by repository.scopedDoseLogs.collectAsState()
    val wellnessLogs by repository.scopedWellnessLogs.collectAsState()
    val isOnline by repository.isOnline.collectAsState()

    val activePatient: Patient? = remember(prefs.selectedPatientId, patients) {
        patients.find { it.id == prefs.selectedPatientId }
    }
    val patientName = activePatient?.name ?: userProfile?.name?.takeIf { it.isNotBlank() } ?: "Primary Patient"
    val patientAge = activePatient?.age?.let { "$it yrs" } ?: "Adult"
    val patientGender = (activePatient?.gender ?: userProfile?.gender)?.replaceFirstChar { it.uppercase() } ?: "N/A"

    var vitalityPoints by remember { mutableStateOf<List<VitalityDataPoint>>(emptyList()) }
    LaunchedEffect(doseLogs, wellnessLogs) {
        vitalityPoints = computeSevenDayVitality(searchEngine, doseLogs, wellnessLogs)
    }

    val adherenceScore = remember(vitalityPoints) {
        if (vitalityPoints.isEmpty()) 100 else vitalityPoints.map { it.adherence }.average().roundToInt()
    }

    val emotionalStats = remember(wellnessLogs) {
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

    var clinicalAssessment by remember { mutableStateOf<ClinicalWellnessInsight?>(null) }
    var assessmentLoading by remember { mutableStateOf(false) }
    var exportingPdf by remember { mutableStateOf(false) }
    var showPreviewDialog by remember { mutableStateOf(false) }

    suspend fun loadClinicalAssessment(force: Boolean = false) {
        if (!force && clinicalAssessment != null) return
        if (doseLogs.isEmpty() && medicines.isEmpty()) return
        assessmentLoading = true
        val fallback = buildLocalClinicalAssessment(doseLogs, wellnessLogs, medicines, patientName)
        clinicalAssessment = if (isOnline) {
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
        assessmentLoading = false
    }

    LaunchedEffect(prefs.selectedPatientId, doseLogs.size, medicines.size, isOnline) {
        clinicalAssessment = null
        loadClinicalAssessment(force = false)
    }

    fun exportAndSharePdf() {
        if (exportingPdf) return
        haptics.impact(HapticImpactStyle.MEDIUM, view)
        exportingPdf = true
        scope.launch {
            val lines = buildList {
                add("Generated: ${SimpleDateFormat("MMM d, yyyy HH:mm", Locale.US).format(Date())}")
                add("Patient: $patientName ($patientAge · $patientGender)")
                add("7-Day Adherence Score: $adherenceScore%")
                emotionalStats?.let { es ->
                    add("7-Day Avg Mood: ${String.format(Locale.US, "%.1f", es.avgMood)}/5 | Avg Energy: ${String.format(Locale.US, "%.1f", es.avgEnergy)}/5 (${es.daysWithData}/7 days logged)")
                }
                add("")
                clinicalAssessment?.let { ca ->
                    add("CLINICAL ASSESSMENT SUMMARY:")
                    add("  ${ca.summary.replace(Regex("[*#]"), "")}")
                    ca.dosagePatterns?.let { add("  Dosage Patterns: ${it.replace(Regex("[*#]"), "")}") }
                    if (ca.actionItems.isNotEmpty()) {
                        add("")
                        add("SUGGESTED ACTION ITEMS:")
                        ca.actionItems.forEach { act -> add("  - ${act.replace(Regex("[*#]"), "")}") }
                    }
                    add("")
                }
                add("ACTIVE MEDICATIONS (${medicines.size}):")
                if (medicines.isEmpty()) add("  None recorded")
                medicines.forEach { m ->
                    add("  - ${m.name} (${m.dosage}) | Stock: ${m.currentQuantity?.toInt() ?: 0} ${m.unit ?: "units"}")
                }
                add("")
                add("ACTIVE REMINDER SCHEDULES (${reminders.size}):")
                reminders.forEach { r ->
                    add("  - ${r.medicineName} (${r.dose}) at ${r.time} [${r.repeatSchedule}]")
                }
                add("")
                add("RECENT DOSE LOGS (LAST 15):")
                doseLogs.take(15).forEach { l ->
                    add("  - ${l.actionTime.take(16)} | ${l.medicineName} | ${l.action.uppercase()}")
                }
            }
            val safeName = patientName.replace(Regex("[^A-Za-z0-9]"), "_")
            val pdfUri = pdfGenerator.generateAndShareCareReport(
                title = "Dawa Lens — Clinical Care Report",
                patientLabel = patientName,
                summaryLines = lines,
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
            appendLine("Medical Report Summary for $patientName")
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

    // Preview Modal (`ReportPage.tsx` lines 1082-1140)
    if (showPreviewDialog) {
        Dialog(
            onDismissRequest = { showPreviewDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .heightIn(max = 640.dp),
                shape = RoundedCornerShape(22.dp),
                color = palette.card,
                border = BorderStroke(1.dp, palette.border),
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("REPORT PREVIEW", style = typo.monoEyebrow.copy(fontSize = 10.5.sp, color = palette.mutedForeground))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                modifier = Modifier.clickable { exportAndSharePdf() },
                                shape = DawaShapes.pill,
                                color = palette.primary.copy(alpha = 0.10f),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(DawaIcons.Download, contentDescription = null, tint = palette.primary, modifier = Modifier.size(13.dp))
                                    Text("PDF", style = typo.caption.copy(color = palette.primary, fontWeight = FontWeight.Bold))
                                }
                            }
                            IconButton(onClick = { showPreviewDialog = false }, modifier = Modifier.size(30.dp)) {
                                Icon(DawaIcons.ClosePlain, contentDescription = "Close", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    HorizontalDivider(color = palette.border)
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("Dawa Lens Clinical Care Dossier", style = typo.headlineSmall.copy(fontWeight = FontWeight.Bold))
                        Text("Patient: $patientName · $patientAge · $patientGender", style = typo.caption.copy(color = palette.mutedForeground))
                        Text("7-Day Adherence Score: $adherenceScore%", style = typo.titleMedium.copy(color = palette.primary, fontWeight = FontWeight.Bold))
                        HorizontalDivider(color = palette.border)
                        clinicalAssessment?.let { ca ->
                            Text("EXECUTIVE SUMMARY", style = typo.monoEyebrow.copy(color = palette.primary, fontSize = 9.5.sp))
                            DawaMarkdownText(markdown = ca.summary, textColor = palette.foreground, fontSize = 13.sp)
                        }
                        Text("ACTIVE MEDICATIONS (${medicines.size})", style = typo.monoEyebrow.copy(color = palette.mutedForeground, fontSize = 9.5.sp))
                        if (medicines.isEmpty()) {
                            Text("No active medications listed.", style = typo.caption.copy(color = palette.mutedForeground))
                        } else {
                            medicines.forEach { m ->
                                Text("• ${m.name} — ${m.dosage}", style = typo.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // 01 / Editorial Split Hero with Primary Export Actions
        ScreenHeroImage(
            indexLabel = "01",
            assetPath = "images/screens/care-report.webp",
            alt = "Doctor and patient reviewing a printed health summary report together",
            eyebrow = "Clinical Dossier · Physician Ready",
            title = "Care Report",
            accentWord = "Report",
            subtitle = "Shareable 7-day adherence, active regimen, and wellness summary for $patientName.",
            actions = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        modifier = Modifier.clickable(enabled = !exportingPdf) { exportAndSharePdf() },
                        shape = DawaShapes.pill,
                        color = palette.primary,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(DawaIcons.Download, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                            Text(
                                text = if (exportingPdf) "PDF…" else "PDF",
                                style = typo.labelMedium.copy(color = Color.White, fontWeight = FontWeight.SemiBold),
                            )
                        }
                    }

                    EditorialIconActionButton(
                        icon = DawaIcons.Eye,
                        contentDescription = "Preview Report",
                        onClick = { showPreviewDialog = true },
                        size = 36.dp,
                        iconSize = 15.dp,
                    )

                    EditorialIconActionButton(
                        icon = DawaIcons.Share2,
                        contentDescription = "Share Summary",
                        onClick = { shareTextSummary() },
                        size = 36.dp,
                        iconSize = 15.dp,
                    )
                }
            },
        )

        // 02 / Luminous Clinical Sapphire / Emerald 7-Day Adherence Rating Panel (`ReportPage.tsx` lines 640-685)
        EditorialPanelCard(
            tone = if (adherenceScore >= 85) JewelTone.EMERALD else JewelTone.SAPPHIRE,
            cornerRadius = 26.dp,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                EditorialEyebrow(
                    index = "02",
                    label = "7-Day Adherence Rating",
                    dotColor = when {
                        adherenceScore >= 85 -> Color(0xFF34D399)
                        adherenceScore >= 65 -> Color(0xFFFBBF24)
                        else -> Color(0xFFFB7185)
                    },
                    onDark = true,
                )

                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = buildAnnotatedString {
                            withStyle(SpanStyle(fontSize = 52.sp, fontWeight = FontWeight.Light, color = Color.White)) {
                                append("$adherenceScore")
                            }
                            withStyle(SpanStyle(fontSize = 24.sp, color = Color.White.copy(alpha = 0.52f))) {
                                append("%")
                            }
                        },
                        style = typo.metricNumeral,
                    )
                    Text(
                        text = "OVERALL SCORE",
                        style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = Color.White.copy(alpha = 0.58f)),
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }

                Text(
                    text = when {
                        adherenceScore >= 90 -> "Excellent tracking consistency across the past 7 days."
                        adherenceScore >= 70 -> "Steady adherence with a few missed intervals to review."
                        else -> "Adherence is below target. Consider adding backup reminder windows."
                    },
                    style = typo.bodySmall.copy(color = Color.White.copy(alpha = 0.76f), lineHeight = 19.sp),
                )

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White.copy(alpha = 0.09f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Text("PATIENT PROFILE", style = typo.monoEyebrow.copy(fontSize = 8.5.sp, color = Color.White.copy(alpha = 0.52f)))
                        Spacer(Modifier.height(2.dp))
                        Text(patientName, style = typo.labelLarge.copy(color = Color.White, fontWeight = FontWeight.Medium))
                        Text("$patientAge · $patientGender", style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = Color.White.copy(alpha = 0.60f)))
                    }
                }
            }
        }

        // Vitality Trends Section
        if (vitalityPoints.isNotEmpty()) {
            VitalityTrendsCanvasCard(points = vitalityPoints)
        }

        // 03 / Emotional Wellness Summary (`ReportPage.tsx` lines 693-810)
        emotionalStats?.let { es ->
            val moodTone = when (es.moodLabel) {
                "Positive" -> palette.success
                "Neutral" -> palette.warning
                else -> palette.destructive
            }
            EditorialCard {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        EditorialEyebrow(index = "03", label = "Emotional Wellness", dotColor = Color(0xFFF43F5E))
                        Surface(
                            shape = DawaShapes.pill,
                            color = moodTone.copy(alpha = 0.12f),
                        ) {
                            Text(
                                text = es.moodLabel.uppercase(),
                                style = typo.monoEyebrow.copy(color = moodTone, fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp),
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        // Avg Mood Tile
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

                        // Avg Energy Tile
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

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = palette.secondary.copy(alpha = 0.4f),
                        border = BorderStroke(1.dp, palette.border),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(DawaIcons.Brain, contentDescription = null, tint = palette.mutedForeground, modifier = Modifier.size(15.dp))
                            Text(
                                text = "Wellness logged on ${es.daysWithData} of 7 days this week." +
                                    when {
                                        es.daysWithData >= 5 -> " Excellent consistency!"
                                        es.daysWithData >= 3 -> " Keep building the habit."
                                        else -> " Try to log daily for richer insights."
                                    },
                                style = typo.caption.copy(color = palette.mutedForeground, fontWeight = FontWeight.Medium),
                            )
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
                }
            }
        }

        // 04 / AI Clinical Assessment (`ReportPage.tsx` lines 813-1077 1:1)
        EditorialCard {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        EditorialEyebrow(index = "04", label = "AI Clinical Assessment", dotColor = palette.primary)
                        if (clinicalAssessment?.source == "local") {
                            Surface(
                                shape = DawaShapes.pill,
                                color = palette.primary.copy(alpha = 0.10f),
                                border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.22f)),
                            ) {
                                Text(
                                    text = "Calculated from logs",
                                    style = typo.monoEyebrow.copy(fontSize = 8.5.sp, color = palette.primary),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = {
                            haptics.selection(view)
                            scope.launch { loadClinicalAssessment(force = true) }
                        },
                        enabled = !assessmentLoading,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(DawaIcons.RefreshCw, contentDescription = "Refresh Assessment", tint = palette.mutedForeground, modifier = Modifier.size(15.dp))
                    }
                }

                when {
                    assessmentLoading -> {
                        PageLoader(inline = true, label = "Generating Clinical Insights...")
                    }
                    clinicalAssessment != null -> {
                        val ca = clinicalAssessment!!
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = palette.secondary.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, palette.border),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                DawaMarkdownText(
                                    markdown = ca.summary,
                                    textColor = palette.foreground,
                                    fontSize = 13.5.sp,
                                    lineHeight = 20.sp,
                                )

                                if (!ca.dosagePatterns.isNullOrBlank()) {
                                    HorizontalDivider(color = palette.border)
                                    DawaMarkdownText(
                                        markdown = "**Dosage Patterns:** ${ca.dosagePatterns}",
                                        textColor = palette.mutedForeground,
                                        fontSize = 12.5.sp,
                                        lineHeight = 18.5.sp,
                                    )
                                }

                                if (!ca.lifestyleAnalysis.isNullOrBlank()) {
                                    HorizontalDivider(color = palette.border)
                                    DawaMarkdownText(
                                        markdown = "**Lifestyle & Symptoms:** ${ca.lifestyleAnalysis}",
                                        textColor = palette.mutedForeground,
                                        fontSize = 12.5.sp,
                                        lineHeight = 18.5.sp,
                                    )
                                }
                            }
                        }

                        if (ca.insights.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("OBSERVED PATTERNS", style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = palette.mutedForeground))
                                ca.insights.forEach { pattern ->
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = palette.secondary.copy(alpha = 0.35f),
                                        border = BorderStroke(1.dp, palette.border),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(13.dp),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.Top,
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(20.dp)
                                                    .clip(CircleShape)
                                                    .background(palette.primary.copy(alpha = 0.12f)),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(DawaIcons.CheckCircle, contentDescription = null, tint = palette.primary, modifier = Modifier.size(12.dp))
                                            }
                                            DawaMarkdownText(
                                                markdown = pattern,
                                                textColor = palette.foreground,
                                                fontSize = 12.5.sp,
                                                lineHeight = 18.5.sp,
                                            )
                                        }
                                    }
                                }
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
                                        border = BorderStroke(1.dp, palette.warning.copy(alpha = 0.22f)),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(13.dp),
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
                                        "TAP GENERATE TO COMPUTE CLINICAL ASSESSMENT"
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
                                    ) {
                                        Icon(DawaIcons.Sparkles, contentDescription = null, tint = palette.primary, modifier = Modifier.size(13.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Generate Clinical Assessment", style = typo.caption.copy(fontWeight = FontWeight.SemiBold))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(96.dp))
    }
}
