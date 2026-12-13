package com.dawainnovation.lens.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import app.rive.runtime.kotlin.RiveAnimationView
import app.rive.runtime.kotlin.core.Alignment as RiveAlignment
import app.rive.runtime.kotlin.core.Fit
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition
import com.dawainnovation.lens.R
import com.dawainnovation.lens.ui.theme.DawaMotion
import com.dawainnovation.lens.ui.theme.rememberReducedMotion

/**
 * Offline Google Noto Animated Emoji composable backed directly by `res/raw/lottie_mood_*.json`.
 * Animates smoothly at 60fps for all mood faces on both Dashboard Mood Selector and Wellness Hub,
 * without intercepting parent click targets.
 */
@Composable
fun LottieMoji(
    emoji: String,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    active: Boolean = false,
    grayscaleInactive: Boolean = false,
) {
    val rawRes = when (emoji) {
        "😔", "😢" -> R.raw.lottie_mood_1f614
        "😕", "🙁" -> R.raw.lottie_mood_1f615
        "😐" -> R.raw.lottie_mood_1f610
        "🙂", "😊" -> R.raw.lottie_mood_1f642
        "🤩", "💎", "Great" -> R.raw.lottie_mood_1f929
        else -> null
    }

    val reducedMotion = rememberReducedMotion()
    val scale by animateFloatAsState(
        targetValue = if (active) 1.12f else 1f,
        animationSpec = DawaMotion.tactileSpring(),
        label = "emojiScale",
    )

    if (rawRes == null) {
        // Delegate non-Noto emojis to RiveMoji so Wellness Hub badges also animate
        RiveMoji(emoji = emoji, modifier = modifier, size = size)
        return
    }

    val composition by rememberLottieComposition(LottieCompositionSpec.RawRes(rawRes))
    val progress by animateLottieCompositionAsState(
        composition = composition,
        isPlaying = !reducedMotion,
        iterations = LottieConstants.IterateForever,
        speed = if (active) 1.05f else 0.85f,
    )

    val alphaVal = when {
        active -> 1f
        grayscaleInactive -> 0.55f
        else -> 0.92f
    }

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = alphaVal
            },
        contentAlignment = Alignment.Center,
    ) {
        if (composition == null || reducedMotion) {
            Text(text = emoji, fontSize = (size.value * 0.72f).sp)
        } else {
            LottieAnimation(
                composition = composition,
                progress = { progress },
                enableMergePaths = true,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * Validated against the exact artboards embedded in `res/raw/animated_emoji_pack.riv`:
 * `Crying`, `Happy`, `Laughing`, `Smiling`, `Surprise`, `Winking`.
 */
fun riveArtboardForEmoji(emoji: String): String = when (emoji) {
    "😔", "❌", "📉", "💉", "⚡", "🪫" -> "Crying"
    "😕", "😐", "👤", "👥", "🏥", "💊", "🛡️", "📊", "📄", "📦", "🛰️", "🥗", "💧" -> "Smiling"
    "🙂", "😊", "🏆", "🆕", "✅", "✔", "✈️", "🎯", "🔋", "📈" -> "Happy"
    "🤩", "💎", "🎉", "Great" -> "Laughing"
    "💡", "🧠", "⚠️", "🚨" -> "Surprise"
    "✨", "📍", "📷", "🤖", "🔍", "⏰", "🔔" -> "Winking"
    else -> "Smiling"
}

@Composable
fun RiveMoji(
    emoji: String,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    autoplay: Boolean = true,
) {
    // Use crisp 60fps Noto Lottie for the 5 primary mood faces
    if (emoji == "😔" || emoji == "😕" || emoji == "😐" || emoji == "🙂" || emoji == "🤩") {
        LottieMoji(emoji = emoji, modifier = modifier, size = size, active = autoplay)
        return
    }

    val reducedMotion = rememberReducedMotion()
    val artboard = remember(emoji) { riveArtboardForEmoji(emoji) }
    var loadFailed by remember(emoji) { mutableStateOf(false) }

    if (reducedMotion || loadFailed) {
        Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
            Text(text = emoji, fontSize = (size.value * 0.7f).sp)
        }
        return
    }

    AndroidView(
        modifier = modifier.size(size),
        factory = { ctx ->
            RiveAnimationView(ctx).apply {
                runCatching {
                    setRiveResource(
                        resId = R.raw.animated_emoji_pack,
                        artboardName = artboard,
                        autoplay = autoplay,
                        fit = Fit.CONTAIN,
                        alignment = RiveAlignment.CENTER,
                    )
                }.onFailure { loadFailed = true }
            }
        },
        update = { view ->
            if (view.artboardName != artboard) {
                runCatching {
                    view.setRiveResource(
                        resId = R.raw.animated_emoji_pack,
                        artboardName = artboard,
                        autoplay = autoplay,
                        fit = Fit.CONTAIN,
                        alignment = RiveAlignment.CENTER,
                    )
                }.onFailure { loadFailed = true }
            }
        },
    )
}
