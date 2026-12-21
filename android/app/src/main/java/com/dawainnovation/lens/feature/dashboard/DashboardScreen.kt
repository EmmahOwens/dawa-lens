package com.dawainnovation.lens.feature.dashboard

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dawainnovation.lens.adherence.NativeAlarmManager
import com.dawainnovation.lens.adherence.NativeRecurrenceEngine
import com.dawainnovation.lens.adherence.SoundPrefsReader
import com.dawainnovation.lens.core.data.model.DoseLog
import com.dawainnovation.lens.core.data.model.Medicine
import com.dawainnovation.lens.core.data.model.Patient
import com.dawainnovation.lens.core.data.model.Reminder
import com.dawainnovation.lens.core.data.model.WellnessLog
import com.dawainnovation.lens.core.data.repository.DawaRepository
import com.dawainnovation.lens.core.data.repository.ScheduleLogic
import com.dawainnovation.lens.core.util.HapticImpactStyle
import com.dawainnovation.lens.core.util.HapticNotifyType
import com.dawainnovation.lens.core.util.NativeHapticsManager
import com.dawainnovation.lens.core.util.NativeSoundManager
import com.dawainnovation.lens.ui.components.BatteryOptimizationGateCard
import com.dawainnovation.lens.ui.components.DawaAssetImage
import com.dawainnovation.lens.ui.components.DawaMarkdownText
import com.dawainnovation.lens.ui.components.DropdownOption
import com.dawainnovation.lens.ui.components.EditorialCard
import com.dawainnovation.lens.ui.components.EditorialEyebrow
import com.dawainnovation.lens.ui.components.EditorialFilterDropdown
import com.dawainnovation.lens.ui.components.EditorialIconActionButton
import com.dawainnovation.lens.ui.components.EditorialPanelCard
import com.dawainnovation.lens.ui.components.EditorialSectionHeader
import com.dawainnovation.lens.ui.components.JewelTone
import com.dawainnovation.lens.ui.components.LottieMoji
import com.dawainnovation.lens.ui.components.RiveMoji
import com.dawainnovation.lens.ui.components.SpringDoseCheckbox
import com.dawainnovation.lens.ui.icons.DawaIcons
import com.dawainnovation.lens.ui.theme.DawaJewelBrushes
import com.dawainnovation.lens.ui.theme.DawaMotion
import com.dawainnovation.lens.ui.theme.DawaTheme
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val DAILY_QUOTES = listOf(
    "Consistency turns small daily doses into lasting health.",
    "Taking your medicine on time protects both today's energy and tomorrow's recovery.",
    "Every completed dose strengthens your treatment's effectiveness.",
    "Pairing medication with clean water and balanced local meals supports gentler absorption.",
    "Completing full antibiotic and antimalarial courses prevents resistance across your community.",
)

