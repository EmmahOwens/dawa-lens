package com.dawainnovation.lens.feature.reminders

import android.app.TimePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.dawainnovation.lens.core.data.model.FuzzySearchHit
import com.dawainnovation.lens.core.data.model.Medicine
import com.dawainnovation.lens.core.data.model.Reminder
import com.dawainnovation.lens.core.data.repository.DawaRepository
import com.dawainnovation.lens.core.data.repository.ScheduleLogic
import com.dawainnovation.lens.core.search.NativeSearchEngine
import com.dawainnovation.lens.ui.components.EditorialCard
import com.dawainnovation.lens.ui.components.EditorialEyebrow
import com.dawainnovation.lens.ui.components.EditorialMetricItem
import com.dawainnovation.lens.ui.components.EditorialMetricStrip
import com.dawainnovation.lens.ui.components.EditorialPillButton
import com.dawainnovation.lens.ui.components.MetricTone
import com.dawainnovation.lens.ui.theme.DawaJewelBrushes
import com.dawainnovation.lens.ui.theme.DawaShapes
import com.dawainnovation.lens.ui.theme.DawaTheme
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val DAY_LABELS = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

@Composable
fun RemindersScreen(
    repository: DawaRepository,
    onAddReminder: () -> Unit,
    onEditReminder: (String) -> Unit,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val scope = rememberCoroutineScope()

    val reminders by repository.scopedReminders.collectAsState()
    val doseLogs by repository.scopedDoseLogs.collectAsState()
    val pendingOps by repository.pendingOfflineOpsCount.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("all") }
    var deleteTarget by remember { mutableStateOf<Reminder?>(null) }

    val todayPrefix = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    val activeCount = reminders.count { it.enabled }
    val pausedCount = reminders.size - activeCount
    val takenToday = doseLogs.count { it.action == "taken" && it.actionTime.startsWith(todayPrefix) }
    val skippedToday = doseLogs.count { it.action == "skipped" && it.actionTime.startsWith(todayPrefix) }

    val filtered = remember(reminders, doseLogs, searchQuery, statusFilter, todayPrefix) {
        reminders
            .sortedWith(compareByDescending<Reminder> { it.enabled }.thenBy { it.time })
            .filter { r ->
                val q = searchQuery.trim().lowercase()
                val matchesQuery = q.isEmpty() ||
                    r.medicineName.lowercase().contains(q) ||
                    r.dose.lowercase().contains(q) ||
                    r.time.lowercase().contains(q) ||
                    (r.notes?.lowercase()?.contains(q) == true)
                if (!matchesQuery) return@filter false

                when (statusFilter) {
                    "active" -> r.enabled
                    "paused" -> !r.enabled
                    "taken" -> doseLogs.any { it.reminderId == r.id && it.action == "taken" && it.actionTime.startsWith(todayPrefix) }
                    "skipped" -> doseLogs.any { it.reminderId == r.id && it.action == "skipped" && it.actionTime.startsWith(todayPrefix) }
                    "missed" -> doseLogs.any { it.reminderId == r.id && it.action == "missed" && it.actionTime.startsWith(todayPrefix) }
                    else -> true
                }
            }
    }

    if (deleteTarget != null) {
        val rem = deleteTarget!!
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete Schedule?") },
            text = { Text("Remove ${rem.medicineName} (${rem.time}) and cancel its upcoming alarms?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch { repository.deleteReminder(rem.id) }
                        deleteTarget = null
                    }
                ) {
                    Text("Delete", color = palette.destructive)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // Editorial Screen Hero Banner
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(172.dp)
                .clip(RoundedCornerShape(26.dp))
                .border(1.dp, palette.border, RoundedCornerShape(26.dp)),
        ) {
            AsyncImage(
                model = "file:///android_asset/images/screens/reminders-schedule.webp",
                contentDescription = "Medication Schedules",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.25f), Color.Black.copy(alpha = 0.80f))))
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                EditorialEyebrow(index = "02", label = "Precision Adherence", onDark = true)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text("Reminders & Schedules", style = typo.displayMedium.copy(color = Color.White))
                    Surface(
                        modifier = Modifier.clickable(onClick = onAddReminder),
                        shape = CircleShape,
                        color = palette.primary,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                            Text("New", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // Metric Strip
        EditorialCard {
            EditorialMetricStrip(
                items = listOf(
                    EditorialMetricItem("Active", "$activeCount", tone = MetricTone.PRIMARY),
                    EditorialMetricItem("Taken", "$takenToday", tone = MetricTone.SUCCESS),
                    EditorialMetricItem("Skipped", "$skippedToday", tone = MetricTone.WARNING),
                    EditorialMetricItem("Paused", "$pausedCount"),
                )
            )
        }

        if (pendingOps > 0) {
            Text(
                text = "⏳ $pendingOps schedule changes queued offline — will sync automatically when online.",
                style = typo.caption.copy(color = palette.warning),
            )
        }

        // Search + Filter Chips
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search medicines, times, notes...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Default.Close, contentDescription = "Clear")
                    }
                }
            },
            singleLine = true,
            shape = DawaShapes.pill,
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                "all" to "All (${reminders.size})",
                "active" to "Active ($activeCount)",
                "taken" to "Taken Today",
                "skipped" to "Skipped",
                "paused" to "Paused ($pausedCount)",
            ).forEach { (key, label) ->
                val active = statusFilter == key
                Surface(
                    modifier = Modifier.clickable { statusFilter = key },
                    shape = CircleShape,
                    color = if (active) palette.primary else palette.secondary,
                    border = BorderStroke(1.dp, if (active) palette.primary else palette.border),
                ) {
                    Text(
                        text = label,
                        color = if (active) Color.White else palette.foreground,
                        fontSize = 12.5.sp,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            EditorialCard {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Default.Schedule, contentDescription = null, tint = palette.mutedForeground, modifier = Modifier.size(32.dp))
                    Text("No matching schedules", style = typo.body.copy(fontWeight = FontWeight.Medium))
                    EditorialPillButton(text = "Create First Schedule", onClick = onAddReminder)
                }
            }
        } else {
            filtered.forEach { rem ->
                val accent = DawaJewelBrushes.accentForKey(rem.color)
                val repeatText = when (rem.repeatSchedule) {
                    "daily" -> "Every day"
                    "once" -> "One time"
                    "weekly", "custom" -> {
                        val daysStr = rem.repeatDays?.joinToString(", ") { DAY_LABELS.getOrElse(it) { "" } }
                        if (!daysStr.isNullOrBlank()) daysStr else "Custom schedule"
                    }
                    else -> rem.repeatSchedule
                }

                EditorialCard(
                    borderColor = if (rem.enabled) accent.copy(alpha = 0.32f) else palette.border,
                    contentPadding = PaddingValues(18.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(accent.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Default.Medication, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                                }
                                Column {
                                    Text(rem.medicineName, style = typo.body.copy(fontWeight = FontWeight.SemiBold, fontSize = 16.sp))
                                    Text(
                                        text = "${rem.dose.ifBlank { "1 dose" }} · $repeatText",
                                        style = typo.caption.copy(color = palette.mutedForeground),
                                    )
                                }
                            }
                            Switch(
                                checked = rem.enabled,
                                onCheckedChange = { enabled ->
                                    scope.launch { repository.updateReminder(rem.copy(enabled = enabled)) }
                                },
                            )
                        }

                        // Time slots + quick actions
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                                ScheduleLogic.parseReminderTimes(rem.time).forEach { slot ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = accent.copy(alpha = 0.12f),
                                    ) {
                                        Text(
                                            text = slot,
                                            style = typo.monoEyebrow.copy(color = accent, fontSize = 11.sp),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        )
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            repository.logDose(
                                                reminderId = rem.id,
                                                medicineName = rem.medicineName,
                                                dose = rem.dose,
                                                scheduledTime = ScheduleLogic.nowIso(),
                                                action = "taken",
                                                patientId = rem.patientId,
                                            )
                                        }
                                    },
                                ) {
                                    Icon(Icons.Default.Check, contentDescription = "Take now", tint = palette.success)
                                }
                                IconButton(onClick = { onEditReminder(rem.id) }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit", tint = palette.primary)
                                }
                                IconButton(onClick = { deleteTarget = rem }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = palette.destructive)
                                }
                            }
                        }

                        if (!rem.notes.isNullOrBlank()) {
                            Text(rem.notes, style = typo.caption.copy(color = palette.mutedForeground))
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(92.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddReminderScreen(
    repository: DawaRepository,
    searchEngine: NativeSearchEngine,
    editId: String? = null,
    prefillMedicineName: String? = null,
    prefillDose: String? = null,
    onBack: () -> Unit,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val allReminders by repository.reminders.collectAsState()
    val scopedMedicines by repository.scopedMedicines.collectAsState()
    val prefs by repository.prefsFlow.collectAsState()

    val existing = remember(editId, allReminders) {
        editId?.let { id -> allReminders.find { it.id == id } }
    }

    var medicineId by remember(existing) { mutableStateOf(existing?.medicineId) }
    var medicineName by remember(existing, prefillMedicineName) {
        mutableStateOf(existing?.medicineName ?: prefillMedicineName.orEmpty())
    }
    var dose by remember(existing, prefillDose) {
        mutableStateOf(existing?.dose ?: prefillDose.orEmpty())
    }
    var timeSlots by remember(existing) {
        mutableStateOf(
            existing?.time?.let { ScheduleLogic.parseReminderTimes(it).ifEmpty { listOf("08:00") } }
                ?: listOf("08:00")
        )
    }
    var repeatSchedule by remember(existing) { mutableStateOf(existing?.repeatSchedule ?: "daily") }
    var repeatDays by remember(existing) { mutableStateOf(existing?.repeatDays ?: listOf(1, 2, 3, 4, 5)) }
    var colorKey by remember(existing) { mutableStateOf(existing?.color ?: "blue") }
    var notes by remember(existing) { mutableStateOf(existing?.notes.orEmpty()) }
    var initialStock by remember { mutableStateOf("") }
    var fuzzyHits by remember { mutableStateOf<List<FuzzySearchHit>>(emptyList()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(medicineName) {
        fuzzyHits = if (medicineName.trim().length >= 2) {
            searchEngine.fuzzySearch(medicineName, limit = 5)
        } else {
            emptyList()
        }
    }

    val hasOverlap = remember(timeSlots, editId, prefs.selectedPatientId, allReminders) {
        ScheduleLogic.hasOverlapConflict(timeSlots, editId, prefs.selectedPatientId, allReminders)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Column {
                EditorialEyebrow(label = if (existing != null) "Edit Schedule" else "New Schedule", dotColor = palette.primary)
                Text(
                    text = if (existing != null) "Update Reminder" else "Add Medication Reminder",
                    style = typo.displaySmall.copy(color = palette.foreground),
                )
            }
        }

        if (errorMsg != null) {
            Text(errorMsg!!, style = typo.caption.copy(color = palette.destructive))
        }

        EditorialCard {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                // Quick pick from cabinet
                if (scopedMedicines.isNotEmpty() && existing == null) {
                    Text("PICK FROM CABINET", style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = palette.mutedForeground))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        scopedMedicines.forEach { med ->
                            val selected = medicineId == med.id
                            Surface(
                                modifier = Modifier.clickable {
                                    medicineId = med.id
                                    medicineName = med.name
                                    if (dose.isBlank()) dose = med.dosage
                                },
                                shape = CircleShape,
                                color = if (selected) palette.primary else palette.secondary,
                            ) {
                                Text(
                                    text = med.name,
                                    color = if (selected) Color.White else palette.foreground,
                                    fontSize = 12.5.sp,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("MEDICINE NAME", style = typo.monoEyebrow.copy(fontSize = 10.sp, color = palette.mutedForeground))
                    OutlinedTextField(
                        value = medicineName,
                        onValueChange = { medicineName = it },
                        placeholder = { Text("e.g. Coartem 80/480mg") },
                        singleLine = true,
                        shape = DawaShapes.inputField,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (fuzzyHits.isNotEmpty() && fuzzyHits.none { it.name.equals(medicineName.trim(), ignoreCase = true) }) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            fuzzyHits.forEach { hit ->
                                Surface(
                                    modifier = Modifier.clickable { medicineName = hit.name },
                                    shape = CircleShape,
                                    color = palette.primary.copy(alpha = 0.10f),
                                ) {
                                    Text(
                                        text = hit.name,
                                        style = typo.caption.copy(color = palette.primary),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("DOSAGE / INSTRUCTION", style = typo.monoEyebrow.copy(fontSize = 10.sp, color = palette.mutedForeground))
                    OutlinedTextField(
                        value = dose,
                        onValueChange = { dose = it },
                        placeholder = { Text("e.g. 1 tablet after food") },
                        singleLine = true,
                        shape = DawaShapes.inputField,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                // Multi-Slot Time Pickers
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("DOSE TIMES", style = typo.monoEyebrow.copy(fontSize = 10.sp, color = palette.mutedForeground))
                        TextButton(
                            onClick = {
                                TimePickerDialog(
                                    context,
                                    { _, h, m ->
                                        val formatted = String.format(Locale.US, "%02d:%02d", h, m)
                                        if (!timeSlots.contains(formatted)) {
                                            timeSlots = (timeSlots + formatted).sorted()
                                        }
                                    },
                                    20,
                                    0,
                                    true,
                                ).show()
                            }
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add Time Slot")
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        timeSlots.forEachIndexed { idx, slot ->
                            Surface(
                                modifier = Modifier.clickable {
                                    val (curH, curM) = slot.split(":").map { it.toInt() }
                                    TimePickerDialog(
                                        context,
                                        { _, h, m ->
                                            val next = timeSlots.toMutableList()
                                            next[idx] = String.format(Locale.US, "%02d:%02d", h, m)
                                            timeSlots = next.distinct().sorted()
                                        },
                                        curH,
                                        curM,
                                        true,
                                    ).show()
                                },
                                shape = CircleShape,
                                color = palette.primary.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.35f)),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(Icons.Default.Schedule, contentDescription = null, tint = palette.primary, modifier = Modifier.size(15.dp))
                                    Text(slot, style = typo.monoEyebrow.copy(color = palette.primary, fontSize = 12.sp))
                                    if (timeSlots.size > 1) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "Remove",
                                            tint = palette.primary,
                                            modifier = Modifier
                                                .size(15.dp)
                                                .clickable { timeSlots = timeSlots.filterIndexed { i, _ -> i != idx } },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (hasOverlap) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = palette.warning.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, palette.warning.copy(alpha = 0.35f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = palette.warning, modifier = Modifier.size(16.dp))
                                Text(
                                    text = "Within 10 minutes of another active reminder for this profile.",
                                    style = typo.caption.copy(color = palette.foreground),
                                )
                            }
                        }
                    }
                }

                // Repeat Schedule
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("REPEAT FREQUENCY", style = typo.monoEyebrow.copy(fontSize = 10.sp, color = palette.mutedForeground))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("daily" to "Daily", "weekly" to "Weekly", "custom" to "Days", "once" to "Once").forEach { (key, label) ->
                            val selected = repeatSchedule == key
                            Surface(
                                modifier = Modifier.weight(1f).clickable { repeatSchedule = key },
                                shape = CircleShape,
                                color = if (selected) palette.primary else palette.secondary,
                            ) {
                                Box(modifier = Modifier.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                                    Text(label, color = if (selected) Color.White else palette.foreground, fontSize = 12.5.sp)
                                }
                            }
                        }
                    }

                    if (repeatSchedule == "weekly" || repeatSchedule == "custom") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            DAY_LABELS.forEachIndexed { dayIdx, dLabel ->
                                val picked = repeatDays.contains(dayIdx)
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(if (picked) palette.primary else palette.secondary)
                                        .clickable {
                                            repeatDays = if (picked && repeatDays.size > 1) repeatDays - dayIdx else (repeatDays + dayIdx).sorted()
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(dLabel.take(1), color = if (picked) Color.White else palette.foreground, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }

                // Optional initial MedVault stock if creating a new medicine
                if (existing == null && medicineId == null) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("OPTIONAL MED VAULT STARTING STOCK", style = typo.monoEyebrow.copy(fontSize = 10.sp, color = palette.mutedForeground))
                        OutlinedTextField(
                            value = initialStock,
                            onValueChange = { initialStock = it.filter { c -> c.isDigit() } },
                            placeholder = { Text("e.g. 24 tablets (tracks refills automatically)") },
                            singleLine = true,
                            shape = DawaShapes.inputField,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                // Accent Swatches
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("COLOR SWATCH", style = typo.monoEyebrow.copy(fontSize = 10.sp, color = palette.mutedForeground))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        listOf("blue", "emerald", "violet", "rose", "amber", "slate").forEach { sw ->
                            val c = DawaJewelBrushes.accentForKey(sw)
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(c)
                                    .border(if (colorKey == sw) 3.dp else 0.dp, palette.foreground, CircleShape)
                                    .clickable { colorKey = sw },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (colorKey == sw) {
                                    Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("CLINICAL NOTES", style = typo.monoEyebrow.copy(fontSize = 10.sp, color = palette.mutedForeground))
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        placeholder = { Text("Take with clean water after meals...") },
                        shape = DawaShapes.inputField,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                EditorialPillButton(
                    text = if (existing != null) "Save Schedule Changes" else "Activate Exact Alarm",
                    onClick = {
                        if (medicineName.isBlank()) {
                            errorMsg = "Please enter the medication name."
                            return@EditorialPillButton
                        }
                        scope.launch {
                            var resolvedMedId = medicineId
                            val stockNum = initialStock.toDoubleOrNull()
                            if (resolvedMedId == null && stockNum != null && stockNum > 0) {
                                val createdMed = repository.addMedicine(
                                    Medicine(
                                        id = "",
                                        name = medicineName.trim(),
                                        dosage = dose.trim(),
                                        totalQuantity = stockNum,
                                        currentQuantity = stockNum,
                                        frequencyPerDay = timeSlots.size.toDouble(),
                                        color = colorKey,
                                    )
                                )
                                resolvedMedId = createdMed.id
                            }

                            val payload = Reminder(
                                id = existing?.id.orEmpty(),
                                medicineId = resolvedMedId,
                                medicineName = medicineName.trim(),
                                dose = dose.trim(),
                                time = timeSlots.joinToString(", "),
                                repeatSchedule = repeatSchedule,
                                repeatDays = if (repeatSchedule in listOf("weekly", "custom")) repeatDays else null,
                                notes = notes.trim().ifBlank { null },
                                enabled = existing?.enabled ?: true,
                                createdAt = existing?.createdAt.orEmpty(),
                                color = colorKey,
                                patientId = existing?.patientId ?: prefs.selectedPatientId,
                            )
                            if (existing != null) repository.updateReminder(payload)
                            else repository.addReminder(payload)
                            onBack()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        Spacer(Modifier.height(40.dp))
    }
}
