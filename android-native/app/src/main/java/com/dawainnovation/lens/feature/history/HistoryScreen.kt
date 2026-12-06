package com.dawainnovation.lens.feature.history

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dawainnovation.lens.core.data.model.DoseLog
import com.dawainnovation.lens.core.data.repository.DawaRepository
import com.dawainnovation.lens.core.data.repository.ScheduleLogic
import com.dawainnovation.lens.ui.components.EditorialCard
import com.dawainnovation.lens.ui.components.EditorialMetricItem
import com.dawainnovation.lens.ui.components.EditorialMetricStrip
import com.dawainnovation.lens.ui.components.EditorialSectionHeader
import com.dawainnovation.lens.ui.components.MetricTone
import com.dawainnovation.lens.ui.theme.DawaShapes
import com.dawainnovation.lens.ui.theme.DawaTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    repository: DawaRepository,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val allLogs by repository.doseLogs.collectAsState()
    val patients by repository.patients.collectAsState()
    val prefs by repository.prefsFlow.collectAsState()

    var statusFilter by remember { mutableStateOf("All") }
    var patientFilter by remember(prefs.selectedPatientId) { mutableStateOf(prefs.selectedPatientId ?: "all") }
    var searchTerm by remember { mutableStateOf("") }
    var deleteCandidate by remember { mutableStateOf<DoseLog?>(null) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    val historyLogs = remember(allLogs, patientFilter, statusFilter, searchTerm) {
        allLogs
            .filter { it.action != "snoozed" }
            .filter { l ->
                when (patientFilter) {
                    "all" -> true
                    "self" -> l.patientId.isNullOrBlank()
                    else -> l.patientId == patientFilter
                }
            }
            .filter { statusFilter == "All" || it.action == statusFilter }
            .filter { searchTerm.isBlank() || it.medicineName.contains(searchTerm.trim(), ignoreCase = true) }
            .sortedByDescending { ScheduleLogic.parseIsoToDate(it.scheduledTime.ifBlank { it.actionTime })?.time ?: 0L }
    }

    val sevenDayStats = remember(historyLogs) {
        val cutoff = System.currentTimeMillis() - 7L * 86_400_000L
        val recent = historyLogs.filter { (ScheduleLogic.parseIsoToDate(it.actionTime)?.time ?: 0L) >= cutoff }
        val taken = recent.count { it.action == "taken" }
        val rate = if (recent.isNotEmpty()) ((taken * 100) / recent.size) else 100
        val streak = ScheduleLogic.computeCurrentStreak(historyLogs)
        Triple(rate, "$taken/${recent.size}", streak)
    }

    val grouped = remember(historyLogs) {
        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val yestCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
        val yestStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(yestCal.time)
        val labelFmt = SimpleDateFormat("EEEE, MMM d", Locale.getDefault())

        historyLogs.groupBy { log ->
            val d = ScheduleLogic.parseIsoToDate(log.scheduledTime.ifBlank { log.actionTime }) ?: Date()
            val key = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(d)
            when (key) {
                todayStr -> "Today"
                yestStr -> "Yesterday"
                else -> labelFmt.format(d)
            }
        }
    }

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
                        historyLogs.forEach { l ->
                            fun esc(v: String) = "\"${v.replace("\"", "\"\"")}\""
                            writer.write("${esc(l.actionTime)},${esc(l.medicineName)},${esc(l.dose)},${esc(l.scheduledTime)},${esc(l.action)}\n")
                        }
                    }
                }
            }
            statusBanner = "Exported ${historyLogs.size} dose records to CSV."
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
                        seq.drop(1).forEach { line ->
                            val cols = line.split(",").map { it.trim().removeSurrounding("\"") }
                            if (cols.size >= 5) {
                                repository.logDose(
                                    reminderId = "csv-import",
                                    medicineName = cols[1],
                                    dose = cols[2],
                                    scheduledTime = cols[3].ifBlank { ScheduleLogic.nowIso() },
                                    action = cols[4].lowercase().takeIf { it in listOf("taken", "skipped", "missed") } ?: "taken",
                                )
                                imported++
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
            title = { Text("Delete Dose Entry?") },
            text = { Text("Remove ${target.medicineName} (${target.action}) from adherence history?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch { repository.deleteDoseLog(target.id) }
                        deleteCandidate = null
                    }
                ) {
                    Text("Delete", color = palette.destructive)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) { Text("Cancel") }
            },
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            EditorialSectionHeader(
                index = "04",
                label = "Adherence Ledger",
                title = "Dose",
                accent = "history",
                action = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IconButton(
                            onClick = {
                                val day = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                                exportLauncher.launch("dawalens-history-$day.csv")
                            }
                        ) {
                            Icon(Icons.Default.FileDownload, contentDescription = "Export CSV", tint = palette.primary)
                        }
                        IconButton(onClick = { importLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "*/*")) }) {
                            Icon(Icons.Default.FileUpload, contentDescription = "Import CSV", tint = palette.primary)
                        }
                    }
                },
            )
        }

        if (statusBanner != null) {
            item {
                Text(statusBanner!!, style = typo.caption.copy(color = palette.primary))
            }
        }

        item {
            EditorialCard {
                EditorialMetricStrip(
                    items = listOf(
                        EditorialMetricItem("7-Day Rate", "${sevenDayStats.first}", unit = "%", tone = MetricTone.SUCCESS),
                        EditorialMetricItem("7-Day Logged", sevenDayStats.second, tone = MetricTone.PRIMARY),
                        EditorialMetricItem("Streak", "${sevenDayStats.third}", unit = "days"),
                    )
                )
            }
        }

        item {
            OutlinedTextField(
                value = searchTerm,
                onValueChange = { searchTerm = it },
                placeholder = { Text("Search medication history...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = DawaShapes.pill,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (patients.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    (listOf("all" to "All Profiles", "self" to "You") + patients.map { it.id to it.name }).forEach { (id, label) ->
                        val active = patientFilter == id
                        Surface(
                            modifier = Modifier.clickable { patientFilter = id },
                            shape = CircleShape,
                            color = if (active) palette.primary else palette.secondary,
                        ) {
                            Text(
                                text = label,
                                color = if (active) Color.White else palette.foreground,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("All" to "All", "taken" to "Taken", "skipped" to "Skipped", "missed" to "Missed").forEach { (key, label) ->
                    val active = statusFilter == key
                    Surface(
                        modifier = Modifier.clickable { statusFilter = key },
                        shape = CircleShape,
                        color = if (active) palette.foreground else palette.secondary,
                        border = BorderStroke(1.dp, palette.border),
                    ) {
                        Text(
                            text = label,
                            color = if (active) palette.background else palette.foreground,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }

        if (grouped.isEmpty()) {
            item {
                EditorialCard {
                    Text(
                        text = "No dose logs recorded yet. Doses marked Taken, Skipped, or Missed appear here chronologically.",
                        style = typo.body.copy(color = palette.mutedForeground),
                    )
                }
            }
        } else {
            grouped.forEach { (dayHeader, entries) ->
                item(key = "hdr-$dayHeader") {
                    Text(
                        text = dayHeader.uppercase(),
                        style = typo.monoEyebrow.copy(color = palette.mutedForeground),
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                items(entries, key = { it.id }) { log ->
                    val tone = when (log.action) {
                        "taken" -> palette.success
                        "missed" -> palette.destructive
                        else -> palette.warning
                    }
                    val timeLabel = remember(log.actionTime) {
                        ScheduleLogic.parseIsoToDate(log.actionTime)?.let {
                            SimpleDateFormat("HH:mm", Locale.getDefault()).format(it)
                        } ?: ""
                    }

                    EditorialCard(contentPadding = PaddingValues(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(tone.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = when (log.action) {
                                            "taken" -> Icons.Default.Check
                                            "missed" -> Icons.Default.Warning
                                            else -> Icons.Default.Close
                                        },
                                        contentDescription = null,
                                        tint = tone,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Column {
                                    Text(log.medicineName, style = typo.body.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp))
                                    Text(
                                        text = "${log.dose.ifBlank { "1 dose" }} · ${log.action.replaceFirstChar { it.uppercase() }} at $timeLabel",
                                        style = typo.caption.copy(color = palette.mutedForeground),
                                    )
                                }
                            }
                            IconButton(onClick = { deleteCandidate = log }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = palette.mutedForeground, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