@Composable
fun DashboardScreen(
    repository: DawaRepository,
    alarmManager: NativeAlarmManager,
    haptics: NativeHapticsManager,
    soundManager: NativeSoundManager,
    onNavigate: (String) -> Unit,
    onOpenDawaGpt: (String?) -> Unit,
    onOpenPharmacies: () -> Unit,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    val userProfile by repository.userProfile.collectAsState()
    val prefs by repository.prefsFlow.collectAsState()
    val patients by repository.patients.collectAsState()
    val medicines by repository.scopedMedicines.collectAsState()
    val reminders by repository.scopedReminders.collectAsState()
    val doseLogs by repository.scopedDoseLogs.collectAsState()
    val wellnessLogs by repository.scopedWellnessLogs.collectAsState()
    val smartSuggestion by repository.smartScheduleSuggestion.collectAsState()

    val todayKey = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    val formattedToday = remember { SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date()) }
    val greeting = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 0..4 -> "Good late night"
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..20 -> "Good evening"
            else -> "Good night"
        }
    }

    val activePatient = remember(prefs.selectedPatientId, patients) {
        patients.find { it.id == prefs.selectedPatientId }
    }
    val displayFirstName = remember(activePatient, userProfile) {
        (activePatient?.name ?: userProfile?.name ?: "there")
            .trim()
            .split(" ")
            .firstOrNull()
            ?.ifBlank { "there" } ?: "there"
    }

    // Filter active reminders scheduled today
    val todayReminders = remember(reminders) {
        val todayDow = Calendar.getInstance().get(Calendar.DAY_OF_WEEK) - 1
        reminders.filter { r ->
            if (!r.enabled) return@filter false
            when (r.repeatSchedule) {
                "custom", "weekly" -> r.repeatDays.isNullOrEmpty() || r.repeatDays.contains(todayDow)
                else -> true
            }
        }
    }

    val expectedDosesToday = remember(todayReminders) {
        todayReminders.sumOf { ScheduleLogic.parseReminderTimes(it.time).size.coerceAtLeast(1) }
    }

    val takenToday = remember(doseLogs, todayKey) {
        doseLogs.count { it.action == "taken" && it.actionTime.startsWith(todayKey) }
    }

    val adherencePercent = remember(doseLogs, expectedDosesToday, takenToday) {
        val sevenDaysAgo = System.currentTimeMillis() - 7L * 86_400_000L
        val recent = doseLogs.filter {
            it.action != "snoozed" && (ScheduleLogic.parseIsoToDate(it.actionTime)?.time ?: 0L) >= sevenDaysAgo
        }
        if (recent.isNotEmpty()) {
            val takenCount = recent.count { it.action == "taken" }
            ((takenCount * 100.0) / recent.size).toInt().coerceIn(0, 100)
        } else if (expectedDosesToday > 0) {
            ((takenToday * 100.0) / expectedDosesToday).toInt().coerceIn(0, 100)
        } else {
            100
        }
    }

    val nextDosePair = remember(reminders, doseLogs) {
        val now = System.currentTimeMillis()
        reminders.filter { it.enabled }.mapNotNull { rem ->
            val nextMs = NativeRecurrenceEngine.computeNextOccurrence(
                NativeRecurrenceEngine.ReminderSchedule(
                    id = rem.id,
                    time = rem.time,
                    repeatSchedule = rem.repeatSchedule,
                    repeatDays = rem.repeatDays,
                    enabled = true,
                ),
                now,
            ) ?: return@mapNotNull null
            rem to nextMs
        }.minByOrNull { it.second }
    }

    val refillWarnings = remember(medicines, reminders) {
        medicines.mapNotNull { m ->
            val st = ScheduleLogic.calculateRefillStatus(m, reminders) ?: return@mapNotNull null
            if (st.isOutOfStock || st.isLow || st.isWarning) m to st else null
        }
    }

    val totalUnitsInVault = remember(medicines) {
        medicines.sumOf { (it.currentQuantity ?: 0.0).toInt() }
    }

    // Celebration overlay when 100% of today's doses are completed
    var lastCelebratedDay by rememberSaveable { mutableStateOf("") }
    var showCelebration by remember { mutableStateOf(false) }
    LaunchedEffect(takenToday, expectedDosesToday) {
        if (expectedDosesToday > 0 && takenToday >= expectedDosesToday && lastCelebratedDay != todayKey) {
            lastCelebratedDay = todayKey
            showCelebration = true
            haptics.notify(HapticNotifyType.SUCCESS, view)
            soundManager.play(SoundPrefsReader.DEFAULTS["taken"] ?: "mixkit_positive_notification_951")
        }
    }

    if (showCelebration) {
        AlertDialog(
            onDismissRequest = { showCelebration = false },
            icon = { RiveMoji(emoji = "🏆", size = 56.dp) },
            title = { Text("Perfect Day!", style = typo.displaySmall) },
            text = {
                Text(
                    "You've taken all $expectedDosesToday scheduled medications for today. Keep up the great clinical consistency!",
                    style = typo.body,
                )
            },
            confirmButton = {
                TextButton(onClick = { showCelebration = false }) {
                    Text("Celebrate")
                }
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        // 1. Editorial Greeting Header + Family Status Dots
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    EditorialEyebrow(
                        label = "$greeting · $formattedToday",
                        dotColor = palette.primary,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                    Text(
                        text = buildAnnotatedString {
                            append("Hi, ")
                            withStyle(
                                SpanStyle(
                                    fontFamily = typo.serifAccent.fontFamily,
                                    fontStyle = typo.serifAccent.fontStyle,
                                    color = palette.mutedForeground,
                                )
                            ) {
                                append("$displayFirstName.")
                            }
                        },
                        style = typo.displayLarge.copy(fontSize = 36.sp, color = palette.foreground),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (prefs.selectedPatientId != null) {
                    EditorialIconActionButton(
                        icon = DawaIcons.RefreshCw,
                        contentDescription = "Return to your profile",
                        onClick = { scope.launch { repository.setSelectedPatient(null) } },
                        size = 42.dp,
                        iconSize = 18.dp,
                        containerColor = palette.card,
                        contentColor = palette.primary,
                        borderColor = palette.border,
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(palette.primary.copy(alpha = 0.12f))
                            .border(1.dp, palette.primary.copy(alpha = 0.25f), CircleShape)
                            .clickable { onNavigate("settings") },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = displayFirstName.first().uppercase(),
                            style = typo.body.copy(color = palette.primary, fontWeight = FontWeight.SemiBold),
                        )
                    }
                }
            }

            if (patients.isNotEmpty()) {
                FamilyStatusDotsRow(
                    patients = patients,
                    selectedId = prefs.selectedPatientId,
                    onSelect = { id -> scope.launch { repository.setSelectedPatient(id) } },
                )
            }
        }

        // Non-blocking Alarm & OEM Battery Readiness Card
        BatteryOptimizationGateCard(alarmManager = alarmManager)

        // 2. Signature Obsidian / Emerald Status Hero Card
        StatusHeroCard(
            nextDosePair = nextDosePair,
            takenToday = takenToday,
            totalToday = expectedDosesToday,
            onNextDoseClick = { onNavigate("reminders") },
            onProgressClick = { onNavigate("history") },
        )

        // Smart Schedule Suggestion Banner (when 3 consecutive doses shifted >5m)
        AnimatedVisibility(visible = smartSuggestion != null) {
            val sug = smartSuggestion ?: return@AnimatedVisibility
            EditorialCard(borderColor = palette.primary.copy(alpha = 0.4f)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RiveMoji(emoji = "💡", size = 24.dp)
                        Text("Smart Schedule Suggestion", style = typo.body.copy(fontWeight = FontWeight.SemiBold))
                    }
                    val dir = if (sug.avgOffsetMinutes > 0) "later" else "earlier"
                    Text(
                        text = "You've taken ${sug.medicineName} ~${kotlin.math.abs(sug.avgOffsetMinutes)}m $dir 3 times in a row. Shift schedule to ${sug.suggestedTimeStr}?",
                        style = typo.caption.copy(color = palette.mutedForeground),
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            modifier = Modifier
                                .height(42.dp)
                                .clip(CircleShape)
                                .clickable {
                                    scope.launch {
                                        reminders.find { it.id == sug.reminderId }?.let {
                                            repository.updateReminder(it.copy(time = sug.suggestedTimeStr))
                                        }
                                        repository.dismissSmartSuggestion()
                                    }
                                },
                            shape = CircleShape,
                            color = palette.primary,
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 18.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("Apply ${sug.suggestedTimeStr}", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        EditorialIconActionButton(
                            icon = DawaIcons.ClosePlain,
                            contentDescription = "Dismiss suggestion",
                            onClick = repository::dismissSmartSuggestion,
                            size = 40.dp,
                            iconSize = 16.dp,
                        )
                    }
                }
            }
        }

        // 3. AI Health Insight & DawaGPT Quick Launch Card
        EditorialCard(
            onClick = { onOpenDawaGpt("Review my 7-day medication adherence ($adherencePercent%) and suggest gentle ways to stay consistent.") },
            borderColor = palette.primary.copy(alpha = 0.28f),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.primary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(DawaIcons.Sparkles, contentDescription = null, tint = palette.primary, modifier = Modifier.size(20.dp))
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    EditorialEyebrow(label = "DawaGPT Clinical Coach · $adherencePercent% 7-Day")
                    val quoteIdx = remember { Calendar.getInstance().get(Calendar.DAY_OF_YEAR) % DAILY_QUOTES.size }
                    DawaMarkdownText(
                        markdown = DAILY_QUOTES[quoteIdx],
                        fontSize = 13.5.sp,
                        lineHeight = 19.5.sp,
                        color = palette.foreground,
                    )
                    Text(
                        text = "Tap to ask DawaGPT in English, Luganda, or Swahili →",
                        style = typo.caption.copy(color = palette.primary, fontSize = 12.sp),
                    )
                }
            }
        }

        // 4. Critical Stock & Refill Alerts
        if (refillWarnings.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                EditorialSectionHeader(
                    index = "02",
                    label = "Attention Required",
                    title = "Refill",
                    accent = "alerts",
                )
                refillWarnings.forEach { (med, status) ->
                    EditorialCard(
                        borderColor = palette.warning.copy(alpha = 0.4f),
                        contentPadding = PaddingValues(16.dp),
                    ) {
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
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(palette.warning.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(DawaIcons.Danger, contentDescription = null, tint = palette.warning, modifier = Modifier.size(18.dp))
                                }
                                Column {
                                    Text(med.name, style = typo.body.copy(fontWeight = FontWeight.Medium, fontSize = 15.sp), maxLines = 1)
                                    Text(
                                        text = if (status.isOutOfStock) "Out of stock"
                                        else "~${status.daysRemaining} day${if (status.daysRemaining == 1) "" else "s"} remaining · ${med.currentQuantity?.toInt() ?: 0} ${med.unit ?: "units"}",
                                        style = typo.caption.copy(color = palette.mutedForeground),
                                    )
                                }
                            }
                            Surface(
                                modifier = Modifier.clickable { onNavigate("medvault") },
                                shape = CircleShape,
                                color = palette.warning,
                            ) {
                                Text(
                                    text = "Refill",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // 5. Daily Timeline
        DailyTimelineSection(
            todayReminders = todayReminders,
            doseLogs = doseLogs,
            todayKey = todayKey,
            onAction = { rem, slotTime, action ->
                haptics.impact(if (action == "taken") HapticImpactStyle.MEDIUM else HapticImpactStyle.LIGHT, view)
                soundManager.play(
                    SoundPrefsReader.DEFAULTS[action] ?: "mixkit_positive_notification_951"
                )
                scope.launch {
                    val cal = Calendar.getInstance()
                    val (h, m) = slotTime.split(":").map { it.toInt() }
                    cal.set(Calendar.HOUR_OF_DAY, h)
                    cal.set(Calendar.MINUTE, m)
                    cal.set(Calendar.SECOND, 0)
                    val schedIso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
                        timeZone = java.util.TimeZone.getTimeZone("UTC")
                    }.format(cal.time)
                    repository.logDose(
                        reminderId = rem.id,
                        medicineName = rem.medicineName,
                        dose = rem.dose,
                        scheduledTime = schedIso,
                        action = action,
                        patientId = rem.patientId,
                    )
                }
            },
            onAddReminder = { onNavigate("add_reminder") },
        )

        // 6. Health Widgets (Live Adaptive Mood Picker using offline Noto Lottie JSONs)
        QuickMoodCheckinCard(
            activeMood = prefs.activeMoodLevel,
            onMoodSelect = { moodLevel ->
                haptics.selection(view)
                scope.launch {
                    repository.addWellnessLog(
                        WellnessLog(
                            id = "",
                            type = "symptom",
                            timestamp = ScheduleLogic.nowIso(),
                            mood = moodLevel,
                            energy = moodLevel,
                            symptoms = emptyList(),
                        )
                    )
                }
            },
            onOpenWellness = { onNavigate("wellness") },
        )

        // 7. Color-Tinted Editorial Bento Grid (matching Dashboard.tsx 1:1)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            EditorialSectionHeader(
                index = "03",
                label = "Clinical Suite",
                title = "Tools &",
                accent = "services",
            )

            // Spotlight Tile: Optical Quick Scan
            EditorialPanelCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        haptics.impact(HapticImpactStyle.MEDIUM, view)
                        onNavigate("scan")
                    },
                tone = JewelTone.ADAPTIVE_HERO,
                cornerRadius = 24.dp,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(DawaIcons.Camera, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                        ) {
                            Text(
                                text = "✨ OPTICAL AI",
                                style = typo.monoEyebrow.copy(color = Color.White, fontSize = 9.5.sp),
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("01 / RECOGNITION", style = typo.monoEyebrow.copy(color = Color.White.copy(alpha = 0.72f), fontSize = 9.5.sp))
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = buildAnnotatedString {
                                    append("Quick ")
                                    withStyle(SpanStyle(fontFamily = typo.serifAccent.fontFamily, fontStyle = typo.serifAccent.fontStyle, color = Color(0xFFBAE6FD))) {
                                        append("Scan")
                                    }
                                },
                                style = typo.displayMedium.copy(color = Color.White),
                            )
                            Text(
                                text = "Identify loose pills, blister strips, and prescriptions instantly",
                                style = typo.caption.copy(color = Color.White.copy(alpha = 0.78f)),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color.White),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(DawaIcons.ArrowRight, contentDescription = null, tint = palette.primary, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            // 2-Column Metric Tiles: Adherence + Med Vault
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BentoMetricTile(
                    icon = DawaIcons.History,
                    accent = Color(0xFF10B981),
                    metric = "$adherencePercent%",
                    label = "ADHERENCE",
                    badge = "7D",
                    onClick = { onNavigate("history") },
                    modifier = Modifier.weight(1f),
                )
                BentoMetricTile(
                    icon = DawaIcons.Package,
                    accent = Color(0xFF0D9488),
                    metric = "$totalUnitsInVault",
                    unit = "units",
                    label = "MED VAULT",
                    badge = "NDA",
                    onClick = { onNavigate("medvault") },
                    modifier = Modifier.weight(1f),
                )
            }

            // Wide Tile: Family Hub + NDA Pharmacy Locator
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BentoFeatureTile(
                    icon = DawaIcons.Users,
                    accent = Color(0xFF0284C7),
                    title = "Family Hub",
                    subtitle = "${patients.size} profiles",
                    onClick = { onNavigate("family") },
                    modifier = Modifier.weight(1f),
                )
                BentoFeatureTile(
                    icon = DawaIcons.Location,
                    accent = Color(0xFF059669),
                    title = "NDA Pharmacies",
                    subtitle = "3,800+ Map",
                    onClick = onOpenPharmacies,
                    modifier = Modifier.weight(1f),
                )
            }

            // 2-Column: Reminders + Wellness
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BentoFeatureTile(
                    icon = DawaIcons.Bell,
                    accent = Color(0xFF4F46E5),
                    title = "Reminders",
                    subtitle = "$takenToday/$expectedDosesToday today",
                    onClick = { onNavigate("reminders") },
                    modifier = Modifier.weight(1f),
                )
                BentoFeatureTile(
                    icon = DawaIcons.Heart,
                    accent = Color(0xFFE11D48),
                    title = "Wellness",
                    subtitle = "Mood & Diet",
                    onClick = { onNavigate("wellness") },
                    modifier = Modifier.weight(1f),
                )
            }

            // 2-Column: Medications + Travel
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BentoFeatureTile(
                    icon = DawaIcons.Pill,
                    accent = Color(0xFF2563EB),
                    title = "Medications",
                    subtitle = "${medicines.size} in cabinet",
                    onClick = { onNavigate("medications") },
                    modifier = Modifier.weight(1f),
                )
                BentoFeatureTile(
                    icon = DawaIcons.Send,
                    accent = Color(0xFF7C3AED),
                    title = "Travel",
                    subtitle = "Timezone Shield",
                    onClick = { onNavigate("travel") },
                    modifier = Modifier.weight(1f),
                )
            }

            // Wide Tile: Safety Check (Interactions & Ugandan Food-Drug Matrix)
            EditorialCard(
                onClick = { onNavigate("interactions") },
                borderColor = Color(0xFFD97706).copy(alpha = 0.35f),
                contentPadding = PaddingValues(18.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFFD97706).copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(DawaIcons.ShieldDone, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(19.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Safety Check", style = typo.body.copy(fontWeight = FontWeight.Medium, fontSize = 15.sp))
                        Text("Rx Interactions & Ugandan Diet Matrix", style = typo.caption.copy(color = palette.mutedForeground))
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFFD97706).copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, Color(0xFFD97706).copy(alpha = 0.35f)),
                    ) {
                        Text("REVIEW", style = typo.monoEyebrow.copy(color = Color(0xFFD97706), fontSize = 9.5.sp), modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                    }
                }
            }

            // Full-Span Tile: Medical Reports + Sparkline
            EditorialCard(
                onClick = { onNavigate("report") },
                borderColor = palette.primary.copy(alpha = 0.32f),
                contentPadding = PaddingValues(18.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.primary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(DawaIcons.FileText, contentDescription = null, tint = palette.primary, modifier = Modifier.size(19.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Medical Reports", style = typo.body.copy(fontWeight = FontWeight.Medium, fontSize = 15.sp))
                        Text("Doctor-Ready Clinical PDF Export & Analytics", style = typo.caption.copy(color = palette.mutedForeground))
                    }
                    Canvas(modifier = Modifier.width(52.dp).height(20.dp)) {
                        val p = Path().apply {
                            moveTo(0f, size.height * 0.8f)
                            cubicTo(size.width * 0.25f, size.height * 0.8f, size.width * 0.35f, size.height * 0.25f, size.width * 0.55f, size.height * 0.5f)
                            cubicTo(size.width * 0.75f, size.height * 0.75f, size.width * 0.85f, size.height * 0.15f, size.width, size.height * 0.15f)
                        }
                        drawPath(p, color = palette.primary, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
                    }
                    EditorialIconActionButton(
                        icon = DawaIcons.ArrowRight,
                        contentDescription = "Open Medical Reports",
                        onClick = { onNavigate("report") },
                        size = 40.dp,
                        iconSize = 17.dp,
                        containerColor = palette.primary,
                        contentColor = palette.primaryForeground,
                        borderColor = palette.primary,
                    )
                }
            }
        }

        // 8. Discover & Learn Feature Carousel (with bundled screen WebP photography)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            EditorialSectionHeader(
                index = "04",
                label = "Clinical Notes",
                title = "Discover &",
                accent = "learn",
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(
                    Triple("Interactions Guard", "Cross-checks matooke, mukene & prescriptions", "file:///android_asset/images/screens/interactions-safety.webp") to "interactions",
                    Triple("Med Vault & NDA", "Track pill stock & locate 1,800+ pharmacies", "file:///android_asset/images/screens/med-vault.webp") to "medvault",
                    Triple("Travel Shield", "Timezone schedule math & 100+ country DRAs", "file:///android_asset/images/screens/travel-companion.webp") to "travel",
                ).forEach { (spec, route) ->
                    val (title, desc, asset) = spec
                    EditorialCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onNavigate(route) },
                        contentPadding = PaddingValues(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            DawaAssetImage(
                                assetPath = asset,
                                contentDescription = title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(68.dp)
                                    .clip(RoundedCornerShape(14.dp)),
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = title,
                                    style = typo.body.copy(fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = desc,
                                    style = typo.caption.copy(color = palette.mutedForeground),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                imageVector = DawaIcons.ChevronRight,
                                contentDescription = null,
                                tint = palette.mutedForeground,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }

        // 9. Clinical Disclaimer
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = palette.secondary.copy(alpha = 0.6f),
            border = BorderStroke(1.dp, palette.border.copy(alpha = 0.75f)),
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(DawaIcons.Info, contentDescription = null, tint = palette.mutedForeground, modifier = Modifier.size(16.dp))
                Text(
                    text = "Dawa Lens provides educational medication tracking and safety insights, not medical diagnosis. Always consult a licensed pharmacist or clinician before changing a prescription.",
                    style = typo.caption.copy(color = palette.mutedForeground, fontSize = 11.5.sp),
                )
            }
        }

        Spacer(Modifier.height(92.dp))
    }
}

