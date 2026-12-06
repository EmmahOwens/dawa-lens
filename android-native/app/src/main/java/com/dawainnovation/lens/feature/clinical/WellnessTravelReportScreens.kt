package com.dawainnovation.lens.feature.clinical

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.dawainnovation.lens.core.data.model.DoseLog
import com.dawainnovation.lens.core.data.model.VitalityDataPoint
import com.dawainnovation.lens.core.data.model.VitalityDoseEntry
import com.dawainnovation.lens.core.data.model.VitalityRequest
import com.dawainnovation.lens.core.data.model.VitalityWellnessEntry
import com.dawainnovation.lens.core.data.model.WellnessLog
import com.dawainnovation.lens.core.data.repository.DawaRepository
import com.dawainnovation.lens.core.data.repository.ScheduleLogic
import com.dawainnovation.lens.core.network.DawaApiService
import com.dawainnovation.lens.core.search.NativeSearchEngine
import com.dawainnovation.lens.core.util.NativePdfReportGenerator
import com.dawainnovation.lens.ui.components.EditorialCard
import com.dawainnovation.lens.ui.components.EditorialEyebrow
import com.dawainnovation.lens.ui.components.EditorialMetricItem
import com.dawainnovation.lens.ui.components.EditorialMetricStrip
import com.dawainnovation.lens.ui.components.EditorialPillButton
import com.dawainnovation.lens.ui.components.EditorialSegmentRail
import com.dawainnovation.lens.ui.components.LottieMoji
import com.dawainnovation.lens.ui.components.MetricTone
import com.dawainnovation.lens.ui.theme.DawaShapes
import com.dawainnovation.lens.ui.theme.DawaTheme
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private val SYMPTOM_CHIPS = listOf(
    "Headache", "Fatigue", "Nausea", "Dizziness", "Stomach Upset", "Insomnia", "Joint Pain", "Fever"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WellnessScreen(
    repository: DawaRepository,
    searchEngine: NativeSearchEngine,
    apiService: DawaApiService,
) {
    val context = LocalContext.current
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val scope = rememberCoroutineScope()

    val medicines by repository.scopedMedicines.collectAsState()
    val doseLogs by repository.scopedDoseLogs.collectAsState()
    val wellnessLogs by repository.scopedWellnessLogs.collectAsState()
    val prefs by repository.prefsFlow.collectAsState()

    var tab by remember { mutableIntStateOf(0) } // 0 = Journal, 1 = Meal & Diet Guard
    var selectedMood by remember(prefs.activeMoodLevel) { mutableIntStateOf(prefs.activeMoodLevel ?: 4) }
    var energySlider by remember { mutableFloatStateOf(4f) }
    var selectedSymptoms by remember { mutableStateOf<Set<String>>(emptySet()) }
    var journalNotes by remember { mutableStateOf("") }
    var aiReflection by remember { mutableStateOf<String?>(null) }

    var mealInput by remember { mutableStateOf("") }
    var mealAlerts by remember { mutableStateOf<List<UgandanFoodDrugRule>>(emptyList()) }
    var vitalityPoints by remember { mutableStateOf<List<VitalityDataPoint>>(emptyList()) }

    LaunchedEffect(doseLogs, wellnessLogs) {
        vitalityPoints = computeSevenDayVitality(searchEngine, doseLogs, wellnessLogs)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(172.dp)
                .clip(RoundedCornerShape(26.dp))
                .border(1.dp, palette.border, RoundedCornerShape(26.dp)),
        ) {
            AsyncImage(
                model = "file:///android_asset/images/screens/wellness-tracker.webp",
                contentDescription = "Wellness Hub",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.2f), Color.Black.copy(alpha = 0.82f))))
            )
            Column(modifier = Modifier.align(Alignment.BottomStart).padding(20.dp)) {
                EditorialEyebrow(index = "07", label = "Adaptive Mood & Vitality", onDark = true)
                Text("Wellness & Dietary Pulse", style = typo.displayMedium.copy(color = Color.White))
            }
        }

        EditorialSegmentRail(
            options = listOf("Mood & Symptoms", "Meal Safety Guard"),
            selectedIndex = tab,
            onSelect = { tab = it },
        )

        // 7-Day Hardware-Accelerated Compose Canvas Vitality Chart
        if (vitalityPoints.isNotEmpty()) {
            VitalityTrendsCanvasCard(points = vitalityPoints)
        }

        if (tab == 0) {
            EditorialCard {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("SELECT TODAY'S MOOD (SHIFTS APP PALETTE)", style = typo.monoEyebrow.copy(color = palette.mutedForeground))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        listOf(
                            1 to ("😔" to "Low"),
                            2 to ("😕" to "Meh"),
                            3 to ("😐" to "Okay"),
                            4 to ("🙂" to "Good"),
                            5 to ("🤩" to "Great"),
                        ).forEach { (lvl, pair) ->
                            val (emoji, label) = pair
                            val active = selectedMood == lvl
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (active) palette.primary.copy(alpha = 0.14f) else Color.Transparent)
                                    .clickable { selectedMood = lvl }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                            ) {
                                LottieMoji(emoji = emoji, size = 42.dp, active = active)
                                Text(label, style = typo.caption.copy(color = if (active) palette.primary else palette.mutedForeground, fontSize = 11.sp))
                            }
                        }
                    }

                    Text("ENERGY LEVEL: ${energySlider.toInt()} / 5", style = typo.monoEyebrow.copy(color = palette.mutedForeground))
                    Slider(
                        value = energySlider,
                        onValueChange = { energySlider = it },
                        valueRange = 1f..5f,
                        steps = 3,
                    )

                    Text("PHYSICAL SYMPTOMS (OPTIONAL)", style = typo.monoEyebrow.copy(color = palette.mutedForeground))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SYMPTOM_CHIPS.forEach { sym ->
                            val picked = selectedSymptoms.contains(sym)
                            Surface(
                                modifier = Modifier.clickable {
                                    selectedSymptoms = if (picked) selectedSymptoms - sym else selectedSymptoms + sym
                                },
                                shape = CircleShape,
                                color = if (picked) palette.primary else palette.secondary,
                            ) {
                                Text(sym, color = if (picked) Color.White else palette.foreground, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                            }
                        }
                    }

                    OutlinedTextField(
                        value = journalNotes,
                        onValueChange = { journalNotes = it },
                        placeholder = { Text("How is your body responding to your regimen?") },
                        shape = DawaShapes.inputField,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    EditorialPillButton(
                        text = "Log Wellness Check-In",
                        onClick = {
                            scope.launch {
                                repository.addWellnessLog(
                                    WellnessLog(
                                        id = "",
                                        type = "symptom",
                                        timestamp = ScheduleLogic.nowIso(),
                                        mood = selectedMood,
                                        energy = energySlider.toInt(),
                                        symptoms = selectedSymptoms.toList(),
                                        notes = journalNotes.trim().ifBlank { null },
                                    )
                                )
                                if (repository.isOnline.value) {
                                    runCatching {
                                        val req = buildJsonObject {
                                            put("mood", selectedMood)
                                            put("energy", energySlider.toInt())
                                            put("symptoms", JsonArray(selectedSymptoms.map { JsonPrimitive(it) }))
                                            put("medicines", JsonArray(emptyList()))
                                        }
                                        val res = apiService.getEmotionReflection(req)
                                        aiReflection = "${res.reflection}\n\nTip: ${res.tip}"
                                    }.onFailure {
                                        aiReflection = "Wellness check-in saved securely. Stay hydrated and pace your rest alongside your scheduled doses."
                                    }
                                } else {
                                    aiReflection = "Saved offline in SQLCipher vault. Adaptive mood theme updated."
                                }
                                journalNotes = ""
                                selectedSymptoms = emptySet()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (aiReflection != null) {
                EditorialCard(borderColor = palette.primary.copy(alpha = 0.35f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = palette.primary)
                        Text(aiReflection!!, style = typo.body.copy(fontSize = 14.sp))
                    }
                }
            }
        } else {
            // Meal Safety Guard
            EditorialCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("CHECK MEAL AGAINST YOUR CABINET", style = typo.monoEyebrow.copy(color = palette.mutedForeground))
                    OutlinedTextField(
                        value = mealInput,
                        onValueChange = { mealInput = it },
                        placeholder = { Text("e.g. Matooke with groundnut sauce and black tea...") },
                        shape = DawaShapes.inputField,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    EditorialPillButton(
                        text = "Evaluate Meal Safety",
                        onClick = {
                            scope.launch {
                                mealAlerts = FoodDrugCsvEngine.matchForMedicines(
                                    context,
                                    medicines.map { it.name },
                                    mealInput,
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (mealInput.isNotBlank() && mealAlerts.isEmpty()) {
                EditorialCard(borderColor = palette.success.copy(alpha = 0.35f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = palette.success)
                        Text("No conflict detected between '$mealInput' and your ${medicines.size} active medicines.", style = typo.body.copy(fontSize = 14.sp))
                    }
                }
            }
            mealAlerts.forEach { rule ->
                EditorialCard(borderColor = palette.warning.copy(alpha = 0.45f)) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Restaurant, contentDescription = null, tint = palette.warning, modifier = Modifier.size(16.dp))
                            Text("${rule.localFood} × ${rule.drugGeneric}", style = typo.body.copy(fontWeight = FontWeight.SemiBold))
                        }
                        Text(rule.guidance, style = typo.caption.copy(color = palette.foreground))
                    }
                }
            }
        }

        Spacer(Modifier.height(92.dp))
    }
}

