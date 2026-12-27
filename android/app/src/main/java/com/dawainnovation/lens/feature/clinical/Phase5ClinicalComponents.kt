package com.dawainnovation.lens.feature.clinical

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dawainnovation.lens.core.data.model.Medicine
import com.dawainnovation.lens.core.data.model.Reminder
import com.dawainnovation.lens.core.data.model.WellnessLog
import com.dawainnovation.lens.core.data.repository.DawaRepository
import com.dawainnovation.lens.core.data.repository.ScheduleLogic
import com.dawainnovation.lens.core.util.NativePdfReportGenerator
import com.dawainnovation.lens.core.util.TravelTimezoneCalculator
import com.dawainnovation.lens.core.util.VitalTone
import com.dawainnovation.lens.core.util.VitalsLogic
import com.dawainnovation.lens.ui.components.EditorialCard
import com.dawainnovation.lens.ui.theme.DawaShapes
import com.dawainnovation.lens.ui.theme.DawaTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private const val TRAVEL_BACKUP_PREFS = "dawa_travel_shift_backup_v1"
private const val TRAVEL_BACKUP_KEY = "original_times_json"
private const val TRAVEL_BACKUP_DEST_KEY = "destination_name"

@Composable
fun CaregiverSharingCard(repository: DawaRepository) {
    val context = LocalContext.current
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val scope = rememberCoroutineScope()

    val uid = repository.activeCloudUid()
    if (uid == null) return

    var myCaregivers by remember { mutableStateOf<List<DawaRepository.CaregiverLinkUi>>(emptyList()) }
    var monitoring by remember { mutableStateOf<List<DawaRepository.CaregiverLinkUi>>(emptyList()) }
    var activeInviteCode by remember { mutableStateOf<String?>(null) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }

    var showJoinDialog by remember { mutableStateOf(false) }
    var joinCode by remember { mutableStateOf("") }
    var joinRelation by remember { mutableStateOf("Family Caregiver") }

    suspend fun refreshLinks() {
        loading = true
        runCatching { repository.fetchCaregiverLinks() }
            .onSuccess { (mine, mon) ->
                myCaregivers = mine
                monitoring = mon
            }
        loading = false
    }

    LaunchedEffect(uid) {
        refreshLinks()
    }

    EditorialCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "CROSS-ACCOUNT CAREGIVER SHARING",
                        style = typo.monoEyebrow.copy(fontSize = 9.sp, color = palette.primary),
                    )
                    Text(
                        text = "Invite-Code Circle",
                        style = typo.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = palette.foreground,
                    )
                }
                TextButton(onClick = { scope.launch { refreshLinks() } }, enabled = !loading) {
                    Text(if (loading) "Syncing…" else "Refresh", style = typo.labelSmall)
                }
            }

            Text(
                text = "Share read-only adherence updates and missed-dose alerts across separate Firebase accounts with a 48-hour 6-character code.",
                style = typo.bodySmall,
                color = palette.mutedForeground,
            )

            activeInviteCode?.let { code ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = palette.primary.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.30f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("SHARE CODE (48H)", style = typo.monoEyebrow.copy(fontSize = 8.5.sp, color = palette.mutedForeground))
                            Text(
                                text = code,
                                style = typo.headlineMedium.copy(
                                    fontFamily = FontFamily.Monospace,
                                    letterSpacing = 4.sp,
                                    color = palette.primary,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cb?.setPrimaryClip(ClipData.newPlainText("Dawa Lens Invite Code", code))
                                    statusText = "Code $code copied to clipboard."
                                },
                                shape = DawaShapes.pill,
                            ) { Text("Copy", fontSize = 11.sp) }
                            Button(
                                onClick = {
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            "Join my Dawa Lens Caregiver Circle using invite code: $code (valid 48 hours).",
                                        )
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    context.startActivity(Intent.createChooser(share, "Share Invite Code").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                },
                                shape = DawaShapes.pill,
                            ) { Text("Share", fontSize = 11.sp, color = Color.White) }
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        scope.launch {
                            statusText = null
                            repository.createCaregiverInvite()
                                .onSuccess { (code, _) ->
                                    activeInviteCode = code
                                    statusText = "Invite code generated (valid 48h)."
                                }
                                .onFailure { err ->
                                    statusText = err.message ?: "Could not generate invite code."
                                }
                        }
                    },
                    shape = DawaShapes.pill,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Generate Code", maxLines = 1, color = Color.White, fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = {
                        joinCode = ""
                        showJoinDialog = true
                    },
                    shape = DawaShapes.pill,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Join with Code", maxLines = 1, fontSize = 12.sp)
                }
            }

            statusText?.let { msg ->
                Text(msg, style = typo.caption.copy(color = palette.primary))
            }

            if (myCaregivers.isNotEmpty()) {
                HorizontalDivider(color = palette.border)
                Text("MY CAREGIVERS (${myCaregivers.size})", style = typo.monoEyebrow.copy(fontSize = 9.sp, color = palette.mutedForeground))
                myCaregivers.forEach { link ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(link.caregiverName, style = typo.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                            Text(
                                "${link.relationship} · Missed alerts ${if (link.notifyMissedDoses) "ON" else "OFF"}",
                                style = typo.caption.copy(color = palette.mutedForeground),
                            )
                        }
                        TextButton(onClick = {
                            scope.launch {
                                repository.revokeCaregiverLink(link.id)
                                refreshLinks()
                            }
                        }) { Text("Revoke", color = palette.destructive, fontSize = 11.sp) }
                    }
                }
            }

            if (monitoring.isNotEmpty()) {
                HorizontalDivider(color = palette.border)
                Text("MONITORED PEOPLE (${monitoring.size})", style = typo.monoEyebrow.copy(fontSize = 9.sp, color = palette.mutedForeground))
                monitoring.forEach { link ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = palette.secondary.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(link.patientName, style = typo.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                                val adhLabel = link.adherence7d?.let { "$it% 7d adherence" } ?: "No recent logs"
                                Text(
                                    "${link.relationship} · $adhLabel · ${link.activeRemindersCount} reminders",
                                    style = typo.caption.copy(color = palette.mutedForeground),
                                )
                            }
                            TextButton(onClick = {
                                scope.launch {
                                    repository.revokeCaregiverLink(link.id)
                                    refreshLinks()
                                }
                            }) { Text("Leave", fontSize = 11.sp) }
                        }
                    }
                }
            }
        }
    }

    if (showJoinDialog) {
        AlertDialog(
            onDismissRequest = { showJoinDialog = false },
            title = { Text("Join Caregiver Circle") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Enter the 6-character invite code shared with you.", style = typo.bodySmall, color = palette.mutedForeground)
                    OutlinedTextField(
                        value = joinCode,
                        onValueChange = { joinCode = it.uppercase(Locale.US).take(8) },
                        label = { Text("Invite Code") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = joinRelation,
                        onValueChange = { joinRelation = it },
                        label = { Text("Relationship") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = joinCode.trim().length >= 6,
                    onClick = {
                        showJoinDialog = false
                        scope.launch {
                            repository.claimCaregiverInvite(joinCode, joinRelation)
                                .onSuccess { patName ->
                                    statusText = "Linked with $patName!"
                                    refreshLinks()
                                }
                                .onFailure { err ->
                                    statusText = err.message ?: "Failed to link invite code."
                                }
                        }
                    },
                ) { Text("Link Account", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { showJoinDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VitalsTabContent(
    wellnessLogs: List<WellnessLog>,
    onSaveVitals: suspend (WellnessLog) -> Unit,
    onDeleteLog: suspend (String) -> Unit,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val scope = rememberCoroutineScope()

    var sysStr by remember { mutableStateOf("") }
    var diaStr by remember { mutableStateOf("") }
    var glucStr by remember { mutableStateOf("") }
    var glucUnit by remember { mutableStateOf("mmol/L") }
    var hrStr by remember { mutableStateOf("") }
    var tempStr by remember { mutableStateOf("") }
    var weightStr by remember { mutableStateOf("") }
    var heightStr by remember { mutableStateOf("") }
    var notesStr by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf<String?>(null) }

    val readings = remember(wellnessLogs) { VitalsLogic.extractReadings(wellnessLogs) }
    val liveBmi = VitalsLogic.calculateBmi(weightStr.toDoubleOrNull(), heightStr.toDoubleOrNull())
    val bmiClass = VitalsLogic.classifyBmi(liveBmi)

    fun toneColor(tone: VitalTone): Color = when (tone) {
        VitalTone.SUCCESS -> palette.success
        VitalTone.WARNING -> Color(0xFFD97706)
        VitalTone.DANGER -> palette.destructive
        VitalTone.NEUTRAL -> palette.mutedForeground
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        EditorialCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("CLINICAL VITALS", style = typo.monoEyebrow.copy(fontSize = 9.sp, color = palette.primary))
                        Text("Log Biometrics", style = typo.titleMedium.copy(fontWeight = FontWeight.Bold))
                    }
                    if (liveBmi != null) {
                        val c = toneColor(bmiClass.tone)
                        Surface(
                            shape = DawaShapes.pill,
                            color = c.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, c.copy(alpha = 0.30f)),
                        ) {
                            Text(
                                text = "BMI $liveBmi · ${bmiClass.label}",
                                style = typo.labelSmall.copy(color = c, fontSize = 10.sp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = sysStr,
                        onValueChange = { sysStr = it },
                        label = { Text("BP Sys") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = diaStr,
                        onValueChange = { diaStr = it },
                        label = { Text("BP Dia") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = glucStr,
                        onValueChange = { glucStr = it },
                        label = { Text("Glucose ($glucUnit)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    FilterChip(
                        selected = glucUnit == "mmol/L",
                        onClick = {
                            if (glucUnit != "mmol/L") {
                                glucStr.toDoubleOrNull()?.let { glucStr = VitalsLogic.mgDlToMmol(it).toString() }
                                glucUnit = "mmol/L"
                            }
                        },
                        label = { Text("mmol/L", fontSize = 11.sp) },
                    )
                    FilterChip(
                        selected = glucUnit == "mg/dL",
                        onClick = {
                            if (glucUnit != "mg/dL") {
                                glucStr.toDoubleOrNull()?.let { glucStr = VitalsLogic.mmolToMgDl(it).toString() }
                                glucUnit = "mg/dL"
                            }
                        },
                        label = { Text("mg/dL", fontSize = 11.sp) },
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = hrStr,
                        onValueChange = { hrStr = it },
                        label = { Text("HR (bpm)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = tempStr,
                        onValueChange = { tempStr = it },
                        label = { Text("Temp (°C)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = weightStr,
                        onValueChange = { weightStr = it },
                        label = { Text("Weight (kg)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = heightStr,
                        onValueChange = { heightStr = it },
                        label = { Text("Height (cm)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }

                OutlinedTextField(
                    value = notesStr,
                    onValueChange = { notesStr = it },
                    label = { Text("Notes (optional, e.g. fasting)") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3,
                )

                feedback?.let { Text(it, style = typo.caption.copy(color = palette.primary)) }

                Button(
                    onClick = {
                        val sys = sysStr.toIntOrNull()
                        val dia = diaStr.toIntOrNull()
                        val gluc = glucStr.toDoubleOrNull()
                        val hr = hrStr.toIntOrNull()
                        val temp = tempStr.toDoubleOrNull()
                        val wt = weightStr.toDoubleOrNull()
                        val ht = heightStr.toDoubleOrNull()
                        if (sys == null && dia == null && gluc == null && hr == null && temp == null && wt == null) {
                            feedback = "Enter at least one measurement."
                            return@Button
                        }
                        val dataJson = buildJsonObject {
                            sys?.let { put("systolic", it) }
                            dia?.let { put("diastolic", it) }
                            gluc?.let { put("glucose", it) }
                            put("glucoseUnit", glucUnit)
                            hr?.let { put("heartRate", it) }
                            temp?.let { put("temperatureC", it) }
                            wt?.let { put("weightKg", it) }
                            ht?.let { put("heightCm", it) }
                            liveBmi?.let { put("bmi", it) }
                            notesStr.trim().takeIf { it.isNotBlank() }?.let { put("notes", it) }
                        }
                        scope.launch {
                            onSaveVitals(
                                WellnessLog(
                                    id = "",
                                    type = "vitals",
                                    timestamp = ScheduleLogic.nowIso(),
                                    notes = notesStr.trim().ifBlank { null },
                                    data = dataJson,
                                )
                            )
                            sysStr = ""; diaStr = ""; glucStr = ""; hrStr = ""; tempStr = ""; notesStr = ""
                            feedback = "Vitals reading saved."
                        }
                    },
                    shape = DawaShapes.pill,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                ) {
                    Text("Save Vitals Reading", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Blood Pressure Trend Canvas
        val bpSeries = remember(readings) {
            readings.filter { it.systolic != null && it.diastolic != null }.take(10).reversed()
        }
        if (bpSeries.isNotEmpty()) {
            EditorialCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("BLOOD PRESSURE TREND", style = typo.monoEyebrow.copy(fontSize = 9.sp, color = palette.mutedForeground))
                    Canvas(modifier = Modifier.fillMaxWidth().height(92.dp)) {
                        val w = size.width
                        val h = size.height
                        fun toY(v: Float, minV: Float, maxV: Float): Float {
                            val norm = ((v - minV) / (maxV - minV)).coerceIn(0f, 1f)
                            return h - 10f - norm * (h - 20f)
                        }
                        fun toX(i: Int): Float = if (bpSeries.size == 1) w / 2f else 12f + i * (w - 24f) / (bpSeries.size - 1)

                        val sysPath = Path()
                        val diaPath = Path()
                        bpSeries.forEachIndexed { idx, r ->
                            val x = toX(idx)
                            val sy = toY(r.systolic!!.toFloat(), 70f, 190f)
                            val dy = toY(r.diastolic!!.toFloat(), 40f, 130f)
                            if (idx == 0) {
                                sysPath.moveTo(x, sy); diaPath.moveTo(x, dy)
                            } else {
                                sysPath.lineTo(x, sy); diaPath.lineTo(x, dy)
                            }
                            drawCircle(Color(0xFF0066CC), 4.dp.toPx(), Offset(x, sy))
                            drawCircle(Color(0xFF10B981), 3.5.dp.toPx(), Offset(x, dy))
                        }
                        if (bpSeries.size > 1) {
                            drawPath(sysPath, Color(0xFF0066CC), style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
                            drawPath(
                                diaPath,
                                Color(0xFF10B981),
                                style = Stroke(
                                    width = 2.5.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)),
                                ),
                            )
                        }
                    }
                    Text("Blue: Systolic · Green dashed: Diastolic", style = typo.caption.copy(color = palette.mutedForeground))
                }
            }
        }

        // Glucose Trend Canvas
        val glucSeries = remember(readings) {
            readings.filter { it.glucose != null }.take(10).reversed().map { r ->
                if (r.glucoseUnit == "mg/dL") VitalsLogic.mgDlToMmol(r.glucose!!) else r.glucose!!
            }
        }
        if (glucSeries.isNotEmpty()) {
            EditorialCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("BLOOD GLUCOSE TREND (mmol/L)", style = typo.monoEyebrow.copy(fontSize = 9.sp, color = palette.mutedForeground))
                    Canvas(modifier = Modifier.fillMaxWidth().height(84.dp)) {
                        val w = size.width
                        val h = size.height
                        val p = Path()
                        glucSeries.forEachIndexed { idx, v ->
                            val x = if (glucSeries.size == 1) w / 2f else 12f + idx * (w - 24f) / (glucSeries.size - 1)
                            val norm = ((v.toFloat() - 2.5f) / 11.5f).coerceIn(0f, 1f)
                            val y = h - 10f - norm * (h - 20f)
                            if (idx == 0) p.moveTo(x, y) else p.lineTo(x, y)
                            drawCircle(Color(0xFFF59E0B), 4.dp.toPx(), Offset(x, y))
                        }
                        if (glucSeries.size > 1) {
                            drawPath(p, Color(0xFFF59E0B), style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
                        }
                    }
                    Text("Normal fasting range: 3.9–5.5 mmol/L (70–99 mg/dL)", style = typo.caption.copy(color = palette.mutedForeground))
                }
            }
        }

        // Recent Vitals List
        EditorialCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("RECENT VITALS (${readings.size})", style = typo.monoEyebrow.copy(fontSize = 9.sp, color = palette.mutedForeground))
                if (readings.isEmpty()) {
                    Text("No vitals recorded yet. Log your biometrics above.", style = typo.bodySmall, color = palette.mutedForeground)
                } else {
                    readings.take(15).forEach { r ->
                        val bpC = VitalsLogic.classifyBloodPressure(r.systolic, r.diastolic)
                        val gC = VitalsLogic.classifyGlucose(r.glucose, r.glucoseUnit)
                        val tC = VitalsLogic.classifyTemperature(r.temperatureC)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = palette.secondary.copy(alpha = 0.4f),
                            border = BorderStroke(1.dp, palette.border),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top,
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(r.timestamp.take(16).replace("T", " "), style = typo.monoEyebrow.copy(fontSize = 9.sp, color = palette.mutedForeground))
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (r.systolic != null && r.diastolic != null) {
                                            Text("BP ${r.systolic}/${r.diastolic} (${bpC.label})", style = typo.caption.copy(color = toneColor(bpC.tone), fontWeight = FontWeight.SemiBold))
                                        }
                                        if (r.glucose != null) {
                                            Text("Gluc ${r.glucose} ${r.glucoseUnit} (${gC.label})", style = typo.caption.copy(color = toneColor(gC.tone), fontWeight = FontWeight.SemiBold))
                                        }
                                        if (r.heartRate != null) {
                                            Text("HR ${r.heartRate} bpm", style = typo.caption)
                                        }
                                        if (r.temperatureC != null) {
                                            Text("${r.temperatureC}°C (${tC.label})", style = typo.caption.copy(color = toneColor(tC.tone)))
                                        }
                                        if (r.weightKg != null) {
                                            Text("${r.weightKg}kg${r.bmi?.let { " · BMI $it" }.orEmpty()}", style = typo.caption)
                                        }
                                    }
                                    r.notes?.let { Text(it, style = typo.caption.copy(color = palette.mutedForeground)) }
                                }
                                TextButton(onClick = { scope.launch { onDeleteLog(r.id) } }) {
                                    Text("Delete", color = palette.destructive, fontSize = 11.sp)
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
fun TravelTimezoneShiftCard(
    destination: String,
    customsNotes: String?,
    reminders: List<Reminder>,
    medicines: List<Medicine>,
    patientName: String,
    onUpdateReminder: suspend (Reminder) -> Unit,
) {
    val context = LocalContext.current
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val scope = rememberCoroutineScope()
    val pdfGenerator = remember(context) { NativePdfReportGenerator(context.applicationContext) }
    val prefs = remember(context) { context.getSharedPreferences(TRAVEL_BACKUP_PREFS, Context.MODE_PRIVATE) }

    val homeTz = remember { TimeZone.getDefault().id }
    val destTz = remember(destination) { TravelTimezoneCalculator.resolveIanaTimezone(destination) }
    val plan = remember(reminders, homeTz, destTz) {
        TravelTimezoneCalculator.computePlan(reminders, homeTz, destTz, System.currentTimeMillis())
    }

    var backupJson by remember { mutableStateOf(prefs.getString(TRAVEL_BACKUP_KEY, null)) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }

    EditorialCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column {
                Text("DST-AWARE DOSE SHIFT CALCULATOR", style = typo.monoEyebrow.copy(fontSize = 9.sp, color = palette.primary))
                Text(
                    "$homeTz → $destTz (${if (plan.deltaHours >= 0) "+" else ""}${plan.deltaHours}h)",
                    style = typo.titleSmall.copy(fontWeight = FontWeight.Bold),
                )
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (plan.requiresGradualShift) Color(0xFFF59E0B).copy(alpha = 0.12f) else palette.secondary.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = plan.advisory,
                    style = typo.bodySmall,
                    color = palette.foreground,
                    modifier = Modifier.padding(12.dp),
                )
            }

            plan.items.take(8).forEach { item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(item.medicineName, style = typo.bodySmall.copy(fontWeight = FontWeight.Medium), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${item.originalTime} → ${item.shiftedTime}", style = typo.caption.copy(fontFamily = FontFamily.Monospace, color = palette.primary))
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    enabled = !working && plan.items.isNotEmpty() && plan.deltaMinutes != 0,
                    onClick = {
                        working = true
                        scope.launch {
                            val mapJson = JSONObject()
                            plan.items.forEach { mapJson.put(it.reminderId, it.originalTime) }
                            prefs.edit()
                                .putString(TRAVEL_BACKUP_KEY, mapJson.toString())
                                .putString(TRAVEL_BACKUP_DEST_KEY, destination)
                                .apply()
                            backupJson = mapJson.toString()

                            plan.items.forEach { item ->
                                val rem = reminders.find { it.id == item.reminderId }
                                if (rem != null) onUpdateReminder(rem.copy(time = item.shiftedTime))
                            }
                            statusMsg = "Shifted ${plan.items.size} reminder(s) to $destTz."
                            working = false
                        }
                    },
                    shape = DawaShapes.pill,
                    modifier = Modifier.weight(1f),
                ) { Text("Apply Times", color = Color.White, fontSize = 12.sp) }

                if (backupJson != null) {
                    OutlinedButton(
                        enabled = !working,
                        onClick = {
                            working = true
                            scope.launch {
                                val obj = runCatching { JSONObject(backupJson!!) }.getOrNull()
                                obj?.keys()?.forEach { id ->
                                    val orig = obj.optString(id)
                                    val rem = reminders.find { it.id == id }
                                    if (rem != null && orig.isNotBlank()) onUpdateReminder(rem.copy(time = orig))
                                }
                                prefs.edit().remove(TRAVEL_BACKUP_KEY).remove(TRAVEL_BACKUP_DEST_KEY).apply()
                                backupJson = null
                                statusMsg = "Restored original home schedule."
                                working = false
                            }
                        },
                        shape = DawaShapes.pill,
                        modifier = Modifier.weight(1f),
                    ) { Text("Revert Home", fontSize = 12.sp) }
                }
            }

            OutlinedButton(
                enabled = !working,
                onClick = {
                    working = true
                    scope.launch {
                        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                        val uri = pdfGenerator.generateTravelCustomsLetterPdf(
                            patientName = patientName,
                            destination = destination,
                            departureDate = today,
                            medicines = medicines,
                            customsNote = customsNotes,
                        )
                        working = false
                        if (uri != null) {
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "application/pdf"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(Intent.createChooser(intent, "Share Customs Medication Letter").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        } else {
                            statusMsg = "Could not generate customs letter PDF."
                        }
                    }
                },
                shape = DawaShapes.pill,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Export Airport Customs Letter (PDF)", fontSize = 12.sp) }

            statusMsg?.let { Text(it, style = typo.caption.copy(color = palette.primary)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileBackupAndDeleteSection(
    repository: DawaRepository,
    onAccountDeleted: () -> Unit,
) {
    val context = LocalContext.current
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val scope = rememberCoroutineScope()
    val profile by repository.userProfile.collectAsStateWithLifecycle()

    var showProfileDialog by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var dob by remember { mutableStateOf("") }
    var gender by remember { mutableStateOf("") }
    var conditions by remember { mutableStateOf<List<String>>(emptyList()) }
    var condInput by remember { mutableStateOf("") }
    var allergies by remember { mutableStateOf<List<String>>(emptyList()) }
    var allergyInput by remember { mutableStateOf("") }

    var showBackupDialog by remember { mutableStateOf(false) }
    var backupPassphrase by remember { mutableStateOf("") }
    var backupStatus by remember { mutableStateOf<String?>(null) }

    var showDeleteAccountDialog by remember { mutableStateOf(false) }
    var deleteConfirmText by remember { mutableStateOf("") }
    var deletingAccount by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Edit Health Profile Card
        EditorialCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("CLINICAL PROFILE", style = typo.monoEyebrow.copy(fontSize = 8.5.sp, color = palette.primary))
                    Text("Conditions & Allergies", style = typo.titleSmall.copy(fontWeight = FontWeight.Bold))
                    Text(
                        "${profile?.conditions?.size ?: 0} condition(s) · ${profile?.allergies?.size ?: 0} allergy(ies)",
                        style = typo.caption.copy(color = palette.mutedForeground),
                    )
                }
                OutlinedButton(
                    onClick = {
                        name = profile?.name.orEmpty()
                        dob = profile?.dateOfBirth.orEmpty()
                        gender = profile?.gender.orEmpty()
                        conditions = profile?.conditions.orEmpty()
                        allergies = profile?.allergies.orEmpty()
                        condInput = ""; allergyInput = ""
                        showProfileDialog = true
                    },
                    shape = DawaShapes.pill,
                ) { Text("Edit Profile", fontSize = 11.5.sp) }
            }
        }

        // Encrypted Backup Card
        EditorialCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("AES-256-GCM ENCRYPTED BACKUP", style = typo.monoEyebrow.copy(fontSize = 8.5.sp, color = palette.success))
                Text("Export Portable Backup", style = typo.titleSmall.copy(fontWeight = FontWeight.Bold))
                Text(
                    "Encrypted with PBKDF2-SHA256 (210k rounds) + AES-256-GCM, compatible with Dawa Lens Web.",
                    style = typo.caption.copy(color = palette.mutedForeground),
                )
                backupStatus?.let { Text(it, style = typo.caption.copy(color = palette.primary)) }
                OutlinedButton(
                    onClick = { backupPassphrase = ""; showBackupDialog = true },
                    shape = DawaShapes.pill,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Export Encrypted Backup (.dawabackup.json)", fontSize = 12.sp) }
            }
        }

        // Permanent Account Deletion Button
        OutlinedButton(
            onClick = { deleteConfirmText = ""; showDeleteAccountDialog = true },
            shape = DawaShapes.pill,
            border = BorderStroke(1.dp, palette.destructive.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Delete Account Permanently", color = palette.destructive, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
        }
    }

    if (showProfileDialog) {
        AlertDialog(
            onDismissRequest = { showProfileDialog = false },
            title = { Text("Edit Health Profile") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Full Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = dob, onValueChange = { dob = it }, label = { Text("Date of Birth (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("female" to "Female", "male" to "Male").forEach { (k, lbl) ->
                            FilterChip(selected = gender == k, onClick = { gender = k }, label = { Text(lbl) })
                        }
                    }

                    Text("Medical Conditions", style = typo.labelSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = condInput, onValueChange = { condInput = it }, label = { Text("Add condition") }, singleLine = true, modifier = Modifier.weight(1f))
                        TextButton(onClick = {
                            val clean = condInput.trim()
                            if (clean.isNotEmpty() && conditions.none { it.equals(clean, true) }) conditions = conditions + clean
                            condInput = ""
                        }) { Text("+ Add") }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        conditions.forEach { c ->
                            FilterChip(selected = true, onClick = { conditions = conditions - c }, label = { Text("$c ×", fontSize = 11.sp) })
                        }
                    }

                    Text("Drug Allergies", style = typo.labelSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = allergyInput, onValueChange = { allergyInput = it }, label = { Text("Add allergy") }, singleLine = true, modifier = Modifier.weight(1f))
                        TextButton(onClick = {
                            val clean = allergyInput.trim()
                            if (clean.isNotEmpty() && allergies.none { it.equals(clean, true) }) allergies = allergies + clean
                            allergyInput = ""
                        }) { Text("+ Add") }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        allergies.forEach { a ->
                            FilterChip(selected = true, onClick = { allergies = allergies - a }, label = { Text("$a ×", fontSize = 11.sp) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    showProfileDialog = false
                    scope.launch {
                        repository.updateUserProfile(
                            mapOf(
                                "name" to name.trim().ifBlank { profile?.name ?: "User" },
                                "dateOfBirth" to dob.trim().ifBlank { null },
                                "gender" to gender.ifBlank { null },
                                "conditions" to conditions,
                                "allergies" to allergies,
                            )
                        )
                    }
                }) { Text("Save Profile", color = Color.White) }
            },
            dismissButton = { TextButton(onClick = { showProfileDialog = false }) { Text("Cancel") } },
        )
    }

    if (showBackupDialog) {
        AlertDialog(
            onDismissRequest = { showBackupDialog = false },
            title = { Text("Encrypt Backup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Choose a passphrase (at least 6 characters). You will need it to decrypt this backup later.", style = typo.bodySmall)
                    OutlinedTextField(
                        value = backupPassphrase,
                        onValueChange = { backupPassphrase = it },
                        label = { Text("Passphrase") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = backupPassphrase.length >= 6,
                    onClick = {
                        val pw = backupPassphrase
                        showBackupDialog = false
                        scope.launch {
                            runCatching {
                                val encrypted = withContext(Dispatchers.Default) {
                                    repository.exportEncryptedBackupJson(pw)
                                }
                                val dir = File(context.cacheDir, "reports").apply { mkdirs() }
                                val file = File(dir, "dawa-lens-backup-${SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())}.dawabackup.json")
                                withContext(Dispatchers.IO) { file.writeText(encrypted) }
                                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                            }.onSuccess { uri ->
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/json"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(Intent.createChooser(share, "Save Encrypted Backup").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                backupStatus = "Encrypted backup created & ready to save."
                            }.onFailure { err ->
                                backupStatus = err.message ?: "Backup failed."
                            }
                        }
                    },
                ) { Text("Encrypt & Share", color = Color.White) }
            },
            dismissButton = { TextButton(onClick = { showBackupDialog = false }) { Text("Cancel") } },
        )
    }

    if (showDeleteAccountDialog) {
        AlertDialog(
            onDismissRequest = { if (!deletingAccount) showDeleteAccountDialog = false },
            title = { Text("Delete Account Permanently?", color = palette.destructive) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("This deletes your Firebase Auth account and all cloud/local health records. Type DELETE to confirm.", style = typo.bodySmall)
                    OutlinedTextField(
                        value = deleteConfirmText,
                        onValueChange = { deleteConfirmText = it },
                        label = { Text("Type DELETE") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !deletingAccount && deleteConfirmText.trim().equals("DELETE", ignoreCase = true),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.destructive),
                    onClick = {
                        deletingAccount = true
                        scope.launch {
                            repository.deleteAccountPermanently()
                            deletingAccount = false
                            showDeleteAccountDialog = false
                            onAccountDeleted()
                        }
                    },
                ) { Text(if (deletingAccount) "Deleting…" else "Delete Forever", color = Color.White) }
            },
            dismissButton = {
                TextButton(enabled = !deletingAccount, onClick = { showDeleteAccountDialog = false }) { Text("Cancel") }
            },
        )
    }
}
