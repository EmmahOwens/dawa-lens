package com.dawainnovation.lens.feature.reminders

import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.input.KeyboardType
import com.dawainnovation.lens.adherence.SoundPrefsReader
import com.dawainnovation.lens.ui.components.DawaDialogTone
import com.dawainnovation.lens.ui.components.DawaEditorialDialog
import com.dawainnovation.lens.ui.components.disableScrollBarsRecursively
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dawainnovation.lens.core.data.model.DoseLog
import com.dawainnovation.lens.core.data.model.FuzzySearchHit
import com.dawainnovation.lens.core.data.model.Medicine
import com.dawainnovation.lens.core.data.model.Reminder
import com.dawainnovation.lens.core.data.repository.DawaRepository
import com.dawainnovation.lens.core.data.repository.ScheduleLogic
import com.dawainnovation.lens.core.search.NativeSearchEngine
import com.dawainnovation.lens.feature.medications.DawaSearchPillBar
import com.dawainnovation.lens.feature.medications.medicineAccentForKey
import com.dawainnovation.lens.feature.medications.medicineIconForKey
import com.dawainnovation.lens.ui.components.DropdownOption
import com.dawainnovation.lens.ui.components.EditorialCard
import com.dawainnovation.lens.ui.components.EditorialEyebrow
import com.dawainnovation.lens.ui.components.EditorialIconActionButton
import com.dawainnovation.lens.ui.components.EditorialFilterDropdown
import com.dawainnovation.lens.ui.components.EditorialMetricItem
import com.dawainnovation.lens.ui.components.EditorialMetricStrip
import com.dawainnovation.lens.ui.components.EditorialPanelCard
import com.dawainnovation.lens.ui.components.HairlineFigureKind
import com.dawainnovation.lens.ui.components.InteractiveHairlineFigure
import com.dawainnovation.lens.ui.components.JewelTone
import com.dawainnovation.lens.ui.components.MetricTone
import com.dawainnovation.lens.ui.components.ScreenHeroImage
import com.dawainnovation.lens.ui.components.SpringDoseCheckbox
import com.dawainnovation.lens.ui.components.specularGlassSheen
import com.dawainnovation.lens.ui.icons.DawaIcons
import com.dawainnovation.lens.ui.theme.DawaMotion
import com.dawainnovation.lens.ui.theme.DawaShapes
import com.dawainnovation.lens.ui.theme.DawaTheme
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

