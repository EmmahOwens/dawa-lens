package com.dawainnovation.lens.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dawainnovation.lens.ui.icons.DawaIcons
import com.dawainnovation.lens.ui.theme.DawaMotion
import com.dawainnovation.lens.ui.theme.DawaShapes
import com.dawainnovation.lens.ui.theme.DawaTheme
import com.dawainnovation.lens.ui.theme.LocalIsActiveScreen
import com.dawainnovation.lens.ui.theme.rememberReducedMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ─────────────────────────────────────────────────────────────────────────────
// 1. HORIZON SUN-TO-MOON MORPHING THEME SWITCH (uiverse.io/switches)
// ─────────────────────────────────────────────────────────────────────────────

/**
 * Tactile pill switch transitioning smoothly from daylight horizon sky (golden sun,
 * rotating solar rays, and layered horizon clouds) to starry midnight cosmos (selenite
 * moon with lunar craters and twinkling stars).
 */
@Composable
fun HorizonThemeSwitch(
    isDark: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 68.dp,
    height: Dp = 34.dp,
) {
    val reducedMotion = rememberReducedMotion()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = DawaMotion.tactileSpring(),
        label = "horizonPressScale",
    )

    val transition = updateTransition(targetState = isDark, label = "horizonThemeTransition")
    val nightProgress by transition.animateFloat(
        transitionSpec = {
            if (reducedMotion) tween(0)
            else spring(dampingRatio = 0.74f, stiffness = 360f)
        },
        label = "nightProgress",
    ) { dark -> if (dark) 1f else 0f }

    val raySpin by transition.animateFloat(
        transitionSpec = {
            if (reducedMotion) tween(0)
            else tween(460, easing = DawaMotion.EditorialOut)
        },
        label = "solarRaySpin",
    ) { dark -> if (dark) 65f else 0f }

    Box(
        modifier = modifier
            .width(width)
            .height(height)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Switch,
                onClick = { onToggle(!isDark) },
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (isDark) 0.28f else 0.48f),
                        Color.White.copy(alpha = 0.12f),
                    )
                ),
                shape = CircleShape,
            ),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val t = nightProgress.coerceIn(0f, 1f)
            val w = size.width
            val h = size.height
            val pad = 4.dp.toPx()
            val orbRadius = (h - pad * 2f) * 0.5f

            // Interpolate track gradient from Crisp Horizon Sky -> Deep Midnight Cosmos
            val skyStart = lerp(Color(0xFF38BDF8), Color(0xFF070B18), t)
            val skyEnd = lerp(Color(0xFF0284C7), Color(0xFF1E293B), t)
            drawRoundRect(
                brush = Brush.horizontalGradient(listOf(skyStart, skyEnd)),
                cornerRadius = CornerRadius(h / 2f, h / 2f),
            )

            // Orb travel center
            val leftX = pad + orbRadius
            val rightX = w - pad - orbRadius
            val orbX = leftX + (rightX - leftX) * t
            val orbY = h * 0.5f

            // Atmospheric concentric horizon halos
            drawCircle(
                color = Color.White.copy(alpha = 0.12f),
                radius = orbRadius * 1.55f,
                center = Offset(orbX, orbY),
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.08f),
                radius = orbRadius * 2.05f,
                center = Offset(orbX, orbY),
            )

            // Daylight layered horizon clouds (glide downward & fade as night falls)
            val cloudAlpha = (1f - t * 1.25f).coerceIn(0f, 1f)
            if (cloudAlpha > 0.01f) {
                val cloudDrop = t * h * 0.45f
                val cColorBack = Color.White.copy(alpha = 0.36f * cloudAlpha)
                val cColorFront = Color.White.copy(alpha = 0.78f * cloudAlpha)

                drawCircle(cColorBack, radius = h * 0.30f, center = Offset(w * 0.62f, h * 0.88f + cloudDrop))
                drawCircle(cColorBack, radius = h * 0.36f, center = Offset(w * 0.78f, h * 0.80f + cloudDrop))
                drawCircle(cColorFront, radius = h * 0.26f, center = Offset(w * 0.56f, h * 0.96f + cloudDrop))
                drawCircle(cColorFront, radius = h * 0.32f, center = Offset(w * 0.72f, h * 0.92f + cloudDrop))
                drawCircle(cColorFront, radius = h * 0.38f, center = Offset(w * 0.89f, h * 0.86f + cloudDrop))
            }

            // Midnight cosmos micro-stars (twinkle in on the left sky as moon glides right)
            val starAlpha = ((t - 0.22f) / 0.78f).coerceIn(0f, 1f)
            if (starAlpha > 0.01f) {
                val starLift = (1f - starAlpha) * (-h * 0.25f)
                val starColor = Color(0xFFF8FAFC).copy(alpha = 0.92f * starAlpha)
                val faintStar = Color(0xFFBAE6FD).copy(alpha = 0.65f * starAlpha)

                // 4-point sparkle star
                val sx = w * 0.24f
                val sy = h * 0.36f + starLift
                val sr = 3.2.dp.toPx() * starAlpha
                drawLine(starColor, Offset(sx - sr, sy), Offset(sx + sr, sy), strokeWidth = 1.1.dp.toPx(), cap = StrokeCap.Round)
                drawLine(starColor, Offset(sx, sy - sr), Offset(sx, sy + sr), strokeWidth = 1.1.dp.toPx(), cap = StrokeCap.Round)

                drawCircle(starColor, radius = 1.4.dp.toPx(), center = Offset(w * 0.40f, h * 0.28f + starLift))
                drawCircle(faintStar, radius = 1.1.dp.toPx(), center = Offset(w * 0.16f, h * 0.66f + starLift))
                drawCircle(faintStar, radius = 1.3.dp.toPx(), center = Offset(w * 0.36f, h * 0.70f + starLift))
                drawCircle(starColor, radius = 0.9.dp.toPx(), center = Offset(w * 0.48f, h * 0.52f + starLift))
            }

            // Solar rays (retract into the orb as it morphs into the moon)
            val rayVisibility = (1f - t * 1.45f).coerceIn(0f, 1f)
            if (rayVisibility > 0.02f) {
                val rayInner = orbRadius * 0.98f
                val rayOuter = orbRadius * (1.0f + 0.30f * rayVisibility)
                for (i in 0 until 8) {
                    val angleRad = ((i * 45f + raySpin) * (PI / 180.0))
                    val ca = cos(angleRad).toFloat()
                    val sa = sin(angleRad).toFloat()
                    drawLine(
                        color = Color(0xFFFEF08A).copy(alpha = 0.88f * rayVisibility),
                        start = Offset(orbX + ca * rayInner, orbY + sa * rayInner),
                        end = Offset(orbX + ca * rayOuter, orbY + sa * rayOuter),
                        strokeWidth = 1.5.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }

            // Morphing Sun -> Moon Orb Body
            val orbTop = lerp(Color(0xFFFEF08A), Color(0xFFF1F5F9), t)
            val orbBottom = lerp(Color(0xFFF59E0B), Color(0xFFCBD5E1), t)
            val currentOrbRadius = orbRadius * (if (t < 0.5f) 0.86f + t * 0.24f else 0.98f)
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(orbTop, orbBottom),
                    start = Offset(orbX - currentOrbRadius, orbY - currentOrbRadius),
                    end = Offset(orbX + currentOrbRadius, orbY + currentOrbRadius),
                ),
                radius = currentOrbRadius,
                center = Offset(orbX, orbY),
            )

            // Lunar craters (emerge smoothly in Dark Mode)
            val craterAlpha = ((t - 0.35f) / 0.65f).coerceIn(0f, 1f)
            if (craterAlpha > 0.01f) {
                val craterFill = Color(0xFF94A3B8).copy(alpha = 0.52f * craterAlpha)
                val craterRim = Color(0xFF64748B).copy(alpha = 0.28f * craterAlpha)
                val c1 = Offset(orbX - currentOrbRadius * 0.26f, orbY + currentOrbRadius * 0.14f)
                val r1 = currentOrbRadius * 0.24f
                drawCircle(craterFill, radius = r1, center = c1)
                drawCircle(craterRim, radius = r1, center = c1, style = Stroke(width = 0.7.dp.toPx()))

                val c2 = Offset(orbX + currentOrbRadius * 0.22f, orbY - currentOrbRadius * 0.24f)
                drawCircle(craterFill, radius = currentOrbRadius * 0.15f, center = c2)

                val c3 = Offset(orbX + currentOrbRadius * 0.25f, orbY + currentOrbRadius * 0.30f)
                drawCircle(craterFill, radius = currentOrbRadius * 0.12f, center = c3)
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 2. SPRING STROKE-DRAW DOSE CHECKBOX (uiverse.io/checkboxes)
// ─────────────────────────────────────────────────────────────────────────────

/**
 * Tactile rounded checkbox that draws its checkmark path via animated `PathMeasure`
 * stroke-dashoffset and emits a radial emerald pulse when marking doses Taken.
 */
@Composable
fun SpringDoseCheckbox(
    checked: Boolean,
    onCheckedChange: (() -> Unit)?,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    enabled: Boolean = true,
    accentColor: Color = Color(0xFF10B981),
) {
    val palette = DawaTheme.palette
    val reducedMotion = rememberReducedMotion()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val fillProgress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = if (reducedMotion) tween(0) else tween(200, easing = DawaMotion.EditorialOut),
        label = "doseCheckFill",
    )

    val strokeProgress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = if (reducedMotion) {
            tween(0)
        } else {
            tween(durationMillis = 270, delayMillis = if (checked) 55 else 0, easing = DawaMotion.EditorialOut)
        },
        label = "doseCheckStroke",
    )

    // Spring pop & radial emerald pulse only when transitioning from unchecked -> checked
    val pulseAnim = remember { Animatable(1f) }
    val popScale = remember { Animatable(1f) }
    var previousChecked by remember { mutableStateOf(checked) }

    LaunchedEffect(checked) {
        if (checked && !previousChecked && !reducedMotion) {
            pulseAnim.snapTo(0f)
            popScale.snapTo(0.84f)
            popScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.56f, stiffness = 500f),
            )
            pulseAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(460, easing = FastOutSlowInEasing),
            )
        }
        previousChecked = checked
    }

    val pressFactor by animateFloatAsState(
        targetValue = if (pressed && enabled && onCheckedChange != null) 0.88f else 1f,
        animationSpec = DawaMotion.tactileSpring(),
        label = "doseCheckPress",
    )

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                val combined = popScale.value * pressFactor
                scaleX = combined
                scaleY = combined
            }
            .then(
                if (onCheckedChange != null && enabled) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Checkbox,
                        onClick = onCheckedChange,
                    )
                } else {
                    Modifier
                }
            )
            .drawWithCache {
                val cw = this.size.width
                val ch = this.size.height
                val corner = (this.size.minDimension * 0.34f)
                val fullCheckPath = Path().apply {
                    moveTo(cw * 0.26f, ch * 0.53f)
                    lineTo(cw * 0.44f, ch * 0.70f)
                    lineTo(cw * 0.76f, ch * 0.33f)
                }
                val pathMeasure = PathMeasure().apply { setPath(fullCheckPath, false) }
                val totalLen = pathMeasure.length
                val activeSegment = Path()
                val borderStroke = Stroke(width = 1.5.dp.toPx())
                val checkStroke = Stroke(
                    width = (this.size.minDimension * 0.11f).coerceAtLeast(1.8.dp.toPx()),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                )

                onDrawBehind {
                    // 1. Radial emerald pulse halo (drawn beyond bounds without shifting layout)
                    val p = pulseAnim.value
                    if (p < 0.99f) {
                        val maxR = this.size.minDimension * 0.95f
                        val minR = this.size.minDimension * 0.42f
                        drawCircle(
                            color = accentColor.copy(alpha = (1f - p) * 0.42f),
                            radius = minR + (maxR - minR) * p,
                            center = center,
                            style = Stroke(width = 2.dp.toPx()),
                        )
                    }

                    // 2. Unchecked chamber base + border
                    val idleFill = palette.secondary.copy(alpha = 0.75f)
                    val idleBorder = palette.border.copy(alpha = 0.95f)
                    drawRoundRect(
                        color = lerp(idleFill, accentColor, fillProgress),
                        cornerRadius = CornerRadius(corner, corner),
                    )
                    if (fillProgress < 0.99f) {
                        drawRoundRect(
                            color = lerp(idleBorder, accentColor, fillProgress),
                            cornerRadius = CornerRadius(corner, corner),
                            style = borderStroke,
                        )
                    }

                    // 3. Top liquid-glass specular rim when checked
                    if (fillProgress > 0.05f) {
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.28f * fillProgress),
                            cornerRadius = CornerRadius(corner, corner),
                            style = Stroke(width = 0.9.dp.toPx()),
                        )
                    }

                    // 4. Animated PathMeasure stroke-dashoffset checkmark
                    if (strokeProgress > 0.01f && totalLen > 0f) {
                        activeSegment.rewind()
                        pathMeasure.getSegment(
                            startDistance = 0f,
                            stopDistance = totalLen * strokeProgress.coerceIn(0f, 1f),
                            destination = activeSegment,
                            startWithMoveTo = true,
                        )
                        drawPath(
                            path = activeSegment,
                            color = Color.White,
                            style = checkStroke,
                        )
                    }
                }
            },
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// 3. CLINICAL ECG PULSE-TRACE MICRO-LOADER (uiverse.io/loaders)
// ─────────────────────────────────────────────────────────────────────────────