@Composable
fun VitalityTrendsCanvasCard(
    points: List<VitalityDataPoint>,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    var scrubbedIndex by remember(points) { mutableIntStateOf(points.lastIndex.coerceAtLeast(0)) }

    val selectedPoint = points.getOrNull(scrubbedIndex)

    EditorialCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EditorialEyebrow(label = "7-Day Vitality & Adherence", dotColor = palette.primary)
                if (selectedPoint != null) {
                    Text(
                        text = "${selectedPoint.name}: ${selectedPoint.adherence.toInt()}% adh" +
                            (selectedPoint.mood?.let { " · Mood ${it / 20}/5" } ?: ""),
                        style = typo.monoEyebrow.copy(color = palette.primary, fontSize = 9.5.sp),
                    )
                }
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .pointerInput(points) {
                        detectTapGestures { offset ->
                            if (points.size > 1) {
                                val step = size.width / (points.size - 1).toFloat()
                                scrubbedIndex = ((offset.x / step).toInt()).coerceIn(0, points.lastIndex)
                            }
                        }
                    },
            ) {
                if (points.size < 2) return@Canvas
                val w = size.width
                val h = size.height - 18.dp.toPx()
                val stepX = w / (points.size - 1).toFloat()

                // Horizontal grid lines
                listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
                    drawLine(
                        color = palette.border,
                        start = Offset(0f, h * frac),
                        end = Offset(w, h * frac),
                        strokeWidth = 1.dp.toPx(),
                    )
                }

                // Adherence curve
                val adhPath = Path()
                points.forEachIndexed { i, pt ->
                    val x = i * stepX
                    val y = h * (1f - (pt.adherence.toFloat() / 100f).coerceIn(0f, 1f))
                    if (i == 0) adhPath.moveTo(x, y) else adhPath.lineTo(x, y)
                }
                drawPath(adhPath, color = palette.primary, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))

                // Mood curve (if present)
                val moodPts = points.mapIndexedNotNull { i, pt -> pt.mood?.let { i to it } }
                if (moodPts.size >= 2) {
                    val mPath = Path()
                    moodPts.forEachIndexed { idx, (slot, mVal) ->
                        val x = slot * stepX
                        val y = h * (1f - (mVal / 100f).coerceIn(0f, 1f))
                        if (idx == 0) mPath.moveTo(x, y) else mPath.lineTo(x, y)
                    }
                    drawPath(mPath, color = Color(0xFF10B981), style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
                }

                // Scrubbed indicator dot
                val sx = scrubbedIndex * stepX
                val sy = h * (1f - ((points[scrubbedIndex].adherence.toFloat()) / 100f).coerceIn(0f, 1f))
                drawCircle(color = palette.primary, radius = 5.dp.toPx(), center = Offset(sx, sy))
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                points.forEachIndexed { idx, pt ->
                    Text(
                        text = pt.name,
                        style = typo.monoEyebrow.copy(
                            fontSize = 9.sp,
                            color = if (idx == scrubbedIndex) palette.primary else palette.mutedForeground,
                        ),
                    )
                }
            }
        }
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