private val DAY_LABELS = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
private val UNITS = listOf("tablets", "capsules", "ml", "puffs", "drops", "units")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RemindersScreen(
    repository: DawaRepository,
    onAddReminder: () -> Unit,
    onEditReminder: (String) -> Unit,
    onOpenMedications: () -> Unit = {},
    onOpenMedVault: () -> Unit = {},
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val scope = rememberCoroutineScope()

    val reminders by repository.scopedReminders.collectAsStateWithLifecycle()
    val doseLogs by repository.scopedDoseLogs.collectAsStateWithLifecycle()
    val pendingOps by repository.pendingOfflineOpsCount.collectAsStateWithLifecycle()
    val isOnline by repository.isOnline.collectAsStateWithLifecycle()
    val patients by repository.patients.collectAsStateWithLifecycle()
    val prefs by repository.prefsFlow.collectAsStateWithLifecycle()
    val userProfile by repository.userProfile.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("all") } // "all" | "active" | "taken" | "skipped" | "missed" | "paused"
    var deleteTarget by remember { mutableStateOf<Reminder?>(null) }
    var profileMenuOpen by remember { mutableStateOf(false) }

    val activePatient = remember(prefs.selectedPatientId, patients) {
        prefs.selectedPatientId?.let { id -> patients.find { it.id == id } }
    }
    val activeProfileLabel = remember(activePatient, userProfile) {
        activePatient?.name ?: "${userProfile?.name?.ifBlank { "Self" } ?: "Self"} (You)"
    }

    val todayPrefix = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    val reminderIds = remember(reminders) { reminders.map { it.id }.toSet() }
    val totalCount = reminders.size
    val enabledCount = reminders.count { it.enabled }
    val pausedCount = totalCount - enabledCount

    val takenToday = remember(doseLogs, reminderIds, todayPrefix) {
        doseLogs.count { reminderIds.contains(it.reminderId) && it.action == "taken" && isSameLocalDay(it.actionTime, todayPrefix) }
    }
    val skippedToday = remember(doseLogs, reminderIds, todayPrefix) {
        doseLogs.count { reminderIds.contains(it.reminderId) && it.action == "skipped" && isSameLocalDay(it.actionTime, todayPrefix) }
    }
    val missedToday = remember(doseLogs, reminderIds, todayPrefix) {
        doseLogs.count { reminderIds.contains(it.reminderId) && it.action == "missed" && isSameLocalDay(it.actionTime, todayPrefix) }
    }
    val expectedSlotsToday = remember(reminders) {
        reminders.filter { it.enabled }.sumOf { r ->
            ScheduleLogic.parseReminderTimes(r.time).size.coerceAtLeast(1)
        }
    }
    val isComplete = takenToday > 0 && expectedSlotsToday > 0 && takenToday >= expectedSlotsToday

    val filtered = remember(reminders, doseLogs, searchQuery, statusFilter, todayPrefix) {
        reminders
            .sortedWith(compareByDescending<Reminder> { it.enabled }.thenBy { it.time })
            .filter { r ->
                val q = searchQuery.trim().lowercase()
                val matchesQuery = q.isEmpty() ||
                    r.medicineName.lowercase().contains(q) ||
                    r.dose.lowercase().contains(q) ||
                    r.time.lowercase().contains(q) ||
                    (r.patientName?.lowercase()?.contains(q) == true) ||
                    (r.notes?.lowercase()?.contains(q) == true)
                if (!matchesQuery) return@filter false

                when (statusFilter) {
                    "active" -> r.enabled
                    "paused" -> !r.enabled
                    "taken" -> doseLogs.any { it.reminderId == r.id && it.action == "taken" && isSameLocalDay(it.actionTime, todayPrefix) }
                    "skipped" -> doseLogs.any { it.reminderId == r.id && it.action == "skipped" && isSameLocalDay(it.actionTime, todayPrefix) }
                    "missed" -> doseLogs.any { it.reminderId == r.id && it.action == "missed" && isSameLocalDay(it.actionTime, todayPrefix) }
                    else -> true
                }
            }
    }

    if (deleteTarget != null) {
        val rem = deleteTarget!!
        DawaEditorialDialog(
            onDismissRequest = { deleteTarget = null },
            tone = DawaDialogTone.DESTRUCTIVE,
            eyebrow = "REMINDERS",
            eyebrowIndex = "01",
            badgeText = "PERMANENT",
            icon = DawaIcons.Trash2,
            title = "Delete Reminder?",
            message = "This reminder (${rem.medicineName}) will be permanently removed. Your past dose logs and adherence history will not be affected.",
            confirmLabel = "Delete",
            onConfirm = {
                scope.launch { repository.deleteReminder(rem.id) }
                deleteTarget = null
            },
            dismissLabel = "Cancel",
        )
    }

    val indigo = if (palette.isDark) Color(0xFF818CF8) else Color(0xFF4F46E5)
    val sky = if (palette.isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
    val emerald = if (palette.isDark) Color(0xFF34D399) else Color(0xFF059669)
    val amber = if (palette.isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
    val rose = if (palette.isDark) Color(0xFFFB7185) else Color(0xFFE11D48)
    val violet = if (palette.isDark) Color(0xFFA78BFA) else Color(0xFF7C3AED)

    fun toggleStatus(target: String) {
        statusFilter = if (statusFilter == target) "all" else target
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 01 / Unified Editorial Split Hero (RemindersPage.tsx lines 279-318)
        item(key = "rem_hero", contentType = "hero") {
        ScreenHeroImage(
            assetPath = "images/screens/reminders-schedule.webp",
            alt = "Morning medication routine with water, daily pill case, and smartphone",
            indexLabel = "01",
            eyebrow = "Daily Schedule · Active Regimen",
            title = "Daily Reminders",
            accentWord = "Reminders",
            subtitle = "Stay on track with smart dosing intervals, native offline alerts, and live schedule tracking for ${activePatient?.name ?: "your routine"}.",
            actions = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        modifier = Modifier
                            .height(42.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onAddReminder),
                        shape = CircleShape,
                        color = palette.primary,
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 16.dp, end = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Add Reminder",
                                style = typo.caption.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White,
                                ),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color.White),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(DawaIcons.Plus, contentDescription = null, tint = palette.primary, modifier = Modifier.size(14.dp))
                            }
                        }
                    }

                    EditorialIconActionButton(
                        icon = DawaIcons.Pill,
                        contentDescription = "All Medications",
                        onClick = onOpenMedications,
                        size = 42.dp,
                        iconSize = 18.dp,
                    )
                }
            },
        )

        }

        // 02 / Luminous Clinical Sapphire / Emerald Live Schedule Panel (RemindersPage.tsx lines 321-400)
        item(key = "rem_panel", contentType = "panel") {
        EditorialPanelCard(
            tone = if (isComplete) JewelTone.EMERALD else JewelTone.SAPPHIRE,
            cornerRadius = 26.dp,
            contentPadding = PaddingValues(22.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    EditorialEyebrow(
                        index = "02",
                        label = "Live Dosing & Schedule",
                        dotColor = if (isComplete) Color(0xFF34D399) else Color(0xFF7DD3FC),
                        onDark = true,
                        modifier = Modifier.weight(1f).padding(end = 10.dp),
                    )

                    EditorialIconActionButton(
                        icon = DawaIcons.Package,
                        contentDescription = "Open Med Vault",
                        onClick = onOpenMedVault,
                        size = 40.dp,
                        iconSize = 18.dp,
                        containerColor = Color.White.copy(alpha = 0.14f),
                        contentColor = Color.White,
                        borderColor = Color.White.copy(alpha = 0.24f),
                    )
                }

                EditorialMetricStrip(
                    onDark = true,
                    items = listOf(
                        EditorialMetricItem(label = "Active Schedules", value = "$enabledCount"),
                        EditorialMetricItem(
                            label = "Taken Today",
                            value = "$takenToday",
                            tone = if (takenToday > 0) MetricTone.SUCCESS else MetricTone.DEFAULT,
                        ),
                        EditorialMetricItem(
                            label = "Missed Today",
                            value = "$missedToday",
                            tone = if (missedToday > 0) MetricTone.DANGER else MetricTone.DEFAULT,
                        ),
                    ),
                )

                HorizontalDivider(color = Color.White.copy(alpha = 0.15f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        when {
                            missedToday > 0 -> {
                                Icon(DawaIcons.AlertTriangle, contentDescription = null, tint = Color(0xFFFDA4AF), modifier = Modifier.size(14.dp))
                                Text(
                                    text = "$missedToday dose${if (missedToday > 1) "s" else ""} recorded as missed today",
                                    style = typo.caption.copy(fontSize = 12.5.sp, color = Color.White.copy(alpha = 0.88f)),
                                )
                            }
                            isComplete -> {
                                Icon(DawaIcons.CheckPlain, contentDescription = null, tint = Color(0xFF6EE7B7), modifier = Modifier.size(14.dp))
                                Text(
                                    text = "All scheduled doses logged for today. Outstanding consistency.",
                                    style = typo.caption.copy(fontSize = 12.5.sp, color = Color(0xFFD1FAE5)),
                                )
                            }
                            else -> {
                                Icon(DawaIcons.Clock, contentDescription = null, tint = Color(0xFF7DD3FC), modifier = Modifier.size(14.dp))
                                Text(
                                    text = if (totalCount == 0) {
                                        "Add medication reminders to track daily doses & smart shift alerts"
                                    } else {
                                        "$enabledCount active reminder${if (enabledCount != 1) "s" else ""} running for ${activePatient?.name ?: "you"}"
                                    },
                                    style = typo.caption.copy(fontSize = 12.5.sp, color = Color.White.copy(alpha = 0.82f)),
                                )
                            }
                        }
                    }

                    EditorialIconActionButton(
                        icon = DawaIcons.Plus,
                        contentDescription = "New Reminder",
                        onClick = onAddReminder,
                        size = 42.dp,
                        iconSize = 19.dp,
                        containerColor = Color.White.copy(alpha = 0.18f),
                        contentColor = Color.White,
                        borderColor = Color.White.copy(alpha = 0.28f),
                    )
                }
            }
        }

        }

        // Active Profile Switcher Pill (RemindersPage.tsx lines 403-474)
        item(key = "rem_profile_switcher", contentType = "switcher") {
        Box {
            Surface(
                modifier = Modifier
                    .height(42.dp)
                    .clip(CircleShape)
                    .clickable(enabled = patients.isNotEmpty()) { profileMenuOpen = true },
                shape = CircleShape,
                color = palette.card,
                border = BorderStroke(1.dp, palette.border.copy(alpha = 0.85f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 15.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(palette.primary.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(DawaIcons.User, contentDescription = null, tint = palette.primary, modifier = Modifier.size(11.dp))
                    }
                    Text(
                        text = "VIEWING:",
                        style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = palette.mutedForeground),
                        maxLines = 1,
                        softWrap = false,
                    )
                    Text(
                        text = activeProfileLabel,
                        style = typo.caption.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = palette.foreground),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (patients.isNotEmpty()) {
                        Icon(
                            imageVector = DawaIcons.ChevronDown,
                            contentDescription = null,
                            tint = palette.mutedForeground,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
            }

            DropdownMenu(
                expanded = profileMenuOpen,
                onDismissRequest = { profileMenuOpen = false },
            ) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "Self (You)",
                            fontSize = 13.sp,
                            color = if (prefs.selectedPatientId == null) palette.primary else palette.foreground,
                        )
                    },
                    leadingIcon = {
                        Icon(DawaIcons.User, contentDescription = null, tint = palette.primary, modifier = Modifier.size(15.dp))
                    },
                    onClick = {
                        profileMenuOpen = false
                        scope.launch { repository.setSelectedPatient(null) }
                    },
                )
                patients.forEach { p ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = if (!p.relation.isNullOrBlank()) "${p.name} (${p.relation})" else p.name,
                                fontSize = 13.sp,
                                color = if (prefs.selectedPatientId == p.id) palette.primary else palette.foreground,
                            )
                        },
                        leadingIcon = {
                            Icon(DawaIcons.User, contentDescription = null, modifier = Modifier.size(15.dp))
                        },
                        onClick = {
                            profileMenuOpen = false
                            scope.launch { repository.setSelectedPatient(p.id) }
                        },
                    )
                }
            }
        }

        }

        // Offline Mode Banner (RemindersPage.tsx lines 478-509)
        if (!isOnline || pendingOps > 0) {
            item(key = "rem_offline_banner", contentType = "banner") {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFFF59E0B).copy(alpha = 0.10f),
                border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.26f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFFF59E0B).copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(DawaIcons.WifiOff, contentDescription = null, tint = amber, modifier = Modifier.size(15.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (!isOnline) "Offline mode" else "Syncing queued changes",
                            style = typo.caption.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = amber),
                        )
                        Text(
                            text = if (pendingOps > 0) {
                                "$pendingOps change${if (pendingOps != 1) "s" else ""} will sync automatically when online"
                            } else {
                                "Authoritative alarms fire offline; edits sync when you reconnect"
                            },
                            style = typo.caption.copy(fontSize = 11.sp, color = amber.copy(alpha = 0.85f)),
                        )
                    }
                    if (pendingOps > 0) {
                        Surface(shape = CircleShape, color = Color(0xFFF59E0B).copy(alpha = 0.20f)) {
                            Text(
                                text = "$pendingOps PENDING",
                                style = typo.monoEyebrow.copy(fontSize = 9.sp, color = amber),
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }
            }
        }

        // Color-Tinted Interactive Status Bento Grid (RemindersPage.tsx lines 512-606)
        item(key = "rem_status_bento", contentType = "status_bento") {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                StatusFilterBentoTile(
                    label = "Total",
                    count = totalCount,
                    tint = indigo,
                    selected = statusFilter == "all",
                    showDot = false,
                    onClick = { toggleStatus("all") },
                    modifier = Modifier.weight(1f),
                )
                StatusFilterBentoTile(
                    label = "Active",
                    count = enabledCount,
                    tint = sky,
                    selected = statusFilter == "active",
                    showDot = true,
                    onClick = { toggleStatus("active") },
                    modifier = Modifier.weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                StatusFilterBentoTile(
                    label = "Taken",
                    count = takenToday,
                    tint = emerald,
                    selected = statusFilter == "taken",
                    showDot = true,
                    onClick = { toggleStatus("taken") },
                    modifier = Modifier.weight(1f),
                )
                StatusFilterBentoTile(
                    label = "Skipped",
                    count = skippedToday,
                    tint = amber,
                    selected = statusFilter == "skipped",
                    showDot = true,
                    onClick = { toggleStatus("skipped") },
                    modifier = Modifier.weight(1f),
                )
                StatusFilterBentoTile(
                    label = "Missed",
                    count = missedToday,
                    tint = rose,
                    selected = statusFilter == "missed",
                    showDot = true,
                    onClick = { toggleStatus("missed") },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        }

        // Search Bar & Filter Chips (shown when reminders exist)
        if (reminders.isNotEmpty()) {
            item(key = "rem_search_filter", contentType = "controls") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            DawaSearchPillBar(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = "Search reminders by medicine, dose, or time...",
            )

            val reminderFilterOptions = remember(totalCount, enabledCount, takenToday, skippedToday, missedToday, pausedCount) {
                listOf(
                    DropdownOption("all", "All Reminders", count = totalCount),
                    DropdownOption("active", "Active", count = enabledCount, dotColor = sky),
                    DropdownOption("taken", "Taken Today", count = takenToday, dotColor = emerald),
                    DropdownOption("skipped", "Skipped", count = skippedToday, dotColor = amber),
                    DropdownOption("missed", "Missed", count = missedToday, dotColor = rose),
                    DropdownOption("paused", "Paused", count = pausedCount, dotColor = palette.mutedForeground),
                )
            }
            EditorialFilterDropdown(
                options = reminderFilterOptions,
                selected = statusFilter,
                onSelect = { statusFilter = it },
                prefixLabel = "Filter",
                leadingIcon = DawaIcons.Sliders,
                modifier = Modifier.fillMaxWidth(),
            )
            }
            }
        }

        // Reminder List or Empty States
        if (reminders.isEmpty()) {
            item(key = "rem_empty", contentType = "empty") {
            // Editorial Empty State with Interactive Isometric Hairline Alarm Figure
            EditorialCard(contentPadding = PaddingValues(24.dp)) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    InteractiveHairlineFigure(
                        kind = HairlineFigureKind.ALARM_BELL,
                        size = 98.dp,
                        accentColor = palette.primary,
                    )

                    Text(
                        text = buildAnnotatedString {
                            append("No reminders ")
                            withStyle(
                                SpanStyle(
                                    fontFamily = typo.serifAccent.fontFamily,
                                    fontStyle = typo.serifAccent.fontStyle,
                                    fontWeight = FontWeight.Normal,
                                    color = palette.mutedForeground,
                                )
                            ) {
                                append("scheduled.")
                            }
                        },
                        style = typo.displayMedium.copy(fontSize = 24.sp, color = palette.foreground),
                    )

                    Text(
                        text = "Add your first medicine reminder to stay on schedule with native offline alarms, dose logging, and intelligent interval shifting.",
                        style = typo.caption.copy(
                            fontSize = 13.5.sp,
                            lineHeight = 20.sp,
                            color = palette.mutedForeground,
                        ),
                        textAlign = TextAlign.Center,
                    )

                    Surface(
                        modifier = Modifier
                            .height(44.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onAddReminder),
                        shape = CircleShape,
                        color = palette.primary,
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 18.dp, end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Add First Reminder",
                                style = typo.body.copy(fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = Color.White),
                            )
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color.White),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(DawaIcons.Plus, contentDescription = null, tint = palette.primary, modifier = Modifier.size(14.dp))
                            }
                        }
                    }

                    HorizontalDivider(color = palette.border.copy(alpha = 0.6f))

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        EmptyFeatureHighlightRow(
                            icon = DawaIcons.Clock,
                            tint = indigo,
                            title = "Smart Intervals",
                            body = "Automatically adjusts follow-up doses when taken late.",
                        )
                        EmptyFeatureHighlightRow(
                            icon = DawaIcons.Bell,
                            tint = sky,
                            title = "Native Alerts",
                            body = "Fires authoritative device alarms even when offline.",
                        )
                        EmptyFeatureHighlightRow(
                            icon = DawaIcons.User,
                            tint = emerald,
                            title = "Family Care",
                            body = "Track prescriptions for dependents and loved ones.",
                        )
                    }
                }
            }
            }
        } else if (filtered.isEmpty()) {
            item(key = "rem_no_match", contentType = "empty") {
            EditorialCard(contentPadding = PaddingValues(vertical = 36.dp, horizontal = 24.dp)) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(DawaIcons.Search, contentDescription = null, tint = palette.mutedForeground.copy(alpha = 0.5f), modifier = Modifier.size(24.dp))
                    Text("No matching reminders", style = typo.body.copy(fontWeight = FontWeight.Bold))
                    Text(
                        text = if (searchQuery.isNotBlank()) {
                            "No reminders matching \"$searchQuery\" in $statusFilter filter."
                        } else {
                            "No reminders in the selected \"$statusFilter\" filter."
                        },
                        style = typo.caption.copy(color = palette.mutedForeground),
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = "Reset Filters",
                        style = typo.caption.copy(color = palette.primary, fontWeight = FontWeight.SemiBold),
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .clickable {
                                searchQuery = ""
                                statusFilter = "all"
                            },
                    )
                }
            }
            }
        } else {
            items(
                items = filtered,
                key = { it.id },
                contentType = { "reminder_card" },
            ) { rem ->
                ReminderCardItem(
                    reminder = rem,
                    doseLogs = doseLogs,
                    todayPrefix = todayPrefix,
                    onToggle = { enabled ->
                        scope.launch { repository.updateReminder(rem.copy(enabled = enabled)) }
                    },
                    onLogAction = { action, slotIso ->
                        scope.launch {
                            repository.logDose(
                                reminderId = rem.id,
                                medicineName = rem.medicineName,
                                dose = rem.dose,
                                scheduledTime = slotIso,
                                action = action,
                                patientId = rem.patientId,
                            )
                        }
                    },
                    onSnooze = {
                        scope.launch {
                            repository.snoozeReminder(rem, rem.snoozeMinutes ?: prefs.defaultSnoozeMinutes)
                        }
                    },
                    onUndoLog = { logId ->
                        scope.launch { repository.deleteDoseLog(logId) }
                    },
                    onTakeLate = { missedLogId, slotIso ->
                        scope.launch { repository.recoverMissedDose(rem, missedLogId, slotIso) }
                    },
                    onEdit = { onEditReminder(rem.id) },
                    onDelete = { deleteTarget = rem },
                )
            }
        }

        // Background Notification Hint Banner (RemindersPage.tsx lines 1109-1123)
        if (reminders.isNotEmpty()) {
            item(key = "rem_hint_banner", contentType = "banner") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = violet.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, violet.copy(alpha = 0.22f)),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(violet.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(DawaIcons.Bell, contentDescription = null, tint = violet, modifier = Modifier.size(16.dp))
                    }
                    Text(
                        text = "Reminders automatically fire as native notifications with custom sound when your scheduled dose is due, even when offline or locked.",
                        style = typo.caption.copy(fontSize = 12.sp, lineHeight = 17.5.sp, color = palette.mutedForeground),
                    )
                }
            }
            }
        }
    }
}

