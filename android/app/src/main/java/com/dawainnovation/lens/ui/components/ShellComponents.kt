package com.dawainnovation.lens.ui.components

import android.app.ActivityManager
import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint as AndroidPaint
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.Shader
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.RenderEffect as ComposeRenderEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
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

class BackdropBlurState {
    var contentLayer: GraphicsLayer? = null
    var sourceRootOffset: Offset = Offset.Zero
    var sourceDrawInvalidator: (() -> Unit)? = null
    var effectDrawInvalidator: (() -> Unit)? = null

    fun invalidateEffect() {
        effectDrawInvalidator?.invoke()
    }

    fun invalidateAll() {
        sourceDrawInvalidator?.invoke()
        effectDrawInvalidator?.invoke()
    }
}

@Composable
fun rememberBackdropBlurState(): BackdropBlurState = remember { BackdropBlurState() }

fun Modifier.backdropBlurSource(
    state: BackdropBlurState,
    backgroundColor: Color,
): Modifier = this.then(BackdropBlurSourceElement(state = state, backgroundColor = backgroundColor))

private data class BackdropBlurSourceElement(
    val state: BackdropBlurState,
    val backgroundColor: Color,
) : ModifierNodeElement<BackdropBlurSourceNode>() {
    override fun create(): BackdropBlurSourceNode =
        BackdropBlurSourceNode(state = state, backgroundColor = backgroundColor)

    override fun update(node: BackdropBlurSourceNode) {
        node.updateConfig(newState = state, newBackgroundColor = backgroundColor)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "backdropBlurSource"
        properties["backgroundColor"] = backgroundColor
    }
}

private class BackdropBlurSourceNode(
    private var state: BackdropBlurState,
    private var backgroundColor: Color,
) : Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode {

    private var layer: GraphicsLayer? = null

    override fun onAttach() {
        val created = requireGraphicsContext().createGraphicsLayer()
        layer = created
        state.contentLayer = created
        state.sourceDrawInvalidator = ::invalidateDraw
    }

    override fun onDetach() {
        state.sourceDrawInvalidator = null
        if (state.contentLayer === layer) {
            state.contentLayer = null
        }
        layer?.let { requireGraphicsContext().releaseGraphicsLayer(it) }
        layer = null
    }

    fun updateConfig(newState: BackdropBlurState, newBackgroundColor: Color) {
        val stateChanged = state !== newState
        val colorChanged = backgroundColor != newBackgroundColor
        if (stateChanged) {
            state.sourceDrawInvalidator = null
            if (state.contentLayer === layer) {
                state.contentLayer = null
            }
            state = newState
            state.contentLayer = layer
            state.sourceDrawInvalidator = ::invalidateDraw
        }
        backgroundColor = newBackgroundColor
        if (stateChanged || colorChanged) {
            invalidateDraw()
        }
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        val nextOffset = coordinates.positionInWindow()
        if (state.sourceRootOffset != nextOffset) {
            state.sourceRootOffset = nextOffset
            state.invalidateEffect()
        }
    }

    override fun ContentDrawScope.draw() {
        val targetLayer = layer
        if (targetLayer != null && size.width > 0f && size.height > 0f) {
            targetLayer.record {
                drawRect(color = backgroundColor)
                this@draw.drawContent()
            }
            drawLayer(targetLayer)
            state.invalidateEffect()
        } else {
            drawContent()
        }
    }
}

fun Modifier.backdropBlurEffect(
    state: BackdropBlurState,
    renderEffect: ComposeRenderEffect?,
    overscanPx: Int,
): Modifier = this.then(
    BackdropBlurEffectElement(
        state = state,
        renderEffect = renderEffect,
        overscanPx = overscanPx,
    )
)

