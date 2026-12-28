package com.dawainnovation.lens.ui.components

import android.os.Build
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView

/**
 * Recursively disables visible vertical and horizontal scrollbars on an Android View hierarchy
 * while keeping scrolling, flinging, and touch input fully enabled.
 */
fun View.disableScrollBarsRecursively() {
    isVerticalScrollBarEnabled = false
    isHorizontalScrollBarEnabled = false
    isScrollbarFadingEnabled = true
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        scrollBarSize = 0
        verticalScrollbarThumbDrawable = null
        horizontalScrollbarThumbDrawable = null
        verticalScrollbarTrackDrawable = null
        horizontalScrollbarTrackDrawable = null
    }
    if (this is ViewGroup) {
        for (index in 0 until childCount) {
            getChildAt(index)?.disableScrollBarsRecursively()
        }
    }
}

/**
 * Suppresses native View-layer scrollbars on the current Composition window
 * (including separate Dialog and ModalBottomSheet windows).
 */
@Composable
fun SuppressWindowScrollbars() {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            view.rootView.disableScrollBarsRecursively()
        }
    }
}
