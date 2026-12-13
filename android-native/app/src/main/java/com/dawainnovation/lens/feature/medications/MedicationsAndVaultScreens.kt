package com.dawainnovation.lens.feature.medications

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dawainnovation.lens.core.data.model.Medicine
import com.dawainnovation.lens.core.data.repository.DawaRepository
import com.dawainnovation.lens.core.data.repository.ScheduleLogic
import com.dawainnovation.lens.ui.components.EditorialCard
import com.dawainnovation.lens.ui.components.EditorialEyebrow
import com.dawainnovation.lens.ui.components.EditorialMetricItem
import com.dawainnovation.lens.ui.components.EditorialMetricStrip
import com.dawainnovation.lens.ui.components.EditorialPanelCard
import com.dawainnovation.lens.ui.components.EditorialSectionHeader
import com.dawainnovation.lens.ui.components.HairlineFigureKind
import com.dawainnovation.lens.ui.components.InteractiveHairlineFigure
import com.dawainnovation.lens.ui.components.JewelTone
import com.dawainnovation.lens.ui.components.MetricTone
import com.dawainnovation.lens.ui.components.ScreenHeroImage
import com.dawainnovation.lens.ui.icons.DawaIcons
import com.dawainnovation.lens.ui.theme.DawaJewelBrushes
import com.dawainnovation.lens.ui.theme.DawaMotion
import com.dawainnovation.lens.ui.theme.DawaShapes
import com.dawainnovation.lens.ui.theme.DawaTheme
import kotlinx.coroutines.launch
import kotlin.math.floor
import kotlin.math.roundToInt

private val UNITS = listOf("tablets", "capsules", "ml", "puffs", "drops", "units")

private val SWATCHES = listOf(
    "blue" to "Sapphire",
    "emerald" to "Emerald",
    "violet" to "Violet",
    "rose" to "Rose",
    "amber" to "Amber",
    "teal" to "Teal",
    "indigo" to "Indigo",
    "slate" to "Slate",
)

private val ICON_CHOICES: List<Pair<String, ImageVector>>
    get() = listOf(
        "pill" to DawaIcons.Pill,
        "tablet" to DawaIcons.Tablets,
        "liquid" to DawaIcons.Droplets,
        "syringe" to DawaIcons.Syringe,
    )

internal fun medicineIconForKey(key: String?): ImageVector = when (key?.lowercase()) {
    "tablet", "tablets" -> DawaIcons.Tablets
    "liquid", "droplets", "drops", "syrup" -> DawaIcons.Droplets
    "syringe", "injection", "insulin" -> DawaIcons.Syringe
    else -> DawaIcons.Pill
}