@Composable
private fun StatusFilterBentoTile(
    label: String,
    count: Int,
    tint: Color,
    selected: Boolean,
    showDot: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = palette.card,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) tint.copy(alpha = 0.65f) else tint.copy(alpha = 0.26f),
        ),
    ) {
        Box(
            modifier = Modifier
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            tint.copy(alpha = if (selected) 0.14f else 0.07f),
                            Color.Transparent,
                        )
                    )
                )
                .padding(vertical = 14.dp, horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "$count",
                    style = typo.metricNumeral.copy(
                        fontSize = 25.sp,
                        lineHeight = 26.sp,
                        fontWeight = FontWeight.Light,
                        color = tint,
                    ),
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (showDot) {
                        Box(
                            modifier = Modifier
                                .size(5.5.dp)
                                .clip(CircleShape)
                                .background(tint),
                        )
                    }
                    Text(
                        text = label.uppercase(),
                        style = typo.monoEyebrow.copy(
                            fontSize = 9.5.sp,
                            color = tint.copy(alpha = 0.85f),
                        ),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyFeatureHighlightRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    body: String,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = tint.copy(alpha = 0.06f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.20f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(13.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
                Text(
                    text = title,
                    style = typo.caption.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = palette.foreground),
                )
            }
            Text(
                text = body,
                style = typo.caption.copy(fontSize = 11.5.sp, color = palette.mutedForeground),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReminderCardItem(
    reminder: Reminder,
    doseLogs: List<DoseLog>,
    todayPrefix: String,
    onToggle: (Boolean) -> Unit,
    onLogAction: (action: String, scheduledIso: String) -> Unit,
    onSnooze: () -> Unit = {},
    onUndoLog: (String) -> Unit = {},
    onTakeLate: (String, String) -> Unit = { _, _ -> },
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val accent = medicineAccentForKey(reminder.color)
    val iconVec = medicineIconForKey(reminder.icon)
    val emerald = if (palette.isDark) Color(0xFF34D399) else Color(0xFF059669)
    val amber = if (palette.isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
    val rose = if (palette.isDark) Color(0xFFFB7185) else Color(0xFFE11D48)
    val sky = if (palette.isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)

    val baseTimes = remember(reminder.time) { ScheduleLogic.parseReminderTimes(reminder.time) }
    val todayLogs = remember(doseLogs, reminder.id, todayPrefix) {
        doseLogs.filter {
            it.reminderId == reminder.id &&
                isSameLocalDay(it.scheduledTime.ifBlank { it.actionTime }, todayPrefix)
        }
    }

    val shiftInfo = remember(reminder, doseLogs, baseTimes) {
        computeDisplayTimesAndShift(reminder, baseTimes, doseLogs)
    }

    val repeatText = remember(reminder) {
        when (reminder.repeatSchedule) {
            "daily" -> "Every day"
            "once" -> "One time"
            "interval" -> "Every ${reminder.intervalDays ?: 2} days"
            "cyclic" -> "${reminder.cycleOnDays ?: 21}d on / ${reminder.cycleOffDays ?: 7}d off"
            "as_needed" -> {
                val cap = reminder.prnMaxDailyDoses?.let { " · max $it/day" }.orEmpty()
                "As needed (PRN)$cap"
            }
            "weekly", "custom" -> {
                val base = if (baseTimes.size > 1) "${baseTimes.size} times a day" else "Custom"
                val daysStr = reminder.repeatDays?.sorted()?.joinToString(" · ") { DAY_LABELS.getOrElse(it) { "" } }
                if (!daysStr.isNullOrBlank()) "$base ($daysStr)" else base
            }
            else -> reminder.repeatSchedule
        }
    }
    val prnStatus = remember(reminder, doseLogs) {
        if (reminder.repeatSchedule == "as_needed") ScheduleLogic.evaluatePrnStatus(reminder, doseLogs) else null
    }
    val mealLabel = when (reminder.mealTiming) {
        "before_meal" -> "Before meal"
        "with_meal" -> "With meal"
        "after_meal" -> "After meal"
        "empty_stomach" -> "Empty stomach"
        else -> null
    }

    var menuOpen by remember { mutableStateOf(false) }

    val accentBarColor = if (reminder.enabled) accent else palette.mutedForeground.copy(alpha = 0.3f)

    EditorialCard(
        modifier = Modifier.graphicsLayer { alpha = if (reminder.enabled) 1f else 0.65f },
        cornerRadius = 22.dp,
        borderColor = if (reminder.enabled) accent.copy(alpha = 0.28f) else palette.border.copy(alpha = 0.6f),
        contentPadding = PaddingValues(0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    val barW = 4.dp.toPx()
                    val insetY = 14.dp.toPx()
                    val barH = (size.height - insetY * 2f).coerceAtLeast(0f)
                    drawRoundRect(
                        color = accentBarColor,
                        topLeft = Offset(0f, insetY),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(barW, barW),
                    )
                }
                .padding(start = 20.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (reminder.enabled) {
                                    Brush.linearGradient(listOf(accent, accent.copy(alpha = 0.78f)))
                                } else {
                                    Brush.linearGradient(listOf(palette.muted, palette.muted))
                                }
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = iconVec,
                            contentDescription = null,
                            tint = if (reminder.enabled) Color.White else palette.mutedForeground,
                            modifier = Modifier.size(21.dp),
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = reminder.medicineName,
                                style = typo.body.copy(
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.foreground,
                                ),
                            )
                            if (reminder.dose.isNotBlank()) {
                                Surface(
                                    shape = CircleShape,
                                    color = accent.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
                                ) {
                                    Text(
                                        text = reminder.dose,
                                        style = typo.caption.copy(
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = accent,
                                        ),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            if (!reminder.patientName.isNullOrBlank()) {
                                Surface(
                                    shape = CircleShape,
                                    color = palette.primary.copy(alpha = 0.10f),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Icon(DawaIcons.User, contentDescription = null, tint = palette.primary, modifier = Modifier.size(9.dp))
                                        Text(
                                            text = "FOR: ${reminder.patientName.uppercase()}",
                                            style = typo.monoEyebrow.copy(fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = palette.primary),
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }

                        // Schedule timing & shift offset
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(DawaIcons.Clock, contentDescription = null, tint = palette.primary, modifier = Modifier.size(11.dp))
                                Text(
                                    text = shiftInfo.first.joinToString(", "),
                                    style = typo.caption.copy(
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.foreground.copy(alpha = 0.85f),
                                    ),
                                )
                            }
                            if (shiftInfo.second != 0) {
                                val off = shiftInfo.second
                                val offColor = if (off > 0) amber else sky
                                Surface(
                                    shape = CircleShape,
                                    color = offColor.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, offColor.copy(alpha = 0.30f)),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Icon(DawaIcons.RefreshCw, contentDescription = null, tint = offColor, modifier = Modifier.size(8.dp))
                                        Text(
                                            text = "${if (off > 0) "+" else ""}${off}M",
                                            style = typo.monoEyebrow.copy(fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = offColor),
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }
                            }
                            Text("·", style = typo.caption.copy(color = palette.mutedForeground.copy(alpha = 0.5f)))
                            Text(
                                text = repeatText,
                                style = typo.caption.copy(fontSize = 11.5.sp, color = palette.mutedForeground),
                            )
                        }
                    }

                    // Toggle & 3-Dots
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Switch(
                            checked = reminder.enabled,
                            onCheckedChange = onToggle,
                        )
                        Box {
                            Surface(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .clickable { menuOpen = true },
                                shape = CircleShape,
                                color = Color.Transparent,
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(DawaIcons.MoreVertical, contentDescription = "More options", tint = palette.mutedForeground, modifier = Modifier.size(18.dp))
                                }
                            }

                            DropdownMenu(
                                expanded = menuOpen,
                                onDismissRequest = { menuOpen = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Edit Schedule", fontSize = 13.sp, fontWeight = FontWeight.SemiBold) },
                                    leadingIcon = {
                                        Icon(DawaIcons.Edit, contentDescription = null, tint = palette.primary, modifier = Modifier.size(15.dp))
                                    },
                                    onClick = {
                                        menuOpen = false
                                        onEdit()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Mark Dose Taken", fontSize = 13.sp, color = emerald) },
                                    leadingIcon = {
                                        Icon(DawaIcons.CheckPlain, contentDescription = null, tint = emerald, modifier = Modifier.size(15.dp))
                                    },
                                    onClick = {
                                        menuOpen = false
                                        val nextPendingIso = baseTimes.indices
                                            .firstOrNull { matchSlotLog(baseTimes, it, todayLogs) == null }
                                            ?.let { todaySlotIso(baseTimes[it]) }
                                            ?: ScheduleLogic.nowIso()
                                        onLogAction("taken", nextPendingIso)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Skip Dose Today", fontSize = 13.sp, color = amber) },
                                    leadingIcon = {
                                        Icon(DawaIcons.ClosePlain, contentDescription = null, tint = amber, modifier = Modifier.size(15.dp))
                                    },
                                    onClick = {
                                        menuOpen = false
                                        val nextPendingIso = baseTimes.indices
                                            .firstOrNull { matchSlotLog(baseTimes, it, todayLogs) == null }
                                            ?.let { todaySlotIso(baseTimes[it]) }
                                            ?: ScheduleLogic.nowIso()
                                        onLogAction("skipped", nextPendingIso)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(if (reminder.enabled) "Pause Schedule" else "Resume Schedule", fontSize = 13.sp) },
                                    leadingIcon = {
                                        Icon(DawaIcons.RefreshCw, contentDescription = null, modifier = Modifier.size(15.dp))
                                    },
                                    onClick = {
                                        menuOpen = false
                                        onToggle(!reminder.enabled)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Delete", fontSize = 13.sp, color = palette.destructive) },
                                    leadingIcon = {
                                        Icon(DawaIcons.Trash2, contentDescription = null, tint = palette.destructive, modifier = Modifier.size(15.dp))
                                    },
                                    onClick = {
                                        menuOpen = false
                                        onDelete()
                                    },
                                )
                            }
                        }
                    }
                }

                // Regimen Metadata Chips (Meal Timing, Course End, Snooze)
                if (mealLabel != null || !reminder.endDate.isNullOrBlank() || reminder.snoozeMinutes != null) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (mealLabel != null) {
                            Surface(
                                shape = CircleShape,
                                color = sky.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, sky.copy(alpha = 0.25f)),
                            ) {
                                Text(
                                    text = mealLabel,
                                    style = typo.caption.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium, color = sky),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                        if (!reminder.endDate.isNullOrBlank()) {
                            Surface(
                                shape = CircleShape,
                                color = amber.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, amber.copy(alpha = 0.25f)),
                            ) {
                                Text(
                                    text = "Ends ${reminder.endDate}",
                                    style = typo.caption.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium, color = amber),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                        if (reminder.snoozeMinutes != null) {
                            Surface(
                                shape = CircleShape,
                                color = palette.secondary,
                                border = BorderStroke(1.dp, palette.border.copy(alpha = 0.6f)),
                            ) {
                                Text(
                                    text = "Snooze ${reminder.snoozeMinutes}m",
                                    style = typo.caption.copy(fontSize = 10.sp, color = palette.mutedForeground),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                }

                // PRN ("As Needed") Logging Control OR Per-Slot Dose Pills with Snooze / Take Late / Undo
                if (reminder.repeatSchedule == "as_needed" && prnStatus != null) {
                    val cooldownMins = prnStatus.nextAllowedAtMillis?.let {
                        ((it - System.currentTimeMillis()) / 60_000L).coerceAtLeast(1L)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = buildString {
                                append("${prnStatus.dosesTakenToday}")
                                if (prnStatus.maxDailyDoses != null) append("/${prnStatus.maxDailyDoses}")
                                append(" taken today")
                                if (cooldownMins != null) append(" · next in ${cooldownMins}m")
                            },
                            style = typo.caption.copy(fontSize = 11.5.sp, color = palette.mutedForeground),
                        )
                        Surface(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(enabled = reminder.enabled && prnStatus.canTakeNow) {
                                    onLogAction("taken", ScheduleLogic.nowIso())
                                },
                            shape = CircleShape,
                            color = if (prnStatus.canTakeNow && reminder.enabled) emerald else palette.muted,
                        ) {
                            Text(
                                text = if (prnStatus.canTakeNow) "Log PRN Dose" else "Limit / Cooldown",
                                style = typo.caption.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (prnStatus.canTakeNow && reminder.enabled) Color.White else palette.mutedForeground,
                                ),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            )
                        }
                    }
                } else if (baseTimes.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        baseTimes.forEachIndexed { idx, slotTime ->
                            val matchedLog = matchSlotLog(baseTimes, idx, todayLogs)
                            val act = matchedLog?.action
                            val (pillColor, pillIcon, pillText) = when (act) {
                                "taken" -> Triple(
                                    emerald,
                                    DawaIcons.CheckPlain,
                                    if (baseTimes.size == 1) "Taken today" else "$slotTime Taken",
                                )
                                "skipped" -> Triple(
                                    amber,
                                    DawaIcons.ClosePlain,
                                    if (baseTimes.size == 1) "Skipped today" else "$slotTime Skipped",
                                )
                                "missed" -> Triple(
                                    rose,
                                    DawaIcons.AlertTriangle,
                                    if (baseTimes.size == 1) "Missed today" else "$slotTime Missed",
                                )
                                "snoozed" -> Triple(
                                    sky,
                                    DawaIcons.Clock,
                                    "$slotTime Snoozed",
                                )
                                else -> Triple(
                                    palette.mutedForeground,
                                    DawaIcons.Clock,
                                    "$slotTime Pending · Tap to Take",
                                )
                            }

                            Surface(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable(enabled = (act == null || act == "snoozed") && reminder.enabled) {
                                        onLogAction("taken", todaySlotIso(slotTime))
                                    },
                                shape = CircleShape,
                                color = if (act != null) pillColor.copy(alpha = 0.14f) else palette.muted,
                                border = BorderStroke(
                                    1.dp,
                                    if (act != null) pillColor.copy(alpha = 0.30f) else palette.border.copy(alpha = 0.65f),
                                ),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (act == "taken" || act == null) {
                                        SpringDoseCheckbox(
                                            checked = act == "taken",
                                            onCheckedChange = null,
                                            size = 17.dp,
                                            accentColor = emerald,
                                        )
                                    } else {
                                        Icon(pillIcon, contentDescription = null, tint = pillColor, modifier = Modifier.size(12.dp))
                                    }
                                    Text(
                                        text = pillText,
                                        style = typo.caption.copy(
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = pillColor,
                                        ),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }

                            if (act == "missed" && matchedLog != null && reminder.enabled) {
                                Surface(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable { onTakeLate(matchedLog.id, todaySlotIso(slotTime)) },
                                    shape = CircleShape,
                                    color = palette.primary,
                                ) {
                                    Text(
                                        text = "Take Late",
                                        style = typo.caption.copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = Color.White),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    )
                                }
                            } else if (act in listOf("taken", "skipped") && matchedLog != null) {
                                Surface(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable { onUndoLog(matchedLog.id) },
                                    shape = CircleShape,
                                    color = palette.secondary,
                                    border = BorderStroke(1.dp, palette.border.copy(alpha = 0.7f)),
                                ) {
                                    Text(
                                        text = "Undo",
                                        style = typo.caption.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Medium, color = palette.mutedForeground),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    )
                                }
                            } else if (act == null && reminder.enabled) {
                                Surface(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable { onSnooze() },
                                    shape = CircleShape,
                                    color = sky.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, sky.copy(alpha = 0.30f)),
                                ) {
                                    Text(
                                        text = "Snooze",
                                        style = typo.caption.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Medium, color = sky),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                if (!reminder.notes.isNullOrBlank()) {
                    Text(
                        text = reminder.notes,
                        style = typo.caption.copy(fontSize = 12.sp, color = palette.mutedForeground),
                    )
                }
        }
    }
}

private fun isSameLocalDay(iso: String?, todayPrefix: String): Boolean {
    val d = ScheduleLogic.parseIsoToDate(iso) ?: return false
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(d) == todayPrefix
}

private fun todaySlotIso(hhMm: String): String {
    val parts = hhMm.split(":")
    val h = parts.getOrNull(0)?.toIntOrNull() ?: 8
    val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
    val cal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, h)
        set(Calendar.MINUTE, m)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
        timeZone = java.util.TimeZone.getTimeZone("UTC")
    }.format(cal.time)
}

private fun timeStrToMins(t: String): Int {
    val parts = t.split(":")
    val h = parts.getOrNull(0)?.toIntOrNull() ?: 0
    val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
    return h * 60 + m
}

private fun circularDiffMins(a: Int, b: Int): Int {
    val d = abs(a - b)
    return if (d > 720) 1440 - d else d
}

private fun matchSlotLog(baseTimes: List<String>, slotIdx: Int, todayLogs: List<DoseLog>): DoseLog? {
    if (todayLogs.isEmpty()) return null
    val prioritized = todayLogs.sortedWith(
        compareByDescending<DoseLog> { if (it.action in listOf("taken", "skipped", "missed")) 1 else 0 }
            .thenByDescending { ScheduleLogic.parseIsoToDate(it.actionTime)?.time ?: 0L }
    )
    if (baseTimes.size <= 1) {
        return prioritized.firstOrNull()
    }
    val slotTime = baseTimes[slotIdx]
    val slotMins = ScheduleLogic.timeStrToMinutes(slotTime)
    return prioritized.firstOrNull { log ->
        val rawSch = log.scheduledTime.trim()
        val logMins = if (rawSch.matches(Regex("^\\d{1,2}:\\d{2}$"))) {
            ScheduleLogic.timeStrToMinutes(rawSch)
        } else {
            val dt = ScheduleLogic.parseIsoToDate(rawSch.ifBlank { log.actionTime }) ?: return@firstOrNull false
            val cal = Calendar.getInstance().apply { time = dt }
            cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        }
        val thisDiff = ScheduleLogic.getCircularDiffMinutes(slotMins, logMins)
        baseTimes.indices.all { otherIdx ->
            otherIdx == slotIdx || thisDiff <= ScheduleLogic.getCircularDiffMinutes(ScheduleLogic.timeStrToMinutes(baseTimes[otherIdx]), logMins)
        }
    }
}

private fun computeDisplayTimesAndShift(
    reminder: Reminder,
    baseTimes: List<String>,
    doseLogs: List<DoseLog>,
): Pair<List<String>, Int> {
    if (baseTimes.isEmpty()) return emptyList<String>() to 0
    val now = Date()
    val todayCal = Calendar.getInstance().apply { time = now }
    val offsetMinutes = ScheduleLogic.computeShiftOffset(reminder, doseLogs, now)

    val todayTakenLog = doseLogs
        .filter { l ->
            if (l.reminderId != reminder.id || l.action != "taken") return@filter false
            val actDate = ScheduleLogic.parseIsoToDate(l.actionTime) ?: return@filter false
            val actCal = Calendar.getInstance().apply { time = actDate }
            actCal.get(Calendar.ERA) == todayCal.get(Calendar.ERA) &&
                actCal.get(Calendar.YEAR) == todayCal.get(Calendar.YEAR) &&
                actCal.get(Calendar.DAY_OF_YEAR) == todayCal.get(Calendar.DAY_OF_YEAR)
        }
        .maxByOrNull { ScheduleLogic.parseIsoToDate(it.actionTime)?.time ?: 0L }
        ?: return baseTimes to 0

    val schDate = ScheduleLogic.parseIsoToDate(todayTakenLog.scheduledTime.ifBlank { todayTakenLog.actionTime })
        ?: return baseTimes to 0
    val actDate = ScheduleLogic.parseIsoToDate(todayTakenLog.actionTime) ?: return baseTimes to 0
    val takenSlotIndex = ScheduleLogic.findSlotIndexForTime(baseTimes, schDate)
    if (takenSlotIndex == -1) return baseTimes to 0

    val actCal = Calendar.getInstance().apply { time = actDate }
    val actMins = actCal.get(Calendar.HOUR_OF_DAY) * 60 + actCal.get(Calendar.MINUTE)

    val displayTimes = baseTimes.mapIndexed { idx, t ->
        if (idx > takenSlotIndex) {
            var cumulativeInterval = 0
            for (s in takenSlotIndex until idx) {
                cumulativeInterval += ScheduleLogic.getInterSlotInterval(baseTimes, s, s + 1)
            }
            ScheduleLogic.minutesToTimeStr(actMins + cumulativeInterval)
        } else {
            t
        }
    }

    val effectiveOffset = if (offsetMinutes != 0) offsetMinutes else 0
    return displayTimes to effectiveOffset
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddReminderScreen(
    repository: DawaRepository,
    searchEngine: NativeSearchEngine,
    editId: String? = null,
    prefillMedicineName: String? = null,
    prefillDose: String? = null,
    prefillTimes: String? = null,
    onBack: () -> Unit,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val allReminders by repository.reminders.collectAsStateWithLifecycle()
    val scopedMedicines by repository.scopedMedicines.collectAsStateWithLifecycle()
    val patients by repository.patients.collectAsStateWithLifecycle()
    val prefs by repository.prefsFlow.collectAsStateWithLifecycle()
    val isOnline by repository.isOnline.collectAsStateWithLifecycle()

    val existing = remember(editId, allReminders) {
        editId?.let { id -> allReminders.find { it.id == id } }
    }
    val isEditing = existing != null

    val targetPatientId = existing?.patientId ?: prefs.selectedPatientId
    val targetPatientName = remember(existing, targetPatientId, patients) {
        existing?.patientName ?: targetPatientId?.let { id -> patients.find { it.id == id }?.name }
    }

    var medicineId by remember(existing) { mutableStateOf(existing?.medicineId) }
    var medicineName by remember(existing, prefillMedicineName) {
        mutableStateOf(existing?.medicineName ?: prefillMedicineName.orEmpty())
    }
    var dose by remember(existing, prefillDose) {
        mutableStateOf(existing?.dose ?: prefillDose.orEmpty())
    }
    var timeSlots by remember(existing, prefillTimes) {
        val parsedPrefill = prefillTimes?.let {
            ScheduleLogic.parseReminderTimes(it).takeIf { list -> list.isNotEmpty() }
        }
        mutableStateOf(
            existing?.time?.let { ScheduleLogic.parseReminderTimes(it).ifEmpty { listOf("08:00") } }
                ?: parsedPrefill
                ?: listOf("08:00")
        )
    }
    var repeatSchedule by remember(existing, prefillTimes) {
        mutableStateOf(
            when {
                existing == null -> if (timeSlots.size > 1) "custom" else "daily"
                existing.repeatSchedule == "daily" && timeSlots.size > 1 -> "custom"
                existing.repeatSchedule in listOf("once", "daily", "weekly", "custom", "interval", "cyclic", "as_needed") -> existing.repeatSchedule
                else -> if (timeSlots.size > 1) "custom" else "daily"
            }
        )
    }
    var selectedDays by remember(existing) {
        mutableStateOf(existing?.repeatDays?.toSet() ?: emptySet())
    }
    var intervalDaysInput by remember(existing) {
        mutableStateOf((existing?.intervalDays ?: 2).toString())
    }
    var cycleOnInput by remember(existing) {
        mutableStateOf((existing?.cycleOnDays ?: 21).toString())
    }
    var cycleOffInput by remember(existing) {
        mutableStateOf((existing?.cycleOffDays ?: 7).toString())
    }
    var cycleStartDate by remember(existing) {
        mutableStateOf(
            existing?.cycleStartDate ?: SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        )
    }
    var startDate by remember(existing) {
        mutableStateOf(existing?.startDate.orEmpty())
    }
    var endDate by remember(existing) {
        mutableStateOf(existing?.endDate.orEmpty())
    }
    var prnMaxDailyInput by remember(existing) {
        mutableStateOf((existing?.prnMaxDailyDoses ?: 4).toString())
    }
    var prnMinIntervalInput by remember(existing) {
        mutableStateOf((existing?.prnMinIntervalHours ?: 4.0).let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() })
    }
    var mealTiming by remember(existing) {
        mutableStateOf(existing?.mealTiming.orEmpty())
    }
    var customChimeId by remember(existing) {
        mutableStateOf(existing?.customChimeId.orEmpty())
    }
    var snoozeMinutesOverride by remember(existing) {
        mutableStateOf(existing?.snoozeMinutes)
    }
    var colorKey by remember(existing) { mutableStateOf(existing?.color ?: "blue") }
    var iconKey by remember(existing) { mutableStateOf(existing?.icon ?: "pill") }
    var notes by remember(existing) { mutableStateOf(existing?.notes.orEmpty()) }

    // Med Vault stock fields
    val linkedMedicine = remember(scopedMedicines, medicineId) {
        medicineId?.let { id -> scopedMedicines.find { it.id == id } }
    }
    var isEditingStock by remember { mutableStateOf(false) }
    var stockQty by remember(linkedMedicine) {
        mutableStateOf(linkedMedicine?.currentQuantity?.toInt()?.toString().orEmpty())
    }
    var stockPerDose by remember(linkedMedicine) {
        mutableStateOf((linkedMedicine?.dosagePerDose ?: 1.0).toString())
    }
    var stockUnit by remember(linkedMedicine) {
        mutableStateOf(linkedMedicine?.unit ?: "tablets")
    }
    var stockTotal by remember(linkedMedicine) {
        mutableStateOf(linkedMedicine?.totalQuantity?.toInt()?.toString().orEmpty())
    }

    // Auto-link prefilled medicine name to cabinet if found
    LaunchedEffect(scopedMedicines, prefillMedicineName) {
        if (!isEditing && medicineId == null && !prefillMedicineName.isNullOrBlank()) {
            val matched = scopedMedicines.firstOrNull {
                it.name.equals(prefillMedicineName.trim(), ignoreCase = true)
            }
            if (matched != null) {
                medicineId = matched.id
                if (dose.isBlank() && matched.dosage.isNotBlank()) dose = matched.dosage
                matched.color?.let { colorKey = it }
                matched.icon?.let { iconKey = it }
                val freqRaw = matched.frequencyPerDay
                if (prefillTimes.isNullOrBlank() && freqRaw != null && freqRaw > 0.0) {
                    val freq = freqRaw.roundToInt().coerceIn(1, 6)
                    if (freq > 1) {
                        repeatSchedule = "custom"
                        timeSlots = ScheduleLogic.distributeScheduleTimes(timeSlots.firstOrNull() ?: "08:00", freq)
                    } else {
                        repeatSchedule = "daily"
                        timeSlots = listOf(timeSlots.firstOrNull() ?: "08:00")
                    }
                }
            }
        }
    }

    var fuzzyHits by remember { mutableStateOf<List<FuzzySearchHit>>(emptyList()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(medicineName) {
        fuzzyHits = if (medicineName.trim().length >= 2) {
            searchEngine.fuzzySearch(medicineName, limit = 5)
        } else {
            emptyList()
        }
    }

    val hasOverlap = remember(timeSlots, editId, targetPatientId, allReminders) {
        ScheduleLogic.hasOverlapConflict(timeSlots, editId, targetPatientId, allReminders)
    }

    val parsedStockQty = stockQty.toDoubleOrNull()
    val parsedStockTotal = stockTotal.toDoubleOrNull()
    val parsedStockPerDose = (stockPerDose.toDoubleOrNull() ?: 1.0).coerceAtLeast(0.1)
    val isStockOverCapacity = parsedStockQty != null && parsedStockTotal != null && parsedStockTotal > 0.0 && parsedStockQty > parsedStockTotal

    val activeAccent = medicineAccentForKey(colorKey)
    val activeIcon = medicineIconForKey(iconKey)
    val teal = if (palette.isDark) Color(0xFF2DD4BF) else Color(0xFF0D9488)
    val amber = if (palette.isDark) Color(0xFFFBBF24) else Color(0xFFD97706)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // Top Back + Offline Indicator Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            EditorialIconActionButton(
                icon = DawaIcons.ArrowLeft,
                contentDescription = "Back",
                onClick = onBack,
                size = 42.dp,
                iconSize = 18.dp,
            )

            if (!isOnline) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xFFF59E0B).copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.30f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(DawaIcons.WifiOff, contentDescription = null, tint = amber, modifier = Modifier.size(11.dp))
                        Text(
                            text = "Saving Locally",
                            style = typo.caption.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = amber),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }

        // Patient Context Banner
        if (!targetPatientName.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = palette.primary.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.24f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(palette.primary.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(DawaIcons.User, contentDescription = null, tint = palette.primary, modifier = Modifier.size(16.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("SCHEDULING FOR", style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = palette.primary))
                        Text(targetPatientName, style = typo.body.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium))
                    }
                    Surface(
                        shape = CircleShape,
                        color = palette.primary.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.20f)),
                    ) {
                        Text(
                            text = "FAMILY HUB",
                            style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = palette.primary),
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }

        // 01 / Schedule Studio Editorial Header + Color-Reactive Live Schedule Preview
        EditorialCard(contentPadding = PaddingValues(22.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                EditorialEyebrow(
                    index = "01",
                    label = if (isEditing) "Schedule Studio · Edit" else "Schedule Studio · New",
                    dotColor = palette.primary,
                )
                Text(
                    text = buildAnnotatedString {
                        append(if (isEditing) "Edit " else "Add ")
                        withStyle(
                            SpanStyle(
                                fontFamily = typo.serifAccent.fontFamily,
                                fontStyle = typo.serifAccent.fontStyle,
                                fontWeight = FontWeight.Normal,
                                color = palette.mutedForeground,
                            )
                        ) {
                            append("reminder.")
                        }
                    },
                    style = typo.displayLarge.copy(fontSize = 32.sp, lineHeight = 34.sp),
                )
                Text(
                    text = if (!targetPatientName.isNullOrBlank()) {
                        "Setting up a medication schedule for $targetPatientName."
                    } else {
                        "Configure your medication schedule, interval timing, and refill vault tracking with precision."
                    },
                    style = typo.caption.copy(fontSize = 13.5.sp, color = palette.mutedForeground),
                )

                HorizontalDivider(color = palette.border.copy(alpha = 0.65f))

                Text(
                    text = "LIVE SCHEDULE PREVIEW",
                    style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = palette.mutedForeground),
                )

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = palette.card,
                    border = BorderStroke(1.dp, activeAccent.copy(alpha = 0.30f)),
                ) {
                    Box(
                        modifier = Modifier
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(activeAccent.copy(alpha = 0.10f), Color.Transparent)
                                )
                            )
                            .padding(16.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(activeAccent.copy(alpha = 0.15f))
                                    .border(1.dp, activeAccent.copy(alpha = 0.28f), RoundedCornerShape(16.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(activeIcon, contentDescription = null, tint = activeAccent, modifier = Modifier.size(22.dp))
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = medicineName.trim().ifBlank { "Medicine Name" },
                                    style = typo.body.copy(fontSize = 16.5.sp, fontWeight = FontWeight.Medium),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = activeAccent.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, activeAccent.copy(alpha = 0.26f)),
                                    ) {
                                        Text(
                                            text = dose.trim().ifBlank { "Dose" },
                                            style = typo.caption.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = activeAccent),
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp),
                                        )
                                    }
                                    Text(
                                        text = timeSlots.joinToString(" · "),
                                        style = typo.monoEyebrow.copy(fontSize = 11.sp, color = palette.mutedForeground),
                                        modifier = Modifier.padding(top = 3.dp),
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(activeAccent),
                            )
                        }
                    }
                }
            }
        }

        if (errorMsg != null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = palette.destructive.copy(alpha = 0.10f),
                border = BorderStroke(1.dp, palette.destructive.copy(alpha = 0.30f)),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(DawaIcons.AlertTriangle, contentDescription = null, tint = palette.destructive, modifier = Modifier.size(16.dp))
                    Text(errorMsg.orEmpty(), style = typo.caption.copy(color = palette.destructive, fontWeight = FontWeight.Medium))
                }
            }
        }

        // 02 / Medication Details Card
        EditorialCard(contentPadding = PaddingValues(22.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                EditorialEyebrow(index = "02", label = "Medication Details", dotColor = Color(0xFF3B82F6))

                if (scopedMedicines.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "LINK TO INVENTORY (OPTIONAL)",
                            style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = palette.mutedForeground),
                        )
                        val cabinetDropdownOptions = remember(scopedMedicines) {
                            listOf(DropdownOption<String?>(value = null, label = "Manual Entry")) +
                                scopedMedicines.map { med ->
                                    DropdownOption<String?>(
                                        value = med.id,
                                        label = "${med.name}${if (med.dosage.isNotBlank()) " (${med.dosage})" else ""}",
                                        dotColor = medicineAccentForKey(med.color),
                                    )
                                }
                        }
                        EditorialFilterDropdown(
                            options = cabinetDropdownOptions,
                            selected = medicineId,
                            onSelect = { pickedId ->
                                medicineId = pickedId
                                val med = scopedMedicines.firstOrNull { it.id == pickedId }
                                if (med != null) {
                                    medicineName = med.name
                                    if (med.dosage.isNotBlank()) dose = med.dosage
                                    med.color?.let { colorKey = it }
                                    med.icon?.let { iconKey = it }
                                    val freqRaw = med.frequencyPerDay
                                    if (freqRaw != null && freqRaw > 0.0) {
                                        val freq = freqRaw.roundToInt().coerceIn(1, 6)
                                        if (freq > 1) {
                                            repeatSchedule = "custom"
                                            timeSlots = ScheduleLogic.distributeScheduleTimes(timeSlots.firstOrNull() ?: "08:00", freq)
                                        } else {
                                            repeatSchedule = "daily"
                                            timeSlots = listOf(timeSlots.firstOrNull() ?: "08:00")
                                        }
                                    }
                                }
                            },
                            prefixLabel = "Cabinet",
                            leadingIcon = DawaIcons.Pill,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = medicineName,
                        onValueChange = { medicineName = it },
                        label = { Text("Medicine Name *") },
                        placeholder = { Text("e.g. Coartem 80/480mg, Amoxicillin") },
                        singleLine = true,
                        shape = DawaShapes.inputField,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (fuzzyHits.isNotEmpty() && fuzzyHits.none { it.name.equals(medicineName.trim(), ignoreCase = true) }) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            fuzzyHits.forEach { hit ->
                                Surface(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable { medicineName = hit.name },
                                    shape = CircleShape,
                                    color = palette.primary.copy(alpha = 0.10f),
                                ) {
                                    Text(
                                        text = hit.name,
                                        style = typo.caption.copy(color = palette.primary, fontWeight = FontWeight.Medium),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = dose,
                        onValueChange = { dose = it },
                        label = { Text("Dose / Instruction *") },
                        placeholder = { Text("e.g. 1 Pill, 500mg, 5ml") },
                        singleLine = true,
                        shape = DawaShapes.inputField,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    val quickDosePresets = remember { listOf("1 Pill", "2 Pills", "5ml", "10ml", "1 Puff") }
                    val quickDoseOptions = remember {
                        listOf(DropdownOption(value = "", label = "Choose preset...")) +
                            quickDosePresets.map { DropdownOption(value = it, label = it) }
                    }
                    EditorialFilterDropdown(
                        options = quickDoseOptions,
                        selected = if (quickDosePresets.contains(dose)) dose else "",
                        onSelect = { preset -> if (preset.isNotBlank()) dose = preset },
                        prefixLabel = "Quick Dose",
                        leadingIcon = DawaIcons.Pill,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                // Color & Icon Pickers
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("REMINDER COLOR", style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = palette.mutedForeground))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        listOf("blue", "emerald", "violet", "rose", "amber", "slate").forEach { sw ->
                            val c = medicineAccentForKey(sw)
                            val sel = colorKey == sw
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(c)
                                    .border(if (sel) 2.5.dp else 0.dp, palette.foreground, CircleShape)
                                    .clickable { colorKey = sw },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (sel) {
                                    Icon(DawaIcons.CheckPlain, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                                }
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("MEDICATION ICON", style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = palette.mutedForeground))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(
                            "pill" to DawaIcons.Pill,
                            "tablet" to DawaIcons.Tablets,
                            "liquid" to DawaIcons.Droplets,
                            "syringe" to DawaIcons.Syringe,
                        ).forEach { (k, vec) ->
                            val sel = iconKey == k
                            Surface(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(13.dp))
                                    .clickable { iconKey = k },
                                shape = RoundedCornerShape(13.dp),
                                color = if (sel) palette.primary else palette.muted,
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(vec, contentDescription = k, tint = if (sel) Color.White else palette.mutedForeground, modifier = Modifier.size(19.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // 03 / Schedule & Timing Card (matches web AddReminderPage.tsx 1:1)
        EditorialCard(contentPadding = PaddingValues(22.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                EditorialEyebrow(index = "03", label = "Schedule & Timing", dotColor = Color(0xFF6366F1))

                // Block 1: Time / Scheduled Times (hidden for PRN "as_needed")
                AnimatedVisibility(visible = repeatSchedule != "as_needed") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (repeatSchedule == "custom") "Scheduled Times" else "Time",
                            style = typo.labelMedium.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.mutedForeground,
                            ),
                        )
                        if (repeatSchedule == "custom" && timeSlots.size > 1) {
                            Text(
                                text = "Auto-filled every ${ScheduleLogic.formatIntervalSummary(timeSlots.size)} from start",
                                style = typo.caption.copy(
                                    fontSize = 11.sp,
                                    color = palette.mutedForeground,
                                ),
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        timeSlots.forEachIndexed { idx, slot ->
                            ScheduleTimePickerPill(
                                time24h = slot,
                                onClick = {
                                    val parts = slot.split(":")
                                    val curH = parts.getOrNull(0)?.toIntOrNull()?.takeIf { it in 0..23 } ?: 8
                                    val curM = parts.getOrNull(1)?.toIntOrNull()?.takeIf { it in 0..59 } ?: 0
                                    TimePickerDialog(
                                        context,
                                        { _, h, m ->
                                            val formatted = String.format(Locale.US, "%02d:%02d", h, m)
                                            if (idx == 0 && (timeSlots.size > 1 || repeatSchedule == "custom")) {
                                                timeSlots = ScheduleLogic.distributeScheduleTimes(formatted, timeSlots.size)
                                            } else {
                                                val next = timeSlots.toMutableList()
                                                next[idx] = formatted
                                                timeSlots = next
                                            }
                                        },
                                        curH,
                                        curM,
                                        DateFormat.is24HourFormat(context),
                                    ).apply {
                                        show()
                                        window?.decorView?.disableScrollBarsRecursively()
                                    }
                                },
                            )
                        }
                    }
                }
                }

                // Block 2: Repeat Schedule (Complex Regimen Modes)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Repeat Schedule",
                        style = typo.labelMedium.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.mutedForeground,
                        ),
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        listOf(
                            "daily" to "DAILY",
                            "weekly" to "SPECIFIC DAYS",
                            "custom" to "MULTI / FREQ",
                            "interval" to "EVERY N DAYS",
                            "cyclic" to "CYCLIC 21/7",
                            "as_needed" to "AS NEEDED (PRN)",
                            "once" to "ONCE",
                        ).forEach { (key, label) ->
                            val sel = repeatSchedule == key
                            Surface(
                                modifier = Modifier
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        repeatSchedule = key
                                        if (key == "custom" && timeSlots.size <= 1) {
                                            timeSlots = ScheduleLogic.distributeScheduleTimes(
                                                timeSlots.firstOrNull() ?: "08:00",
                                                2,
                                            )
                                        } else if (key in listOf("once", "daily", "interval", "cyclic") && timeSlots.size > 1) {
                                            timeSlots = listOf(timeSlots.first())
                                        }
                                    },
                                shape = RoundedCornerShape(14.dp),
                                color = if (sel) palette.primary.copy(alpha = 0.12f) else palette.card,
                                border = BorderStroke(
                                    width = if (sel) 1.25.dp else 1.dp,
                                    color = if (sel) palette.primary.copy(alpha = 0.45f) else palette.border.copy(alpha = 0.70f),
                                ),
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = label,
                                        style = typo.labelMedium.copy(
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.5.sp,
                                            color = if (sel) palette.primary else palette.mutedForeground,
                                        ),
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        }
                    }
                }

                // Day-of-Week Selector (unlocked for "weekly" and "custom")
                AnimatedVisibility(visible = repeatSchedule == "weekly" || repeatSchedule == "custom") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Active Days (leave empty for every day)",
                            style = typo.labelMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.mutedForeground),
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            listOf(0 to "S", 1 to "M", 2 to "T", 3 to "W", 4 to "T", 5 to "F", 6 to "S").forEach { (dayIdx, label) ->
                                val sel = dayIdx in selectedDays
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            selectedDays = if (sel) selectedDays - dayIdx else selectedDays + dayIdx
                                        },
                                    shape = CircleShape,
                                    color = if (sel) palette.primary else palette.muted.copy(alpha = 0.25f),
                                    border = BorderStroke(1.dp, if (sel) palette.primary else palette.border.copy(alpha = 0.7f)),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = label,
                                            style = typo.labelMedium.copy(
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (sel) Color.White else palette.mutedForeground,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Interval Days ("Every N Days")
                AnimatedVisibility(visible = repeatSchedule == "interval") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Repeat Every N Days",
                            style = typo.labelMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.mutedForeground),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            listOf(2, 3, 4, 7, 14).forEach { d ->
                                val sel = intervalDaysInput.toIntOrNull() == d
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(38.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { intervalDaysInput = d.toString() },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (sel) palette.primary else palette.card,
                                    border = BorderStroke(1.dp, if (sel) palette.primary else palette.border.copy(alpha = 0.7f)),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text("${d}d", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (sel) Color.White else palette.mutedForeground)
                                    }
                                }
                            }
                        }
                        OutlinedTextField(
                            value = intervalDaysInput,
                            onValueChange = { intervalDaysInput = it.filter(Char::isDigit).take(3) },
                            label = { Text("Custom interval (days)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                // Cyclic Schedule ("21 on / 7 off")
                AnimatedVisibility(visible = repeatSchedule == "cyclic") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Cyclic Regimen",
                                style = typo.labelMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.mutedForeground),
                            )
                            Surface(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        cycleOnInput = "21"
                                        cycleOffInput = "7"
                                    },
                                shape = CircleShape,
                                color = palette.primary.copy(alpha = 0.12f),
                            ) {
                                Text(
                                    "21 on / 7 off",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.primary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = cycleOnInput,
                                onValueChange = { cycleOnInput = it.filter(Char::isDigit).take(2) },
                                label = { Text("Active days") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = cycleOffInput,
                                onValueChange = { cycleOffInput = it.filter(Char::isDigit).take(2) },
                                label = { Text("Rest days") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        OutlinedTextField(
                            value = cycleStartDate,
                            onValueChange = { cycleStartDate = it.take(10) },
                            label = { Text("Cycle start date (YYYY-MM-DD)") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                // PRN ("As Needed") Settings
                AnimatedVisibility(visible = repeatSchedule == "as_needed") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "As-Needed Safety Limits (No fixed alarms)",
                            style = typo.labelMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.mutedForeground),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = prnMaxDailyInput,
                                onValueChange = { prnMaxDailyInput = it.filter(Char::isDigit).take(2) },
                                label = { Text("Max doses / day") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = prnMinIntervalInput,
                                onValueChange = { prnMinIntervalInput = it.filter { c -> c.isDigit() || c == '.' }.take(4) },
                                label = { Text("Min hours apart") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                // Course Duration, Meal Timing, Snooze & Custom Chime
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    HorizontalDivider(color = palette.border.copy(alpha = 0.55f))
                    Text(
                        text = "Course Duration",
                        style = typo.labelMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.mutedForeground),
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val todayStr = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
                        listOf(0 to "Ongoing", 5 to "5d", 7 to "7d", 10 to "10d", 14 to "14d", 30 to "30d").forEach { (days, lbl) ->
                            val isOngoing = days == 0 && endDate.isBlank()
                            Surface(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        if (days == 0) {
                                            startDate = ""
                                            endDate = ""
                                        } else {
                                            startDate = todayStr
                                            val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, days - 1) }
                                            endDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
                                        }
                                    },
                                shape = CircleShape,
                                color = if (isOngoing) palette.primary.copy(alpha = 0.14f) else palette.card,
                                border = BorderStroke(1.dp, if (isOngoing) palette.primary else palette.border.copy(alpha = 0.7f)),
                            ) {
                                Text(lbl, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (isOngoing) palette.primary else palette.mutedForeground, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = startDate,
                            onValueChange = { startDate = it.take(10) },
                            label = { Text("Start (YYYY-MM-DD)") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = endDate,
                            onValueChange = { endDate = it.take(10) },
                            label = { Text("End (YYYY-MM-DD)") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Text(
                        text = "Meal Timing",
                        style = typo.labelMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.mutedForeground),
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(
                            "" to "Any time",
                            "before_meal" to "Before meal",
                            "with_meal" to "With meal",
                            "after_meal" to "After meal",
                            "empty_stomach" to "Empty stomach",
                        ).forEach { (k, lbl) ->
                            val sel = mealTiming == k
                            Surface(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { mealTiming = k },
                                shape = CircleShape,
                                color = if (sel) palette.primary else palette.card,
                                border = BorderStroke(1.dp, if (sel) palette.primary else palette.border.copy(alpha = 0.7f)),
                            ) {
                                Text(lbl, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = if (sel) Color.White else palette.mutedForeground, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                            }
                        }
                    }

                    Text(
                        text = "Snooze Override",
                        style = typo.labelMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.mutedForeground),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf(null to "Default", 5 to "5m", 10 to "10m", 15 to "15m", 30 to "30m", 60 to "60m").forEach { (mins, lbl) ->
                            val sel = snoozeMinutesOverride == mins
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .clip(CircleShape)
                                    .clickable { snoozeMinutesOverride = mins },
                                shape = CircleShape,
                                color = if (sel) palette.primary else palette.card,
                                border = BorderStroke(1.dp, if (sel) palette.primary else palette.border.copy(alpha = 0.7f)),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(lbl, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = if (sel) Color.White else palette.mutedForeground, maxLines = 1)
                                }
                            }
                        }
                    }

                    val chimeOptions = remember {
                        listOf(DropdownOption(value = "", label = "Global Default Chime")) +
                            SoundPrefsReader.AVAILABLE_SOUNDS.map { (id, label) -> DropdownOption(value = id, label = label) }
                    }
                    EditorialFilterDropdown(
                        options = chimeOptions,
                        selected = customChimeId,
                        onSelect = { customChimeId = it },
                        prefixLabel = "Chime",
                        leadingIcon = DawaIcons.Bell,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                // Block 3: Frequency selector (1x..6x) revealed when FREQUENCY is selected
                AnimatedVisibility(visible = repeatSchedule == "custom") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Frequency (Doses per day)",
                            style = typo.labelMedium.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.mutedForeground,
                            ),
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            (1..6).forEach { f ->
                                val sel = timeSlots.size == f
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(42.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            timeSlots = ScheduleLogic.distributeScheduleTimes(
                                                timeSlots.firstOrNull() ?: "08:00",
                                                f,
                                            )
                                        },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (sel) palette.primary else palette.muted.copy(alpha = 0.22f),
                                    border = BorderStroke(
                                        1.dp,
                                        if (sel) palette.primary else palette.border.copy(alpha = 0.70f),
                                    ),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "${f}x",
                                            style = typo.labelMedium.copy(
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFeatureSettings = "tnum",
                                                color = if (sel) Color.White else palette.mutedForeground,
                                            ),
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }
                            }
                        }
                        Text(
                            text = "Example: 2 pills taken 3 times a day",
                            style = typo.caption.copy(
                                fontSize = 11.sp,
                                fontStyle = FontStyle.Italic,
                                color = palette.mutedForeground,
                            ),
                        )
                    }
                }

                if (hasOverlap) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFF59E0B).copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.35f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(DawaIcons.AlertTriangle, contentDescription = null, tint = amber, modifier = Modifier.size(15.dp))
                            Text(
                                text = "Within 10 minutes of another active reminder for this profile.",
                                style = typo.caption.copy(fontSize = 12.sp, color = palette.foreground),
                            )
                        }
                    }
                }
            }
        }

        // 04 / Stock Tracking · Med Vault Card (AddReminderPage.tsx lines 834-1046)
        EditorialCard(contentPadding = PaddingValues(22.dp)) {
            val isAlreadyTracked = linkedMedicine?.currentQuantity != null
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                EditorialEyebrow(
                    index = "04",
                    label = "Stock Tracking · Med Vault",
                    dotColor = teal,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (isAlreadyTracked && !isEditingStock) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = teal.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, teal.copy(alpha = 0.22f)),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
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
                                    Icon(DawaIcons.Package, contentDescription = null, tint = teal, modifier = Modifier.size(16.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "STOCK TRACKING ACTIVE",
                                            style = typo.monoEyebrow.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = teal),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text("Managed in Med Vault", style = typo.caption.copy(fontSize = 10.5.sp, color = palette.mutedForeground), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                EditorialIconActionButton(
                                    icon = DawaIcons.Edit,
                                    contentDescription = "Adjust Stock",
                                    onClick = { isEditingStock = true },
                                    size = 40.dp,
                                    iconSize = 17.dp,
                                    containerColor = teal.copy(alpha = 0.12f),
                                    contentColor = teal,
                                    borderColor = teal.copy(alpha = 0.28f),
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("CURRENT STOCK", style = typo.monoEyebrow.copy(fontSize = 9.sp, color = palette.mutedForeground))
                                    Text(
                                        text = "${(linkedMedicine.currentQuantity ?: 0.0).toInt()} ${linkedMedicine.unit ?: "units"}",
                                        style = typo.body.copy(fontSize = 18.sp, fontWeight = FontWeight.Black),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("PACK SIZE", style = typo.monoEyebrow.copy(fontSize = 9.sp, color = palette.mutedForeground))
                                    Text(
                                        text = "${(linkedMedicine.totalQuantity ?: linkedMedicine.currentQuantity ?: 0.0).toInt()} ${linkedMedicine.unit ?: "units"}",
                                        style = typo.body.copy(fontSize = 18.sp, fontWeight = FontWeight.Black),
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = stockQty,
                            onValueChange = { stockQty = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text("Current Stock") },
                            placeholder = { Text("Optional") },
                            singleLine = true,
                            shape = DawaShapes.inputField,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = stockTotal,
                            onValueChange = { stockTotal = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text("Pack Size") },
                            placeholder = { Text("e.g. 30") },
                            singleLine = true,
                            isError = isStockOverCapacity,
                            shape = DawaShapes.inputField,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    OutlinedTextField(
                        value = stockPerDose,
                        onValueChange = { stockPerDose = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Pills / units per dose") },
                        singleLine = true,
                        shape = DawaShapes.inputField,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    EditorialFilterDropdown(
                        options = remember { UNITS.map { u -> DropdownOption(value = u, label = u) } },
                        selected = stockUnit,
                        onSelect = { stockUnit = it },
                        prefixLabel = "Unit",
                        leadingIcon = DawaIcons.Package,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (parsedStockQty != null && parsedStockQty >= 0.0) {
                        val dosesOnHand = floor(parsedStockQty / parsedStockPerDose).toInt()
                        val daysSupply = floor(parsedStockQty / (parsedStockPerDose * timeSlots.size.coerceAtLeast(1))).toInt()
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = teal.copy(alpha = 0.07f),
                            border = BorderStroke(1.dp, teal.copy(alpha = 0.22f)),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(13.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("DOSES ON HAND", style = typo.monoEyebrow.copy(fontSize = 9.sp, color = palette.mutedForeground), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                    Text("$dosesOnHand doses", style = typo.body.copy(fontWeight = FontWeight.Bold, color = teal), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                }
                                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                    Text("DAYS OF SUPPLY", style = typo.monoEyebrow.copy(fontSize = 9.sp, color = palette.mutedForeground), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                    Text("~$daysSupply days (${timeSlots.size}x/day)", style = typo.body.copy(fontWeight = FontWeight.Bold, color = teal), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }

                    if (isStockOverCapacity) {
                        Text(
                            text = "Remaining pills cannot exceed total pack size.",
                            style = typo.caption.copy(color = palette.destructive, fontWeight = FontWeight.SemiBold),
                        )
                    }

                    Text(
                        text = "Setting a stock count enables Med Vault tracking, automatically deducting doses as you take them.",
                        style = typo.caption.copy(fontSize = 11.sp, fontStyle = FontStyle.Italic, color = palette.mutedForeground),
                    )
                }
            }
        }

        // 05 / Clinical Notes Card
        EditorialCard(contentPadding = PaddingValues(22.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                EditorialEyebrow(index = "05", label = "Notes", dotColor = Color(0xFFF59E0B))
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    placeholder = { Text("Take with clean water after meals, avoid dairy within 2 hours...") },
                    minLines = 3,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // Primary Editorial Roll Save Button with 115° Specular Glass-Sheen
        val saveInteraction = remember { MutableInteractionSource() }
        val savePressed by saveInteraction.collectIsPressedAsState()
        val saveEnabled = !isSaving && !isStockOverCapacity
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .specularGlassSheen(
                    pressed = savePressed,
                    enabled = saveEnabled,
                    shape = CircleShape,
                    triggerKey = medicineName.isNotBlank() && dose.isNotBlank(),
                )
                .clickable(
                    enabled = saveEnabled,
                    interactionSource = saveInteraction,
                    indication = null,
                ) {
                    if (medicineName.isBlank() || dose.isBlank()) {
                        errorMsg = "Please fill in both Medicine Name and Dose / Instruction."
                        return@clickable
                    }
                    isSaving = true
                    scope.launch {
                        var resolvedMedId = medicineId
                        val sQty = parsedStockQty
                        val sTot = parsedStockTotal?.takeIf { it > 0.0 } ?: sQty

                        if (resolvedMedId == null) {
                            val created = repository.addMedicine(
                                med = Medicine(
                                    id = "",
                                    name = medicineName.trim(),
                                    dosage = dose.trim(),
                                    currentQuantity = sQty,
                                    totalQuantity = sTot,
                                    dosagePerDose = if (sQty != null) parsedStockPerDose else null,
                                    frequencyPerDay = timeSlots.size.coerceAtLeast(1).toDouble(),
                                    unit = if (sQty != null) stockUnit else null,
                                    color = colorKey,
                                    icon = iconKey,
                                    patientId = targetPatientId,
                                ),
                                emitToast = false,
                            )
                            resolvedMedId = created.id
                        } else if (linkedMedicine != null && (isEditingStock || linkedMedicine.currentQuantity == null) && sQty != null) {
                            repository.updateMedicine(
                                linkedMedicine.copy(
                                    currentQuantity = sQty,
                                    totalQuantity = sTot,
                                    dosagePerDose = parsedStockPerDose,
                                    frequencyPerDay = timeSlots.size.coerceAtLeast(1).toDouble(),
                                    unit = stockUnit,
                                )
                            )
                        }

                        val payload = Reminder(
                            id = existing?.id.orEmpty(),
                            medicineId = resolvedMedId,
                            medicineName = medicineName.trim(),
                            dose = dose.trim(),
                            time = if (repeatSchedule == "as_needed") "" else timeSlots.joinToString(","),
                            repeatSchedule = repeatSchedule,
                            repeatDays = if (repeatSchedule in listOf("weekly", "custom") && selectedDays.isNotEmpty()) {
                                selectedDays.sorted()
                            } else {
                                null
                            },
                            startDate = startDate.trim().ifBlank { null },
                            endDate = endDate.trim().ifBlank { null },
                            intervalDays = if (repeatSchedule == "interval") intervalDaysInput.toIntOrNull()?.coerceIn(1, 365) ?: 2 else null,
                            cycleOnDays = if (repeatSchedule == "cyclic") cycleOnInput.toIntOrNull()?.coerceIn(1, 90) ?: 21 else null,
                            cycleOffDays = if (repeatSchedule == "cyclic") cycleOffInput.toIntOrNull()?.coerceIn(1, 90) ?: 7 else null,
                            cycleStartDate = if (repeatSchedule == "cyclic") cycleStartDate.trim().ifBlank { null } else null,
                            prnMaxDailyDoses = if (repeatSchedule == "as_needed") prnMaxDailyInput.toIntOrNull()?.coerceIn(1, 24) else null,
                            prnMinIntervalHours = if (repeatSchedule == "as_needed") prnMinIntervalInput.toDoubleOrNull()?.coerceIn(0.5, 72.0) else null,
                            mealTiming = mealTiming.trim().ifBlank { null },
                            customChimeId = customChimeId.trim().ifBlank { null },
                            snoozeMinutes = snoozeMinutesOverride,
                            notes = notes.trim().ifBlank { null },
                            enabled = existing?.enabled ?: true,
                            createdAt = existing?.createdAt.orEmpty(),
                            color = colorKey,
                            icon = iconKey,
                            patientId = targetPatientId,
                            patientName = targetPatientName,
                        )
                        if (isEditing) repository.updateReminder(payload)
                        else repository.addReminder(payload)
                        isSaving = false
                        onBack()
                    }
                },
            shape = CircleShape,
            color = palette.primary,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 22.dp, end = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(DawaIcons.CheckCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Text(
                        text = when {
                            isSaving -> "Saving Schedule..."
                            isEditing -> "Update Reminder"
                            !isOnline -> "Save Offline"
                            else -> "Save Reminder"
                        },
                        style = typo.body.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White,
                        ),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.White),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(DawaIcons.ArrowRight, contentDescription = null, tint = palette.primary, modifier = Modifier.size(14.dp))
                }
            }
        }

        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun ScheduleTimePickerPill(
    time24h: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = DawaMotion.tactileSpring(),
        label = "scheduleTimePillScale",
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        shape = CircleShape,
        color = palette.card,
        border = BorderStroke(1.dp, palette.border.copy(alpha = 0.85f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(palette.primary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = DawaIcons.Clock,
                        contentDescription = null,
                        tint = palette.primary,
                        modifier = Modifier.size(14.dp),
                    )
                }
                Text(
                    text = ScheduleLogic.formatTime12Hour(time24h),
                    style = typo.titleSmall.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = palette.foreground,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Surface(
                shape = CircleShape,
                color = palette.secondary,
                border = BorderStroke(1.dp, palette.border.copy(alpha = 0.8f)),
            ) {
                Text(
                    text = time24h.ifBlank { "08:00" },
                    style = typo.monoSmall.copy(
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.mutedForeground,
                    ),
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
    }
}