// ─── Travel Companion Screen ─────────────────────────────────────────────────

private data class DestinationDraSpec(
    val cityCountry: String,
    val timezoneId: String,
    val regulator: String,
    val emergencyNumber: String,
    val customsGuidance: String,
)

private val DESTINATIONS = listOf(
    DestinationDraSpec("Nairobi, Kenya", "Africa/Nairobi", "Pharmacy and Poisons Board (PPB)", "999 / 112", "Carry original NDA-labeled packaging & signed prescription for antibiotics/chronic meds."),
    DestinationDraSpec("Kigali, Rwanda", "Africa/Kigali", "Rwanda FDA", "912", "Keep medicines in original blister packs inside hand luggage with clinician note."),
    DestinationDraSpec("Dar es Salaam, Tanzania", "Africa/Dar_es_Salaam", "TMDA Tanzania", "114 / 112", "Personal 30-day supply permitted in labeled containers."),
    DestinationDraSpec("London, United Kingdom", "Europe/London", "MHRA United Kingdom", "999 / 111", "Controlled analgesics or sedatives require a doctor's letter stating daily dosage."),
    DestinationDraSpec("Dubai, UAE", "Asia/Dubai", "MOHAP / Emirates Drug Establishment", "998", "Strict controlled-substance rules (codeine, tramadol, pregabalin require prior MOHAP permit)."),
    DestinationDraSpec("New York, USA", "America/New_York", "US FDA", "911", "Up to 90-day personal supply in original pharmacy-labeled containers with English prescription."),
    DestinationDraSpec("Johannesburg, South Africa", "Africa/Johannesburg", "SAHPRA", "10177 / 112", "30-day personal prescription supply permitted with signed medical script."),
)