/**
 * Hairline `1.25dp` electrocardiogram (P-QRS-T) waveform trace with animated
 * `PathMeasure` dash sweep and leading telemetry beacon.
 */
@Composable
fun ClinicalEcgPulseTrace(
    modifier: Modifier = Modifier,
    width: Dp = 58.dp,
    height: Dp = 20.dp,
    active: Boolean = true,
    accentColor: Color = DawaTheme.palette.primary,
) {
    val reducedMotion = rememberReducedMotion()
    val isActiveScreen = LocalIsActiveScreen.current
    val animateSweep = active && isActiveScreen && !reducedMotion

    val sweepProgress = if (animateSweep) {
        val infinite = rememberInfiniteTransition(label = "clinicalEcgSweep")
        val anim by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1500, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "ecgHeadFraction",
        )
        anim
    } else {
        1f
    }

    Box(
        modifier = modifier
            .width(width)
            .height(height)
            .drawWithCache {
                val w = size.width
                val h = size.height
                val midY = h * 0.56f

                // Authentic P-QRS-T clinical ECG waveform geometry
                val ecgPath = Path().apply {
                    moveTo(0f, midY)
                    lineTo(w * 0.16f, midY)
                    // P wave
                    cubicTo(w * 0.20f, midY - h * 0.16f, w * 0.25f, midY - h * 0.16f, w * 0.29f, midY)
                    lineTo(w * 0.36f, midY)
                    // Q dip
                    lineTo(w * 0.40f, midY + h * 0.16f)
                    // R peak
                    lineTo(w * 0.46f, midY - h * 0.46f)
                    // S trough
                    lineTo(w * 0.52f, midY + h * 0.32f)
                    // ST segment
                    lineTo(w * 0.58f, midY)
                    lineTo(w * 0.64f, midY)
                    // T wave
                    cubicTo(w * 0.70f, midY - h * 0.24f, w * 0.78f, midY - h * 0.24f, w * 0.84f, midY)
                    lineTo(w, midY)
                }

                val pm = PathMeasure().apply { setPath(ecgPath, false) }
                val totalLength = pm.length
                val tailSegment = Path()
                val wrapSegment = Path()
                val hairlineStroke = Stroke(
                    width = 1.35.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                )

                onDrawBehind {
                    // Ghost ECG trace baseline
                    drawPath(
                        path = ecgPath,
                        color = accentColor.copy(alpha = if (active) 0.18f else 0.32f),
                        style = hairlineStroke,
                    )

                    if (!animateSweep || totalLength <= 0f) {
                        if (active) {
                            drawPath(
                                path = ecgPath,
                                color = accentColor.copy(alpha = 0.82f),
                                style = hairlineStroke,
                            )
                        }
                        return@onDrawBehind
                    }

                    val headDist = totalLength * sweepProgress
                    val tailLen = totalLength * 0.44f
                    val startDist = headDist - tailLen

                    tailSegment.rewind()
                    if (startDist >= 0f) {
                        pm.getSegment(startDist, headDist, tailSegment, startWithMoveTo = true)
                        drawPath(path = tailSegment, color = accentColor, style = hairlineStroke)
                    } else {
                        // Seamless wrap-around across cycle boundary
                        pm.getSegment(0f, headDist, tailSegment, startWithMoveTo = true)
                        drawPath(path = tailSegment, color = accentColor, style = hairlineStroke)

                        wrapSegment.rewind()
                        pm.getSegment(totalLength + startDist, totalLength, wrapSegment, startWithMoveTo = true)
                        drawPath(
                            path = wrapSegment,
                            color = accentColor.copy(alpha = 0.45f),
                            style = hairlineStroke,
                        )
                    }

                    // Glowing leading telemetry beacon dot
                    val headPos = pm.getPosition(headDist.coerceIn(0f, totalLength))
                    if (headPos != Offset.Unspecified) {
                        drawCircle(
                            color = accentColor.copy(alpha = 0.26f),
                            radius = 4.2.dp.toPx(),
                            center = headPos,
                        )
                        drawCircle(
                            color = accentColor,
                            radius = 1.9.dp.toPx(),
                            center = headPos,
                        )
                    }
                }
            },
    )
}