private data class BackdropBlurEffectElement(
    val state: BackdropBlurState,
    val renderEffect: ComposeRenderEffect?,
    val overscanPx: Int,
) : ModifierNodeElement<BackdropBlurEffectNode>() {
    override fun create(): BackdropBlurEffectNode = BackdropBlurEffectNode(
        state = state,
        renderEffect = renderEffect,
        overscanPx = overscanPx,
    )

    override fun update(node: BackdropBlurEffectNode) {
        node.updateConfig(
            newState = state,
            newRenderEffect = renderEffect,
            newOverscanPx = overscanPx,
        )
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "backdropBlurEffect"
        properties["overscanPx"] = overscanPx
    }
}

private class BackdropBlurEffectNode(
    private var state: BackdropBlurState,
    private var renderEffect: ComposeRenderEffect?,
    private var overscanPx: Int,
) : Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode {

    private var blurLayer: GraphicsLayer? = null
    private var effectRootOffset: Offset = Offset.Zero

    override fun onAttach() {
        blurLayer = requireGraphicsContext().createGraphicsLayer()
        state.effectDrawInvalidator = ::invalidateDraw
    }

    override fun onDetach() {
        state.effectDrawInvalidator = null
        blurLayer?.let { requireGraphicsContext().releaseGraphicsLayer(it) }
        blurLayer = null
    }

    fun updateConfig(
        newState: BackdropBlurState,
        newRenderEffect: ComposeRenderEffect?,
        newOverscanPx: Int,
    ) {
        val stateChanged = state !== newState
        val effectChanged = renderEffect != newRenderEffect
        val overscanChanged = overscanPx != newOverscanPx
        if (stateChanged) {
            state.effectDrawInvalidator = null
            state = newState
            state.effectDrawInvalidator = ::invalidateDraw
        }
        renderEffect = newRenderEffect
        overscanPx = newOverscanPx
        if (stateChanged || effectChanged || overscanChanged) {
            invalidateDraw()
        }
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        val nextOffset = coordinates.positionInWindow()
        if (effectRootOffset != nextOffset) {
            effectRootOffset = nextOffset
            invalidateDraw()
        }
    }

    override fun ContentDrawScope.draw() {
        val sourceLayer = state.contentLayer
        val targetLayer = blurLayer
        val effect = renderEffect
        if (effect != null && sourceLayer != null && targetLayer != null && size.width > 0f && size.height > 0f) {
            val overscanW = (size.width.roundToInt() + overscanPx * 2).coerceAtLeast(1)
            val overscanH = (size.height.roundToInt() + overscanPx * 2).coerceAtLeast(1)
            val dx = -(effectRootOffset.x - state.sourceRootOffset.x) + overscanPx.toFloat()
            val dy = -(effectRootOffset.y - state.sourceRootOffset.y) + overscanPx.toFloat()
            targetLayer.record(size = IntSize(overscanW, overscanH)) {
                clipRect(0f, 0f, overscanW.toFloat(), overscanH.toFloat()) {
                    translate(left = dx, top = dy) {
                        drawLayer(sourceLayer)
                    }
                }
            }
            targetLayer.renderEffect = effect
            targetLayer.clip = true
            translate(left = -overscanPx.toFloat(), top = -overscanPx.toFloat()) {
                drawLayer(targetLayer)
            }
        }
        drawContent()
    }
}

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
    backdropBlurState: BackdropBlurState? = null,
) {
    val imeVisible = WindowInsets.isImeVisible
    val hiddenRoutes = setOf("scan", "welcome", "auth", "onboarding", "add_reminder")
    val shouldShow = !imeVisible && currentRoute != null && hiddenRoutes.none { currentRoute.startsWith(it) }

    val palette = DawaTheme.palette
    val view = LocalView.current
    val density = LocalDensity.current
    val context = LocalContext.current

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
            .padding(bottom = 10.dp, start = 12.dp, end = 12.dp),
    ) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(modifier = Modifier.widthIn(max = 312.dp).fillMaxWidth()) {
                // 1:1 `.frosted-bottom-dock` Liquid-Glass Rim + Live GPU Backdrop Blur (`saturate(185%) blur(20dp)`)
                val isLowRam = remember(context) {
                    (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice == true
                }
                val hasHardwareBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    backdropBlurState != null &&
                    !isLowRam
                val overscanPx = remember(density) { with(density) { 48.dp.roundToPx() } }
                val frostVeilBrush = remember(palette.isDark, hasHardwareBlur) {
                    if (!hasHardwareBlur) {
                        val solid = if (palette.isDark) {
                            Color(0xFF18181D).copy(alpha = 0.96f)
                        } else {
                            Color.White.copy(alpha = 0.96f)
                        }
                        Brush.verticalGradient(listOf(solid, solid))
                    } else if (palette.isDark) {
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.00f to Color(0xFF1A1A22).copy(alpha = 0.64f),
                                0.50f to Color(0xFF121218).copy(alpha = 0.48f),
                                1.00f to Color(0xFF16161E).copy(alpha = 0.58f),
                            )
                        )
                    } else {
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.00f to Color.White.copy(alpha = 0.62f),
                                0.50f to Color.White.copy(alpha = 0.46f),
                                1.00f to Color.White.copy(alpha = 0.56f),
                            )
                        )
                    }
                }
                val outerBorderColor = if (palette.isDark) {
                    Color.White.copy(alpha = 0.16f)
                } else {
                    Color.White.copy(alpha = 0.72f)
                }
                val topInsetSpecular = if (palette.isDark) {
                    Color.White.copy(alpha = 0.18f)
                } else {
                    Color.White.copy(alpha = 0.88f)
                }

                val dockBlurRenderEffect = remember(density, hasHardwareBlur) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && hasHardwareBlur) {
                        val blurPx = with(density) { 20.dp.toPx() }
                        val blur = AndroidRenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.MIRROR)
                        val satMatrix = ColorMatrix().apply { setSaturation(1.85f) }
                        val saturate = AndroidRenderEffect.createColorFilterEffect(ColorMatrixColorFilter(satMatrix))
                        AndroidRenderEffect.createChainEffect(saturate, blur).asComposeRenderEffect()
                    } else {
                        null
                    }
                }

                // Frosted Capsule Container with exterior-only Gaussian drop shadow
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .align(Alignment.BottomCenter)
                        .drawWithCache {
                            val radiusPx = size.height / 2f
                            val shadowOffsetY = if (palette.isDark) 12.dp.toPx() else 10.dp.toPx()
                            val blurPx = if (palette.isDark) 24.dp.toPx() else 22.dp.toPx()
                            val spreadInset = 4.dp.toPx()
                            val shadowRadius = (radiusPx - spreadInset).coerceAtLeast(0f)
                            val capsulePath = Path().apply {
                                addRoundRect(
                                    RoundRect(
                                        left = 0f,
                                        top = 0f,
                                        right = size.width,
                                        bottom = size.height,
                                        cornerRadius = CornerRadius(radiusPx, radiusPx),
                                    )
                                )
                            }
                            val shadowPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                                color = if (palette.isDark) 0x94000000.toInt() else 0x240F172A
                                maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
                            }
                            onDrawBehind {
                                drawIntoCanvas { canvas ->
                                    canvas.save()
                                    canvas.clipPath(capsulePath, ClipOp.Difference)
                                    canvas.nativeCanvas.drawRoundRect(
                                        spreadInset,
                                        shadowOffsetY + spreadInset,
                                        size.width - spreadInset,
                                        size.height + shadowOffsetY - spreadInset,
                                        shadowRadius,
                                        shadowRadius,
                                        shadowPaint,
                                    )
                                    canvas.restore()
                                }
                            }
                        }
                        .clip(DawaShapes.pill)
                        .then(
                            if (backdropBlurState != null && dockBlurRenderEffect != null) {
                                Modifier.backdropBlurEffect(
                                    state = backdropBlurState,
                                    renderEffect = dockBlurRenderEffect,
                                    overscanPx = overscanPx,
                                )
                            } else {
                                Modifier
                            }
                        )
                        .border(1.dp, outerBorderColor, DawaShapes.pill),
                ) {
                    // Layer 1: Multi-stop Frosted Glass Veil + Micro-Grain + curved `inset 0 1px 0` specular rim
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(frostVeilBrush)
                            .drawWithCache {
                                val r = size.height / 2f
                                val strokePx = 1.dp.toPx()
                                val grainStroke = 1.dp.toPx()
                                val grainPts = ArrayList<Offset>(180)
                                var seed = 0x41C6CE57L
                                repeat(180) {
                                    seed = (seed * 25214903917L + 11L) and ((1L shl 48) - 1)
                                    val gx = ((seed ushr 16).toInt() and 0xFFFF) / 65535f
                                    seed = (seed * 25214903917L + 11L) and ((1L shl 48) - 1)
                                    val gy = ((seed ushr 16).toInt() and 0xFFFF) / 65535f
                                    grainPts.add(Offset(gx * size.width, gy * size.height))
                                }
                                val grainColor = if (palette.isDark) {
                                    Color.White.copy(alpha = 0.035f)
                                } else {
                                    Color.White.copy(alpha = 0.06f)
                                }
                                val specBrush = Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0.00f to topInsetSpecular,
                                        0.24f to Color.Transparent,
                                        1.00f to Color.Transparent,
                                    )
                                )
                                onDrawBehind {
                                    drawPoints(
                                        points = grainPts,
                                        pointMode = PointMode.Points,
                                        color = grainColor,
                                        strokeWidth = grainStroke,
                                        cap = StrokeCap.Round,
                                    )
                                    drawRoundRect(
                                        brush = specBrush,
                                        topLeft = Offset(0.5.dp.toPx(), 0.5.dp.toPx()),
                                        size = size.copy(
                                            width = size.width - strokePx,
                                            height = size.height - strokePx,
                                        ),
                                        cornerRadius = CornerRadius(r, r),
                                        style = Stroke(width = strokePx),
                                    )
                                }
                            },
                    )

                    // Layer 2: Interactive Navigation Cells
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
                                val isActive = currentRoute == item.route ||
                                    (item.route != "dashboard" && currentRoute != null && currentRoute.startsWith(item.route))
                                DockIconCell(
                                    item = item,
                                    active = isActive,
                                    onClick = {
                                        if (!isActive) haptics.selection(view)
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
                                val isActive = currentRoute == item.route ||
                                    (item.route != "dashboard" && currentRoute != null && currentRoute.startsWith(item.route))
                                DockIconCell(
                                    item = item,
                                    active = isActive,
                                    onClick = {
                                        if (!isActive) haptics.selection(view)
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
                    targetValue = if (scanPressed) 0.95f else 1f,
                    animationSpec = DawaMotion.tactileSpring(),
                    label = "scanDockScale",
                )

                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = (-16).dp)
                        .size(64.dp)
                        .graphicsLayer {
                            scaleX = scanScale
                            scaleY = scanScale
                        }
                        .clip(CircleShape)
                        .background(
                            if (palette.isDark) {
                                Color(0xFF18181B).copy(alpha = 0.70f)
                            } else {
                                Color.White.copy(alpha = 0.65f)
                            }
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
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .shadow(14.dp, CircleShape, ambientColor = palette.primary, spotColor = palette.primary)
                            .clip(CircleShape)
                            .background(palette.primary.copy(alpha = 0.95f))
                            .drawBehind {
                                val r = size.height / 2f
                                drawRoundRect(
                                    brush = Brush.verticalGradient(
                                        colorStops = arrayOf(
                                            0.00f to Color.White.copy(alpha = 0.45f),
                                            0.28f to Color.Transparent,
                                            1.00f to Color.Transparent,
                                        )
                                    ),
                                    topLeft = Offset(0.5.dp.toPx(), 0.5.dp.toPx()),
                                    size = size.copy(
                                        width = size.width - 1.dp.toPx(),
                                        height = size.height - 1.dp.toPx(),
                                    ),
                                    cornerRadius = CornerRadius(r, r),
                                    style = Stroke(width = 1.dp.toPx()),
                                )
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
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = DawaMotion.tactileSpring(),
        label = "dockCellScale",
    )
    val dotAlpha by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = DawaMotion.tabTween(200),
        label = "dockDotAlpha",
    )
    val dotScale by animateFloatAsState(
        targetValue = if (active) 1f else 0.5f,
        animationSpec = DawaMotion.tabTween(200),
        label = "dockDotScale",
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
                    if (palette.isDark) Color.White.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.65f)
                } else {
                    Color.Transparent
                }
            )
            .then(
                if (active) {
                    Modifier.border(
                        width = 1.dp,
                        color = if (palette.isDark) Color.White.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.80f),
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
                    if (palette.isDark) Color.White.copy(alpha = 0.80f) else palette.foreground.copy(alpha = 0.75f)
                },
                modifier = Modifier.size(20.dp),
            )
            if (item.badgeCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 4.dp, y = (-4).dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(palette.destructive)
                        .border(
                            2.dp,
                            if (palette.isDark) Color.Black.copy(alpha = 0.60f) else Color.White.copy(alpha = 0.60f),
                            CircleShape,
                        )
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset(y = 6.dp)
                    .graphicsLayer {
                        alpha = dotAlpha
                        scaleX = dotScale
                        scaleY = dotScale
                    }
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(palette.primary)
            )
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
                Box(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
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
                            Text(initials, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                        Column(modifier = Modifier.weight(1f, fill = false)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "VIEWING ${pat.name.uppercase()}'S PROFILE",
                                    style = DawaTheme.typography.monoEyebrow.copy(
                                        color = accent,
                                        fontSize = 9.5.sp,
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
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
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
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

                EditorialIconActionButton(
                    icon = DawaIcons.ClosePlain,
                    contentDescription = "Exit patient profile",
                    onClick = { onSelectPatient(null) },
                    size = 36.dp,
                    iconSize = 15.dp,
                    containerColor = accent.copy(alpha = 0.14f),
                    contentColor = accent,
                    borderColor = accent.copy(alpha = 0.35f),
                )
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
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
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
                        modifier = Modifier
                            .height(38.dp)
                            .clip(CircleShape)
                            .clickable { onTakeCaregiverDose(dueRem, dueSlot) },
                        shape = CircleShape,
                        color = warn,
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Take Dose",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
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
                            IconButton(onClick = { dismissed = true }, modifier = Modifier.size(38.dp)) {
                                Icon(DawaIcons.ClosePlain, contentDescription = "Dismiss", tint = palette.mutedForeground, modifier = Modifier.size(17.dp))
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
                            status = if (info.batteryOptimizationExempt) "Exempt" else "Optimized",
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
                                .height(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    when {
                                        !info.canExactAlarms -> alarmManager.openExactAlarmSettings()
                                        else -> alarmManager.requestBatteryOptimizationExemption()
                                    }
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = palette.primary,
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = when {
                                        !info.notificationsEnabled -> "Enable Notifications"
                                        !info.canExactAlarms -> "Allow Exact Alarms"
                                        else -> "Unrestrict Battery"
                                    },
                                    color = palette.primaryForeground,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        if (info.isAggressiveOem && !info.batteryOptimizationExempt) {
                            EditorialIconActionButton(
                                icon = DawaIcons.Settings,
                                contentDescription = "Open OEM Autostart Settings",
                                onClick = { alarmManager.openAutostartSettings() },
                                size = 44.dp,
                                iconSize = 18.dp,
                                containerColor = palette.card,
                                contentColor = palette.warning,
                                borderColor = palette.warning.copy(alpha = 0.45f),
                            )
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
                        Row(
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(DawaIcons.Smartphone, contentDescription = null, tint = palette.mutedForeground, modifier = Modifier.size(13.dp))
                            Text(
                                text = "Tips for ${info.brand.ifBlank { "Android" }}",
                                style = typo.caption.copy(fontSize = 11.5.sp, color = palette.mutedForeground),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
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
            Text(title, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = tone, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            Text(status, fontSize = 10.sp, color = tone, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
        }
    }
}