@Composable
fun TravelCompanionScreen(
    repository: DawaRepository,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val medicines by repository.scopedMedicines.collectAsState()
    val reminders by repository.scopedReminders.collectAsState()

    var selectedDest by remember { mutableStateOf(DESTINATIONS.first()) }
    val homeTz = TimeZone.getDefault()
    val destTz = TimeZone.getTimeZone(selectedDest.timezoneId)
    val hourDiff = (destTz.rawOffset - homeTz.rawOffset) / 3_600_000.0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(172.dp)
                .clip(RoundedCornerShape(26.dp))
                .border(1.dp, palette.border, RoundedCornerShape(26.dp)),
        ) {
            AsyncImage(
                model = "file:///android_asset/images/screens/travel-companion.webp",
                contentDescription = "Travel Companion",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.25f), Color.Black.copy(alpha = 0.82f))))
            )
            Column(modifier = Modifier.align(Alignment.BottomStart).padding(20.dp)) {
                EditorialEyebrow(index = "08", label = "Cross-Border Regimen Shield", onDark = true)
                Text("Travel Companion", style = typo.displayMedium.copy(color = Color.White))
            }
        }

        Text("SELECT DESTINATION", style = typo.monoEyebrow.copy(color = palette.mutedForeground))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DESTINATIONS.forEach { dest ->
                val active = dest.cityCountry == selectedDest.cityCountry
                Surface(
                    modifier = Modifier.clickable { selectedDest = dest },
                    shape = CircleShape,
                    color = if (active) palette.primary else palette.secondary,
                ) {
                    Text(
                        text = dest.cityCountry,
                        color = if (active) Color.White else palette.foreground,
                        fontSize = 12.5.sp,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
        }

        // DRA Regulatory & Emergency Card
        EditorialCard(borderColor = palette.primary.copy(alpha = 0.35f)) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Public, contentDescription = null, tint = palette.primary)
                    Text(selectedDest.regulator, style = typo.body.copy(fontWeight = FontWeight.SemiBold))
                }
                Text("Emergency Medical Dispatch: ${selectedDest.emergencyNumber}", style = typo.monoEyebrow.copy(color = palette.destructive))
                Text(selectedDest.customsGuidance, style = typo.body.copy(fontSize = 14.sp, color = palette.mutedForeground))
            }
        }

        // Timezone Drift Schedule Calculator
        EditorialCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.FlightTakeoff, contentDescription = null, tint = Color(0xFF7C3AED))
                    Text(
                        text = if (hourDiff == 0.0) "Same Timezone (${selectedDest.timezoneId})"
                        else String.format(Locale.US, "Timezone Shift: %+.1f hours (%s)", hourDiff, selectedDest.timezoneId),
                        style = typo.body.copy(fontWeight = FontWeight.SemiBold),
                    )
                }

                if (reminders.isEmpty()) {
                    Text("No active reminders to convert across timezones.", style = typo.caption.copy(color = palette.mutedForeground))
                } else {
                    reminders.filter { it.enabled }.forEach { rem ->
                        val converted = ScheduleLogic.parseReminderTimes(rem.time).joinToString(", ") { t ->
                            val (h, m) = t.split(":").map { it.toInt() }
                            val totalMins = (((h * 60 + m + (hourDiff * 60).toInt()) % 1440) + 1440) % 1440
                            String.format(Locale.US, "%02d:%02d", totalMins / 60, totalMins % 60)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(rem.medicineName, style = typo.body.copy(fontSize = 14.sp))
                            Text("${rem.time} → $converted local", style = typo.monoEyebrow.copy(color = palette.primary, fontSize = 10.sp))
                        }
                    }
                }
            }
        }

        // Active Cabinet Packing Checklist
        if (medicines.isNotEmpty()) {
            EditorialCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("CABINET TRAVEL CHECKLIST (GENERIC SUBSTANCES)", style = typo.monoEyebrow.copy(color = palette.mutedForeground))
                    medicines.forEach { med ->
                        Text(
                            text = "• ${med.name} (${med.genericName ?: "Carry generic INN name on script"}) — ${med.dosage}",
                            style = typo.body.copy(fontSize = 14.sp),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(92.dp))
    }
}

