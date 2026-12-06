package com.dawainnovation.lens.feature.medications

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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocalPharmacy
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.dawainnovation.lens.core.data.model.Medicine
import com.dawainnovation.lens.core.data.repository.DawaRepository
import com.dawainnovation.lens.core.data.repository.ScheduleLogic
import com.dawainnovation.lens.ui.components.EditorialCard
import com.dawainnovation.lens.ui.components.EditorialEyebrow
import com.dawainnovation.lens.ui.components.EditorialMetricItem
import com.dawainnovation.lens.ui.components.EditorialMetricStrip
import com.dawainnovation.lens.ui.components.EditorialPillButton
import com.dawainnovation.lens.ui.components.EditorialSectionHeader
import com.dawainnovation.lens.ui.components.MetricTone
import com.dawainnovation.lens.ui.theme.DawaJewelBrushes
import com.dawainnovation.lens.ui.theme.DawaMotion
import com.dawainnovation.lens.ui.theme.DawaShapes
import com.dawainnovation.lens.ui.theme.DawaTheme
import kotlinx.coroutines.launch

private val UNITS = listOf("tablets", "capsules", "ml", "puffs", "drops", "units")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedicationsScreen(
    repository: DawaRepository,
    onCreateReminder: (String, String) -> Unit,
    onOpenMonograph: (String) -> Unit,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val scope = rememberCoroutineScope()

    val medicines by repository.scopedMedicines.collectAsState()
    val reminders by repository.scopedReminders.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    var sheetTarget by remember { mutableStateOf<Medicine?>(null) }
    var showSheet by remember { mutableStateOf(false) }
    var deleteCandidate by remember { mutableStateOf<Medicine?>(null) }

    val filtered = remember(medicines, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) medicines
        else medicines.filter {
            it.name.lowercase().contains(q) ||
                (it.genericName?.lowercase()?.contains(q) == true) ||
                it.dosage.lowercase().contains(q)
        }
    }

    if (deleteCandidate != null) {
        val m = deleteCandidate!!
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text("Remove ${m.name}?") },
            text = { Text("Remove this medication from your active cabinet?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch { repository.deleteMedicine(m.id) }
                        deleteCandidate = null
                    }
                ) {
                    Text("Remove", color = palette.destructive)
                }
            },
            dismissButton = { TextButton(onClick = { deleteCandidate = null }) { Text("Cancel") } },
        )
    }

    if (showSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSheet = false },
            containerColor = palette.card,
        ) {
            MedicineFormSheet(
                existing = sheetTarget,
                onSave = { med ->
                    scope.launch {
                        if (sheetTarget != null) repository.updateMedicine(med)
                        else repository.addMedicine(med)
                        showSheet = false
                    }
                },
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        EditorialSectionHeader(
            index = "01",
            label = "Prescription Registry",
            title = "Active",
            accent = "cabinet",
            action = {
                Surface(
                    modifier = Modifier.clickable {
                        sheetTarget = null
                        showSheet = true
                    },
                    shape = CircleShape,
                    color = palette.primary,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                        Text("Add", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            },
        )

        val trackedCount = medicines.count { it.currentQuantity != null }
        val lowCount = medicines.count { m ->
            val st = ScheduleLogic.calculateRefillStatus(m, reminders)
            st?.isLow == true || st?.isOutOfStock == true
        }
        EditorialCard {
            EditorialMetricStrip(
                items = listOf(
                    EditorialMetricItem("Total Meds", "${medicines.size}", tone = MetricTone.PRIMARY),
                    EditorialMetricItem("Stock Tracked", "$trackedCount", tone = MetricTone.SUCCESS),
                    EditorialMetricItem("Needs Refill", "$lowCount", tone = if (lowCount > 0) MetricTone.DANGER else MetricTone.DEFAULT),
                )
            )
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search active cabinet...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            shape = DawaShapes.pill,
            modifier = Modifier.fillMaxWidth(),
        )

        if (filtered.isEmpty()) {
            EditorialCard {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Default.Medication, contentDescription = null, tint = palette.mutedForeground, modifier = Modifier.size(32.dp))
                    Text("Your cabinet is empty", style = typo.body.copy(fontWeight = FontWeight.Medium))
                    EditorialPillButton(
                        text = "Add First Medicine",
                        onClick = {
                            sheetTarget = null
                            showSheet = true
                        },
                    )
                }
            }
        } else {
            filtered.forEach { med ->
                val accent = DawaJewelBrushes.accentForKey(med.color)
                EditorialCard(borderColor = accent.copy(alpha = 0.30f), contentPadding = PaddingValues(16.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                                    Text(med.name, style = typo.body.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.5.sp))
                                    val sub = listOfNotNull(
                                        med.genericName?.takeIf { it.isNotBlank() },
                                        med.dosage.takeIf { it.isNotBlank() },
                                        med.currentQuantity?.let { "${it.toInt()} ${med.unit ?: "units"} left" },
                                    ).joinToString(" · ")
                                    if (sub.isNotBlank()) {
                                        Text(sub, style = typo.caption.copy(color = palette.mutedForeground))
                                    }
                                }
                            }
                            Row {
                                IconButton(onClick = { onOpenMonograph(med.name) }) {
                                    Icon(Icons.Default.Info, contentDescription = "Monograph", tint = palette.primary, modifier = Modifier.size(19.dp))
                                }
                                IconButton(
                                    onClick = {
                                        sheetTarget = med
                                        showSheet = true
                                    }
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit", tint = palette.mutedForeground, modifier = Modifier.size(19.dp))
                                }
                                IconButton(onClick = { deleteCandidate = med }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = palette.destructive, modifier = Modifier.size(19.dp))
                                }
                            }
                        }

                        if (med.isConflict == true) {
                            Text(
                                text = "⚠️ Sync conflict flagged during local-to-cloud merge — verify quantity.",
                                style = typo.caption.copy(color = palette.warning),
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                modifier = Modifier.clickable { onCreateReminder(med.name, med.dosage) },
                                shape = CircleShape,
                                color = palette.secondary,
                                border = BorderStroke(1.dp, palette.border),
                            ) {
                                Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Notifications, contentDescription = null, tint = palette.primary, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Set Schedule", style = typo.caption.copy(color = palette.foreground))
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedVaultScreen(
    repository: DawaRepository,
    onOpenPharmacies: () -> Unit,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val scope = rememberCoroutineScope()

    val medicines by repository.scopedMedicines.collectAsState()
    val reminders by repository.scopedReminders.collectAsState()
    var refillTarget by remember { mutableStateOf<Medicine?>(null) }

    val totalUnits = medicines.sumOf { (it.currentQuantity ?: 0.0).toInt() }
    val lowCount = medicines.count { m ->
        val st = ScheduleLogic.calculateRefillStatus(m, reminders)
        st?.isLow == true || st?.isOutOfStock == true
    }

    if (refillTarget != null) {
        val target = refillTarget!!
        ModalBottomSheet(
            onDismissRequest = { refillTarget = null },
            containerColor = palette.card,
        ) {
            RefillStockSheet(
                medicine = target,
                onSave = { updated ->
                    scope.launch {
                        repository.updateMedicine(updated)
                        refillTarget = null
                    }
                },
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // MedVault Hero Banner
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(172.dp)
                .clip(RoundedCornerShape(26.dp))
                .border(1.dp, palette.border, RoundedCornerShape(26.dp)),
        ) {
            AsyncImage(
                model = "file:///android_asset/images/screens/med-vault.webp",
                contentDescription = "Med Vault",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.2f), Color.Black.copy(alpha = 0.82f))))
            )
            Column(
                modifier = Modifier.align(Alignment.BottomStart).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                EditorialEyebrow(index = "03", label = "Inventory & NDA Refill", onDark = true)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text("Med Vault", style = typo.displayMedium.copy(color = Color.White))
                    Surface(
                        modifier = Modifier.clickable(onClick = onOpenPharmacies),
                        shape = CircleShape,
                        color = Color(0xFF0D9488),
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.LocalPharmacy, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Find Pharmacy", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        EditorialCard {
            EditorialMetricStrip(
                items = listOf(
                    EditorialMetricItem("Vault Units", "$totalUnits", tone = MetricTone.PRIMARY),
                    EditorialMetricItem("Tracked Meds", "${medicines.count { it.currentQuantity != null }}", tone = MetricTone.SUCCESS),
                    EditorialMetricItem("Critical Low", "$lowCount", tone = if (lowCount > 0) MetricTone.DANGER else MetricTone.DEFAULT),
                )
            )
        }

        if (medicines.isEmpty()) {
            EditorialCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Default.Inventory2, contentDescription = null, tint = palette.mutedForeground)
                    Text("Add medications in your Active Cabinet to monitor remaining doses and refill timelines.", style = typo.body.copy(fontSize = 14.sp, color = palette.mutedForeground))
                }
            }
        } else {
            medicines.forEach { med ->
                val status = ScheduleLogic.calculateRefillStatus(med, reminders)
                val accent = DawaJewelBrushes.accentForKey(med.color)
                val cur = med.currentQuantity ?: 0.0
                val tot = (med.totalQuantity ?: cur).coerceAtLeast(1.0)

                EditorialCard(
                    borderColor = when {
                        status?.isOutOfStock == true || status?.isLow == true -> palette.destructive.copy(alpha = 0.4f)
                        status?.isWarning == true -> palette.warning.copy(alpha = 0.4f)
                        else -> palette.border
                    }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            StockRingCanvas(
                                current = cur.toFloat(),
                                total = tot.toFloat(),
                                accent = accent,
                                critical = status?.isOutOfStock == true || status?.isLow == true,
                                warning = status?.isWarning == true,
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(med.name, style = typo.body.copy(fontWeight = FontWeight.SemiBold, fontSize = 16.sp))
                                Text(
                                    text = if (med.currentQuantity != null) {
                                        "${cur.toInt()} / ${tot.toInt()} ${med.unit ?: "units"}"
                                    } else {
                                        "Stock tracking not configured"
                                    },
                                    style = typo.caption.copy(color = palette.mutedForeground),
                                )
                                if (status != null) {
                                    val daysMsg = when {
                                        status.isOutOfStock -> "Out of stock — refill now"
                                        else -> "~${status.daysRemaining} days (${status.dosesRemaining} doses) left"
                                    }
                                    Text(
                                        text = daysMsg,
                                        style = typo.caption.copy(
                                            color = if (status.isLow || status.isOutOfStock) palette.destructive else palette.primary,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                    )
                                }
                            }
                        }

                        Surface(
                            modifier = Modifier.clickable { refillTarget = med },
                            shape = CircleShape,
                            color = palette.primary.copy(alpha = 0.12f),
                        ) {
                            Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Refresh, contentDescription = null, tint = palette.primary, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Refill", style = typo.caption.copy(color = palette.primary, fontWeight = FontWeight.SemiBold))
                            }
                        }
                    }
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
    size: Dp = 62.dp,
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
            val sw = 5.dp.toPx()
            val arcSize = Size(this.size.width - sw, this.size.height - sw)
            val tl = Offset(sw / 2f, sw / 2f)
            drawArc(
                color = palette.border,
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
        Text(
            text = "${(ratio * 100).toInt()}%",
            style = DawaTheme.typography.monoEyebrow.copy(fontSize = 10.sp, color = strokeColor),
        )
    }
}

@Composable
private fun MedicineFormSheet(
    existing: Medicine?,
    onSave: (Medicine) -> Unit,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography

    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var genericName by remember { mutableStateOf(existing?.genericName.orEmpty()) }
    var dosage by remember { mutableStateOf(existing?.dosage.orEmpty()) }
    var trackStock by remember { mutableStateOf(existing?.currentQuantity != null || existing == null) }
    var qty by remember { mutableStateOf(existing?.currentQuantity?.toInt()?.toString() ?: "30") }
    var total by remember { mutableStateOf(existing?.totalQuantity?.toInt()?.toString() ?: "30") }
    var perDose by remember { mutableStateOf(existing?.dosagePerDose?.toString() ?: "1") }
    var freqPerDay by remember { mutableStateOf(existing?.frequencyPerDay?.toInt()?.toString() ?: "1") }
    var unit by remember { mutableStateOf(existing?.unit ?: "tablets") }
    var colorKey by remember { mutableStateOf(existing?.color ?: "blue") }
    var notes by remember { mutableStateOf(existing?.notes.orEmpty()) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = if (existing != null) "Edit Medication" else "Add to Cabinet",
            style = typo.displaySmall,
        )
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Medicine Name *") },
            singleLine = true,
            shape = DawaShapes.inputField,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = genericName,
            onValueChange = { genericName = it },
            label = { Text("Generic Substance (optional)") },
            singleLine = true,
            shape = DawaShapes.inputField,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = dosage,
            onValueChange = { dosage = it },
            label = { Text("Strength / Dosage (e.g. 500mg) *") },
            singleLine = true,
            shape = DawaShapes.inputField,
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Track Stock in Med Vault", style = typo.body.copy(fontSize = 14.5.sp))
            Switch(checked = trackStock, onCheckedChange = { trackStock = it })
        }

        if (trackStock) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = qty,
                    onValueChange = { qty = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("On Hand") },
                    singleLine = true,
                    shape = DawaShapes.inputField,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = total,
                    onValueChange = { total = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Pack Size") },
                    singleLine = true,
                    shape = DawaShapes.inputField,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = perDose,
                    onValueChange = { perDose = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Units / Dose") },
                    singleLine = true,
                    shape = DawaShapes.inputField,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = freqPerDay,
                    onValueChange = { freqPerDay = it.filter { c -> c.isDigit() } },
                    label = { Text("Doses / Day") },
                    singleLine = true,
                    shape = DawaShapes.inputField,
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
                        modifier = Modifier.clickable { unit = u },
                        shape = CircleShape,
                        color = if (sel) palette.primary else palette.secondary,
                    ) {
                        Text(u, color = if (sel) Color.White else palette.foreground, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("blue", "emerald", "violet", "rose", "amber", "slate").forEach { sw ->
                val c = DawaJewelBrushes.accentForKey(sw)
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(c)
                        .clickable { colorKey = sw },
                    contentAlignment = Alignment.Center,
                ) {
                    if (colorKey == sw) Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                }
            }
        }

        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text("Instructions / Notes") },
            shape = DawaShapes.inputField,
            modifier = Modifier.fillMaxWidth(),
        )

        EditorialPillButton(
            text = if (existing != null) "Save Changes" else "Save Medication",
            enabled = name.isNotBlank() && dosage.isNotBlank(),
            onClick = {
                val qVal = qty.toDoubleOrNull()
                val tVal = total.toDoubleOrNull()
                onSave(
                    Medicine(
                        id = existing?.id.orEmpty(),
                        name = name.trim(),
                        genericName = genericName.trim().ifBlank { null },
                        dosage = dosage.trim(),
                        currentQuantity = if (trackStock) qVal else null,
                        totalQuantity = if (trackStock) (tVal?.takeIf { it >= (qVal ?: 0.0) } ?: qVal) else null,
                        dosagePerDose = perDose.toDoubleOrNull() ?: 1.0,
                        frequencyPerDay = freqPerDay.toDoubleOrNull() ?: 1.0,
                        unit = unit,
                        color = colorKey,
                        notes = notes.trim().ifBlank { null },
                        addedAt = existing?.addedAt.orEmpty(),
                        patientId = existing?.patientId,
                    )
                )
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun RefillStockSheet(
    medicine: Medicine,
    onSave: (Medicine) -> Unit,
) {
    val typo = DawaTheme.typography
    var qty by remember { mutableStateOf((medicine.totalQuantity ?: 30.0).toInt().toString()) }
    var total by remember { mutableStateOf((medicine.totalQuantity ?: 30.0).toInt().toString()) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Refill ${medicine.name}", style = typo.displaySmall)
        OutlinedTextField(
            value = qty,
            onValueChange = { qty = it.filter { c -> c.isDigit() || c == '.' } },
            label = { Text("New Quantity on Hand (${medicine.unit ?: "units"})") },
            singleLine = true,
            shape = DawaShapes.inputField,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = total,
            onValueChange = { total = it.filter { c -> c.isDigit() || c == '.' } },
            label = { Text("Full Pack Capacity") },
            singleLine = true,
            shape = DawaShapes.inputField,
            modifier = Modifier.fillMaxWidth(),
        )
        EditorialPillButton(
            text = "Confirm Refill",
            onClick = {
                val q = qty.toDoubleOrNull() ?: return@EditorialPillButton
                val t = (total.toDoubleOrNull() ?: q).coerceAtLeast(q)
                onSave(medicine.copy(currentQuantity = q, totalQuantity = t, isConflict = false))
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))
    }
}
