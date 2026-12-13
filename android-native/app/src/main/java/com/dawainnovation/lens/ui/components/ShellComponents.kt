package com.dawainnovation.lens.ui.components

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dawainnovation.lens.adherence.NativeAlarmManager
import com.dawainnovation.lens.adherence.OemReliabilityInfo
import com.dawainnovation.lens.core.data.model.DoseLog
import com.dawainnovation.lens.core.data.model.Patient
import com.dawainnovation.lens.core.data.model.Reminder
import com.dawainnovation.lens.core.data.repository.ScheduleLogic
import com.dawainnovation.lens.core.util.HapticImpactStyle
import com.dawainnovation.lens.core.util.NativeHapticsManager
import com.dawainnovation.lens.ui.icons.DawaIcons
import com.dawainnovation.lens.ui.theme.DawaJewelBrushes
import com.dawainnovation.lens.ui.theme.DawaMotion
import com.dawainnovation.lens.ui.theme.DawaShapes
import com.dawainnovation.lens.ui.theme.DawaTheme
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class DockNavItem(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val badgeCount: Int = 0,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FloatingBottomDock(
    currentRoute: String?,
    pendingReminderCount: Int,
    haptics: NativeHapticsManager,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier,
    backdropLayer: GraphicsLayer? = null,
    backdropRootOffset: Offset = Offset.Zero,
) {
    val imeVisible = WindowInsets.isImeVisible
    val hiddenRoutes = setOf("scan", "welcome", "auth", "onboarding", "add_reminder")
    val shouldShow = !imeVisible && currentRoute != null && hiddenRoutes.none { currentRoute.startsWith(it) }

    val palette = DawaTheme.palette
    val view = LocalView.current
    var dockRootOffset by remember { mutableStateOf(Offset.Zero) }

    val items = remember(pendingReminderCount) {
        listOf(
            DockNavItem("dashboard", "Home", DawaIcons.Home),
            DockNavItem("reminders", "Reminders", DawaIcons.Bell, pendingReminderCount),
            DockNavItem("history", "History", DawaIcons.History),
            DockNavItem("settings", "Settings", DawaIcons.Settings),
        )
    }

    AnimatedVisibility(
        visible = shouldShow,
        enter = slideInVertically(initialOffsetY = { it }, animationSpec = DawaMotion.tabTween(220)) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it }, animationSpec = DawaMotion.tabTween(180)) + fadeOut(),
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = 10.dp, start = 16.dp, end = 16.dp),
    ) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(modifier = Modifier.widthIn(max = 336.dp).fillMaxWidth()) {
                // 1:1 `.frosted-bottom-dock` Liquid-Glass Rim + Real GPU Backdrop Blur (`backdrop-filter: saturate(170%) blur(16px)`)
                val dockLensRim = remember(palette.isDark) {
                    if (palette.isDark) {
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.00f to Color.White.copy(alpha = 0.28f),
                                0.35f to Color.White.copy(alpha = 0.12f),
                                0.70f to Color.White.copy(alpha = 0.08f),
                                1.00f to Color.White.copy(alpha = 0.18f),
                            )
                        )
                    } else {
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.00f to Color.White.copy(alpha = 0.96f),
                                0.50f to Color.White.copy(alpha = 0.72f),
                                1.00f to Color(0x260F172A),
                            )
                        )
                    }
                }

                val hasHardwareBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && backdropLayer != null
                val frostTint = if (palette.isDark) {
                    Color(0xFF16161C).copy(alpha = if (hasHardwareBlur) 0.58f else 0.82f)
                } else {
                    Color.White.copy(alpha = if (hasHardwareBlur) 0.62f else 0.80f)
                }

                // Frosted Capsule Container (avoids M3 Surface opaque shadow caster so translucency & blur shine through!)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .align(Alignment.BottomCenter)
                        .onGloballyPositioned { coords ->
                            dockRootOffset = coords.positionInRoot()
                        }
                        .drawBehind {
                            // Soft floating ambient drop shadow matching `0 10px 28px -4px rgba(15,23,42,0.14)`
                            val shadowColor = if (palette.isDark) {
                                Color.Black.copy(alpha = 0.46f)
                            } else {
                                Color(0xFF0F172A).copy(alpha = 0.13f)
                            }
                            drawRoundRect(
                                color = shadowColor,
                                topLeft = Offset(4.dp.toPx(), 6.dp.toPx()),
                                size = size.copy(width = size.width - 8.dp.toPx()),
                                cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                            )
                        }
                        .clip(DawaShapes.pill)
                        .border(1.1.dp, dockLensRim, DawaShapes.pill),
                ) {
                    // Layer 1: Live 120Hz GPU Backdrop Blur of content scrolling underneath the dock
                    if (hasHardwareBlur && backdropLayer != null) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    renderEffect = BlurEffect(
                                        radiusX = 20.dp.toPx(),
                                        radiusY = 20.dp.toPx(),
                                        edgeTreatment = TileMode.Clamp,
                                    )
                                },
                        ) {
                            val dx = -(dockRootOffset.x - backdropRootOffset.x)
                            val dy = -(dockRootOffset.y - backdropRootOffset.y)
                            translate(left = dx, top = dy) {
                                drawLayer(backdropLayer)
                            }
                        }
                    }

                    // Layer 2: Frosted Milky Glass Veil + Inner Top Specular Frost Highlight
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(frostTint)
                            .background(
                                Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0.00f to Color.White.copy(alpha = if (palette.isDark) 0.14f else 0.56f),
                                        0.38f to Color.White.copy(alpha = if (palette.isDark) 0.03f else 0.18f),
                                        1.00f to if (palette.isDark) Color.Black.copy(alpha = 0.18f) else Color(0x0D0F172A),
                                    )
                                )
                            ),
                    )

                    // Layer 3: Interactive Navigation Cells
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.SpaceAround,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            items.take(2).forEach { item ->
                                DockIconCell(
                                    item = item,
                                    active = currentRoute == item.route,
                                    onClick = {
                                        if (currentRoute != item.route) haptics.selection(view)
                                        onNavigate(item.route)
                                    },
                                )
                            }
                        }

                        // Spacer reserved for protruding Scan FAB
                        Spacer(modifier = Modifier.width(64.dp))

                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.SpaceAround,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            items.drop(2).forEach { item ->
                                DockIconCell(
                                    item = item,
                                    active = currentRoute == item.route,
                                    onClick = {
                                        if (currentRoute != item.route) haptics.selection(view)
                                        onNavigate(item.route)
                                    },
                                )
                            }
                        }
                    }
                }

                // Protruding Central Optical Scanner FAB (`BottomNav.tsx` lines 160-175 1:1)
                val scanInteraction = remember { MutableInteractionSource() }
                val scanPressed by scanInteraction.collectIsPressedAsState()
                val scanScale by animateFloatAsState(
                    targetValue = if (scanPressed) 0.94f else 1f,
                    animationSpec = DawaMotion.tactileSpring(),
                    label = "scanDockScale",
                )

                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = (-16).dp)
                        .size(56.dp)
                        .graphicsLayer {
                            scaleX = scanScale
                            scaleY = scanScale
                        }
                        .shadow(14.dp, CircleShape, ambientColor = palette.primary, spotColor = palette.primary)
                        .clip(CircleShape)
                        .background(palette.primary.copy(alpha = 0.96f))
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.28f),
                                    Color.Transparent,
                                )
                            )
                        )
                        .border(
                            width = 3.5.dp,
                            color = if (palette.isDark) Color(0xB318181B) else Color.White.copy(alpha = 0.72f),
                            shape = CircleShape,
                        )
                        .clickable(
                            interactionSource = scanInteraction,
                            indication = null,
                        ) {
                            haptics.impact(HapticImpactStyle.MEDIUM, view)
                            onNavigate("scan")
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = DawaIcons.Camera,
                        contentDescription = "Scan Medicine",
                        tint = palette.primaryForeground,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DockIconCell(
    item: DockNavItem,
    active: Boolean,
    onClick: () -> Unit,
) {
    val palette = DawaTheme.palette
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.91f else 1f,
        animationSpec = DawaMotion.tactileSpring(),
        label = "dockCellScale",
    )

    Box(
        modifier = Modifier
            .size(44.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(
                if (active) {
                    if (palette.isDark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.68f)
                } else {
                    Color.Transparent
                }
            )
            .then(
                if (active) {
                    Modifier.border(
                        width = 0.9.dp,
                        color = if (palette.isDark) Color.White.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.88f),
                        shape = CircleShape,
                    )
                } else {
                    Modifier
                }
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = item.icon,
                contentDescription = item.label,
                tint = if (active) {
                    palette.primary
                } else {
                    if (palette.isDark) Color.White.copy(alpha = 0.82f) else palette.foreground.copy(alpha = 0.78f)
                },
                modifier = Modifier.size(20.dp),
            )
            if (item.badgeCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 3.dp, y = (-2).dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(palette.destructive)
                        .border(
                            1.5.dp,
                            if (palette.isDark) Color.Black.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.75f),
                            CircleShape,
                        )
                )
            }
            if (active) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .offset(y = 6.dp)
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(palette.primary)
                )
            }
        }
    }
}

