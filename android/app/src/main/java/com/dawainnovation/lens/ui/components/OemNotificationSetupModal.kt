package com.dawainnovation.lens.ui.components

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.dawainnovation.lens.adherence.NativeAlarmManager
import com.dawainnovation.lens.adherence.OemReliabilityInfo
import com.dawainnovation.lens.core.util.HapticImpactStyle
import com.dawainnovation.lens.core.util.NativeHapticsManager
import com.dawainnovation.lens.ui.icons.DawaIcons
import com.dawainnovation.lens.ui.theme.DawaFontFamilies
import com.dawainnovation.lens.ui.theme.DawaJewelBrushes
import com.dawainnovation.lens.ui.theme.DawaShapes
import com.dawainnovation.lens.ui.theme.DawaTheme
import java.util.Locale

private const val STEP_KEY_AUTOSTART = "autostart_done"
private const val STEP_KEY_POWER_MARATHON = "power_marathon_done"
private const val STEP_KEY_RECENTS_LOCK = "recents_lock_done"

/**
 * Proactive 6-step guided setup modal for reliable background notifications on Infinix/Transsion
 * (XOS), Xiaomi, Samsung, Huawei, Oppo, Vivo, and standard Android devices.
 *
 * Combines live OS permission probes (notifications, battery optimization, power saver,
 * background data, exact alarms) with 1-tap deep links and manual confirmations for OEM-only
 * toggles (Phone Master Auto-Start, Power Marathon cleanup, Recents padlock).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OemNotificationSetupModal(
    reliability: OemReliabilityInfo,
    alarmManager: NativeAlarmManager,
    haptics: NativeHapticsManager,
    onComplete: () -> Unit,
    onDismissLater: () -> Unit,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val view = LocalView.current

    var autostartDone by remember { mutableStateOf(alarmManager.getManualStepChecked(STEP_KEY_AUTOSTART)) }
    var powerMarathonDone by remember { mutableStateOf(alarmManager.getManualStepChecked(STEP_KEY_POWER_MARATHON)) }
    var recentsLockDone by remember { mutableStateOf(alarmManager.getManualStepChecked(STEP_KEY_RECENTS_LOCK)) }
    var testScheduledMsg by remember { mutableStateOf<String?>(null) }

    val lowerBrand = remember(reliability.brand, reliability.manufacturer) {
        "${reliability.brand} ${reliability.manufacturer}".lowercase(Locale.ROOT)
    }
    val isTranssion = remember(lowerBrand) {
        lowerBrand.contains("infinix") || lowerBrand.contains("tecno") ||
            lowerBrand.contains("itel") || lowerBrand.contains("transsion")
    }
    val deviceChipLabel = remember(reliability.brand) {
        reliability.brand.ifBlank { "Android" }
    }
    val autoStartDesc = remember(lowerBrand) {
        when {
            lowerBrand.contains("infinix") || lowerBrand.contains("tecno") ||
                lowerBrand.contains("itel") || lowerBrand.contains("transsion") ->
                "Open Phone Master > Auto-start management (under Toolbox or App management) and switch Dawa Lens ON."
            lowerBrand.contains("xiaomi") || lowerBrand.contains("redmi") || lowerBrand.contains("poco") ->
                "Open Security > Permissions > Autostart and allow Dawa Lens to start automatically."
            lowerBrand.contains("samsung") ->
                "Open Device care > Battery > Background usage limits > Never sleeping apps and add Dawa Lens."
            lowerBrand.contains("huawei") || lowerBrand.contains("honor") ->
                "Set App Launch to Manual with Auto-launch and Run in background enabled."
            else ->
                "Allow Dawa Lens to auto-start and run in the background inside your phone's battery manager."
        }
    }
    val powerSaveDesc = remember(isTranssion) {
        if (isTranssion) {
            "In Settings > Battery or Power Marathon, turn off Ultra Power, power saving modes, and options that freeze background apps."
        } else {
            "Turn off battery saver / ultra power modes and any option that freezes or cleans up background apps."
        }
    }

    val powerStepReady = !reliability.isPowerSaveModeActive && powerMarathonDone
    val dataStepReady = !reliability.isBackgroundDataRestricted
    val completedCount = listOf(
        reliability.notificationsEnabled,
        autostartDone,
        reliability.batteryOptimizationExempt,
        powerStepReady,
        dataStepReady,
        recentsLockDone,
    ).count { it }

    Dialog(
        onDismissRequest = onDismissLater,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false,
        ),
    ) {
        SuppressWindowScrollbars()
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .widthIn(max = 430.dp),
            shape = DawaShapes.heroCard,
            color = palette.card,
            border = BorderStroke(1.dp, palette.border.copy(alpha = if (palette.isDark) 0.55f else 0.9f)),
            shadowElevation = 18.dp,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Sapphire Jewel Editorial Header
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(DawaJewelBrushes.heroSapphire)
                        .padding(horizontal = 22.dp, vertical = 18.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            EditorialEyebrow(
                                label = "ALERT RELIABILITY",
                                index = "OEM",
                                dotColor = Color(0xFF38BDF8),
                                onDark = true,
                            )
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = DawaIcons.Notification,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }

                        Text(
                            text = buildAnnotatedString {
                                append("Keep Alerts ")
                                withStyle(
                                    SpanStyle(
                                        fontFamily = DawaFontFamilies.InstrumentSerif,
                                        fontStyle = FontStyle.Italic,
                                        fontWeight = FontWeight.Normal,
                                    )
                                ) {
                                    append("Always On")
                                }
                            },
                            style = typo.displayMedium.copy(
                                color = Color.White,
                                fontSize = 25.sp,
                                lineHeight = 28.sp,
                            ),
                        )

                        Text(
                            text = "One-time setup so medication reminders, hydration alerts, and daily quotes ring even when your screen is off.",
                            style = typo.body.copy(
                                color = Color.White.copy(alpha = 0.84f),
                                fontSize = 12.5.sp,
                                lineHeight = 17.sp,
                            ),
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            OemHeaderChip(deviceChipLabel)
                            OemHeaderChip("$completedCount / 6 ready")
                        }
                    }
                }

                // Scrollable 6-Step Checklist Body
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 390.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !reliability.canExactAlarms) {
                        OemSetupStepRow(
                            stepLabel = "EXACT",
                            title = "Allow Exact Alarms",
                            description = "Required on Android 12+ so dose alarms fire at the exact scheduled minute.",
                            icon = DawaIcons.Danger,
                            isDone = false,
                            isManualToggle = false,
                            actionLabel = "Allow",
                            onAction = {
                                haptics.impact(HapticImpactStyle.LIGHT, view)
                                alarmManager.openExactAlarmSettings()
                            },
                            onToggleManual = null,
                        )
                    }

                    OemSetupStepRow(
                        stepLabel = "01",
                        title = "Allow Notifications",
                        description = "Turn on notifications, pop-up banners, sound, and lock-screen display.",
                        icon = DawaIcons.Notification,
                        isDone = reliability.notificationsEnabled,
                        isManualToggle = false,
                        actionLabel = "Open",
                        onAction = {
                            haptics.impact(HapticImpactStyle.LIGHT, view)
                            alarmManager.openNotificationSettings()
                        },
                        onToggleManual = null,
                    )

                    OemSetupStepRow(
                        stepLabel = "02",
                        title = "Enable Auto-Start",
                        description = autoStartDesc,
                        icon = DawaIcons.Smartphone,
                        isDone = autostartDone,
                        isManualToggle = true,
                        actionLabel = "Open",
                        onAction = {
                            haptics.impact(HapticImpactStyle.LIGHT, view)
                            alarmManager.openAutostartSettings()
                        },
                        onToggleManual = {
                            haptics.selection(view)
                            autostartDone = !autostartDone
                            alarmManager.setManualStepChecked(STEP_KEY_AUTOSTART, autostartDone)
                        },
                    )

                    OemSetupStepRow(
                        stepLabel = "03",
                        title = "Disable Battery Optimization",
                        description = "Choose 'Don't optimise' or Unrestricted so Android won't kill Dawa Lens in sleep.",
                        icon = DawaIcons.BatteryCharging,
                        isDone = reliability.batteryOptimizationExempt,
                        isManualToggle = false,
                        actionLabel = "Allow",
                        onAction = {
                            haptics.impact(HapticImpactStyle.LIGHT, view)
                            alarmManager.requestBatteryOptimizationExemption()
                        },
                        onToggleManual = null,
                    )

                    OemSetupStepRow(
                        stepLabel = "04",
                        title = if (isTranssion) "Relax Power Marathon" else "Relax Power Saving",
                        description = powerSaveDesc,
                        icon = DawaIcons.Setting,
                        isDone = powerStepReady,
                        isManualToggle = true,
                        actionLabel = "Open",
                        onAction = {
                            haptics.impact(HapticImpactStyle.LIGHT, view)
                            alarmManager.openPowerSavingSettings()
                        },
                        onToggleManual = {
                            haptics.selection(view)
                            powerMarathonDone = !powerMarathonDone
                            alarmManager.setManualStepChecked(STEP_KEY_POWER_MARATHON, powerMarathonDone)
                        },
                    )

                    OemSetupStepRow(
                        stepLabel = "05",
                        title = "Allow Background Data",
                        description = "Enable Background data and Unrestricted data usage under Mobile data & Wi-Fi.",
                        icon = DawaIcons.ShieldDone,
                        isDone = dataStepReady,
                        isManualToggle = false,
                        actionLabel = "Open",
                        onAction = {
                            haptics.impact(HapticImpactStyle.LIGHT, view)
                            alarmManager.openBackgroundDataSettings()
                        },
                        onToggleManual = null,
                    )

                    OemSetupStepRow(
                        stepLabel = "06",
                        title = "Lock Dawa Lens in Recents",
                        description = "Open Recent Apps, tap the padlock on Dawa Lens (or pull down to lock), and avoid Force Stop.",
                        icon = DawaIcons.Lock,
                        isDone = recentsLockDone,
                        isManualToggle = true,
                        actionLabel = null,
                        onAction = null,
                        onToggleManual = {
                            haptics.selection(view)
                            recentsLockDone = !recentsLockDone
                            alarmManager.setManualStepChecked(STEP_KEY_RECENTS_LOCK, recentsLockDone)
                        },
                    )

                    // Built-in 5-second test trigger
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                haptics.impact(HapticImpactStyle.MEDIUM, view)
                                alarmManager.scheduleTestAlarm(delaySeconds = 5)
                                testScheduledMsg = "Test alert scheduled in 5s — lock your screen now to confirm it rings."
                            },
                        shape = RoundedCornerShape(14.dp),
                        color = palette.primary.copy(alpha = if (palette.isDark) 0.14f else 0.08f),
                        border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.28f)),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = DawaIcons.Play,
                                    contentDescription = null,
                                    tint = palette.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "Send 5s Test Notification",
                                    style = typo.labelMedium.copy(color = palette.primary),
                                )
                            }
                            if (testScheduledMsg != null) {
                                Text(
                                    text = testScheduledMsg!!,
                                    style = typo.bodySmall.copy(
                                        color = palette.mutedForeground,
                                        fontSize = 11.5.sp,
                                        lineHeight = 15.sp,
                                    ),
                                )
                            }
                        }
                    }
                }

                // Footer Buttons
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    EditorialPillButton(
                        text = "Done — Alerts Protected",
                        onClick = {
                            haptics.impact(HapticImpactStyle.MEDIUM, view)
                            onComplete()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        trailingChip = {
                            Icon(
                                imageVector = DawaIcons.ArrowRight,
                                contentDescription = null,
                                tint = palette.primaryForeground,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                    )
                    TextButton(
                        onClick = {
                            haptics.selection(view)
                            onDismissLater()
                        },
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    ) {
                        Text(
                            text = "Remind Me Later",
                            color = palette.mutedForeground,
                            style = typo.labelMedium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OemHeaderChip(label: String) {
    Surface(
        shape = DawaShapes.pill,
        color = Color.White.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
    ) {
        Text(
            text = label,
            style = DawaTheme.typography.monoSmall.copy(
                color = Color.White.copy(alpha = 0.94f),
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
            ),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            maxLines = 1,
        )
    }
}

@Composable
private fun OemSetupStepRow(
    stepLabel: String,
    title: String,
    description: String,
    icon: ImageVector,
    isDone: Boolean,
    isManualToggle: Boolean,
    actionLabel: String?,
    onAction: (() -> Unit)?,
    onToggleManual: (() -> Unit)?,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val accent = if (isDone) palette.success else palette.warning
    val container = if (isDone) {
        palette.success.copy(alpha = if (palette.isDark) 0.11f else 0.06f)
    } else {
        palette.secondary
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isManualToggle && onToggleManual != null) {
                    Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onToggleManual)
                } else {
                    Modifier
                }
            ),
        shape = RoundedCornerShape(14.dp),
        color = container,
        border = BorderStroke(
            1.dp,
            if (isDone) palette.success.copy(alpha = 0.34f) else palette.border.copy(alpha = 0.72f),
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 11.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = if (palette.isDark) 0.22f else 0.14f))
                    .border(1.dp, accent.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isDone) DawaIcons.CheckPlain else icon,
                    contentDescription = if (isDone) "Done" else null,
                    tint = accent,
                    modifier = Modifier.size(13.dp),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stepLabel,
                        style = typo.monoSmall.copy(
                            color = accent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                    Text(
                        text = title,
                        style = typo.labelMedium.copy(
                            color = palette.foreground,
                            fontSize = 12.8.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        maxLines = 1,
                    )
                }
                Text(
                    text = description,
                    style = typo.bodySmall.copy(
                        color = palette.mutedForeground,
                        fontSize = 11.5.sp,
                        lineHeight = 15.5.sp,
                    ),
                )
                if (isManualToggle) {
                    Spacer(modifier = Modifier.height(1.dp))
                    Text(
                        text = if (isDone) "Marked done — tap to undo" else "Tap row to mark done",
                        style = typo.monoSmall.copy(
                            color = if (isDone) palette.success else palette.mutedForeground.copy(alpha = 0.85f),
                            fontSize = 10.sp,
                        ),
                    )
                }
            }

            if (actionLabel != null && onAction != null) {
                Surface(
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .clip(DawaShapes.pill)
                        .clickable(onClick = onAction),
                    shape = DawaShapes.pill,
                    color = palette.card,
                    border = BorderStroke(1.dp, palette.border),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = actionLabel,
                            style = typo.monoSmall.copy(
                                color = palette.foreground,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            maxLines = 1,
                        )
                        Icon(
                            imageVector = DawaIcons.ExternalLink,
                            contentDescription = null,
                            tint = palette.mutedForeground,
                            modifier = Modifier.size(11.dp),
                        )
                    }
                }
            }
        }
    }
}
