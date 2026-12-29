package com.dawainnovation.lens.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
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
import com.dawainnovation.lens.core.updater.AppUpdateRelease
import com.dawainnovation.lens.core.updater.AppUpdateUiState
import com.dawainnovation.lens.core.updater.UpdateReleaseMatcher
import com.dawainnovation.lens.core.util.HapticImpactStyle
import com.dawainnovation.lens.core.util.NativeHapticsManager
import com.dawainnovation.lens.ui.icons.DawaIcons
import com.dawainnovation.lens.ui.theme.DawaFontFamilies
import com.dawainnovation.lens.ui.theme.DawaJewelBrushes
import com.dawainnovation.lens.ui.theme.DawaShapes
import com.dawainnovation.lens.ui.theme.DawaTheme

/**
 * Editorial in-app GitHub Release update prompt that manages download progress, SHA-256
 * verification, Android 8+ unknown-source permission handoff, and direct PackageInstaller launch.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StoreUpdateModal(
    state: AppUpdateUiState,
    haptics: NativeHapticsManager,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onOpenInstallPermissionSettings: () -> Unit,
    onTriggerInstall: () -> Unit,
    onManualInstallFallback: () -> Unit,
    onDismiss: () -> Unit,
) {
    val release = state.releaseOrNull() ?: return
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val view = LocalView.current

    val isBusy = state is AppUpdateUiState.Downloading ||
        state is AppUpdateUiState.Verifying ||
        state is AppUpdateUiState.Installing

    Dialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !isBusy,
            dismissOnClickOutside = !isBusy,
            usePlatformDefaultWidth = false,
        ),
    ) {
        SuppressWindowScrollbars()
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 420.dp),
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
                        .padding(horizontal = 22.dp, vertical = 20.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            EditorialEyebrow(
                                label = "APP UPDATE",
                                index = "OTA",
                                dotColor = Color(0xFF38BDF8),
                                onDark = true,
                            )
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = DawaIcons.Download,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }

                        Text(
                            text = buildAnnotatedString {
                                append("New Version ")
                                withStyle(
                                    SpanStyle(
                                        fontFamily = DawaFontFamilies.InstrumentSerif,
                                        fontStyle = FontStyle.Italic,
                                        fontWeight = FontWeight.Normal,
                                    )
                                ) {
                                    append("Available")
                                }
                            },
                            style = typo.displayMedium.copy(
                                color = Color.White,
                                fontSize = 26.sp,
                                lineHeight = 29.sp,
                            ),
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            HeaderMetaChip("v${release.currentVersion} → v${release.latestVersion}")
                            val sizeLabel = UpdateReleaseMatcher.formatByteSize(release.sizeBytes)
                            if (sizeLabel.isNotEmpty()) {
                                HeaderMetaChip(sizeLabel)
                            }
                            if (!release.matchedAbi.isNullOrBlank()) {
                                HeaderMetaChip(release.matchedAbi)
                            }
                        }
                    }
                }

                // Body & Action Footer
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Release Notes Box
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 170.dp),
                        shape = RoundedCornerShape(16.dp),
                        color = palette.secondary,
                        border = BorderStroke(1.dp, palette.border.copy(alpha = 0.7f)),
                    ) {
                        Column(
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "WHAT'S NEW IN v${release.latestVersion}",
                                style = typo.monoEyebrow.copy(
                                    color = palette.mutedForeground,
                                    fontSize = 9.5.sp,
                                ),
                            )
                            val notes = release.releaseNotes
                            if (!notes.isNullOrBlank()) {
                                DawaMarkdownText(
                                    markdown = notes,
                                    color = palette.foreground,
                                    fontSize = 13.5.sp,
                                    lineHeight = 19.sp,
                                    blockSpacing = 6.dp,
                                )
                            } else {
                                Text(
                                    text = "Includes the latest clinical reliability fixes, performance updates, and security improvements for Dawa Lens.",
                                    style = typo.body.copy(
                                        color = palette.mutedForeground,
                                        fontSize = 13.5.sp,
                                        lineHeight = 19.sp,
                                    ),
                                )
                            }
                        }
                    }

                    when (state) {
                        is AppUpdateUiState.Hidden -> Unit

                        is AppUpdateUiState.Available -> {
                            Text(
                                text = "Download and install right inside Dawa Lens — your reminders, vault, and history stay safely intact.",
                                style = typo.body.copy(
                                    color = palette.mutedForeground,
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                ),
                            )
                            EditorialPillButton(
                                text = "Download & Install",
                                onClick = {
                                    haptics.impact(HapticImpactStyle.MEDIUM, view)
                                    onStartDownload()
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
                                    onDismiss()
                                },
                                modifier = Modifier.align(Alignment.CenterHorizontally),
                            ) {
                                Text(
                                    text = "Later",
                                    color = palette.mutedForeground,
                                    style = typo.labelMedium,
                                )
                            }
                        }

                        is AppUpdateUiState.Downloading -> {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (state.percent != null) {
                                    LinearProgressIndicator(
                                        progress = { (state.percent / 100f).coerceIn(0f, 1f) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(7.dp)
                                            .clip(DawaShapes.pill),
                                        color = palette.primary,
                                        trackColor = palette.secondary,
                                    )
                                } else {
                                    LinearProgressIndicator(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(7.dp)
                                            .clip(DawaShapes.pill),
                                        color = palette.primary,
                                        trackColor = palette.secondary,
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    val downloadedStr = UpdateReleaseMatcher.formatByteSize(state.downloadedBytes)
                                        .ifEmpty { "0 KB" }
                                    val totalStr = UpdateReleaseMatcher.formatByteSize(state.totalBytes)
                                    Text(
                                        text = if (totalStr.isNotEmpty()) {
                                            "Downloading · $downloadedStr / $totalStr"
                                        } else {
                                            "Downloading · $downloadedStr"
                                        },
                                        style = typo.monoSmall.copy(
                                            color = palette.mutedForeground,
                                            fontSize = 11.sp,
                                        ),
                                    )
                                    if (state.percent != null) {
                                        Text(
                                            text = "${state.percent}%",
                                            style = typo.monoSmall.copy(
                                                color = palette.primary,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 11.5.sp,
                                            ),
                                        )
                                    }
                                }
                            }
                            TextButton(
                                onClick = {
                                    haptics.selection(view)
                                    onCancelDownload()
                                },
                                modifier = Modifier.align(Alignment.CenterHorizontally),
                            ) {
                                Text(
                                    text = "Cancel Download",
                                    color = palette.mutedForeground,
                                    style = typo.labelMedium,
                                )
                            }
                        }

                        is AppUpdateUiState.Verifying -> {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(7.dp)
                                        .clip(DawaShapes.pill),
                                    color = palette.primary,
                                    trackColor = palette.secondary,
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = DawaIcons.ShieldDone,
                                        contentDescription = null,
                                        tint = palette.primary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = "Verifying SHA-256 package integrity…",
                                        style = typo.monoSmall.copy(
                                            color = palette.mutedForeground,
                                            fontSize = 11.sp,
                                        ),
                                    )
                                }
                            }
                        }

                        is AppUpdateUiState.NeedsInstallPermission -> {
                            StatusCallout(
                                icon = DawaIcons.Setting,
                                tint = palette.warning,
                                containerColor = palette.warning.copy(alpha = if (palette.isDark) 0.16f else 0.12f),
                                text = state.hint
                                    ?: "One-time step: allow Dawa Lens to install app updates. As soon as you return, installation starts automatically.",
                            )
                            EditorialPillButton(
                                text = "Allow App Installs",
                                onClick = {
                                    haptics.impact(HapticImpactStyle.MEDIUM, view)
                                    onOpenInstallPermissionSettings()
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
                                    onDismiss()
                                },
                                modifier = Modifier.align(Alignment.CenterHorizontally),
                            ) {
                                Text(
                                    text = "Later",
                                    color = palette.mutedForeground,
                                    style = typo.labelMedium,
                                )
                            }
                        }

                        is AppUpdateUiState.ReadyToInstall -> {
                            StatusCallout(
                                icon = DawaIcons.ShieldDone,
                                tint = palette.success,
                                containerColor = palette.success.copy(alpha = if (palette.isDark) 0.16f else 0.10f),
                                text = state.message
                                    ?: "Update downloaded and verified. Tap below to install directly — no file manager needed.",
                            )
                            EditorialPillButton(
                                text = "Install Update",
                                onClick = {
                                    haptics.impact(HapticImpactStyle.MEDIUM, view)
                                    onTriggerInstall()
                                },
                                containerColor = palette.success,
                                contentColor = Color.White,
                                modifier = Modifier.fillMaxWidth(),
                                trailingChip = {
                                    Icon(
                                        imageVector = DawaIcons.ArrowRight,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                            )
                            TextButton(
                                onClick = {
                                    haptics.selection(view)
                                    onDismiss()
                                },
                                modifier = Modifier.align(Alignment.CenterHorizontally),
                            ) {
                                Text(
                                    text = "Later",
                                    color = palette.mutedForeground,
                                    style = typo.labelMedium,
                                )
                            }
                        }

                        is AppUpdateUiState.Installing -> {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(7.dp)
                                        .clip(DawaShapes.pill),
                                    color = palette.success,
                                    trackColor = palette.secondary,
                                )
                                Text(
                                    text = "Opening Android installer…",
                                    style = typo.monoSmall.copy(
                                        color = palette.mutedForeground,
                                        fontSize = 11.sp,
                                    ),
                                )
                            }
                            TextButton(
                                onClick = {
                                    haptics.selection(view)
                                    onManualInstallFallback()
                                },
                                modifier = Modifier.align(Alignment.CenterHorizontally),
                            ) {
                                Text(
                                    text = "Open Installer Again",
                                    color = palette.primary,
                                    style = typo.labelMedium,
                                )
                            }
                        }

                        is AppUpdateUiState.Error -> {
                            val uriHandler = LocalUriHandler.current
                            StatusCallout(
                                icon = DawaIcons.Danger,
                                tint = palette.destructive,
                                containerColor = palette.destructive.copy(alpha = if (palette.isDark) 0.16f else 0.10f),
                                text = state.message,
                            )
                            if (state.isSignatureConflict) {
                                val releasePageUrl = release.releasePageUrl
                                if (!releasePageUrl.isNullOrBlank()) {
                                    EditorialPillButton(
                                        text = "Open Release Page",
                                        onClick = {
                                            haptics.impact(HapticImpactStyle.MEDIUM, view)
                                            runCatching { uriHandler.openUri(releasePageUrl) }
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
                                }
                                TextButton(
                                    onClick = {
                                        haptics.selection(view)
                                        onDismiss()
                                    },
                                    modifier = Modifier.align(Alignment.CenterHorizontally),
                                ) {
                                    Text(
                                        text = "Dismiss",
                                        color = palette.mutedForeground,
                                        style = typo.labelMedium,
                                    )
                                }
                            } else {
                                val hasCached = state.cachedApkFile != null
                                EditorialPillButton(
                                    text = if (hasCached) "Try Installing Again" else "Retry Download",
                                    onClick = {
                                        haptics.impact(HapticImpactStyle.MEDIUM, view)
                                        if (hasCached) onTriggerInstall() else onStartDownload()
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
                                        onDismiss()
                                    },
                                    modifier = Modifier.align(Alignment.CenterHorizontally),
                                ) {
                                    Text(
                                        text = "Later",
                                        color = palette.mutedForeground,
                                        style = typo.labelMedium,
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))
                }
            }
        }
    }
}

@Composable
private fun HeaderMetaChip(label: String) {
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
private fun StatusCallout(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    containerColor: Color,
    text: String,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(1.dp, tint.copy(alpha = 0.30f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(16.dp),
            )
            Text(
                text = text,
                style = DawaTheme.typography.body.copy(
                    color = DawaTheme.palette.foreground,
                    fontSize = 12.8.sp,
                    lineHeight = 18.sp,
                ),
            )
        }
    }
}

private fun AppUpdateUiState.releaseOrNull(): AppUpdateRelease? = when (this) {
    is AppUpdateUiState.Hidden -> null
    is AppUpdateUiState.Available -> release
    is AppUpdateUiState.Downloading -> release
    is AppUpdateUiState.Verifying -> release
    is AppUpdateUiState.NeedsInstallPermission -> release
    is AppUpdateUiState.ReadyToInstall -> release
    is AppUpdateUiState.Installing -> release
    is AppUpdateUiState.Error -> release
}
