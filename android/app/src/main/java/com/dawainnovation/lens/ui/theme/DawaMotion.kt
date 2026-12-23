package com.dawainnovation.lens.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

object DawaMotion {
    val EditorialEase = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
    val EditorialQuint = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    val EditorialOut = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
    val DrawerEase = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

    fun <T> editorialTween(durationMillis: Int = 420): TweenSpec<T> =
        tween(durationMillis = durationMillis, easing = EditorialEase)

    fun <T> tabTween(durationMillis: Int = 180): TweenSpec<T> =
        tween(durationMillis = durationMillis, easing = EditorialOut)

    fun <T> tactileSpring(): SpringSpec<T> =
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 420f)

    fun tabEnter(): EnterTransition =
        fadeIn(animationSpec = tween(140, easing = EditorialOut))

    fun tabExit(): ExitTransition =
        fadeOut(animationSpec = tween(100, easing = EditorialOut))

    fun pageEnter(): EnterTransition =
        slideInHorizontally(
            initialOffsetX = { fullWidth -> (fullWidth * 0.08f).toInt() },
            animationSpec = tween(190, easing = EditorialQuint),
        ) + fadeIn(animationSpec = tween(150, easing = EditorialOut))

    fun pageExit(): ExitTransition =
        slideOutHorizontally(
            targetOffsetX = { fullWidth -> -(fullWidth * 0.05f).toInt() },
            animationSpec = tween(150, easing = EditorialQuint),
        ) + fadeOut(animationSpec = tween(120, easing = EditorialOut))

    fun popEnter(): EnterTransition =
        slideInHorizontally(
            initialOffsetX = { fullWidth -> -(fullWidth * 0.06f).toInt() },
            animationSpec = tween(180, easing = EditorialQuint),
        ) + fadeIn(animationSpec = tween(140, easing = EditorialOut))

    fun popExit(): ExitTransition =
        slideOutHorizontally(
            targetOffsetX = { fullWidth -> (fullWidth * 0.08f).toInt() },
            animationSpec = tween(140, easing = EditorialQuint),
        ) + fadeOut(animationSpec = tween(110, easing = EditorialOut))

    fun isReducedMotion(context: Context): Boolean {
        return try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        } catch (_: Throwable) {
            false
        }
    }
}

@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) { DawaMotion.isReducedMotion(context) }
}
