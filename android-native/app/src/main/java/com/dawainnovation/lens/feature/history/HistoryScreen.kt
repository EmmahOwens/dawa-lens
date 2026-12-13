package com.dawainnovation.lens.feature.history

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dawainnovation.lens.core.data.model.DoseLog
import com.dawainnovation.lens.core.data.repository.DawaRepository
import com.dawainnovation.lens.core.data.repository.ScheduleLogic
import com.dawainnovation.lens.feature.medications.DawaSearchPillBar
import com.dawainnovation.lens.ui.components.EditorialCard
import com.dawainnovation.lens.ui.components.EditorialEyebrow
import com.dawainnovation.lens.ui.components.EditorialPanelCard
import com.dawainnovation.lens.ui.components.HairlineFigureKind
import com.dawainnovation.lens.ui.components.InteractiveHairlineFigure
import com.dawainnovation.lens.ui.components.JewelTone
import com.dawainnovation.lens.ui.icons.DawaIcons
import com.dawainnovation.lens.ui.theme.DawaMotion
import com.dawainnovation.lens.ui.theme.DawaTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HistoryScreen(
    repository: DawaRepository,
    onNavigate: (String) -> Unit = {},
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val allLogs by repository.doseLogs.collectAsState()
    val scopedLogs by repository.scopedDoseLogs.collectAsState()
    val patients by repository.patients.collectAsState()
    val prefs by repository.prefsFlow.collectAsState()
    val userProfile by repository.userProfile.collectAsState()

    var statusFilter by remember { mutableStateOf("All") } // "All" | "taken" | "skipped" | "missed"
    var patientFilter by remember(prefs.selectedPatientId) { mutableStateOf(prefs.selectedPatientId ?: "all") }
    var searchTerm by remember { mutableStateOf("") }
    var visibleCount by remember { mutableIntStateOf(30) }
    var deleteCandidate by remember { mutableStateOf<DoseLog?>(null) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    val patientScopedLogs = remember(allLogs, scopedLogs, patientFilter, userProfile?.id) {
        val base = if (allLogs.isNotEmpty()) allLogs else scopedLogs
        base
            .filter { it.action != "snoozed" }
            .filter { l ->
                when (patientFilter) {
                    "all" -> true
                    "self" -> l.patientId.isNullOrBlank() || l.patientId == userProfile?.id
                    else -> l.patientId == patientFilter
                }
            }
    }

    val filteredLogs = remember(patientScopedLogs, statusFilter, searchTerm) {
        patientScopedLogs
            .filter { statusFilter == "All" || it.action == statusFilter }
            .filter { searchTerm.isBlank() || it.medicineName.contains(searchTerm.trim(), ignoreCase = true) }
            .sortedByDescending {
                ScheduleLogic.parseIsoToDate(it.scheduledTime.ifBlank { it.actionTime })?.time ?: 0L
            }
    }

    val visibleLogs = remember(filteredLogs, visibleCount) {
        filteredLogs.take(visibleCount)
    }

    val sevenDayStats = remember(patientScopedLogs) {
        val startCal = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -7)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val cutoff = startCal.timeInMillis
        val recent = patientScopedLogs.filter {
            (ScheduleLogic.parseIsoToDate(it.actionTime)?.time ?: 0L) >= cutoff
        }
        val taken = recent.count { it.action == "taken" }
        val total = recent.size
        val rate = if (total > 0) ((taken * 100) / total) else 0
        Triple(rate, taken, total)
    }

    val grouped = remember(visibleLogs) {
        val dayKeyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val todayStr = dayKeyFmt.format(Date())
        val yestCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
        val yestStr = dayKeyFmt.format(yestCal.time)
        val labelFmt = SimpleDateFormat("EEEE, MMM d", Locale.getDefault())

        visibleLogs.groupBy { log ->
            val d = ScheduleLogic.parseIsoToDate(log.scheduledTime.ifBlank { log.actionTime }) ?: Date()
            when (dayKeyFmt.format(d)) {
                todayStr -> "Today"
                yestStr -> "Yesterday"
                else -> labelFmt.format(d)
            }
        }
    }

    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    // Native Storage Access Framework CSV Export
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { writer ->
                        writer.write("Date,Medicine,Dose,Scheduled Time,Action\n")
                        patientScopedLogs.forEach { l ->
                            fun esc(v: String) = "\"${v.replace("\"", "\"\"")}\""
                            writer.write(
                                "${esc(l.actionTime)},${esc(l.medicineName)},${esc(l.dose)},${esc(l.scheduledTime)},${esc(l.action)}\n"
                            )
                        }
                    }
                }
            }
            statusBanner = "Exported ${patientScopedLogs.size} dose records to CSV."
        }
    }

    // Native Storage Access Framework CSV Import
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            var imported = 0
            withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.useLines { seq ->
                        val csvSplit = Regex(",(?=(?:(?:[^\"]*\"){2})*[^\"]*$)")
                        seq.drop(1).forEach { line ->
                            if (line.isBlank()) return@forEach
                            val cols = line.split(csvSplit).map {
                                it.trim().removeSurrounding("\"").replace("\"\"", "\"")
                            }
                            if (cols.size >= 4) {
                                val med = cols.getOrNull(1).orEmpty().trim()
                                val dose = cols.getOrNull(2).orEmpty().trim()
                                val sch = cols.getOrNull(3).orEmpty().trim().ifBlank { ScheduleLogic.nowIso() }
                                val act = cols.getOrNull(4)?.trim()?.lowercase()
                                    ?.takeIf { it in listOf("taken", "skipped", "missed") }
                                    ?: "taken"
                                if (med.isNotBlank()) {
                                    repository.logDose(
                                        reminderId = "csv-import",
                                        medicineName = med,
                                        dose = dose,
                                        scheduledTime = sch,
                                        action = act,
                                    )
                                    imported++
                                }
                            }
                        }
                    }
                }
            }
            statusBanner = "Imported $imported dose records from CSV."
        }
    }

    if (deleteCandidate != null) {
        val target = deleteCandidate!!
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text("Delete Record") },
            text = { Text("Are you sure you want to delete the dose record for ${target.medicineName}?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch { repository.deleteDoseLog(target.id) }
                        deleteCandidate = null
                    }
                ) {
                    Text("Delete Record", color = palette.destructive, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) { Text("Cancel") }
            },
        )
    }

    val emerald = if (palette.isDark) Color(0xFF34D399) else Color(0xFF059669)
    val amber = if (palette.isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
    val rose = if (palette.isDark) Color(0xFFFB7185) else Color(0xFFE11D48)
    val indigo = if (palette.isDark) Color(0xFF818CF8) else Color(0xFF4F46E5)

    val animRing by animateFloatAsState(
        targetValue = (sevenDayStats.first / 100f).coerceIn(0f, 1f),
        animationSpec = DawaMotion.editorialTween(800),
        label = "historyAdherenceRing",
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 01 / Unified Editorial Header Card (HistoryPage.tsx lines 244-314)
        item(key = "history_header", contentType = "header") {
            EditorialCard(
                cornerRadius = 26.dp,
                contentPadding = PaddingValues(22.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f).padding(end = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            EditorialEyebrow(
                                index = "01",
                                label = "Adherence Archive · ${patientScopedLogs.size} Logs",
                                dotColor = palette.primary,
                            )
                            Text(
                                text = "Dose History",
                                style = typo.displayLarge.copy(
                                    fontSize = 30.sp,
                                    lineHeight = 32.sp,
                                    color = palette.foreground,
                                ),
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                modifier = Modifier
                                    .height(36.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        val day = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                                        exportLauncher.launch("dawalens-history-$day.csv")
                                    },
                                shape = CircleShape,
                                color = palette.primary,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(DawaIcons.Download, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                                    Text("Export", style = typo.caption.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = Color.White))
                                }
                            }

                            Surface(
                                modifier = Modifier
                                    .height(36.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        importLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "*/*"))
                                    },
                                shape = CircleShape,
                                color = palette.card,
                                border = BorderStroke(1.dp, palette.border),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(DawaIcons.Upload, contentDescription = null, tint = palette.primary, modifier = Modifier.size(13.dp))
                                    Text("Import", style = typo.caption.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = palette.foreground))
                                }
                            }
                        }
                    }

                    Text(
                        text = "Keep track of your adherence, daily dose logs, and exportable clinical records.",
                        style = typo.caption.copy(fontSize = 13.5.sp, color = palette.mutedForeground),
                    )
                }
            }
        }

        if (statusBanner != null) {
            item(key = "csv_banner", contentType = "banner") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = palette.primary.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.25f)),
                ) {
                    Text(
                        text = statusBanner.orEmpty(),
                        style = typo.caption.copy(color = palette.primary, fontWeight = FontWeight.Medium),
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                    )
                }
            }
        }

        // 02 / Luminous Midnight Indigo 7-Day Adherence Hero (HistoryPage.tsx lines 317-391)
        item(key = "indigo_adherence_hero", contentType = "hero") {
            EditorialPanelCard(
                tone = JewelTone.INDIGO,
                cornerRadius = 26.dp,
                contentPadding = PaddingValues(22.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 96dp Circular Adherence Ring
                    Box(
                        modifier = Modifier.size(96.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val ringColor = if (sevenDayStats.first >= 80) Color(0xFF34D399) else Color(0xFF38BDF8)
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val sw = 4.5.dp.toPx()
                            val arcSize = Size(size.width - sw, size.height - sw)
                            val tl = Offset(sw / 2f, sw / 2f)
                            drawArc(
                                color = Color.White.copy(alpha = 0.14f),
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = tl,
                                size = arcSize,
                                style = Stroke(width = sw),
                            )
                            drawArc(
                                color = ringColor,
                                startAngle = -90f,
                                sweepAngle = 360f * animRing,
                                useCenter = false,
                                topLeft = tl,
                                size = arcSize,
                                style = Stroke(width = sw, cap = StrokeCap.Round),
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "${sevenDayStats.first}%",
                                style = typo.metricNumeral.copy(
                                    fontSize = 23.sp,
                                    lineHeight = 24.sp,
                                    fontWeight = FontWeight.Light,
                                    color = Color.White,
                                ),
                            )
                            Text(
                                text = "7-DAY",
                                style = typo.monoEyebrow.copy(
                                    fontSize = 8.sp,
                                    color = Color.White.copy(alpha = 0.58f),
                                ),
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        EditorialEyebrow(
                            index = "02",
                            label = "7-Day Adherence",
                            dotColor = if (sevenDayStats.first >= 80) Color(0xFF34D399) else Color(0xFF7DD3FC),
                            onDark = true,
                        )
                        Text(
                            text = buildAnnotatedString {
                                append("Consistency ")
                                withStyle(
                                    SpanStyle(
                                        fontFamily = typo.serifAccent.fontFamily,
                                        fontStyle = typo.serifAccent.fontStyle,
                                        fontWeight = FontWeight.Normal,
                                        color = Color(0xFFC7D2FE),
                                    )
                                ) {
                                    append("overview.")
                                }
                            },
                            style = typo.displayMedium.copy(
                                fontSize = 24.sp,
                                lineHeight = 26.sp,
                                color = Color.White,
                            ),
                        )
                        Text(
                            text = "You've taken ${sevenDayStats.second} of your last ${sevenDayStats.third} scheduled doses.",
                            style = typo.caption.copy(
                                fontSize = 13.sp,
                                color = Color.White.copy(alpha = 0.76f),
                            ),
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Surface(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { onNavigate("wellness") },
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.10f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(DawaIcons.CheckPlain, contentDescription = null, tint = Color(0xFFA7F3D0), modifier = Modifier.size(11.dp))
                                    Text("Good Progress", style = typo.caption.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = Color(0xFFA7F3D0)))
                                }
                            }

                            Surface(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { onNavigate("report") },
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.10f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(DawaIcons.Calendar, contentDescription = null, tint = Color(0xFFE0F2FE), modifier = Modifier.size(11.dp))
                                    Text("Weekly Report", style = typo.caption.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = Color(0xFFE0F2FE)))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Search & Filter Pill Bars (HistoryPage.tsx lines 394-506)
        item(key = "search_and_filters", contentType = "filters") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DawaSearchPillBar(
                    value = searchTerm,
                    onValueChange = { searchTerm = it },
                    placeholder = "Search medicine logs...",
                )

                if (patients.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val profileTabs = listOf(
                            "all" to "All Profiles",
                            "self" to (userProfile?.name?.ifBlank { "You" } ?: "You"),
                        ) + patients.map { it.id to it.name }

                        profileTabs.forEach { (id, label) ->
                            val active = patientFilter == id
                            Surface(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { patientFilter = id },
                                shape = CircleShape,
                                color = if (active) palette.primary else palette.card,
                                border = BorderStroke(1.dp, if (active) palette.primary else palette.border.copy(alpha = 0.85f)),
                            ) {
                                Text(
                                    text = label,
                                    style = typo.caption.copy(
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (active) Color.White else palette.mutedForeground,
                                    ),
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        "All" to "All",
                        "taken" to "Taken",
                        "skipped" to "Skipped",
                        "missed" to "Missed",
                    ).forEach { (key, label) ->
                        val active = statusFilter == key
                        Surface(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { statusFilter = key },
                            shape = CircleShape,
                            color = if (active) palette.primary else palette.card,
                            border = BorderStroke(1.dp, if (active) palette.primary else palette.border.copy(alpha = 0.85f)),
                        ) {
                            Text(
                                text = label,
                                style = typo.caption.copy(
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (active) Color.White else palette.mutedForeground,
                                ),
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                            )
                        }
                    }
                }
            }
        }

        // Empty State or Chronological Timeline (HistoryPage.tsx lines 509-670)
        if (grouped.isEmpty()) {
            item(key = "history_empty", contentType = "empty") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = palette.card,
                    border = BorderStroke(1.dp, indigo.copy(alpha = 0.26f)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(indigo.copy(alpha = 0.08f), Color.Transparent)
                                )
                            )
                            .padding(vertical = 38.dp, horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        InteractiveHairlineFigure(
                            kind = HairlineFigureKind.CHRONO_DIAL,
                            size = 98.dp,
                            accentColor = indigo,
                        )
                        Text(
                            text = "No dose history yet",
                            style = typo.displaySmall.copy(fontSize = 21.sp, fontWeight = FontWeight.Medium),
                        )
                        Text(
                            text = "No records found matching your filters.",
                            style = typo.caption.copy(fontSize = 13.5.sp, color = palette.mutedForeground),
                            textAlign = TextAlign.Center,
                        )
                        if (searchTerm.isNotBlank() || statusFilter != "All") {
                            Text(
                                text = "RESET ALL FILTERS",
                                style = typo.monoEyebrow.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.primary,
                                ),
                                modifier = Modifier
                                    .padding(top = 6.dp)
                                    .clickable {
                                        searchTerm = ""
                                        statusFilter = "All"
                                    },
                            )
                        }
                    }
                }
            }
        } else {
            grouped.forEach { (dayHeader, entries) ->
                item(key = "day_hdr_$dayHeader", contentType = "day_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(palette.primary.copy(alpha = 0.10f))
                                .border(1.dp, palette.primary.copy(alpha = 0.30f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(DawaIcons.Calendar, contentDescription = null, tint = palette.primary, modifier = Modifier.size(15.dp))
                        }
                        Text(
                            text = dayHeader.uppercase(),
                            style = typo.monoEyebrow.copy(
                                fontSize = 10.5.sp,
                                color = palette.mutedForeground,
                            ),
                        )
                    }
                }

                items(
                    items = entries,
                    key = { it.id },
                    contentType = { "dose_log_row" },
                ) { log ->
                    val (tone, actionIcon) = when (log.action) {
                        "taken" -> emerald to DawaIcons.CheckPlain
                        "missed" -> rose to DawaIcons.Info
                        else -> amber to DawaIcons.ClosePlain
                    }
                    val scheduledLabel = ScheduleLogic.parseIsoToDate(log.scheduledTime)?.let { timeFmt.format(it) }
                        ?: log.scheduledTime.takeIf { it.matches(Regex("^\\d{1,2}:\\d{2}$")) }
                        ?: "N/A"
                    val loggedLabel = ScheduleLogic.parseIsoToDate(log.actionTime)?.let { timeFmt.format(it) } ?: "—"
                    val patientLabel = if (!log.patientId.isNullOrBlank() && patients.isNotEmpty()) {
                        patients.find { it.id == log.patientId }?.name
                    } else null

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                    ) {
                        // Left timeline spine aligned under the 38dp Calendar node
                        Box(
                            modifier = Modifier
                                .width(38.dp)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .fillMaxHeight()
                                    .background(palette.border),
                            )
                        }
                        Spacer(Modifier.width(12.dp))

                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(20.dp),
                            color = palette.card,
                            border = BorderStroke(1.dp, tone.copy(alpha = 0.24f)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .background(
                                        Brush.horizontalGradient(
                                            colors = listOf(tone.copy(alpha = 0.09f), Color.Transparent)
                                        )
                                    )
                                    .padding(15.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f).padding(end = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(13.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(42.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(tone.copy(alpha = 0.15f))
                                                .border(1.dp, tone.copy(alpha = 0.26f), RoundedCornerShape(12.dp)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(actionIcon, contentDescription = null, tint = tone, modifier = Modifier.size(18.dp))
                                        }

                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(
                                                text = log.medicineName,
                                                style = typo.body.copy(
                                                    fontSize = 15.5.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = palette.foreground,
                                                ),
                                            )
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = tone.copy(alpha = 0.11f),
                                                    border = BorderStroke(1.dp, tone.copy(alpha = 0.26f)),
                                                ) {
                                                    Text(
                                                        text = log.action.uppercase(),
                                                        style = typo.monoEyebrow.copy(
                                                            fontSize = 9.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = tone,
                                                        ),
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                    )
                                                }
                                                Text(
                                                    text = "SCH: $scheduledLabel",
                                                    style = typo.monoEyebrow.copy(
                                                        fontSize = 9.5.sp,
                                                        color = palette.mutedForeground,
                                                    ),
                                                    modifier = Modifier.padding(top = 2.dp),
                                                )
                                                if (!patientLabel.isNullOrBlank()) {
                                                    Surface(
                                                        shape = CircleShape,
                                                        color = palette.primary.copy(alpha = 0.10f),
                                                        border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.20f)),
                                                    ) {
                                                        Text(
                                                            text = patientLabel,
                                                            style = typo.caption.copy(
                                                                fontSize = 10.sp,
                                                                fontWeight = FontWeight.Medium,
                                                                color = palette.primary,
                                                            ),
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 1.dp),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = "LOGGED AT",
                                                style = typo.monoEyebrow.copy(
                                                    fontSize = 8.5.sp,
                                                    color = palette.mutedForeground,
                                                ),
                                            )
                                            Text(
                                                text = loggedLabel,
                                                style = typo.metricNumeral.copy(
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = palette.foreground,
                                                ),
                                            )
                                        }

                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .clickable { deleteCandidate = log },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = DawaIcons.Trash2,
                                                contentDescription = "Delete record",
                                                tint = palette.mutedForeground,
                                                modifier = Modifier.size(15.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (filteredLogs.size > visibleCount) {
                item(key = "load_older", contentType = "load_more") {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 50.dp, top = 8.dp)
                            .height(44.dp)
                            .clip(CircleShape)
                            .clickable { visibleCount += 30 },
                        shape = CircleShape,
                        color = palette.card,
                        border = BorderStroke(1.dp, palette.border),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "Load Older Records",
                                style = typo.caption.copy(
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.foreground,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}