internal fun medicineAccentForKey(key: String?): Color = when (key?.lowercase()) {
    "teal" -> Color(0xFF0D9488)
    "indigo" -> Color(0xFF4F46E5)
    else -> DawaJewelBrushes.accentForKey(key)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MedicationsScreen(
    repository: DawaRepository,
    onCreateReminder: (String, String) -> Unit,
    onOpenMonograph: (String) -> Unit,
    onOpenMedVault: () -> Unit = {},
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val scope = rememberCoroutineScope()

    val medicines by repository.scopedMedicines.collectAsState()
    val reminders by repository.scopedReminders.collectAsState()
    val patients by repository.patients.collectAsState()
    val prefs by repository.prefsFlow.collectAsState()

    val activePatient = remember(prefs.selectedPatientId, patients) {
        prefs.selectedPatientId?.let { id -> patients.find { it.id == id } }
    }

    var searchQuery by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("all") } // "all" | "in-stock" | "low-stock" | "untracked"
    var sheetTarget by remember { mutableStateOf<Medicine?>(null) }
    var showSheet by remember { mutableStateOf(false) }
    var deleteCandidate by remember { mutableStateOf<Medicine?>(null) }

    val stats = remember(medicines, reminders) {
        var inStock = 0
        var lowStock = 0
        var untracked = 0
        medicines.forEach { med ->
            if (med.currentQuantity == null) {
                untracked++
            } else {
                val refill = ScheduleLogic.calculateRefillStatus(med, reminders)
                if ((med.currentQuantity <= 0.0) || refill?.isLow == true || refill?.isWarning == true) {
                    lowStock++
                } else {
                    inStock++
                }
            }
        }
        MedCabinetStats(total = medicines.size, inStock = inStock, lowStock = lowStock, untracked = untracked)
    }

    val filtered = remember(medicines, reminders, searchQuery, filter) {
        val q = searchQuery.trim().lowercase()
        medicines.filter { m ->
            if (q.isNotEmpty()) {
                val matchesName = m.name.lowercase().contains(q)
                val matchesGeneric = m.genericName?.lowercase()?.contains(q) == true
                val matchesDose = m.dosage.lowercase().contains(q)
                if (!matchesName && !matchesGeneric && !matchesDose) return@filter false
            }
            when (filter) {
                "in-stock" -> {
                    if (m.currentQuantity == null) return@filter false
                    val r = ScheduleLogic.calculateRefillStatus(m, reminders)
                    m.currentQuantity > 0.0 && r?.isLow != true && r?.isWarning != true
                }
                "low-stock" -> {
                    if (m.currentQuantity == null) return@filter false
                    val r = ScheduleLogic.calculateRefillStatus(m, reminders)
                    m.currentQuantity <= 0.0 || r?.isLow == true || r?.isWarning == true
                }
                "untracked" -> m.currentQuantity == null
                else -> true
            }
        }
    }

    if (deleteCandidate != null) {
        val m = deleteCandidate!!
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text("Delete Medication?") },
            text = {
                Text(
                    "Are you sure you want to delete ${m.name}? This removes it from your cabinet and stock trackers. Reminders linked to it will remain active."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch { repository.deleteMedicine(m.id) }
                        deleteCandidate = null
                    }
                ) {
                    Text("Delete", color = palette.destructive, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) { Text("Cancel") }
            },
        )
    }

    if (showSheet) {
        ModalBottomSheet(
            onDismissRequest = {
                showSheet = false
                sheetTarget = null
            },
            containerColor = palette.card,
        ) {
            MedicineFormSheet(
                existing = sheetTarget,
                onDismiss = {
                    showSheet = false
                    sheetTarget = null
                },
                onSave = { med ->
                    scope.launch {
                        if (sheetTarget != null) repository.updateMedicine(med)
                        else repository.addMedicine(med)
                        showSheet = false
                        sheetTarget = null
                    }
                },
            )
        }
    }

    val emerald = if (palette.isDark) Color(0xFF34D399) else Color(0xFF059669)
    val amber = if (palette.isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
    val rose = if (palette.isDark) Color(0xFFFB7185) else Color(0xFFE11D48)
    val teal = if (palette.isDark) Color(0xFF2DD4BF) else Color(0xFF0D9488)
    val indigo = if (palette.isDark) Color(0xFF818CF8) else Color(0xFF4F46E5)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 01 / Prescription Cabinet Editorial Glass Header Card (MedicationsPage.tsx lines 747-802)
        EditorialCard(
            cornerRadius = 26.dp,
            contentPadding = PaddingValues(22.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        EditorialEyebrow(
                            index = "01",
                            label = "Prescription Cabinet",
                            dotColor = palette.primary,
                        )
                        Text(
                            text = buildAnnotatedString {
                                append("Active ")
                                withStyle(
                                    SpanStyle(
                                        fontFamily = typo.serifAccent.fontFamily,
                                        fontStyle = typo.serifAccent.fontStyle,
                                        fontWeight = FontWeight.Normal,
                                        color = palette.mutedForeground,
                                    )
                                ) {
                                    append("medications.")
                                }
                            },
                            style = typo.displayLarge.copy(
                                fontSize = 32.sp,
                                lineHeight = 34.sp,
                                color = palette.foreground,
                            ),
                        )
                        Text(
                            text = "Manage dosages, clinical notes, and live inventory across your active prescriptions.",
                            style = typo.caption.copy(
                                fontSize = 13.5.sp,
                                lineHeight = 19.5.sp,
                                color = palette.mutedForeground,
                            ),
                        )
                    }

                    // Editorial Roll Add Button
                    Surface(
                        modifier = Modifier
                            .height(40.dp)
                            .clip(CircleShape)
                            .clickable {
                                sheetTarget = null
                                showSheet = true
                            },
                        shape = CircleShape,
                        color = palette.primary,
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, end = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Add",
                                style = typo.caption.copy(
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White,
                                ),
                            )
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(Color.White),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = DawaIcons.Plus,
                                    contentDescription = "Add Medicine",
                                    tint = palette.primary,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = palette.border.copy(alpha = 0.65f))

                EditorialMetricStrip(
                    items = listOf(
                        EditorialMetricItem(label = "Saved", value = "${stats.total}"),
                        EditorialMetricItem(label = "In Stock", value = "${stats.inStock}", tone = MetricTone.SUCCESS),
                        EditorialMetricItem(
                            label = "Low / Out",
                            value = "${stats.lowStock}",
                            tone = if (stats.lowStock > 0) MetricTone.WARNING else MetricTone.DEFAULT,
                        ),
                        EditorialMetricItem(label = "Untracked", value = "${stats.untracked}"),
                    )
                )
            }
        }

        // Patient Scoped Context Banner (MedicationsPage.tsx lines 805-826)
        if (activePatient != null) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = palette.primary.copy(alpha = 0.06f),
                border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.20f)),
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
                            .background(palette.primary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = DawaIcons.User,
                            contentDescription = null,
                            tint = palette.primary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "VIEWING CABINET FOR",
                            style = typo.monoEyebrow.copy(
                                fontSize = 9.5.sp,
                                color = palette.primary.copy(alpha = 0.85f),
                            ),
                        )
                        Text(
                            text = activePatient.name,
                            style = typo.body.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.foreground,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = palette.primary.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.20f)),
                    ) {
                        Text(
                            text = "FAMILY HUB",
                            style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = palette.primary),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }

        // Quick Navigation 2-Card Bento Grid (MedicationsPage.tsx lines 829-868)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(22.dp))
                    .clickable(onClick = onOpenMedVault),
                shape = RoundedCornerShape(22.dp),
                color = palette.card,
                border = BorderStroke(1.dp, teal.copy(alpha = 0.28f)),
            ) {
                Box(
                    modifier = Modifier
                        .background(
                            Brush.linearGradient(
                                colors = listOf(teal.copy(alpha = 0.10f), Color.Transparent),
                            )
                        )
                        .padding(16.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(teal.copy(alpha = 0.15f))
                                .border(1.dp, teal.copy(alpha = 0.28f), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = DawaIcons.Package,
                                contentDescription = null,
                                tint = teal,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Med Vault",
                                style = typo.body.copy(
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.foreground,
                                ),
                                maxLines = 1,
                            )
                            Text(
                                text = "Pill supply & refills",
                                style = typo.caption.copy(
                                    fontSize = 11.5.sp,
                                    color = palette.mutedForeground,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            Surface(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(22.dp))
                    .clickable { onCreateReminder("", "") },
                shape = RoundedCornerShape(22.dp),
                color = palette.card,
                border = BorderStroke(1.dp, indigo.copy(alpha = 0.28f)),
            ) {
                Box(
                    modifier = Modifier
                        .background(
                            Brush.linearGradient(
                                colors = listOf(indigo.copy(alpha = 0.10f), Color.Transparent),
                            )
                        )
                        .padding(16.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(indigo.copy(alpha = 0.15f))
                                .border(1.dp, indigo.copy(alpha = 0.28f), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = DawaIcons.Plus,
                                contentDescription = null,
                                tint = indigo,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Add Reminder",
                                style = typo.body.copy(
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.foreground,
                                ),
                                maxLines = 1,
                            )
                            Text(
                                text = "Schedule & alerts",
                                style = typo.caption.copy(
                                    fontSize = 11.5.sp,
                                    color = palette.mutedForeground,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        // Apple Pill Search Bar (MedicationsPage.tsx lines 870-892)
        DawaSearchPillBar(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = "Search saved medications or generic names...",
        )

        // Filter / Inventory Status Chips (MedicationsPage.tsx lines 895-926)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                FilterChipSpec("all", "All", stats.total, null),
                FilterChipSpec("in-stock", "In Stock", stats.inStock, emerald),
                FilterChipSpec("low-stock", "Low / Out", stats.lowStock, amber),
                FilterChipSpec("untracked", "Untracked", stats.untracked, palette.mutedForeground.copy(alpha = 0.55f)),
            ).forEach { chip ->
                val active = filter == chip.id
                Surface(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { filter = chip.id },
                    shape = CircleShape,
                    color = if (active) palette.primary else palette.card,
                    border = BorderStroke(1.dp, if (active) palette.primary else palette.border.copy(alpha = 0.85f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        if (chip.dotColor != null) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(if (active) Color.White else chip.dotColor),
                            )
                        }
                        Text(
                            text = chip.label,
                            style = typo.caption.copy(
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (active) Color.White else palette.mutedForeground,
                            ),
                        )
                        Text(
                            text = "${chip.count}",
                            style = typo.metricNumeral.copy(
                                fontSize = 11.5.sp,
                                color = if (active) Color.White.copy(alpha = 0.82f) else palette.mutedForeground,
                            ),
                        )
                    }
                }
            }
        }

        // Medications List / Empty State
        if (filtered.isEmpty()) {
            EditorialCard(contentPadding = PaddingValues(vertical = 36.dp, horizontal = 24.dp)) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    InteractiveHairlineFigure(
                        kind = HairlineFigureKind.CAPSULE,
                        size = 94.dp,
                        accentColor = palette.primary,
                    )
                    Text(
                        text = if (searchQuery.isNotBlank()) "No matches found" else "Cabinet is empty",
                        style = typo.displaySmall.copy(
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Medium,
                            color = palette.foreground,
                        ),
                    )
                    Text(
                        text = if (searchQuery.isNotBlank()) {
                            "Try searching for a different brand or generic name."
                        } else {
                            "Add medications for ${activePatient?.name ?: "your routine"} to track schedules and refill stock."
                        },
                        style = typo.caption.copy(
                            fontSize = 13.5.sp,
                            lineHeight = 19.5.sp,
                            color = palette.mutedForeground,
                        ),
                        textAlign = TextAlign.Center,
                    )
                    if (searchQuery.isBlank()) {
                        Surface(
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .clip(CircleShape)
                                .clickable {
                                    sheetTarget = null
                                    showSheet = true
                                },
                            shape = CircleShape,
                            color = palette.primary,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                Icon(
                                    imageVector = DawaIcons.Plus,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = "Add First Medicine",
                                    style = typo.caption.copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Color.White,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        } else {
            filtered.forEach { med ->
                val accent = medicineAccentForKey(med.color)
                val iconVec = medicineIconForKey(med.icon)
                val isTracked = med.currentQuantity != null
                val refillStatus = ScheduleLogic.calculateRefillStatus(med, reminders)
                val isOutOfStock = isTracked && (med.currentQuantity ?: 0.0) <= 0.0

                val (badgeColor, badgeText) = when {
                    !isTracked -> palette.mutedForeground to "UNTRACKED"
                    isOutOfStock -> rose to "OUT OF STOCK"
                    refillStatus?.isLow == true -> rose to "CRITICAL"
                    refillStatus?.isWarning == true -> amber to "LOW STOCK"
                    else -> emerald to "IN STOCK"
                }

                val stockCountText = if (isTracked) {
                    "${(med.currentQuantity ?: 0.0).toInt()} ${med.unit ?: "units"} left"
                } else {
                    "Not tracked"
                }

                val stockPct: Float? = if (isTracked && (med.totalQuantity ?: 0.0) > 0.0) {
                    (((med.currentQuantity ?: 0.0) / (med.totalQuantity ?: 1.0)).toFloat()).coerceIn(0f, 1f)
                } else null

                var menuOpen by remember { mutableStateOf(false) }

                EditorialCard(
                    cornerRadius = 24.dp,
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                        // Left hairline semantic color indicator
                        Box(
                            modifier = Modifier
                                .padding(vertical = 18.dp)
                                .width(3.5.dp)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
                                .background(accent),
                        )

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 18.dp, vertical = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top,
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f).padding(end = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(13.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(accent.copy(alpha = 0.12f))
                                            .border(1.dp, accent.copy(alpha = 0.25f), RoundedCornerShape(14.dp)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = iconVec,
                                            contentDescription = null,
                                            tint = accent,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Text(
                                                text = med.name,
                                                style = typo.body.copy(
                                                    fontSize = 16.5.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = palette.foreground,
                                                ),
                                            )
                                            if (med.dosage.isNotBlank()) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = palette.secondary,
                                                    border = BorderStroke(1.dp, palette.border.copy(alpha = 0.75f)),
                                                ) {
                                                    Text(
                                                        text = med.dosage.uppercase(),
                                                        style = typo.monoEyebrow.copy(
                                                            fontSize = 9.5.sp,
                                                            color = palette.foreground.copy(alpha = 0.82f),
                                                        ),
                                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp),
                                                    )
                                                }
                                            }
                                        }

                                        if (!med.genericName.isNullOrBlank()) {
                                            Text(
                                                text = med.genericName,
                                                style = typo.caption.copy(
                                                    fontSize = 12.5.sp,
                                                    color = palette.mutedForeground,
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }

                                        if (!med.notes.isNullOrBlank()) {
                                            Surface(
                                                shape = RoundedCornerShape(11.dp),
                                                color = palette.secondary.copy(alpha = 0.65f),
                                                border = BorderStroke(1.dp, palette.border.copy(alpha = 0.6f)),
                                                modifier = Modifier.padding(top = 4.dp),
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = DawaIcons.Info,
                                                        contentDescription = null,
                                                        tint = palette.primary,
                                                        modifier = Modifier.size(12.dp),
                                                    )
                                                    Text(
                                                        text = med.notes,
                                                        style = typo.caption.copy(
                                                            fontSize = 12.sp,
                                                            color = palette.mutedForeground,
                                                        ),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // Right Status & Count
                                Column(
                                    horizontalAlignment = Alignment.End,
                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (isTracked) badgeColor.copy(alpha = 0.11f) else palette.secondary,
                                        border = BorderStroke(
                                            1.dp,
                                            if (isTracked) badgeColor.copy(alpha = 0.25f) else palette.border.copy(alpha = 0.75f),
                                        ),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(badgeColor),
                                            )
                                            Text(
                                                text = badgeText,
                                                style = typo.monoEyebrow.copy(
                                                    fontSize = 9.sp,
                                                    color = badgeColor,
                                                ),
                                            )
                                        }
                                    }
                                    Text(
                                        text = stockCountText,
                                        style = typo.metricNumeral.copy(
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = palette.foreground,
                                        ),
                                    )
                                }
                            }

                            if (med.isConflict == true) {
                                Text(
                                    text = "Sync conflict flagged during local-to-cloud merge — tap Edit to confirm quantity.",
                                    style = typo.caption.copy(fontSize = 11.5.sp, color = amber),
                                )
                            }

                            // Precision Hairline Stock Progress Bar
                            if (stockPct != null) {
                                val barColor = when {
                                    isOutOfStock || refillStatus?.isLow == true -> rose
                                    refillStatus?.isWarning == true -> amber
                                    else -> emerald
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(3.dp)
                                        .clip(CircleShape)
                                        .background(palette.secondary),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(stockPct.coerceAtLeast(0.04f))
                                            .fillMaxHeight()
                                            .clip(CircleShape)
                                            .background(barColor),
                                    )
                                }
                            }

                            HorizontalDivider(color = palette.border.copy(alpha = 0.6f))

                            // Bottom Row Actions
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (!isTracked) {
                                    Row(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .clickable {
                                                sheetTarget = med
                                                showSheet = true
                                            }
                                            .padding(vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = DawaIcons.Package,
                                            contentDescription = null,
                                            tint = palette.primary,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            text = "Enable Stock Tracker",
                                            style = typo.caption.copy(
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = palette.primary,
                                            ),
                                        )
                                    }
                                } else if (refillStatus != null) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = DawaIcons.Clock,
                                            contentDescription = null,
                                            tint = palette.mutedForeground,
                                            modifier = Modifier.size(12.dp),
                                        )
                                        Text(
                                            text = "${refillStatus.dosesRemaining} doses · ~${refillStatus.daysRemaining} days remaining",
                                            style = typo.caption.copy(
                                                fontSize = 12.sp,
                                                color = palette.mutedForeground,
                                            ),
                                        )
                                    }
                                } else {
                                    Text(
                                        text = "No active schedule",
                                        style = typo.caption.copy(fontSize = 11.5.sp, color = palette.mutedForeground),
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    SmallCircleIconAction(
                                        icon = DawaIcons.Info,
                                        tint = palette.primary,
                                        contentDescription = "Clinical Monograph",
                                        onClick = { onOpenMonograph(med.name) },
                                    )
                                    SmallCircleIconAction(
                                        icon = DawaIcons.Bell,
                                        tint = palette.foreground,
                                        contentDescription = "Set Reminder",
                                        onClick = { onCreateReminder(med.name, med.dosage) },
                                    )
                                    Box {
                                        SmallCircleIconAction(
                                            icon = DawaIcons.MoreVertical,
                                            tint = palette.mutedForeground,
                                            contentDescription = "Options",
                                            onClick = { menuOpen = true },
                                        )
                                        DropdownMenu(
                                            expanded = menuOpen,
                                            onDismissRequest = { menuOpen = false },
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text("Edit Details", fontSize = 13.sp) },
                                                leadingIcon = {
                                                    Icon(DawaIcons.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                                                },
                                                onClick = {
                                                    menuOpen = false
                                                    sheetTarget = med
                                                    showSheet = true
                                                },
                                            )
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        if (isTracked) "Adjust Stock Tracking" else "Enable Stock Tracker",
                                                        fontSize = 13.sp,
                                                    )
                                                },
                                                leadingIcon = {
                                                    Icon(DawaIcons.Package, contentDescription = null, modifier = Modifier.size(15.dp))
                                                },
                                                onClick = {
                                                    menuOpen = false
                                                    sheetTarget = med
                                                    showSheet = true
                                                },
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Delete Medication", fontSize = 13.sp, color = palette.destructive) },
                                                leadingIcon = {
                                                    Icon(
                                                        DawaIcons.Trash2,
                                                        contentDescription = null,
                                                        tint = palette.destructive,
                                                        modifier = Modifier.size(15.dp),
                                                    )
                                                },
                                                onClick = {
                                                    menuOpen = false
                                                    deleteCandidate = med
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
        }

        Spacer(Modifier.height(92.dp))
    }
}

private data class MedCabinetStats(
    val total: Int,
    val inStock: Int,
    val lowStock: Int,
    val untracked: Int,
)

private data class FilterChipSpec(
    val id: String,
    val label: String,
    val count: Int,
    val dotColor: Color?,
)

@Composable
private fun SmallCircleIconAction(
    icon: ImageVector,
    tint: Color,
    contentDescription: String?,
    onClick: () -> Unit,
) {
    val palette = DawaTheme.palette
    Surface(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = palette.card,
        border = BorderStroke(1.dp, palette.border.copy(alpha = 0.75f)),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

@Composable
internal fun DawaSearchPillBar(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp),
        shape = CircleShape,
        color = palette.card,
        border = BorderStroke(1.dp, palette.border.copy(alpha = 0.85f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = DawaIcons.Search,
                contentDescription = null,
                tint = palette.mutedForeground,
                modifier = Modifier.size(15.dp),
            )
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = typo.body.copy(
                            fontSize = 13.5.sp,
                            color = palette.mutedForeground,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = typo.body.copy(
                        fontSize = 14.sp,
                        color = palette.foreground,
                    ),
                    cursorBrush = SolidColor(palette.primary),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (value.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .clickable { onValueChange("") },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = DawaIcons.ClosePlain,
                        contentDescription = "Clear search",
                        tint = palette.mutedForeground,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MedVaultScreen(
    repository: DawaRepository,
    onOpenPharmacies: () -> Unit,
    onOpenMedications: () -> Unit = {},
    onOpenMonograph: (String) -> Unit = {},
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val scope = rememberCoroutineScope()

    val medicines by repository.scopedMedicines.collectAsState()
    val reminders by repository.scopedReminders.collectAsState()

    var refillTarget by remember { mutableStateOf<Medicine?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("all") } // "all" | "in-stock" | "low-stock" | "critical" | "untracked"

    val medicineStatuses = remember(medicines, reminders) {
        medicines.map { med -> med to ScheduleLogic.calculateRefillStatus(med, reminders) }
    }
    val tracked = remember(medicineStatuses) { medicineStatuses.filter { it.first.currentQuantity != null } }
    val untracked = remember(medicineStatuses) { medicineStatuses.filter { it.first.currentQuantity == null } }

    val totalUnits = remember(tracked) { tracked.sumOf { (it.first.currentQuantity ?: 0.0).toInt() } }
    val criticalCount = remember(tracked) {
        tracked.count { (med, st) -> (med.currentQuantity ?: 0.0) <= 0.0 || st?.isLow == true }
    }
    val warningCount = remember(tracked) {
        tracked.count { (med, st) -> (med.currentQuantity ?: 0.0) > 0.0 && st?.isWarning == true && st.isLow != true }
    }
    val inStockCount = remember(tracked) {
        tracked.count { (med, st) -> (med.currentQuantity ?: 0.0) > 0.0 && st?.isLow != true && st?.isWarning != true }
    }

    val filteredTracked = remember(tracked, searchQuery, filter) {
        if (filter == "untracked") emptyList()
        else {
            val q = searchQuery.trim().lowercase()
            tracked
                .filter { (med, st) ->
                    if (q.isNotEmpty() &&
                        !med.name.lowercase().contains(q) &&
                        med.genericName?.lowercase()?.contains(q) != true
                    ) return@filter false
                    when (filter) {
                        "in-stock" -> (med.currentQuantity ?: 0.0) > 0.0 && st?.isLow != true && st?.isWarning != true
                        "low-stock" -> (med.currentQuantity ?: 0.0) > 0.0 && st?.isWarning == true && st.isLow != true
                        "critical" -> (med.currentQuantity ?: 0.0) <= 0.0 || st?.isLow == true
                        else -> true
                    }
                }
                .sortedWith(
                    compareBy<Pair<Medicine, com.dawainnovation.lens.core.data.repository.RefillStatus?>> { (med, st) ->
                        when {
                            (med.currentQuantity ?: 0.0) <= 0.0 -> 0
                            st?.isLow == true -> 1
                            st?.isWarning == true -> 2
                            else -> 3
                        }
                    }.thenBy { (med, _) -> med.currentQuantity ?: 0.0 }
                )
        }
    }

    val filteredUntracked = remember(untracked, searchQuery, filter) {
        if (filter != "all" && filter != "untracked") emptyList()
        else {
            val q = searchQuery.trim().lowercase()
            untracked.filter { (med, _) ->
                q.isEmpty() ||
                    med.name.lowercase().contains(q) ||
                    med.genericName?.lowercase()?.contains(q) == true
            }
        }
    }

    if (refillTarget != null) {
        val target = refillTarget!!
        ModalBottomSheet(
            onDismissRequest = { refillTarget = null },
            containerColor = palette.card,
        ) {
            RefillStockSheet(
                medicine = target,
                onDismiss = { refillTarget = null },
                onSave = { updated ->
                    scope.launch {
                        repository.updateMedicine(updated)
                        refillTarget = null
                    }
                },
            )
        }
    }

    val emerald = if (palette.isDark) Color(0xFF34D399) else Color(0xFF059669)
    val amber = if (palette.isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
    val rose = if (palette.isDark) Color(0xFFFB7185) else Color(0xFFE11D48)
    val teal = if (palette.isDark) Color(0xFF2DD4BF) else Color(0xFF0D9488)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // 01 / Unified Editorial Split Hero (MedVaultPage.tsx lines 794-824)
        ScreenHeroImage(
            assetPath = "images/screens/med-vault.webp",
            alt = "Organized smart medicine cabinet and pill bottles",
            indexLabel = "01",
            eyebrow = "Smart Inventory · Med Vault",
            title = "Track every refill before it runs low",
            accentWord = "runs low",
            subtitle = "Monitor live pill counts, projected days remaining, and 1,800+ verified NDA Uganda pharmacies.",
            actions = {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        modifier = Modifier
                            .height(36.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onOpenPharmacies),
                        shape = CircleShape,
                        color = palette.primary,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Icon(
                                imageVector = DawaIcons.Compass,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "NDA Pharmacies",
                                style = typo.caption.copy(
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White,
                                ),
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .height(36.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onOpenMedications),
                        shape = CircleShape,
                        color = palette.card,
                        border = BorderStroke(1.dp, palette.border),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Icon(
                                imageVector = DawaIcons.Pill,
                                contentDescription = null,
                                tint = palette.primary,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "All Medications",
                                style = typo.caption.copy(
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.foreground,
                                ),
                            )
                        }
                    }
                }
            },
        )

        // 02 / Deep Apothecary Teal Inventory Telemetry Panel (MedVaultPage.tsx lines 827-886)
        EditorialPanelCard(
            tone = JewelTone.TEAL,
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
                        label = "Live Inventory Overview",
                        dotColor = if (criticalCount > 0) Color(0xFFFB7185) else Color(0xFF34D399),
                        onDark = true,
                    )

                    Surface(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onOpenPharmacies),
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = DawaIcons.Compass,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = "Nearby Pharmacies",
                                style = typo.caption.copy(
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White,
                                ),
                            )
                        }
                    }
                }

                EditorialMetricStrip(
                    onDark = true,
                    items = listOf(
                        EditorialMetricItem(label = "Tracked Meds", value = "${tracked.size}"),
                        EditorialMetricItem(label = "Total Units", value = "$totalUnits"),
                        EditorialMetricItem(
                            label = "Critical Needs",
                            value = "$criticalCount",
                            tone = if (criticalCount > 0) MetricTone.DANGER else MetricTone.DEFAULT,
                        ),
                    ),
                )

                if (criticalCount > 0 || warningCount > 0) {
                    HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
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
                            Icon(
                                imageVector = DawaIcons.AlertTriangle,
                                contentDescription = null,
                                tint = if (criticalCount > 0) Color(0xFFFB7185) else Color(0xFFFCD34D),
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = if (criticalCount > 0) {
                                    "$criticalCount medicine${if (criticalCount > 1) "s" else ""} critically low or depleted"
                                } else {
                                    "$warningCount medicine${if (warningCount > 1) "s" else ""} running low on supply"
                                },
                                style = typo.caption.copy(
                                    fontSize = 12.5.sp,
                                    color = Color.White.copy(alpha = 0.84f),
                                ),
                            )
                        }

                        Surface(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(onClick = onOpenPharmacies),
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.20f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = DawaIcons.Compass,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = "Refill Map",
                                    style = typo.caption.copy(
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Color.White,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Search Bar + Filter Chips
        DawaSearchPillBar(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = "Search inventory by medicine or generic name...",
        )

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                FilterChipSpec("all", "All Inventory", tracked.size, null),
                FilterChipSpec("in-stock", "Good Supply", inStockCount, emerald),
                FilterChipSpec("low-stock", "Running Low", warningCount, amber),
                FilterChipSpec("critical", "Critical", criticalCount, rose),
                FilterChipSpec("untracked", "Untracked", untracked.size, palette.mutedForeground.copy(alpha = 0.55f)),
            ).forEach { chip ->
                val active = filter == chip.id
                Surface(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { filter = chip.id },
                    shape = CircleShape,
                    color = if (active) palette.primary else palette.card,
                    border = BorderStroke(1.dp, if (active) palette.primary else palette.border.copy(alpha = 0.85f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        if (chip.dotColor != null) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(if (active) Color.White else chip.dotColor),
                            )
                        }
                        Text(
                            text = chip.label,
                            style = typo.caption.copy(
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (active) Color.White else palette.mutedForeground,
                            ),
                        )
                        Text(
                            text = "${chip.count}",
                            style = typo.metricNumeral.copy(
                                fontSize = 11.5.sp,
                                color = if (active) Color.White.copy(alpha = 0.82f) else palette.mutedForeground,
                            ),
                        )
                    }
                }
            }
        }

        if (tracked.isEmpty() && untracked.isEmpty()) {
            EditorialCard(contentPadding = PaddingValues(vertical = 38.dp, horizontal = 24.dp)) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    InteractiveHairlineFigure(
                        kind = HairlineFigureKind.VAULT_BOTTLE,
                        size = 98.dp,
                        accentColor = teal,
                    )
                    Text(
                        text = "Med Vault is empty",
                        style = typo.displaySmall.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
                    )
                    Text(
                        text = "Add your medicines with pill counts to start tracking your stock and refill timelines.",
                        style = typo.caption.copy(fontSize = 13.sp, color = palette.mutedForeground),
                        textAlign = TextAlign.Center,
                    )
                    Surface(
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(onClick = onOpenMedications),
                        shape = RoundedCornerShape(16.dp),
                        color = teal,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(DawaIcons.Plus, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                            Text(
                                text = "MANAGE MEDICATIONS",
                                style = typo.monoEyebrow.copy(fontSize = 10.5.sp, color = Color.White),
                            )
                        }
                    }
                }
            }
        } else if (filteredTracked.isEmpty() && filteredUntracked.isEmpty()) {
            EditorialCard(contentPadding = PaddingValues(vertical = 36.dp, horizontal = 24.dp)) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(DawaIcons.Package, contentDescription = null, tint = teal, modifier = Modifier.size(26.dp))
                    Text("No matching medications", style = typo.body.copy(fontWeight = FontWeight.Bold))
                    Text(
                        text = "No items match your filter or search query.",
                        style = typo.caption.copy(color = palette.mutedForeground),
                    )
                    Text(
                        text = "Reset Filters",
                        style = typo.caption.copy(color = teal, fontWeight = FontWeight.Bold),
                        modifier = Modifier.clickable {
                            searchQuery = ""
                            filter = "all"
                        },
                    )
                }
            }
        } else {
            // 03 / Tracked Inventory Cards
            if (filteredTracked.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    EditorialSectionHeader(
                        index = "03",
                        label = "Tracked Inventory · ${filteredTracked.size}",
                        title = "Active",
                        accent = "supply",
                    )

                    filteredTracked.forEach { (med, status) ->
                        val accent = medicineAccentForKey(med.color)
                        val iconVec = medicineIconForKey(med.icon)
                        val cur = med.currentQuantity ?: 0.0
                        val tot = (med.totalQuantity ?: cur).coerceAtLeast(1.0)
                        val pct = ((cur / tot) * 100.0).roundToInt().coerceIn(0, 100)
                        val isOut = cur <= 0.0
                        val isCritical = isOut || status?.isLow == true
                        val isWarn = !isCritical && status?.isWarning == true

                        val (statusColor, statusText) = when {
                            isOut -> rose to "OUT OF STOCK"
                            isCritical -> rose to "CRITICAL SUPPLY"
                            isWarn -> amber to "RUNNING LOW"
                            else -> emerald to "IN STOCK"
                        }

                        var menuOpen by remember { mutableStateOf(false) }

                        EditorialCard(
                            cornerRadius = 24.dp,
                            borderColor = when {
                                isCritical -> rose.copy(alpha = 0.40f)
                                isWarn -> amber.copy(alpha = 0.40f)
                                else -> accent.copy(alpha = 0.25f)
                            },
                            contentPadding = PaddingValues(0.dp),
                        ) {
                            Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                                Box(
                                    modifier = Modifier
                                        .padding(vertical = 16.dp)
                                        .width(4.dp)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
                                        .background(statusColor),
                                )

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        // Progress Ring with centered elevated Gradient Icon Avatar
                                        StockRingCanvas(
                                            current = cur.toFloat(),
                                            total = tot.toFloat(),
                                            accent = accent,
                                            critical = isCritical,
                                            warning = isWarn,
                                            size = 74.dp,
                                            centerIcon = iconVec,
                                        )

                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.Top,
                                            ) {
                                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                                    FlowRow(
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                                    ) {
                                                        Text(
                                                            text = med.name,
                                                            style = typo.body.copy(
                                                                fontSize = 17.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = palette.foreground,
                                                            ),
                                                        )
                                                        if (med.dosage.isNotBlank()) {
                                                            Surface(
                                                                shape = CircleShape,
                                                                color = accent.copy(alpha = 0.12f),
                                                                border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
                                                            ) {
                                                                Text(
                                                                    text = med.dosage,
                                                                    style = typo.caption.copy(
                                                                        fontSize = 10.sp,
                                                                        fontWeight = FontWeight.Bold,
                                                                        color = accent,
                                                                    ),
                                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                                )
                                                            }
                                                        }
                                                    }
                                                    if (!med.genericName.isNullOrBlank()) {
                                                        Text(
                                                            text = med.genericName,
                                                            style = typo.caption.copy(
                                                                fontSize = 11.5.sp,
                                                                fontStyle = FontStyle.Italic,
                                                                color = palette.mutedForeground,
                                                            ),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    }
                                                }

                                                Surface(
                                                    shape = CircleShape,
                                                    color = statusColor.copy(alpha = 0.14f),
                                                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.30f)),
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(5.5.dp)
                                                                .clip(CircleShape)
                                                                .background(statusColor),
                                                        )
                                                        Text(
                                                            text = statusText,
                                                            style = typo.monoEyebrow.copy(
                                                                fontSize = 8.5.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = statusColor,
                                                            ),
                                                        )
                                                    }
                                                }
                                            }

                                            // Large Pill & Dose Count Row
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Text(
                                                    text = "${cur.toInt()}",
                                                    style = typo.metricNumeral.copy(
                                                        fontSize = 28.sp,
                                                        lineHeight = 30.sp,
                                                        fontWeight = FontWeight.Black,
                                                        color = when {
                                                            isCritical -> rose
                                                            isWarn -> amber
                                                            else -> palette.foreground
                                                        },
                                                    ),
                                                )
                                                Text(
                                                    text = "${med.unit ?: "units"} left",
                                                    style = typo.caption.copy(
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = palette.mutedForeground,
                                                    ),
                                                    modifier = Modifier.padding(top = 10.dp),
                                                )
                                                if (status != null) {
                                                    Surface(
                                                        shape = RoundedCornerShape(8.dp),
                                                        color = accent.copy(alpha = 0.11f),
                                                        border = BorderStroke(1.dp, accent.copy(alpha = 0.24f)),
                                                        modifier = Modifier.padding(top = 6.dp),
                                                    ) {
                                                        Text(
                                                            text = "${status.dosesRemaining} ${if (status.dosesRemaining == 1) "dose" else "doses"}",
                                                            style = typo.caption.copy(
                                                                fontSize = 11.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = accent,
                                                            ),
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = "($pct%)",
                                                    style = typo.caption.copy(
                                                        fontSize = 11.5.sp,
                                                        color = palette.mutedForeground.copy(alpha = 0.7f),
                                                    ),
                                                    modifier = Modifier.padding(top = 10.dp),
                                                )
                                            }

                                            // Linear Stock Progress Bar
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(6.dp)
                                                    .clip(CircleShape)
                                                    .background(palette.muted.copy(alpha = 0.55f)),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth((pct / 100f).coerceIn(0.03f, 1f))
                                                        .fillMaxHeight()
                                                        .clip(CircleShape)
                                                        .background(
                                                            when {
                                                                isCritical -> rose
                                                                isWarn -> amber
                                                                else -> accent
                                                            }
                                                        ),
                                                )
                                            }

                                            // Days remaining & frequency subtitle
                                            if (status != null) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = DawaIcons.Clock,
                                                        contentDescription = null,
                                                        tint = if (isCritical) rose else if (isWarn) amber else palette.foreground.copy(alpha = 0.8f),
                                                        modifier = Modifier.size(12.dp),
                                                    )
                                                    val freqInt = (med.frequencyPerDay ?: 1.0).toInt().coerceAtLeast(1)
                                                    Text(
                                                        text = if (isOut) {
                                                            "No doses left · Refill required"
                                                        } else {
                                                            "~${status.daysRemaining} day${if (status.daysRemaining != 1) "s" else ""} of supply · $freqInt dose${if (freqInt != 1) "s" else ""}/day"
                                                        },
                                                        style = typo.caption.copy(
                                                            fontSize = 11.5.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = if (isCritical) rose else if (isWarn) amber else palette.foreground.copy(alpha = 0.82f),
                                                        ),
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    HorizontalDivider(color = palette.border.copy(alpha = 0.5f))

                                    // Card Actions: Refill Stock + Find NDA Pharmacy + More (FDA Safety & Storage)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Surface(
                                                modifier = Modifier
                                                    .height(38.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable { refillTarget = med },
                                                shape = RoundedCornerShape(12.dp),
                                                color = if (isCritical) rose else palette.primary,
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 14.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = DawaIcons.RefreshCw,
                                                        contentDescription = null,
                                                        tint = Color.White,
                                                        modifier = Modifier.size(13.dp),
                                                    )
                                                    Text(
                                                        text = "Refill Stock",
                                                        style = typo.caption.copy(
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = Color.White,
                                                        ),
                                                    )
                                                }
                                            }

                                            Surface(
                                                modifier = Modifier
                                                    .height(38.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable(onClick = onOpenPharmacies),
                                                shape = RoundedCornerShape(12.dp),
                                                color = teal.copy(alpha = 0.11f),
                                                border = BorderStroke(1.dp, teal.copy(alpha = 0.28f)),
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 12.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = DawaIcons.Compass,
                                                        contentDescription = null,
                                                        tint = teal,
                                                        modifier = Modifier.size(13.dp),
                                                    )
                                                    Text(
                                                        text = "NDA Pharmacy",
                                                        style = typo.caption.copy(
                                                            fontSize = 11.5.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = teal,
                                                        ),
                                                    )
                                                }
                                            }
                                        }

                                        Box {
                                            Surface(
                                                modifier = Modifier
                                                    .size(38.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable { menuOpen = true },
                                                shape = RoundedCornerShape(12.dp),
                                                color = palette.card,
                                                border = BorderStroke(1.dp, palette.border.copy(alpha = 0.7f)),
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = DawaIcons.MoreVertical,
                                                        contentDescription = "Stock options",
                                                        tint = palette.mutedForeground,
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                }
                                            }

                                            DropdownMenu(
                                                expanded = menuOpen,
                                                onDismissRequest = { menuOpen = false },
                                            ) {
                                                DropdownMenuItem(
                                                    text = { Text("Find NDA Pharmacy", fontSize = 13.sp, color = teal) },
                                                    leadingIcon = {
                                                        Icon(DawaIcons.Compass, contentDescription = null, tint = teal, modifier = Modifier.size(15.dp))
                                                    },
                                                    onClick = {
                                                        menuOpen = false
                                                        onOpenPharmacies()
                                                    },
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("FDA Safety & Storage", fontSize = 13.sp) },
                                                    leadingIcon = {
                                                        Icon(DawaIcons.Info, contentDescription = null, tint = palette.primary, modifier = Modifier.size(15.dp))
                                                    },
                                                    onClick = {
                                                        menuOpen = false
                                                        onOpenMonograph(med.name)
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
            }

            // Untracked Medicines Section (MedVaultPage.tsx lines 1059-1078)
            if (filteredUntracked.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = DawaIcons.Info,
                            contentDescription = null,
                            tint = palette.mutedForeground,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = "NOT TRACKED IN MED VAULT (${filteredUntracked.size})",
                            style = typo.monoEyebrow.copy(
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.mutedForeground,
                            ),
                        )
                    }
                    Text(
                        text = "Add pill counts to these medicines to enable stock tracking and automatic refill alerts.",
                        style = typo.caption.copy(fontSize = 12.sp, color = palette.mutedForeground),
                    )

                    filteredUntracked.forEach { (med, _) ->
                        val accent = medicineAccentForKey(med.color)
                        val iconVec = medicineIconForKey(med.icon)
                        EditorialCard(
                            cornerRadius = 18.dp,
                            borderColor = accent.copy(alpha = 0.25f),
                            contentPadding = PaddingValues(14.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(13.dp))
                                        .background(
                                            Brush.linearGradient(
                                                colors = listOf(accent, accent.copy(alpha = 0.78f))
                                            )
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = iconVec,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = med.name,
                                            style = typo.body.copy(
                                                fontSize = 14.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = palette.foreground,
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (med.dosage.isNotBlank()) {
                                            Surface(
                                                shape = CircleShape,
                                                color = accent.copy(alpha = 0.12f),
                                                border = BorderStroke(1.dp, accent.copy(alpha = 0.24f)),
                                            ) {
                                                Text(
                                                    text = med.dosage,
                                                    style = typo.caption.copy(
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = accent,
                                                    ),
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp),
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = "Stock not tracked in Med Vault",
                                        style = typo.caption.copy(fontSize = 11.5.sp, color = palette.mutedForeground),
                                    )
                                }

                                Surface(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { refillTarget = med },
                                    shape = RoundedCornerShape(12.dp),
                                    color = teal.copy(alpha = 0.11f),
                                    border = BorderStroke(1.dp, teal.copy(alpha = 0.26f)),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = "Track Stock",
                                            style = typo.caption.copy(
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = teal,
                                            ),
                                        )
                                        Icon(
                                            imageVector = DawaIcons.ChevronRight,
                                            contentDescription = null,
                                            tint = teal,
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

        // Info Footer (MedVaultPage.tsx lines 1083-1096)
        if (tracked.isNotEmpty() || untracked.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = teal.copy(alpha = 0.06f),
                border = BorderStroke(1.dp, teal.copy(alpha = 0.18f)),
            ) {
                Row(
                    modifier = Modifier.padding(15.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = DawaIcons.Package,
                        contentDescription = null,
                        tint = teal,
                        modifier = Modifier.size(15.dp).padding(top = 1.dp),
                    )
                    Text(
                        text = "Med Vault automatically decreases your pill count each time you log a dose. You'll receive a native notification when you have 2 days of supply left.",
                        style = typo.caption.copy(
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            color = palette.mutedForeground,
                        ),
                    )
                }
            }
        }

        Spacer(Modifier.height(92.dp))
    }
}

@Composable
fun StockRingCanvas(
    current: Float,
    total: Float,
    accent: Color,
    critical: Boolean = false,
    warning: Boolean = false,
    size: Dp = 74.dp,
    centerIcon: ImageVector? = null,
) {
    val palette = DawaTheme.palette
    val ratio = if (total > 0f) (current / total).coerceIn(0f, 1f) else 0f
    val animRatio by animateFloatAsState(ratio, DawaMotion.editorialTween(700), label = "stockRing")
    val strokeColor = when {
        critical -> palette.destructive
        warning -> palette.warning
        else -> accent
    }

    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val sw = 5.5.dp.toPx()
            val arcSize = Size(this.size.width - sw, this.size.height - sw)
            val tl = Offset(sw / 2f, sw / 2f)
            drawArc(
                color = palette.muted,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = tl,
                size = arcSize,
                style = Stroke(width = sw),
            )
            drawArc(
                color = strokeColor,
                startAngle = -90f,
                sweepAngle = 360f * animRatio,
                useCenter = false,
                topLeft = tl,
                size = arcSize,
                style = Stroke(width = sw, cap = StrokeCap.Round),
            )
        }
        if (centerIcon != null) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(accent, accent.copy(alpha = 0.78f))
                        )
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(13.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = centerIcon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(19.dp),
                )
            }
        } else {
            Text(
                text = "${(ratio * 100).toInt()}%",
                style = DawaTheme.typography.monoEyebrow.copy(fontSize = 10.sp, color = strokeColor),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MedicineFormSheet(
    existing: Medicine?,
    onDismiss: () -> Unit,
    onSave: (Medicine) -> Unit,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val emerald = if (palette.isDark) Color(0xFF34D399) else Color(0xFF059669)
    val sapphireBtn = if (palette.isDark) Color(0xFF0071E3) else Color(0xFF0066CC)

    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var genericName by remember { mutableStateOf(existing?.genericName.orEmpty()) }
    var dosage by remember { mutableStateOf(existing?.dosage.orEmpty()) }
    var trackStock by remember { mutableStateOf(existing?.currentQuantity != null) }
    var qty by remember { mutableStateOf(existing?.currentQuantity?.toInt()?.toString().orEmpty()) }
    var total by remember { mutableStateOf(existing?.totalQuantity?.toInt()?.toString().orEmpty()) }
    var perDose by remember { mutableStateOf(existing?.dosagePerDose?.toString() ?: "1") }
    var freqPerDay by remember { mutableStateOf((existing?.frequencyPerDay ?: 1.0).toInt().toString()) }
    var unit by remember { mutableStateOf(existing?.unit ?: "tablets") }
    var colorKey by remember { mutableStateOf(existing?.color ?: "blue") }
    var iconKey by remember { mutableStateOf(existing?.icon ?: "pill") }
    var notes by remember { mutableStateOf(existing?.notes.orEmpty()) }

    val parsedQty = qty.toDoubleOrNull()
    val parsedTotal = total.toDoubleOrNull()
    val parsedPerDose = (perDose.toDoubleOrNull() ?: 1.0).coerceAtLeast(0.1)
    val parsedFreq = (freqPerDay.toDoubleOrNull() ?: 1.0).coerceAtLeast(1.0)
    val isOverCapacity = trackStock && parsedQty != null && parsedTotal != null && parsedTotal > 0.0 && parsedQty > parsedTotal
    val isStockInvalid = trackStock && (parsedQty == null || parsedQty < 0.0 || isOverCapacity)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (existing != null) "Edit Medication" else "Add Medication",
                style = typo.displayMedium.copy(fontSize = 23.sp, fontWeight = FontWeight.Bold),
            )
            Surface(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onDismiss),
                shape = CircleShape,
                color = palette.card,
                border = BorderStroke(1.dp, palette.border),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(DawaIcons.ClosePlain, contentDescription = "Close", tint = palette.mutedForeground, modifier = Modifier.size(15.dp))
                }
            }
        }

        // Basic Info
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Medicine Name *") },
            placeholder = { Text("e.g. Ibuprofen, Paracetamol, Coartem") },
            singleLine = true,
            shape = DawaShapes.inputField,
            modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
            value = dosage,
            onValueChange = { dosage = it },
            label = { Text("Strength / Dosage Description *") },
            placeholder = { Text("e.g. 500mg, 10ml, 1 tablet") },
            singleLine = true,
            shape = DawaShapes.inputField,
            modifier = Modifier.fillMaxWidth(),
        )

        // Quick Dosage Presets
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf("500mg", "250mg", "1 Pill", "2 Pills", "5ml", "10ml", "1 Puff").forEach { preset ->
                val selected = dosage == preset
                Surface(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { dosage = preset },
                    shape = CircleShape,
                    color = if (selected) palette.primary else palette.muted.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, if (selected) palette.primary else palette.border),
                ) {
                    Text(
                        text = preset,
                        style = typo.caption.copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (selected) Color.White else palette.mutedForeground,
                        ),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }
            }
        }

        OutlinedTextField(
            value = genericName,
            onValueChange = { genericName = it },
            label = { Text("Generic Name (Optional)") },
            placeholder = { Text("e.g. Acetaminophen") },
            singleLine = true,
            shape = DawaShapes.inputField,
            modifier = Modifier.fillMaxWidth(),
        )

        HorizontalDivider(color = palette.border)

        // Daily Frequency Presets (1x..4x/day)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "DAILY FREQUENCY",
                    style = typo.monoEyebrow.copy(fontSize = 10.sp, color = palette.mutedForeground),
                )
                Surface(
                    shape = CircleShape,
                    color = palette.primary.copy(alpha = 0.10f),
                ) {
                    val fInt = parsedFreq.toInt()
                    Text(
                        text = "$fInt dose${if (fInt != 1) "s" else ""}/day",
                        style = typo.caption.copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.primary,
                        ),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    Triple(1, "1x / day", "Once"),
                    Triple(2, "2x / day", "Twice"),
                    Triple(3, "3x / day", "3 times"),
                    Triple(4, "4x / day", "4 times"),
                ).forEach { (v, title, sub) ->
                    val sel = parsedFreq.toInt() == v
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { freqPerDay = v.toString() },
                        shape = RoundedCornerShape(14.dp),
                        color = if (sel) palette.primary else palette.muted.copy(alpha = 0.35f),
                        border = BorderStroke(1.dp, if (sel) palette.primary else palette.border),
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 9.dp, horizontal = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = title,
                                style = typo.caption.copy(
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (sel) Color.White else palette.foreground,
                                ),
                            )
                            Text(
                                text = sub,
                                style = typo.caption.copy(
                                    fontSize = 9.5.sp,
                                    color = if (sel) Color.White.copy(alpha = 0.8f) else palette.mutedForeground,
                                ),
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = palette.border)

        // Color Theme & Icon Picker + Live Visual Card Preview
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "MEDICATION THEME COLOR",
                style = typo.monoEyebrow.copy(fontSize = 10.sp, color = palette.mutedForeground),
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SWATCHES.forEach { (key, label) ->
                    val swatchColor = medicineAccentForKey(key)
                    val sel = colorKey == key
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { colorKey = key },
                        shape = RoundedCornerShape(14.dp),
                        color = if (sel) palette.primary.copy(alpha = 0.10f) else Color.Transparent,
                        border = BorderStroke(1.dp, if (sel) palette.primary else palette.border.copy(alpha = 0.65f)),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (sel) {
                                    Icon(DawaIcons.CheckPlain, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                }
                            }
                            Text(
                                text = label,
                                style = typo.caption.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = palette.mutedForeground),
                            )
                        }
                    }
                }
            }

            Text(
                text = "MEDICATION ICON",
                style = typo.monoEyebrow.copy(fontSize = 10.sp, color = palette.mutedForeground),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ICON_CHOICES.forEach { (key, vec) ->
                    val sel = iconKey == key
                    Surface(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { iconKey = key },
                        shape = RoundedCornerShape(14.dp),
                        color = if (sel) palette.primary else palette.muted.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, if (sel) palette.primary else palette.border),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = vec,
                                contentDescription = key,
                                tint = if (sel) Color.White else palette.mutedForeground,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            // Live Visual Card Preview
            val previewAccent = medicineAccentForKey(colorKey)
            val previewIcon = medicineIconForKey(iconKey)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = palette.card,
                border = BorderStroke(1.dp, previewAccent.copy(alpha = 0.32f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Brush.linearGradient(listOf(previewAccent, previewAccent.copy(alpha = 0.78f)))),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(previewIcon, contentDescription = null, tint = Color.White, modifier = Modifier.size(21.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = name.trim().ifBlank { "Medicine Name" },
                                    style = typo.body.copy(fontSize = 14.5.sp, fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = previewAccent.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, previewAccent.copy(alpha = 0.25f)),
                                ) {
                                    Text(
                                        text = dosage.trim().ifBlank { "Dosage" },
                                        style = typo.caption.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = previewAccent),
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            Text(
                                text = genericName.trim().ifBlank { "Live Appearance Preview" },
                                style = typo.caption.copy(fontSize = 11.sp, fontStyle = FontStyle.Italic, color = palette.mutedForeground),
                                maxLines = 1,
                            )
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = emerald.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, emerald.copy(alpha = 0.28f)),
                    ) {
                        Text(
                            text = "PREVIEW",
                            style = typo.monoEyebrow.copy(fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = emerald),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }
        }

        // Stock Tracking Toggle Card
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = palette.muted.copy(alpha = 0.30f),
            border = BorderStroke(1.dp, palette.border),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(15.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = "Track Stock (Link to Med Vault)",
                        style = typo.body.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                    )
                    Text(
                        text = "Keep track of pill quantity and receive automatic refill notices.",
                        style = typo.caption.copy(fontSize = 11.5.sp, color = palette.mutedForeground),
                    )
                }
                Switch(
                    checked = trackStock,
                    onCheckedChange = { enabled ->
                        trackStock = enabled
                        if (enabled && qty.isBlank()) {
                            qty = "30"
                            if (total.isBlank()) total = "30"
                        }
                    },
                )
            }
        }

        AnimatedVisibility(visible = trackStock) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = qty,
                        onValueChange = { qty = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Stock on Hand") },
                        singleLine = true,
                        shape = DawaShapes.inputField,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = total,
                        onValueChange = { total = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Total Pack Size") },
                        singleLine = true,
                        isError = isOverCapacity,
                        shape = DawaShapes.inputField,
                        modifier = Modifier.weight(1f),
                    )
                }

                OutlinedTextField(
                    value = perDose,
                    onValueChange = { perDose = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Units per Dose") },
                    singleLine = true,
                    shape = DawaShapes.inputField,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    UNITS.forEach { u ->
                        val sel = unit == u
                        Surface(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { unit = u },
                            shape = CircleShape,
                            color = if (sel) palette.primary else palette.secondary,
                            border = BorderStroke(1.dp, if (sel) palette.primary else palette.border),
                        ) {
                            Text(
                                text = u,
                                color = if (sel) Color.White else palette.foreground,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }

                if (parsedQty != null && parsedQty >= 0.0) {
                    val dosesInStock = floor(parsedQty / parsedPerDose).toInt()
                    val daysSupply = floor(parsedQty / (parsedPerDose * parsedFreq)).toInt()
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = palette.muted.copy(alpha = 0.35f),
                        border = BorderStroke(1.dp, palette.border),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Daily Intake Rate:", style = typo.caption.copy(fontWeight = FontWeight.Medium))
                                Text(
                                    text = "${(parsedPerDose * parsedFreq).toInt()} $unit/day",
                                    style = typo.caption.copy(color = palette.mutedForeground),
                                )
                            }
                            HorizontalDivider(color = palette.border)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(14.dp),
                                    color = palette.card,
                                    border = BorderStroke(1.dp, palette.border),
                                ) {
                                    Column(modifier = Modifier.padding(11.dp)) {
                                        Text("Doses in Stock", style = typo.caption.copy(fontSize = 10.5.sp, color = palette.mutedForeground))
                                        Text("$dosesInStock doses", style = typo.body.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold))
                                    }
                                }
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(14.dp),
                                    color = palette.card,
                                    border = BorderStroke(1.dp, palette.border),
                                ) {
                                    Column(modifier = Modifier.padding(11.dp)) {
                                        Text("Days of Supply", style = typo.caption.copy(fontSize = 10.5.sp, color = palette.mutedForeground))
                                        Text("~$daysSupply days", style = typo.body.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold))
                                    }
                                }
                            }
                        }
                    }
                }

                if (isOverCapacity) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(DawaIcons.AlertTriangle, contentDescription = null, tint = palette.destructive, modifier = Modifier.size(14.dp))
                        Text(
                            text = "Stock on hand cannot exceed total pack size.",
                            style = typo.caption.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = palette.destructive),
                        )
                    }
                }
            }
        }

        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text("Medication Notes (Optional)") },
            placeholder = { Text("e.g. Take with food, keep refrigerated") },
            shape = DawaShapes.inputField,
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onDismiss),
                shape = RoundedCornerShape(14.dp),
                color = palette.card,
                border = BorderStroke(1.dp, palette.border),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("Cancel", style = typo.caption.copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium))
                }
            }

            val canSave = name.isNotBlank() && dosage.isNotBlank() && !isStockInvalid
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(enabled = canSave) {
                        val qVal = parsedQty
                        val tVal = parsedTotal
                        onSave(
                            Medicine(
                                id = existing?.id.orEmpty(),
                                name = name.trim(),
                                genericName = genericName.trim().ifBlank { null },
                                dosage = dosage.trim(),
                                currentQuantity = if (trackStock) qVal else null,
                                totalQuantity = if (trackStock) (tVal?.takeIf { it > 0.0 } ?: qVal) else null,
                                dosagePerDose = if (trackStock) parsedPerDose else null,
                                frequencyPerDay = parsedFreq,
                                unit = if (trackStock) unit else null,
                                color = colorKey,
                                icon = iconKey,
                                notes = notes.trim().ifBlank { null },
                                rxcui = existing?.rxcui,
                                addedAt = existing?.addedAt.orEmpty(),
                                patientId = existing?.patientId,
                                isConflict = false,
                            )
                        )
                    },
                shape = RoundedCornerShape(14.dp),
                color = if (canSave) sapphireBtn else sapphireBtn.copy(alpha = 0.45f),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = if (existing != null) "Update Medication" else "Save Medication",
                        style = typo.caption.copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Color.White),
                    )
                }
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun RefillStockSheet(
    medicine: Medicine,
    onDismiss: () -> Unit,
    onSave: (Medicine) -> Unit,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography

    var qty by remember {
        mutableStateOf((medicine.currentQuantity ?: medicine.totalQuantity ?: 30.0).toInt().toString())
    }
    var total by remember {
        mutableStateOf((medicine.totalQuantity ?: medicine.currentQuantity ?: 30.0).toInt().toString())
    }
    var perDose by remember { mutableStateOf((medicine.dosagePerDose ?: 1.0).toString()) }
    var freqPerDay by remember { mutableStateOf((medicine.frequencyPerDay ?: 1.0).toInt().toString()) }
    var unit by remember { mutableStateOf(medicine.unit ?: "tablets") }

    val parsedQty = qty.toDoubleOrNull()
    val parsedTotal = total.toDoubleOrNull()
    val parsedPerDose = (perDose.toDoubleOrNull() ?: 1.0).coerceAtLeast(0.1)
    val parsedFreq = (freqPerDay.toDoubleOrNull() ?: 1.0).coerceAtLeast(1.0)
    val isOverCapacity = parsedQty != null && parsedTotal != null && parsedTotal > 0.0 && parsedQty > parsedTotal
    val isInvalid = parsedQty == null || parsedQty < 0.0 || isOverCapacity

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "Update Stock & Frequency",
                style = typo.displayMedium.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold),
            )
            Text(
                text = "${medicine.name} · Current: ${medicine.currentQuantity?.toInt() ?: "—"} ${medicine.unit ?: "units"}",
                style = typo.caption.copy(fontSize = 12.sp, color = palette.mutedForeground),
            )
        }

        OutlinedTextField(
            value = qty,
            onValueChange = { qty = it.filter { c -> c.isDigit() || c == '.' } },
            label = { Text("Pills / Units you have right now") },
            singleLine = true,
            isError = isOverCapacity,
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth(),
        )

        if (isOverCapacity) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(DawaIcons.AlertTriangle, contentDescription = null, tint = palette.destructive, modifier = Modifier.size(14.dp))
                Text(
                    text = "Remaining stock (${parsedQty?.toInt()}) cannot exceed total capacity (${parsedTotal?.toInt()}).",
                    style = typo.caption.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = palette.destructive),
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = perDose,
                onValueChange = { perDose = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("Pills per dose") },
                singleLine = true,
                shape = CircleShape,
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = total,
                onValueChange = { total = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("Full pack size") },
                singleLine = true,
                shape = CircleShape,
                modifier = Modifier.weight(1f),
            )
        }

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            UNITS.forEach { u ->
                val sel = unit == u
                Surface(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { unit = u },
                    shape = CircleShape,
                    color = if (sel) palette.primary else palette.secondary,
                    border = BorderStroke(1.dp, if (sel) palette.primary else palette.border),
                ) {
                    Text(
                        text = u,
                        color = if (sel) Color.White else palette.foreground,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }

        // Daily Frequency Tiles (1x..4x/day)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "DAILY FREQUENCY",
                    style = typo.monoEyebrow.copy(fontSize = 10.sp, color = palette.mutedForeground),
                )
                val fInt = parsedFreq.toInt()
                Surface(shape = CircleShape, color = palette.primary.copy(alpha = 0.10f)) {
                    Text(
                        text = "$fInt dose${if (fInt != 1) "s" else ""}/day",
                        style = typo.caption.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = palette.primary),
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp),
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    Triple(1, "1x / day", "Once"),
                    Triple(2, "2x / day", "Twice"),
                    Triple(3, "3x / day", "3 times"),
                    Triple(4, "4x / day", "4 times"),
                ).forEach { (v, title, sub) ->
                    val sel = parsedFreq.toInt() == v
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { freqPerDay = v.toString() },
                        shape = RoundedCornerShape(14.dp),
                        color = if (sel) palette.primary else palette.muted.copy(alpha = 0.35f),
                        border = BorderStroke(1.dp, if (sel) palette.primary else palette.border),
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = title,
                                style = typo.caption.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (sel) Color.White else palette.foreground,
                                ),
                            )
                            Text(
                                text = sub,
                                style = typo.caption.copy(
                                    fontSize = 9.sp,
                                    color = if (sel) Color.White.copy(alpha = 0.82f) else palette.mutedForeground,
                                ),
                            )
                        }
                    }
                }
            }
        }

        // Live Dose vs Day Breakdown Preview
        if (parsedQty != null && parsedQty >= 0.0) {
            val dosesRemaining = floor(parsedQty / parsedPerDose).toInt()
            val daysSupply = floor(parsedQty / (parsedPerDose * parsedFreq)).toInt()
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = palette.muted.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, palette.border),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Daily Dosage:", style = typo.caption.copy(fontWeight = FontWeight.SemiBold))
                        Text(
                            text = "${(parsedPerDose * parsedFreq).toInt()} $unit/day",
                            style = typo.caption.copy(color = palette.mutedForeground),
                        )
                    }
                    HorizontalDivider(color = palette.border)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            color = palette.card,
                            border = BorderStroke(1.dp, palette.border),
                        ) {
                            Column(modifier = Modifier.padding(11.dp)) {
                                Text("DOSES REMAINING", style = typo.monoEyebrow.copy(fontSize = 9.sp, color = palette.mutedForeground))
                                Text("$dosesRemaining doses", style = typo.body.copy(fontSize = 15.5.sp, fontWeight = FontWeight.Bold))
                            }
                        }
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            color = palette.card,
                            border = BorderStroke(1.dp, palette.border),
                        ) {
                            Column(modifier = Modifier.padding(11.dp)) {
                                Text("DAYS OF SUPPLY", style = typo.monoEyebrow.copy(fontSize = 9.sp, color = palette.mutedForeground))
                                Text("~$daysSupply days", style = typo.body.copy(fontSize = 15.5.sp, fontWeight = FontWeight.Bold))
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onDismiss),
                shape = CircleShape,
                color = palette.card,
                border = BorderStroke(1.dp, palette.border),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("Cancel", style = typo.caption.copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold))
                }
            }

            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(CircleShape)
                    .clickable(enabled = !isInvalid) {
                        val q = parsedQty ?: return@clickable
                        val t = (parsedTotal?.takeIf { it > 0.0 } ?: q).coerceAtLeast(q)
                        onSave(
                            medicine.copy(
                                currentQuantity = q,
                                totalQuantity = t,
                                dosagePerDose = parsedPerDose,
                                frequencyPerDay = parsedFreq,
                                unit = unit,
                                isConflict = false,
                            )
                        )
                    },
                shape = CircleShape,
                color = if (!isInvalid) palette.primary else palette.primary.copy(alpha = 0.45f),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "Save Stock",
                        style = typo.caption.copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Color.White),
                    )
                }
            }
        }

        Spacer(Modifier.height(22.dp))
    }
}
