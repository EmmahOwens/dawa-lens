package com.dawainnovation.lens.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.dawainnovation.lens.ui.icons.DawaIcons
import com.dawainnovation.lens.ui.theme.DawaFontFamilies
import com.dawainnovation.lens.ui.theme.DawaJewelBrushes
import com.dawainnovation.lens.ui.theme.DawaMotion
import com.dawainnovation.lens.ui.theme.DawaShapes
import com.dawainnovation.lens.ui.theme.DawaTheme
import com.dawainnovation.lens.ui.theme.rememberReducedMotion

enum class DawaDialogTone {
    APPROVAL,
    DESTRUCTIVE,
    ERROR,
    WARNING,
    CELEBRATION,
}

private val CrimsonHeaderBrush = Brush.linearGradient(
    colors = listOf(Color(0xFF4C0D20), Color(0xFF2B0813), Color(0xFF17050B)),
)

private val AmberHeaderBrush = Brush.linearGradient(
    colors = listOf(Color(0xFF4A2506), Color(0xFF2B1605), Color(0xFF170C03)),
)

@Composable
fun DawaEditorialDialog(
    onDismissRequest: () -> Unit,
    title: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    tone: DawaDialogTone = DawaDialogTone.APPROVAL,
    eyebrow: String? = null,
    eyebrowIndex: String = "01",
    badgeText: String? = null,
    accentWord: String? = null,
    message: String? = null,
    impactItems: List<String> = emptyList(),
    icon: ImageVector? = null,
    customHeaderVisual: (@Composable () -> Unit)? = null,
    dismissLabel: String? = "Cancel",
    onDismissClick: (() -> Unit)? = null,
    confirmEnabled: Boolean = true,
    dismissEnabled: Boolean = true,
    showArrowChip: Boolean = tone == DawaDialogTone.APPROVAL || tone == DawaDialogTone.CELEBRATION,
    dismissOnBackPress: Boolean = true,
    dismissOnClickOutside: Boolean = true,
    bodyContent: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val reducedMotion = rememberReducedMotion()

    var entered by remember { mutableStateOf(reducedMotion) }
    LaunchedEffect(Unit) { entered = true }

    val animAlpha by animateFloatAsState(
        targetValue = if (entered) 1f else 0.25f,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 180, easing = DawaMotion.EditorialOut),
        label = "dawaDialogAlpha",
    )
    val animScale by animateFloatAsState(
        targetValue = if (entered) 1f else 0.96f,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 240, easing = DawaMotion.EditorialQuint),
        label = "dawaDialogScale",
    )

    val headerBrush = when (tone) {
        DawaDialogTone.APPROVAL -> DawaJewelBrushes.heroSapphire
        DawaDialogTone.DESTRUCTIVE, DawaDialogTone.ERROR -> CrimsonHeaderBrush
        DawaDialogTone.WARNING -> AmberHeaderBrush
        DawaDialogTone.CELEBRATION -> DawaJewelBrushes.emeraldPanel
    }

    val dotColor = when (tone) {
        DawaDialogTone.APPROVAL -> Color(0xFF38BDF8)
        DawaDialogTone.DESTRUCTIVE, DawaDialogTone.ERROR -> Color(0xFFFB7185)
        DawaDialogTone.WARNING -> Color(0xFFFBBF24)
        DawaDialogTone.CELEBRATION -> Color(0xFF34D399)
    }

    val primaryColor = when (tone) {
        DawaDialogTone.APPROVAL -> palette.primary
        DawaDialogTone.DESTRUCTIVE, DawaDialogTone.ERROR -> Color(0xFFE11D48)
        DawaDialogTone.WARNING -> Color(0xFFD97706)
        DawaDialogTone.CELEBRATION -> Color(0xFF059669)
    }

    val rimColor = when (tone) {
        DawaDialogTone.APPROVAL -> palette.primary.copy(alpha = if (palette.isDark) 0.42f else 0.34f)
        DawaDialogTone.DESTRUCTIVE, DawaDialogTone.ERROR -> Color(0xFFE11D48).copy(alpha = if (palette.isDark) 0.45f else 0.32f)
        DawaDialogTone.WARNING -> Color(0xFFD97706).copy(alpha = if (palette.isDark) 0.45f else 0.32f)
        DawaDialogTone.CELEBRATION -> Color(0xFF059669).copy(alpha = if (palette.isDark) 0.45f else 0.32f)
    }

    val resolvedEyebrow = eyebrow ?: when (tone) {
        DawaDialogTone.APPROVAL -> "APPROVAL"
        DawaDialogTone.DESTRUCTIVE -> "CONFIRM DELETE"
        DawaDialogTone.ERROR -> "SYSTEM ERROR"
        DawaDialogTone.WARNING -> "CAUTION"
        DawaDialogTone.CELEBRATION -> "MILESTONE"
    }

    val titleText = remember(title, accentWord) {
        val accent = accentWord?.takeIf { it.isNotBlank() && title.contains(it, ignoreCase = false) }
        if (accent == null) {
            buildAnnotatedString { append(title) }
        } else {
            val idx = title.indexOf(accent)
            buildAnnotatedString {
                append(title.substring(0, idx))
                withStyle(
                    SpanStyle(
                        fontFamily = DawaFontFamilies.InstrumentSerif,
                        fontStyle = FontStyle.Italic,
                        fontWeight = FontWeight.Normal,
                    )
                ) {
                    append(accent)
                }
                append(title.substring(idx + accent.length))
            }
        }
    }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            dismissOnBackPress = dismissOnBackPress,
            dismissOnClickOutside = dismissOnClickOutside,
            usePlatformDefaultWidth = false,
        ),
    ) {
        SuppressWindowScrollbars()
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 420.dp)
                .graphicsLayer {
                    alpha = animAlpha
                    scaleX = animScale
                    scaleY = animScale
                },
            shape = DawaShapes.heroCard,
            color = palette.card,
            border = BorderStroke(1.dp, rimColor),
            shadowElevation = 18.dp,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Editorial Jewel Header Band
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(headerBrush)
                        .padding(horizontal = 22.dp, vertical = 20.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            EditorialEyebrow(
                                label = resolvedEyebrow,
                                index = eyebrowIndex,
                                dotColor = dotColor,
                                onDark = true,
                            )
                            when {
                                customHeaderVisual != null -> customHeaderVisual()
                                icon != null -> Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.14f))
                                        .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }

                        Text(
                            text = titleText,
                            style = typo.headlineSmall.copy(
                                fontSize = 20.sp,
                                lineHeight = 25.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                            ),
                        )

                        if (!badgeText.isNullOrBlank()) {
                            Surface(
                                shape = DawaShapes.pill,
                                color = Color.White.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.26f)),
                            ) {
                                Text(
                                    text = badgeText.uppercase(),
                                    style = typo.monoEyebrow.copy(
                                        fontSize = 9.5.sp,
                                        color = Color.White.copy(alpha = 0.92f),
                                    ),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }

                // Scrollable Body (scrollbars globally hidden)
                val hasBody = !message.isNullOrBlank() || impactItems.isNotEmpty() || bodyContent != null
                if (hasBody) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 22.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (!message.isNullOrBlank()) {
                            Text(
                                text = message,
                                style = typo.bodySmall.copy(
                                    fontSize = 13.5.sp,
                                    lineHeight = 20.sp,
                                    color = palette.mutedForeground,
                                ),
                            )
                        }

                        if (impactItems.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = palette.secondary.copy(alpha = 0.65f),
                                border = BorderStroke(1.dp, palette.border.copy(alpha = 0.75f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    impactItems.forEach { item ->
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(5.dp)
                                                    .clip(CircleShape)
                                                    .background(primaryColor.copy(alpha = 0.85f)),
                                            )
                                            Text(
                                                text = item,
                                                style = typo.bodySmall.copy(
                                                    fontSize = 12.5.sp,
                                                    color = palette.foreground,
                                                    fontWeight = FontWeight.Medium,
                                                ),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (bodyContent != null) {
                            bodyContent()
                        }
                    }
                }

                // Tactile Pill Action Footer
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 22.dp, end = 22.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    EditorialPillButton(
                        text = confirmLabel,
                        onClick = onConfirm,
                        enabled = confirmEnabled,
                        containerColor = primaryColor,
                        contentColor = Color.White,
                        modifier = Modifier.fillMaxWidth(),
                        trailingChip = if (showArrowChip) {
                            {
                                Icon(
                                    imageVector = DawaIcons.ArrowRight,
                                    contentDescription = null,
                                    tint = primaryColor,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        } else null,
                    )

                    if (!dismissLabel.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = { (onDismissClick ?: onDismissRequest)() },
                            enabled = dismissEnabled,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, palette.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp),
                        ) {
                            Text(
                                text = dismissLabel,
                                style = typo.caption.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.foreground,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}