@Composable
private fun StatusHeroCard(
    nextDosePair: Pair<Reminder, Long>?,
    takenToday: Int,
    totalToday: Int,
    onNextDoseClick: () -> Unit,
    onProgressClick: () -> Unit,
) {
    val typo = DawaTheme.typography
    val isComplete = totalToday > 0 && takenToday >= totalToday
    val progressRatio = if (totalToday > 0) (takenToday.toFloat() / totalToday.toFloat()).coerceIn(0f, 1f) else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = progressRatio,
        animationSpec = DawaMotion.editorialTween(650),
        label = "heroRing",
    )

    EditorialPanelCard(
        modifier = Modifier.fillMaxWidth(),
        tone = if (isComplete) JewelTone.EMERALD else JewelTone.ADAPTIVE_HERO,
        cornerRadius = 28.dp,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(22.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EditorialEyebrow(
                    index = "01",
                    label = if (isComplete) "Regimen Completed" else "Daily Schedule",
                    dotColor = if (isComplete) Color(0xFF34D399) else Color(0xFF2997FF),
                    onDark = true,
                )
                if (isComplete) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.12f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(DawaIcons.CheckCircle, contentDescription = null, tint = Color(0xFF6EE7B7), modifier = Modifier.size(13.dp))
                            Text("100% Completed", color = Color(0xFF6EE7B7), fontSize = 11.sp)
                        }
                    }
                } else if (totalToday > 0) {
                    Text(
                        text = "$takenToday / $totalToday DOSES TAKEN",
                        style = typo.monoEyebrow.copy(color = Color.White.copy(alpha = 0.65f), fontSize = 9.5.sp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onNextDoseClick),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(
                            DawaIcons.Clock,
                            contentDescription = null,
                            tint = if (isComplete) Color(0xFF34D399) else Color(0xFF2997FF),
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = if (isComplete) "Daily Target Achieved" else "Next Scheduled Dose",
                            style = typo.caption.copy(color = Color.White.copy(alpha = 0.65f)),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    if (nextDosePair != null && !isComplete) {
                        val (rem, triggerMs) = nextDosePair
                        val diffMins = ((triggerMs - System.currentTimeMillis()) / 60_000L).coerceAtLeast(1L)
                        val timeUntil = if (diffMins >= 60) "${diffMins / 60}h ${diffMins % 60}m" else "in ${diffMins}m"
                        Text(
                            text = timeUntil,
                            style = typo.displayLarge.copy(fontSize = 40.sp, fontWeight = FontWeight.Light, color = Color.White),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${rem.medicineName} · ${rem.time}",
                            style = typo.body.copy(fontSize = 14.sp, color = Color.White.copy(alpha = 0.80f)),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        Text(
                            text = buildAnnotatedString {
                                append(if (isComplete) "Regimen " else "All ")
                                withStyle(
                                    SpanStyle(
                                        fontFamily = typo.serifAccent.fontFamily,
                                        fontStyle = typo.serifAccent.fontStyle,
                                        color = if (isComplete) Color(0xFF6EE7B7) else Color.White.copy(alpha = 0.7f),
                                    )
                                ) {
                                    append(if (isComplete) "complete." else "clear.")
                                }
                            },
                            style = typo.displayLarge.copy(fontSize = 34.sp, color = Color.White),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (isComplete) "100% adherence logged for today's scheduled medications." else "No remaining doses scheduled for today.",
                            style = typo.caption.copy(color = Color.White.copy(alpha = 0.7f)),
                        )
                    }
                }

                Spacer(Modifier.width(16.dp))

                // Hardware-accelerated Compose Canvas Adherence Ring
                Box(
                    modifier = Modifier
                        .size(96.dp)
                        .clickable(onClick = onProgressClick),
                    contentAlignment = Alignment.Center,
                ) {
                    val ringStroke = if (isComplete) Color(0xFF34D399) else Color(0xFF2997FF)
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val sw = 5.dp.toPx()
                        val arcSize = Size(size.width - sw, size.height - sw)
                        val topLeft = Offset(sw / 2f, sw / 2f)
                        drawArc(
                            color = Color.White.copy(alpha = 0.14f),
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = sw),
                        )
                        drawArc(
                            color = ringStroke,
                            startAngle = -90f,
                            sweepAngle = 360f * animatedProgress,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = sw, cap = StrokeCap.Round),
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "${(progressRatio * 100).toInt()}%",
                            style = typo.metricNumeral.copy(fontSize = 21.sp, color = Color.White),
                        )
                        Text(
                            text = "TODAY",
                            style = typo.monoEyebrow.copy(fontSize = 8.sp, color = Color.White.copy(alpha = 0.55f)),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FamilyStatusDotsRow(
    patients: List<Patient>,
    selectedId: String?,
    onSelect: (String?) -> Unit,
) {
    val palette = DawaTheme.palette
    val options = remember(patients, palette.primary) {
        listOf(
            DropdownOption<String?>(
                value = null,
                label = "You (Personal)",
                dotColor = palette.primary,
            )
        ) + patients.map { p ->
            DropdownOption<String?>(
                value = p.id,
                label = p.name,
                dotColor = DawaJewelBrushes.accentForKey(p.color),
            )
        }
    }
    EditorialFilterDropdown(
        options = options,
        selected = selectedId,
        onSelect = onSelect,
        prefixLabel = "Viewing",
        leadingIcon = DawaIcons.Users,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun DailyTimelineSection(
    todayReminders: List<Reminder>,
    doseLogs: List<DoseLog>,
    todayKey: String,
    onAction: (Reminder, String, String) -> Unit,
    onAddReminder: () -> Unit,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        EditorialSectionHeader(
            index = "02",
            label = "Today's Regimen",
            title = "Daily",
            accent = "timeline",
            action = {
                EditorialIconActionButton(
                    icon = DawaIcons.Plus,
                    contentDescription = "Add Reminder",
                    onClick = onAddReminder,
                    size = 40.dp,
                    iconSize = 18.dp,
                    containerColor = palette.primary.copy(alpha = 0.12f),
                    contentColor = palette.primary,
                    borderColor = palette.primary.copy(alpha = 0.25f),
                )
            },
        )

        if (todayReminders.isEmpty()) {
            EditorialCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("No schedules for today", style = typo.body.copy(fontWeight = FontWeight.Medium))
                        Text("Tap + Add to set up exact medication reminders.", style = typo.caption.copy(color = palette.mutedForeground))
                    }
                    RiveMoji(emoji = "⏰", size = 34.dp)
                }
            }
        } else {
            val slots = remember(todayReminders) {
                todayReminders.flatMap { r ->
                    ScheduleLogic.parseReminderTimes(r.time).map { t -> r to t }
                }.sortedBy { it.second }
            }

            slots.forEach { (rem, slotTime) ->
                val loggedAction = doseLogs.firstOrNull { l ->
                    l.reminderId == rem.id &&
                        l.action != "snoozed" &&
                        l.actionTime.startsWith(todayKey) &&
                        (l.scheduledTime.contains(slotTime) || slots.count { it.first.id == rem.id } == 1)
                }?.action

                val accent = DawaJewelBrushes.accentForKey(rem.color)
                EditorialCard(contentPadding = PaddingValues(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(accent.copy(alpha = 0.14f))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                            ) {
                                Text(slotTime, style = typo.monoEyebrow.copy(color = accent, fontSize = 12.sp), maxLines = 1, softWrap = false)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = rem.medicineName,
                                    style = typo.body.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (rem.dose.isNotBlank()) {
                                    Text(
                                        text = rem.dose,
                                        style = typo.caption.copy(color = palette.mutedForeground),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        if (loggedAction != null) {
                            val badgeTone = if (loggedAction == "taken") palette.success else palette.mutedForeground
                            Surface(
                                shape = CircleShape,
                                color = badgeTone.copy(alpha = 0.14f),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (loggedAction == "taken") {
                                        SpringDoseCheckbox(
                                            checked = true,
                                            onCheckedChange = null,
                                            size = 17.dp,
                                            accentColor = badgeTone,
                                        )
                                    }
                                    Text(
                                        text = loggedAction.uppercase(),
                                        style = typo.monoEyebrow.copy(color = badgeTone, fontSize = 9.5.sp),
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                SpringDoseCheckbox(
                                    checked = false,
                                    onCheckedChange = { onAction(rem, slotTime, "taken") },
                                    size = 26.dp,
                                    accentColor = palette.success,
                                )
                                IconButtonChip(
                                    icon = DawaIcons.ClosePlain,
                                    tint = palette.mutedForeground,
                                    bg = palette.secondary,
                                    contentDescription = "Skip dose",
                                    onClick = { onAction(rem, slotTime, "skipped") },
                                )
                                Surface(
                                    modifier = Modifier
                                        .height(38.dp)
                                        .clip(CircleShape)
                                        .clickable { onAction(rem, slotTime, "taken") },
                                    shape = CircleShape,
                                    color = palette.primary,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Icon(DawaIcons.CheckPlain, contentDescription = "Take", tint = Color.White, modifier = Modifier.size(14.dp))
                                        Text("Take", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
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

@Composable
private fun IconButtonChip(
    icon: ImageVector,
    tint: Color,
    bg: Color,
    contentDescription: String? = null,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun QuickMoodCheckinCard(
    activeMood: Int?,
    onMoodSelect: (Int) -> Unit,
    onOpenWellness: () -> Unit,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val moods = listOf(
        1 to ("😔" to "Low"),
        2 to ("😕" to "Meh"),
        3 to ("😐" to "Okay"),
        4 to ("🙂" to "Good"),
        5 to ("🤩" to "Great"),
    )

    EditorialCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EditorialEyebrow(
                    label = "How are you feeling today?",
                    dotColor = palette.primary,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                EditorialIconActionButton(
                    icon = DawaIcons.ArrowRight,
                    contentDescription = "Open Wellness Journal",
                    onClick = onOpenWellness,
                    size = 38.dp,
                    iconSize = 16.dp,
                    containerColor = palette.primary.copy(alpha = 0.12f),
                    contentColor = palette.primary,
                    borderColor = palette.primary.copy(alpha = 0.25f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                moods.forEach { (level, pair) ->
                    val (emoji, label) = pair
                    val selected = activeMood == level
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) palette.primary.copy(alpha = 0.12f) else Color.Transparent)
                            .clickable { onMoodSelect(level) }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    ) {
                        LottieMoji(emoji = emoji, size = 40.dp, active = selected)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = label,
                            style = typo.caption.copy(
                                fontSize = 11.sp,
                                color = if (selected) palette.primary else palette.mutedForeground,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BentoMetricTile(
    icon: ImageVector,
    accent: Color,
    metric: String,
    label: String,
    badge: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    unit: String? = null,
) {
    val typo = DawaTheme.typography
    EditorialCard(
        modifier = modifier,
        onClick = onClick,
        borderColor = accent.copy(alpha = 0.28f),
        contentPadding = PaddingValues(18.dp),
    ) {
        Column(
            modifier = Modifier.height(106.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(accent.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(17.dp))
                }
                Surface(
                    shape = CircleShape,
                    color = accent.copy(alpha = 0.12f),
                ) {
                    Text(
                        badge,
                        style = typo.monoEyebrow.copy(color = accent, fontSize = 9.sp),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            Column {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        metric,
                        style = typo.metricNumeral.copy(fontSize = 26.sp, color = accent),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (unit != null) {
                        Text(
                            unit,
                            style = typo.caption.copy(color = accent.copy(alpha = 0.75f)),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(bottom = 3.dp),
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    label,
                    style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = accent.copy(alpha = 0.85f)),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun BentoFeatureTile(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    EditorialCard(
        modifier = modifier,
        onClick = onClick,
        borderColor = accent.copy(alpha = 0.26f),
        contentPadding = PaddingValues(16.dp),
    ) {
        Column(
            modifier = Modifier.height(96.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(accent.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(17.dp))
            }
            Column {
                Text(
                    title,
                    style = typo.body.copy(fontWeight = FontWeight.Medium, fontSize = 14.5.sp),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    subtitle,
                    style = typo.caption.copy(color = palette.mutedForeground, fontSize = 12.sp),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
