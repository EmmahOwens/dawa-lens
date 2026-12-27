package com.dawainnovation.lens.feature.scan

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import android.provider.Settings
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dawainnovation.lens.core.telemetry.DawaTelemetry
import com.dawainnovation.lens.core.util.HapticImpactStyle
import com.dawainnovation.lens.core.util.NativeHapticsManager
import com.dawainnovation.lens.ui.components.EditorialPillButton
import com.dawainnovation.lens.ui.icons.DawaIcons
import com.dawainnovation.lens.ui.theme.DawaMotion
import com.dawainnovation.lens.ui.theme.DawaTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private val ScannerObsidian = Color(0xFF060709)

@Composable
fun ScanScreen(
    viewModel: ScanViewModel,
    haptics: NativeHapticsManager,
    onClose: () -> Unit,
    onCaptured: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val view = LocalView.current
    val typo = DawaTheme.typography
    val scope = rememberCoroutineScope()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasRequestedPermission by remember { mutableStateOf(false) }
    var permissionDeniedPermanently by remember { mutableStateOf(false) }

    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var torchOn by remember { mutableStateOf(false) }
    var capturing by remember { mutableStateOf(false) }
    var cameraReady by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var retryToken by remember { mutableIntStateOf(0) }
    var useCompatibleFallback by remember { mutableStateOf(false) }
    var scanBarcodeMode by remember { mutableStateOf(false) }
    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var cameraProviderRef by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var imageCaptureRef by remember { mutableStateOf<ImageCapture?>(null) }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasRequestedPermission = true
        hasCameraPermission = granted
        if (granted) {
            permissionDeniedPermanently = false
            cameraError = null
            retryToken++
        } else {
            val activity = context.findActivity()
            permissionDeniedPermanently = activity != null &&
                !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            withFrameNanos { }
            hasRequestedPermission = true
            runCatching { permLauncher.launch(Manifest.permission.CAMERA) }
        }
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            viewModel.analyzeUri(uri, onReady = onCaptured)
        }
    }

    // Create PreviewView once outside AndroidView factory (avoids backwards state write & detached bind races).
    // Uses PERFORMANCE (SurfaceView) by default and automatically switches to COMPATIBLE (TextureView) if needed.
    val previewView = remember(context, useCompatibleFallback) {
        PreviewView(context).apply {
            implementationMode = if (useCompatibleFallback) {
                PreviewView.ImplementationMode.COMPATIBLE
            } else {
                PreviewView.ImplementationMode.PERFORMANCE
            }
            scaleType = PreviewView.ScaleType.FILL_CENTER
            val scaleDetector = ScaleGestureDetector(
                context,
                object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    override fun onScale(detector: ScaleGestureDetector): Boolean {
                        val cam = cameraRef ?: return false
                        val zs = cam.cameraInfo.zoomState.value
                        val cur = zs?.zoomRatio ?: 1f
                        val minZ = zs?.minZoomRatio ?: 1f
                        val maxZ = zs?.maxZoomRatio ?: 4f
                        runCatching {
                            cam.cameraControl.setZoomRatio((cur * detector.scaleFactor).coerceIn(minZ, maxZ))
                        }
                        return true
                    }
                },
            )
            setOnTouchListener { v, ev ->
                scaleDetector.onTouchEvent(ev)
                if (ev.action == MotionEvent.ACTION_UP && !scaleDetector.isInProgress) {
                    v.performClick()
                    cameraRef?.let { cam ->
                        runCatching {
                            val pt = meteringPointFactory.createPoint(ev.x, ev.y)
                            val action = FocusMeteringAction.Builder(pt)
                                .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                .build()
                            cam.cameraControl.startFocusAndMetering(action)
                        }
                    }
                }
                true
            }
        }
    }

    // Re-check permission & camera liveness on ON_RESUME (e.g. after returning from App Settings)
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val grantedNow = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CAMERA,
                ) == PackageManager.PERMISSION_GRANTED
                if (grantedNow && !hasCameraPermission) {
                    hasCameraPermission = true
                    permissionDeniedPermanently = false
                    cameraError = null
                    retryToken++
                } else if (grantedNow && cameraRef == null && cameraError == null) {
                    retryToken++
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { cameraProviderRef?.unbindAll() }
            cameraRef = null
            imageCaptureRef = null
        }
    }

    // Observe PreviewView stream state so UI reflects actual streaming frames
    var isStreaming by remember(previewView) {
        mutableStateOf(previewView.previewStreamState.value == PreviewView.StreamState.STREAMING)
    }
    DisposableEffect(previewView, lifecycleOwner) {
        val streamObserver = Observer<PreviewView.StreamState> { state ->
            val streaming = state == PreviewView.StreamState.STREAMING
            isStreaming = streaming
            if (streaming) {
                cameraReady = true
                cameraError = null
            }
        }
        previewView.previewStreamState.observe(lifecycleOwner, streamObserver)
        onDispose {
            previewView.previewStreamState.removeObserver(streamObserver)
        }
    }

    LaunchedEffect(hasCameraPermission, lensFacing, previewView, retryToken) {
        if (!hasCameraPermission) return@LaunchedEffect
        cameraReady = false
        cameraError = null
        try {
            previewView.awaitAttached()
            withFrameNanos { }
            val provider = withTimeout(8_000L) {
                awaitCameraProvider(context.applicationContext)
            }
            cameraProviderRef = provider
            val requested = CameraSelector.Builder().requireLensFacing(lensFacing).build()
            val selector = when {
                provider.hasCamera(requested) -> requested
                provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
                provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
                else -> throw IllegalStateException("No camera available on this device.")
            }

            var boundCamera: Camera? = null
            var boundCapture: ImageCapture? = null
            var lastBindError: Throwable? = null
            for (attempt in 0..1) {
                try {
                    val preview = Preview.Builder().build()
                    val capture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build()
                    provider.unbindAll()
                    val cam = provider.bindToLifecycle(lifecycleOwner, selector, preview, capture)
                    preview.surfaceProvider = previewView.surfaceProvider
                    boundCamera = cam
                    boundCapture = capture
                    lastBindError = null
                    break
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    lastBindError = t
                    if (attempt == 0) delay(350L)
                }
            }
            if (boundCamera == null || boundCapture == null) {
                throw lastBindError ?: IllegalStateException("Camera bind returned null.")
            }

            cameraRef = boundCamera
            imageCaptureRef = boundCapture
            torchOn = false
            cameraReady = true

            // Watchdog: if SurfaceView does not start streaming within 3.5s, fall back to TextureView
            var waitedMs = 0L
            while (waitedMs < 3_500L) {
                if (previewView.previewStreamState.value == PreviewView.StreamState.STREAMING) {
                    isStreaming = true
                    break
                }
                delay(150L)
                waitedMs += 150L
            }
            if (previewView.previewStreamState.value != PreviewView.StreamState.STREAMING && !useCompatibleFallback) {
                useCompatibleFallback = true
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            cameraRef = null
            imageCaptureRef = null
            torchOn = false
            cameraReady = false
            cameraError = "Unable to start the camera preview on this device. You can retry or upload a photo from your gallery."
            DawaTelemetry.recordNonFatal("scan_camera_bind", t)
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "opticalScanSweep")
    val scanLineFraction by infiniteTransition.animateFloat(
        initialValue = 0.04f,
        targetValue = 0.96f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "scanLineFraction",
    )
    val spinnerDeg by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = LinearEasing),
        ),
        label = "cameraSpinnerDeg",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ScannerObsidian),
    ) {
        if (hasCameraPermission) {
            key(previewView) {
                AndroidView(
                    factory = { previewView },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Architectural Optical Reticle (1:1 with ScanPage.tsx lines 243-283)
            if (cameraError != null) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 28.dp)
                        .widthIn(max = 360.dp),
                    shape = RoundedCornerShape(26.dp),
                    color = Color(0xFF12141A),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                ) {
                    Column(
                        modifier = Modifier.padding(26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.08f))
                                .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = DawaIcons.Camera,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        Text(
                            text = "Camera Unavailable",
                            style = typo.displaySmall.copy(color = Color.White, fontWeight = FontWeight.SemiBold),
                        )
                        Text(
                            text = cameraError.orEmpty(),
                            style = typo.body.copy(fontSize = 13.5.sp, color = Color.White.copy(alpha = 0.72f)),
                            textAlign = TextAlign.Center,
                        )
                        EditorialPillButton(
                            text = "Retry Camera",
                            onClick = { retryToken++ },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        EditorialPillButton(
                            text = "Upload Photo",
                            onClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            } else if (cameraReady) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth(0.78f)
                        .widthIn(max = 320.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f),
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val r = 26.dp.toPx()
                            val bracketLen = 36.dp.toPx()
                            val bracketStroke = 2.dp.toPx()
                            val hairline = 1.dp.toPx()

                            // Subtle hairline frame border (border-white/15 rounded-[26px])
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.16f),
                                topLeft = Offset.Zero,
                                size = size,
                                cornerRadius = CornerRadius(r, r),
                                style = Stroke(width = hairline),
                            )

                            // 4 Precision Optical Corner Brackets
                            val tlPath = Path().apply {
                                moveTo(0f, bracketLen)
                                lineTo(0f, r)
                                quadraticTo(0f, 0f, r, 0f)
                                lineTo(bracketLen, 0f)
                            }
                            val trPath = Path().apply {
                                moveTo(size.width - bracketLen, 0f)
                                lineTo(size.width - r, 0f)
                                quadraticTo(size.width, 0f, size.width, r)
                                lineTo(size.width, bracketLen)
                            }
                            val blPath = Path().apply {
                                moveTo(0f, size.height - bracketLen)
                                lineTo(0f, size.height - r)
                                quadraticTo(0f, size.height, r, size.height)
                                lineTo(bracketLen, size.height)
                            }
                            val brPath = Path().apply {
                                moveTo(size.width - bracketLen, size.height)
                                lineTo(size.width - r, size.height)
                                quadraticTo(size.width, size.height, size.width, size.height - r)
                                lineTo(size.width, size.height - bracketLen)
                            }
                            val cornerStyle = Stroke(width = bracketStroke, cap = StrokeCap.Round)
                            drawPath(tlPath, Color.White, style = cornerStyle)
                            drawPath(trPath, Color.White, style = cornerStyle)
                            drawPath(blPath, Color.White, style = cornerStyle)
                            drawPath(brPath, Color.White, style = cornerStyle)

                            // Center crosshair micro-tick (opacity-35)
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val tickHalf = 8.dp.toPx()
                            drawLine(
                                color = Color.White.copy(alpha = 0.35f),
                                start = Offset(cx - tickHalf, cy),
                                end = Offset(cx + tickHalf, cy),
                                strokeWidth = hairline,
                            )
                            drawLine(
                                color = Color.White.copy(alpha = 0.35f),
                                start = Offset(cx, cy - tickHalf),
                                end = Offset(cx, cy + tickHalf),
                                strokeWidth = hairline,
                            )

                            // Composite-only white optical scan line
                            val lineY = size.height * scanLineFraction
                            val inset = 10.dp.toPx()
                            drawLine(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color.White.copy(alpha = 0.90f),
                                        Color.Transparent,
                                    ),
                                    startX = inset,
                                    endX = size.width - inset,
                                ),
                                start = Offset(inset, lineY),
                                end = Offset(size.width - inset, lineY),
                                strokeWidth = 1.6.dp.toPx(),
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.56f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    ) {
                        Text(
                            text = if (scanBarcodeMode) "CENTER GS1 DATAMATRIX OR BARCODE" else "ALIGN LABEL OR BLISTER STRIP",
                            style = typo.monoEyebrow.copy(
                                fontSize = 9.5.sp,
                                color = Color.White.copy(alpha = 0.82f),
                            ),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                    }
                }
            } else {
                // Camera Initializing Stage matching ScanPage.tsx lines 286-297
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    Canvas(
                        modifier = Modifier
                            .size(44.dp)
                            .graphicsLayer { rotationZ = spinnerDeg },
                    ) {
                        val sw = 2.dp.toPx()
                        drawArc(
                            color = Color.White.copy(alpha = 0.15f),
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = Stroke(width = sw),
                        )
                        drawArc(
                            color = Color.White,
                            startAngle = -90f,
                            sweepAngle = 95f,
                            useCenter = false,
                            style = Stroke(width = sw, cap = StrokeCap.Round),
                        )
                    }
                    Text(
                        text = "INITIALIZING CAMERA...",
                        style = typo.monoEyebrow.copy(
                            fontSize = 10.sp,
                            color = Color.White.copy(alpha = 0.65f),
                        ),
                    )
                }
            }
        } else {
            // Permission Request Card matching ScanPage.tsx PermissionRequest modal
            Surface(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 28.dp)
                    .widthIn(max = 360.dp),
                shape = RoundedCornerShape(26.dp),
                color = Color(0xFF12141A),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
            ) {
                Column(
                    modifier = Modifier.padding(26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = DawaIcons.Camera,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Text(
                        text = "Camera Access",
                        style = typo.displaySmall.copy(color = Color.White, fontWeight = FontWeight.SemiBold),
                    )
                    Text(
                        text = if (permissionDeniedPermanently && hasRequestedPermission) {
                            "Camera permission is turned off in Settings. Open App Settings to enable Camera access, or upload a photo from your gallery."
                        } else {
                            "We need your camera to scan medicine labels and identify pills for interaction safety. You can also upload a photo from your gallery."
                        },
                        style = typo.body.copy(fontSize = 13.5.sp, color = Color.White.copy(alpha = 0.72f)),
                        textAlign = TextAlign.Center,
                    )
                    if (permissionDeniedPermanently && hasRequestedPermission) {
                        EditorialPillButton(
                            text = "Open Camera Settings",
                            onClick = {
                                val intent = Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null),
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                runCatching { context.startActivity(intent) }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        EditorialPillButton(
                            text = "Allow Camera",
                            onClick = {
                                hasRequestedPermission = true
                                runCatching { permLauncher.launch(Manifest.permission.CAMERA) }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    EditorialPillButton(
                        text = "Upload Photo",
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        containerColor = Color.White.copy(alpha = 0.12f),
                        contentColor = Color.White,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        // Capture Shutter Flash Overlay
        AnimatedVisibility(
            visible = capturing,
            enter = fadeIn(tween(60)),
            exit = fadeOut(tween(280)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(modifier = Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.65f)))
        }

        // Top Floating Liquid-Glass Telemetry HUD (ScanPage.tsx lines 197-229)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.85f),
                            Color.Black.copy(alpha = 0.40f),
                            Color.Transparent,
                        )
                    )
                )
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DarkGlassCircleButton(
                    icon = DawaIcons.ClosePlain,
                    active = false,
                    size = 44.dp,
                    iconSize = 19.dp,
                    contentDescription = "Close scanner",
                    onClick = onClose,
                )

                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.54f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                ) {
                    Row(
                        modifier = Modifier
                            .height(44.dp)
                            .padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF34D399)),
                        )
                        Icon(
                            imageVector = DawaIcons.FileText,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = if (scanBarcodeMode) "GS1 BARCODE · DATAMATRIX" else "SCAN LABEL · OPTICAL OCR",
                            modifier = Modifier.clickable { scanBarcodeMode = !scanBarcodeMode },
                            style = typo.monoEyebrow.copy(fontSize = 10.sp, color = Color.White),
                        )
                    }
                }

                DarkGlassCircleButton(
                    icon = DawaIcons.Bolt,
                    active = torchOn,
                    size = 44.dp,
                    iconSize = 18.dp,
                    contentDescription = if (torchOn) "Turn off flashlight" else "Turn on flashlight",
                    onClick = {
                        val cam = cameraRef ?: return@DarkGlassCircleButton
                        if (cam.cameraInfo.hasFlashUnit()) {
                            val next = !torchOn
                            runCatching {
                                cam.cameraControl.enableTorch(next)
                                torchOn = next
                            }
                        }
                    },
                )
            }
        }

        // Bottom Precision Shutter & Controls Bar (ScanPage.tsx lines 310-366)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            ScannerObsidian.copy(alpha = 0.86f),
                            ScannerObsidian,
                        )
                    )
                )
                .navigationBarsPadding()
                .padding(top = 48.dp, bottom = 28.dp, start = 36.dp, end = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 360.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Upload Pill (Left)
                DarkGlassCircleButton(
                    icon = DawaIcons.Upload,
                    active = false,
                    size = 50.dp,
                    iconSize = 19.dp,
                    contentDescription = "Upload photo",
                    onClick = {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                )

                // Machined Precision Shutter Button (Center)
                val shutterInteraction = remember { MutableInteractionSource() }
                val shutterPressed by shutterInteraction.collectIsPressedAsState()
                val shutterScale by animateFloatAsState(
                    targetValue = if (shutterPressed) 0.93f else 1f,
                    animationSpec = DawaMotion.tactileSpring(),
                    label = "shutterScale",
                )

                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .graphicsLayer {
                            scaleX = shutterScale
                            scaleY = shutterScale
                            alpha = if (hasCameraPermission && cameraReady) 1f else 0.35f
                        }
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.05f))
                        .border(2.5.dp, Color.White.copy(alpha = 0.82f), CircleShape)
                        .clickable(
                            interactionSource = shutterInteraction,
                            indication = null,
                            enabled = !capturing && hasCameraPermission && cameraReady,
                        ) {
                            val capture = imageCaptureRef ?: return@clickable
                            capturing = true
                            haptics.impact(HapticImpactStyle.MEDIUM, view)
                            capture.takePicture(
                                ContextCompat.getMainExecutor(context),
                                object : ImageCapture.OnImageCapturedCallback() {
                                    override fun onCaptureSuccess(image: ImageProxy) {
                                        scope.launch {
                                            val bmp = withContext(Dispatchers.Default) {
                                                try {
                                                    imageProxyToRotatedBitmap(image)
                                                } finally {
                                                    image.close()
                                                }
                                            }
                                            capturing = false
                                            if (bmp != null) {
                                                viewModel.analyzeBitmap(bmp)
                                                onCaptured()
                                            }
                                        }
                                    }

                                    override fun onError(exception: ImageCaptureException) {
                                        capturing = false
                                    }
                                },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(62.dp)
                            .clip(CircleShape)
                            .background(if (shutterPressed) Color.White.copy(alpha = 0.84f) else Color.White),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (capturing) {
                            Canvas(
                                modifier = Modifier
                                    .size(24.dp)
                                    .graphicsLayer { rotationZ = spinnerDeg },
                            ) {
                                drawArc(
                                    color = ScannerObsidian,
                                    startAngle = -90f,
                                    sweepAngle = 250f,
                                    useCenter = false,
                                    style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round),
                                )
                            }
                        }
                    }
                }

                // Switch Camera Pill (Right)
                DarkGlassCircleButton(
                    icon = DawaIcons.RefreshCw,
                    active = false,
                    size = 50.dp,
                    iconSize = 19.dp,
                    contentDescription = "Switch camera",
                    onClick = {
                        haptics.selection(view)
                        lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                            CameraSelector.LENS_FACING_FRONT
                        } else {
                            CameraSelector.LENS_FACING_BACK
                        }
                    },
                )
            }

            Spacer(Modifier.height(20.dp))

            Text(
                text = "HOLD STEADY UNDER BRIGHT LIGHT",
                style = typo.monoEyebrow.copy(
                    fontSize = 9.5.sp,
                    color = Color.White.copy(alpha = 0.50f),
                ),
                textAlign = TextAlign.Center,
            )
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private suspend fun awaitCameraProvider(appContext: Context): ProcessCameraProvider =
    suspendCancellableCoroutine { cont ->
        val future = ProcessCameraProvider.getInstance(appContext)
        future.addListener(
            {
                runCatching { future.get() }
                    .onSuccess { if (cont.isActive) cont.resume(it) }
                    .onFailure { if (cont.isActive) cont.resumeWithException(it) }
            },
            ContextCompat.getMainExecutor(appContext),
        )
    }