// ─── Care Reports Screen ─────────────────────────────────────────────────────

@Composable
fun ReportScreen(
    repository: DawaRepository,
    searchEngine: NativeSearchEngine,
    pdfGenerator: NativePdfReportGenerator,
) {
    val context = LocalContext.current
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

    var vitalityPoints by remember { mutableStateOf<List<VitalityDataPoint>>(emptyList()) }
    var exporting by remember { mutableStateOf(false) }

    LaunchedEffect(doseLogs, wellnessLogs) {
        vitalityPoints = computeSevenDayVitality(searchEngine, doseLogs, wellnessLogs)
    }

    val activePatient = patients.find { it.id == prefs.selectedPatientId }
    val patientLabel = activePatient?.name ?: userProfile?.name ?: "Primary Patient"
    val sevenDayRate = remember(vitalityPoints) {
        if (vitalityPoints.isEmpty()) 100 else vitalityPoints.map { it.adherence }.average().toInt()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(172.dp)
                .clip(RoundedCornerShape(26.dp))
                .border(1.dp, palette.border, RoundedCornerShape(26.dp)),
        ) {
            AsyncImage(
                model = "file:///android_asset/images/screens/care-report.webp",
                contentDescription = "Clinical Care Report",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.25f), Color.Black.copy(alpha = 0.82f))))
            )
            Column(modifier = Modifier.align(Alignment.BottomStart).padding(20.dp)) {
                EditorialEyebrow(index = "09", label = "Clinician Handover Dossier", onDark = true)
                Text("Medical Care Report", style = typo.displayMedium.copy(color = Color.White))
            }
        }

        EditorialCard {
            EditorialMetricStrip(
                items = listOf(
                    EditorialMetricItem("7-Day Adherence", "$sevenDayRate", unit = "%", tone = MetricTone.SUCCESS),
                    EditorialMetricItem("Active Meds", "${medicines.size}", tone = MetricTone.PRIMARY),
                    EditorialMetricItem("Schedules", "${reminders.count { it.enabled }}"),
                )
            )
        }

        if (vitalityPoints.isNotEmpty()) {
            VitalityTrendsCanvasCard(points = vitalityPoints)
        }

        EditorialCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("CLINICAL SUMMARY FOR ${patientLabel.uppercase()}", style = typo.monoEyebrow.copy(color = palette.primary))
                Text(
                    text = "Over the past 7 days, $patientLabel maintained a $sevenDayRate% medication adherence rate across ${reminders.count { it.enabled }} active schedules and ${medicines.size} cabinet medications.",
                    style = typo.body.copy(fontSize = 14.5.sp),
                )
                medicines.forEach { m ->
                    Text("• ${m.name} ${m.dosage} (${m.currentQuantity?.toInt() ?: 0} ${m.unit ?: "units"} remaining)", style = typo.caption.copy(color = palette.mutedForeground))
                }
            }
        }

        EditorialPillButton(
            text = if (exporting) "Generating A4 PDF..." else "Export & Share Doctor-Ready PDF",
            enabled = !exporting,
            onClick = {
                exporting = true
                scope.launch {
                    val lines = buildList {
                        add("Generated: ${SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())}")
                        add("7-Day Adherence Rate: $sevenDayRate%")
                        add("")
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
                    val pdfUri = pdfGenerator.generateAndShareCareReport(
                        title = "Dawa Lens — Clinical Adherence Report",
                        patientLabel = patientLabel,
                        summaryLines = lines,
                    )
                    exporting = false
                    if (pdfUri != null) {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "application/pdf"
                            putExtra(Intent.EXTRA_STREAM, pdfUri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share Clinical PDF Report").apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        })
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            trailingChip = {
                Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = palette.primary, modifier = Modifier.size(16.dp))
            },
        )

        Spacer(Modifier.height(92.dp))
    }
}