/**
 * Exact Compose port of `PatientContextBanner.tsx` including:
 * 1. Active Family/Client profile color banner + dropdown profile switcher + Exit chip
 * 2. Caregiver's own due-dose alert bar (`[-15m, +120m]`) with 1-tap `Take Dose`
 */
@Composable
fun PatientContextBannerBar(
    selectedPatientId: String?,
    patients: List<Patient>,
    allReminders: List<Reminder>,
    allDoseLogs: List<DoseLog>,
    onSelectPatient: (String?) -> Unit,
    onTakeCaregiverDose: (Reminder, String) -> Unit,
) {
    val activePatient = remember(selectedPatientId, patients) {
        patients.find { it.id == selectedPatientId }
    }

    val caregiverDue = remember(selectedPatientId, allReminders, allDoseLogs) {
        if (selectedPatientId == null) return@remember null
        val hostRems = allReminders.filter { it.patientId.isNullOrBlank() && it.enabled }
        if (hostRems.isEmpty()) return@remember null
        val cal = Calendar.getInstance()
        val nowMins = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

        for (r in hostRems) {
            for (slot in ScheduleLogic.parseReminderTimes(r.time)) {
                val (h, m) = slot.split(":").map { it.toInt() }
                val diff = nowMins - (h * 60 + m)
                if (diff in -15..120) {
                    val logged = allDoseLogs.any { l ->
                        l.patientId.isNullOrBlank() &&
                            l.reminderId == r.id &&
                            (l.actionTime.startsWith(todayStr) || l.scheduledTime.startsWith(todayStr))
                    }
                    if (!logged) return@remember r to slot
                }
            }
        }
        null
    }

    var menuExpanded by remember { mutableStateOf(false) }

    AnimatedVisibility(
        visible = activePatient != null,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
    ) {
        val pat = activePatient ?: return@AnimatedVisibility
        val accent = DawaJewelBrushes.accentForKey(pat.color)
        val initials = pat.name.split(" ")
            .mapNotNull { it.firstOrNull()?.uppercaseChar() }
            .take(2)
            .joinToString("")
            .ifEmpty { "P" }
        val typeLabel = if (pat.type == "client") "CLIENT" else "FAMILY"

        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(accent.copy(alpha = 0.12f))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.clickable { menuExpanded = true },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(accent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(initials, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "VIEWING ${pat.name.uppercase()}'S PROFILE",
                                    style = DawaTheme.typography.monoEyebrow.copy(
                                        color = accent,
                                        fontSize = 9.5.sp,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Icon(DawaIcons.ChevronDown, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
                            }
                            val sub = buildString {
                                append(typeLabel)
                                if (!pat.relation.isNullOrBlank()) append(" · ${pat.relation.uppercase()}")
                                if (pat.age != null) append(" · ${pat.age} YRS")
                            }
                            Text(
                                text = sub,
                                style = DawaTheme.typography.monoEyebrow.copy(
                                    color = DawaTheme.palette.mutedForeground,
                                    fontSize = 8.5.sp,
                                ),
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("👤 Switch to You (Host)") },
                            onClick = {
                                menuExpanded = false
                                onSelectPatient(null)
                            },
                        )
                        patients.forEach { item ->
                            DropdownMenuItem(
                                text = {
                                    Text("👥 ${item.name}${if (!item.relation.isNullOrBlank()) " (${item.relation})" else ""}")
                                },
                                onClick = {
                                    menuExpanded = false
                                    onSelectPatient(item.id)
                                },
                            )
                        }
                    }
                }

                Surface(
                    modifier = Modifier.clickable { onSelectPatient(null) },
                    shape = CircleShape,
                    color = accent.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(DawaIcons.ClosePlain, contentDescription = null, tint = accent, modifier = Modifier.size(11.dp))
                        Text("EXIT", style = DawaTheme.typography.monoEyebrow.copy(color = accent, fontSize = 9.sp))
                    }
                }
            }

            // Caregiver Due Dose Alert Bar
            if (caregiverDue != null) {
                val (dueRem, dueSlot) = caregiverDue
                val warn = DawaTheme.palette.warning
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(warn.copy(alpha = 0.16f))
                        .padding(horizontal = 16.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(DawaIcons.Pill, contentDescription = null, tint = warn, modifier = Modifier.size(15.dp))
                        Text(
                            text = "Your dose due ($dueSlot): ${dueRem.medicineName}${if (dueRem.dose.isNotBlank()) " (${dueRem.dose})" else ""}",
                            style = DawaTheme.typography.caption.copy(color = DawaTheme.palette.foreground, fontSize = 12.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Surface(
                        modifier = Modifier.clickable { onTakeCaregiverDose(dueRem, dueSlot) },
                        shape = CircleShape,
                        color = warn,
                    ) {
                        Text(
                            text = "Take Dose",
                            color = Color.White,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Non-blocking Android Alarm & Battery Reliability Card matching `BatteryOptimizationGate.tsx`.
 */
@Composable
fun BatteryOptimizationGateCard(
    alarmManager: NativeAlarmManager,
    modifier: Modifier = Modifier,
) {
    var info by remember { mutableStateOf(alarmManager.getReliabilityInfo()) }
    var dismissed by remember { mutableStateOf(false) }
    var showTips by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                info = alarmManager.getReliabilityInfo()
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    val isFullyCompliant = info.notificationsEnabled && info.canExactAlarms && info.batteryOptimizationExempt
    val shouldShow = !isFullyCompliant && (!dismissed || !info.notificationsEnabled)

    AnimatedVisibility(visible = shouldShow, modifier = modifier) {
        val palette = DawaTheme.palette
        val typo = DawaTheme.typography
        val stripeColor = when {
            !info.notificationsEnabled -> palette.destructive
            !info.canExactAlarms -> palette.warning
            else -> palette.primary
        }

        EditorialCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 20.dp,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
        ) {
            Column {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .background(stripeColor)
                )
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(stripeColor.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = when {
                                        !info.notificationsEnabled -> DawaIcons.BellOff
                                        !info.canExactAlarms -> DawaIcons.Clock
                                        else -> DawaIcons.BatteryCharging
                                    },
                                    contentDescription = null,
                                    tint = stripeColor,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Column {
                                Text(
                                    text = when {
                                        !info.notificationsEnabled -> "Notifications Paused"
                                        !info.canExactAlarms -> "Degraded Timing Mode"
                                        else -> "Optimize Alarm Reliability"
                                    },
                                    style = typo.body.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = palette.foreground),
                                )
                                Text(
                                    text = when {
                                        !info.notificationsEnabled -> "Notifications are disabled in system settings"
                                        !info.canExactAlarms -> "Alarms will ring, but delivery window is approximate"
                                        else -> "Prevent battery manager from delaying medication alarms"
                                    },
                                    style = typo.caption.copy(fontSize = 11.5.sp, color = palette.mutedForeground),
                                )
                            }
                        }
                        if (info.notificationsEnabled) {
                            IconButton(onClick = { dismissed = true }, modifier = Modifier.size(28.dp)) {
                                Icon(DawaIcons.ClosePlain, contentDescription = "Dismiss", tint = palette.mutedForeground, modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    // 3 Status Pills
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ReadinessPill(
                            title = "Notifications",
                            status = if (info.notificationsEnabled) "Active" else "Blocked",
                            ok = info.notificationsEnabled,
                            modifier = Modifier.weight(1f),
                        )
                        ReadinessPill(
                            title = "Exact Alarms",
                            status = if (info.canExactAlarms) "Exact" else "Approx",
                            ok = info.canExactAlarms,
                            modifier = Modifier.weight(1f),
                        )
                        ReadinessPill(
                            title = "Battery",
                            status = if (info.batteryOptimizationExempt) "Unrestricted" else "Optimized",
                            ok = info.batteryOptimizationExempt,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    // Action Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .clickable {
                                    when {
                                        !info.canExactAlarms -> alarmManager.openExactAlarmSettings()
                                        else -> alarmManager.requestBatteryOptimizationExemption()
                                    }
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = palette.primary,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = when {
                                        !info.notificationsEnabled -> "Fix Notification Settings"
                                        !info.canExactAlarms -> "Allow Exact Alarms"
                                        else -> "Unrestrict Battery"
                                    },
                                    color = palette.primaryForeground,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }

                        if (info.isAggressiveOem && !info.batteryOptimizationExempt) {
                            Surface(
                                modifier = Modifier
                                    .height(38.dp)
                                    .clickable { alarmManager.openAutostartSettings() },
                                shape = RoundedCornerShape(12.dp),
                                color = palette.warning.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, palette.warning.copy(alpha = 0.4f)),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(DawaIcons.Lock, contentDescription = null, tint = palette.warning, modifier = Modifier.size(13.dp))
                                    Text("Autostart", color = palette.warning, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .size(38.dp)
                                .clickable { info = alarmManager.getReliabilityInfo() },
                            shape = RoundedCornerShape(12.dp),
                            color = palette.secondary,
                            border = BorderStroke(1.dp, palette.border),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(DawaIcons.RefreshCw, contentDescription = "Recheck", tint = palette.mutedForeground, modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    // Expandable OEM tips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showTips = !showTips },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(DawaIcons.Smartphone, contentDescription = null, tint = palette.mutedForeground, modifier = Modifier.size(13.dp))
                            Text("Tips for ${info.brand.ifBlank { "Android" }}", style = typo.caption.copy(fontSize = 11.5.sp, color = palette.mutedForeground))
                        }
                        Icon(DawaIcons.ChevronDown, contentDescription = null, tint = palette.mutedForeground, modifier = Modifier.size(15.dp))
                    }
                    AnimatedVisibility(visible = showTips) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = palette.secondary,
                        ) {
                            Text(
                                text = info.guidanceText,
                                style = typo.caption.copy(fontSize = 12.sp, color = palette.mutedForeground),
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadinessPill(
    title: String,
    status: String,
    ok: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = DawaTheme.palette
    val tone = if (ok) palette.success else palette.warning
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = tone.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, tone.copy(alpha = 0.25f)),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = tone, maxLines = 1)
            Text(status, fontSize = 10.sp, color = tone, maxLines = 1)
        }
    }
}