/**
 * Compact liquid-glass inline telemetry badge combining `ClinicalEcgPulseTrace`
 * with a monospace clinical status label.
 */
@Composable
fun ClinicalEcgTelemetryBadge(
    label: String,
    modifier: Modifier = Modifier,
    active: Boolean = true,
    accentColor: Color = DawaTheme.palette.primary,
) {
    Surface(
        modifier = modifier,
        shape = DawaShapes.pill,
        color = accentColor.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.22f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            ClinicalEcgPulseTrace(
                width = 40.dp,
                height = 14.dp,
                active = active,
                accentColor = accentColor,
            )
            Text(
                text = label.uppercase(),
                style = DawaTheme.typography.monoEyebrow.copy(
                    fontSize = 9.sp,
                    color = accentColor,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 4. SPECULAR GLASS-SHEEN PRIMARY CTA PILL MODIFIER (uiverse.io/buttons)
// ─────────────────────────────────────────────────────────────────────────────

/**
 * Applies a `115°` diagonal specular light-sweep across primary CTA pills on
 * pointer-down press, paired with a subtle top specular rim.
 * Implemented via `Modifier.Node` (zero `Modifier.composed` subcomposition overhead,
 * no unprompted mount sweep animation).
 */
fun Modifier.specularGlassSheen(
    pressed: Boolean,
    enabled: Boolean = true,
    shape: Shape = CircleShape,
    triggerKey: Any? = null,
): Modifier = this
    .clip(shape)
    .then(SpecularGlassSheenElement(pressed = pressed, enabled = enabled))

private data class SpecularGlassSheenElement(
    val pressed: Boolean,
    val enabled: Boolean,
) : ModifierNodeElement<SpecularGlassSheenNode>() {
    override fun create(): SpecularGlassSheenNode =
        SpecularGlassSheenNode(pressed = pressed, enabled = enabled)

    override fun update(node: SpecularGlassSheenNode) {
        node.updateConfig(newPressed = pressed, newEnabled = enabled)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "specularGlassSheen"
        properties["pressed"] = pressed
        properties["enabled"] = enabled
    }
}

private class SpecularGlassSheenNode(
    private var pressed: Boolean,
    private var enabled: Boolean,
) : Modifier.Node(),
    DrawModifierNode,
    CompositionLocalConsumerModifierNode {

    private val sweep = Animatable(-0.45f)
    private var sweepJob: Job? = null
    private val topRimBrush = Brush.horizontalGradient(
        colors = listOf(
            Color.Transparent,
            Color.White.copy(alpha = 0.30f),
            Color.Transparent,
        )
    )

    override fun onDetach() {
        sweepJob?.cancel()
        sweepJob = null
    }

    fun updateConfig(newPressed: Boolean, newEnabled: Boolean) {
        val wasPressed = pressed
        val enabledChanged = enabled != newEnabled
        pressed = newPressed
        enabled = newEnabled
        if (newPressed && !wasPressed && newEnabled && isAttached) {
            val context = currentValueOf(LocalContext)
            if (!DawaMotion.isReducedMotion(context)) {
                sweepJob?.cancel()
                sweepJob = coroutineScope.launch {
                    sweep.snapTo(-0.42f)
                    sweep.animateTo(
                        targetValue = 1.42f,
                        animationSpec = tween(durationMillis = 560, easing = DawaMotion.EditorialOut),
                    )
                }
            }
        }
        if (enabledChanged) {
            invalidateDraw()
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (!enabled) return

        val progress = sweep.value
        if (progress in -0.40f..1.40f) {
            val bandWidth = size.width * 0.36f
            val centerX = size.width * progress
            // 115-degree diagonal tilt vector (tan(25°) ≈ 0.466)
            val slant = size.height * 0.47f
            val sheenBrush = Brush.linearGradient(
                colorStops = arrayOf(
                    0.00f to Color.Transparent,
                    0.38f to Color.White.copy(alpha = 0.08f),
                    0.52f to Color.White.copy(alpha = 0.30f),
                    0.68f to Color.White.copy(alpha = 0.10f),
                    1.00f to Color.Transparent,
                ),
                start = Offset(centerX - bandWidth * 0.5f, 0f),
                end = Offset(centerX + bandWidth * 0.5f + slant, size.height * 0.42f),
            )
            drawRect(brush = sheenBrush)
        }

        // Crisp top liquid-glass specular rim
        val rimY = 1.dp.toPx()
        drawLine(
            brush = topRimBrush,
            start = Offset(size.width * 0.10f, rimY),
            end = Offset(size.width * 0.90f, rimY),
            strokeWidth = rimY,
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 6. STACKED FROSTED CONFIRMATION TOAST CARD (uiverse.io/cards)
// ─────────────────────────────────────────────────────────────────────────────

enum class DawaToastKind { DOSE_LOGGED, CABINET_SAVED, OFFLINE_SYNCED, REFILL_ALERT }

@Immutable
data class DawaToastNotice(
    val id: Long = System.nanoTime(),
    val title: String,
    val subtitle: String,
    val kind: DawaToastKind = DawaToastKind.DOSE_LOGGED,
    val durationMillis: Long = 3_200L,
)

/**
 * 3-layer stacked translucent confirmation toast card with an animated bottom
 * countdown hairline (`"Saved to Cabinet"`, `"Dose Logged"`, `"Offline Sync Complete"`).
 */
@Composable
fun StackedFrostedToastOverlay(
    notice: DawaToastNotice?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Remember last non-null notice so exit animation renders full card content cleanly
    var activeNotice by remember { mutableStateOf(notice) }
    if (notice != null) {
        activeNotice = notice
    }

    AnimatedVisibility(
        visible = notice != null,
        enter = slideInVertically(
            initialOffsetY = { -it },
            animationSpec = spring(dampingRatio = 0.76f, stiffness = 380f),
        ) + fadeIn(tween(180)) + scaleIn(initialScale = 0.94f, animationSpec = tween(220)),
        exit = slideOutVertically(
            targetOffsetY = { -it / 2 },
            animationSpec = tween(190, easing = DawaMotion.EditorialOut),
        ) + fadeOut(tween(160)) + scaleOut(targetScale = 0.95f, animationSpec = tween(180)),
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 18.dp, vertical = 10.dp),
    ) {
        val item = activeNotice ?: return@AnimatedVisibility
        StackedFrostedToastCard(
            notice = item,
            onDismiss = onDismiss,
        )
    }
}

@Composable
fun StackedFrostedToastCard(
    notice: DawaToastNotice,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val reducedMotion = rememberReducedMotion()

    val accent = when (notice.kind) {
        DawaToastKind.DOSE_LOGGED -> if (palette.isDark) Color(0xFF34D399) else Color(0xFF059669)
        DawaToastKind.CABINET_SAVED -> palette.primary
        DawaToastKind.OFFLINE_SYNCED -> if (palette.isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
        DawaToastKind.REFILL_ALERT -> if (notice.title.contains("Out of Stock") || notice.title.contains("Immediately")) {
            if (palette.isDark) Color(0xFFFB7185) else Color(0xFFE11D48)
        } else {
            if (palette.isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
        }
    }

    val eyebrowLabel = when (notice.kind) {
        DawaToastKind.DOSE_LOGGED -> "ADHERENCE TELEMETRY"
        DawaToastKind.CABINET_SAVED -> "PRESCRIPTION CABINET"
        DawaToastKind.OFFLINE_SYNCED -> "CLOUD VAULT SYNC"
        DawaToastKind.REFILL_ALERT -> "MED VAULT REFILL"
    }

    val countdown = remember(notice.id) { Animatable(1f) }
    LaunchedEffect(notice.id) {
        countdown.snapTo(1f)
        countdown.animateTo(
            targetValue = 0f,
            animationSpec = tween(
                durationMillis = notice.durationMillis.toInt().coerceAtLeast(1200),
                easing = LinearEasing,
            ),
        )
        onDismiss()
    }

    val cardShape = RoundedCornerShape(20.dp)
    val rimBrush = remember(palette.isDark, accent) {
        Brush.verticalGradient(
            colors = listOf(
                if (palette.isDark) Color.White.copy(alpha = 0.28f) else accent.copy(alpha = 0.30f),
                palette.border.copy(alpha = 0.65f),
            )
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        // Layer 3 (Deepest receding frosted echo card)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset(y = 11.dp)
                .graphicsLayer {
                    scaleX = 0.90f
                    alpha = if (reducedMotion) 0.22f else 0.30f
                }
                .height(62.dp)
                .clip(cardShape)
                .background(palette.card)
                .border(1.dp, palette.border.copy(alpha = 0.55f), cardShape),
        )

        // Layer 2 (Middle frosted echo card)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset(y = 6.dp)
                .graphicsLayer {
                    scaleX = 0.95f
                    alpha = if (reducedMotion) 0.42f else 0.56f
                }
                .height(64.dp)
                .clip(cardShape)
                .background(palette.card)
                .border(1.dp, palette.border.copy(alpha = 0.72f), cardShape),
        )

        // Layer 1 (Primary Foreground Liquid-Glass Confirmation Card)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = cardShape,
            color = palette.card.copy(alpha = if (palette.isDark) 0.96f else 0.98f),
            border = BorderStroke(1.1.dp, rimBrush),
            shadowElevation = if (palette.isDark) 10.dp else 8.dp,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawWithContent {
                        drawContent()
                        // Animated bottom countdown hairline (100% -> 0% width in Draw phase only)
                        val barH = 2.6.dp.toPx()
                        val y = size.height - barH
                        drawRect(
                            color = accent.copy(alpha = 0.14f),
                            topLeft = Offset(0f, y),
                            size = Size(size.width, barH),
                        )
                        val activeW = (size.width * countdown.value.coerceIn(0f, 1f))
                        if (activeW > 0f) {
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(accent.copy(alpha = 0.65f), accent),
                                    startX = 0f,
                                    endX = activeW.coerceAtLeast(1f),
                                ),
                                topLeft = Offset(0f, y),
                                size = Size(activeW, barH),
                            )
                        }
                    },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 12.dp, top = 12.dp, bottom = 15.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Leading Clinical Icon / Animated Stroke-Draw Checkmark Orb
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(accent.copy(alpha = 0.13f))
                            .border(1.dp, accent.copy(alpha = 0.26f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        when (notice.kind) {
                            DawaToastKind.DOSE_LOGGED -> {
                                SpringDoseCheckbox(
                                    checked = true,
                                    onCheckedChange = null,
                                    size = 22.dp,
                                    accentColor = accent,
                                )
                            }
                            DawaToastKind.CABINET_SAVED -> {
                                Icon(
                                    imageVector = DawaIcons.CheckCircle,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                            DawaToastKind.OFFLINE_SYNCED -> {
                                Icon(
                                    imageVector = DawaIcons.RefreshCw,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                            DawaToastKind.REFILL_ALERT -> {
                                Icon(
                                    imageVector = DawaIcons.AlertTriangle,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = eyebrowLabel,
                            style = typo.monoEyebrow.copy(
                                fontSize = 8.5.sp,
                                color = accent,
                            ),
                            maxLines = 1,
                        )
                        Text(
                            text = notice.title,
                            style = typo.body.copy(
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.foreground,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (notice.subtitle.isNotBlank()) {
                            Text(
                                text = notice.subtitle,
                                style = typo.caption.copy(
                                    fontSize = 12.sp,
                                    color = palette.mutedForeground,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(palette.secondary.copy(alpha = 0.75f))
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = DawaIcons.ClosePlain,
                            contentDescription = "Dismiss",
                            tint = palette.mutedForeground,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
        }
    }
}
