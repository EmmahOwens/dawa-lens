package com.dawainnovation.lens.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.airbnb.lottie.compose.rememberLottieComposition
import com.dawainnovation.lens.R
import com.dawainnovation.lens.ui.theme.DawaMotion
import com.dawainnovation.lens.ui.theme.rememberReducedMotion

/**
 * Offline Noto Emoji Lottie composable backed directly by `res/raw/lottie_mood_*.json`.
 * Zero network fetches, frame-0 static emoji shown instantly underneath.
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
        "😔" -> R.raw.lottie_mood_1f614
        "😕" -> R.raw.lottie_mood_1f615
        "😐" -> R.raw.lottie_mood_1f610
        "🙂" -> R.raw.lottie_mood_1f642
        "🤩" -> R.raw.lottie_mood_1f929
        else -> null
    }

    val reducedMotion = rememberReducedMotion()
    var replayNonce by remember { mutableIntStateOf(0) }
    val scale by animateFloatAsState(
        targetValue = if (active) 1.08f else 1f,
        animationSpec = DawaMotion.tactileSpring(),
        label = "emojiScale",
    )

    if (rawRes == null) {
        Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
            Text(text = emoji, fontSize = (size.value * 0.72f).sp)
        }
        return
    }

    val composition by rememberLottieComposition(
        LottieCompositionSpec.RawRes(rawRes),
        cacheKey = "$rawRes-$replayNonce",
    )

    val inactiveAlpha = if (!active && grayscaleInactive) 0.45f else if (active) 1f else 0.85f

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = inactiveAlpha
            }
            .clickable(enabled = active) { replayNonce++ },
        contentAlignment = Alignment.Center,
    ) {
        if (composition == null || reducedMotion || !active) {
            Text(text = emoji, fontSize = (size.value * 0.72f).sp)
        }
        if (composition != null && !reducedMotion && active) {
            LottieAnimation(
                composition = composition,
                iterations = LottieConstants.IterateForever,
                isPlaying = true,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

fun riveArtboardForEmoji(emoji: String): String = when (emoji) {
    "😔", "❌", "📉", "💉", "⚡", "🪫" -> "Crying"
    "😕", "😐", "👤", "👥", "🏥", "💊", "🛡️", "📊", "📄", "📦", "🛰️" -> "Smiling"
    "🙂", "😊", "🏆", "🆕", "✅", "✔", "✈️", "🎯", "🔋", "📈" -> "Happy"
    "💎", "Great" -> "Laughing"
    "💡", "🧠" -> "Wow"
    "⚠️", "🚨" -> "Surprise"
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