private suspend fun View.awaitAttached() {
    if (isAttachedToWindow) return
    suspendCancellableCoroutine { cont ->
        val listener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                v.removeOnAttachStateChangeListener(this)
                if (cont.isActive) cont.resume(Unit)
            }

            override fun onViewDetachedFromWindow(v: View) = Unit
        }
        addOnAttachStateChangeListener(listener)
        cont.invokeOnCancellation { removeOnAttachStateChangeListener(listener) }
    }
}

private fun imageProxyToRotatedBitmap(image: ImageProxy): Bitmap? {
    return runCatching {
        val raw = image.toBitmap()
        val rot = image.imageInfo.rotationDegrees
        if (rot == 0) raw
        else {
            val m = Matrix().apply { postRotate(rot.toFloat()) }
            val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
            if (rotated !== raw) raw.recycle()
            rotated
        }
    }.getOrNull()
}

@Composable
private fun DarkGlassCircleButton(
    icon: ImageVector,
    active: Boolean,
    size: Dp,
    iconSize: Dp,
    contentDescription: String?,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = DawaMotion.tactileSpring(),
        label = "glassBtnScale",
    )

    Surface(
        modifier = Modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        shape = CircleShape,
        color = if (active) Color.White else Color.Black.copy(alpha = 0.54f),
        border = BorderStroke(
            1.dp,
            if (active) Color.White else Color.White.copy(alpha = 0.18f),
        ),
        shadowElevation = if (active) 8.dp else 0.dp,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (active) ScannerObsidian else Color.White,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}
