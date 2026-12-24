package com.sofi.music.core.designsystem.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Material 3 width/height breakpoints (phone, tablet, desktop). */
enum class WindowWidthSize { COMPACT, MEDIUM, EXPANDED }
enum class WindowHeightSize { COMPACT, MEDIUM, EXPANDED }

/** Where the primary navigation lives for the current window. */
enum class NavigationMode { BOTTOM_BAR, RAIL, DRAWER }

/** Whether detail screens can show a supporting pane beside the main content. */
enum class PaneMode { SINGLE, TWO_PANE }

/**
 * Pure UI layout state derived from the window size. No Android framework or
 * domain dependency: ViewModels and data layers never know the orientation.
 */
data class AdaptiveLayout(
    val widthDp: Dp,
    val heightDp: Dp,
    val widthSize: WindowWidthSize,
    val heightSize: WindowHeightSize,
    val isLandscape: Boolean,
) {
    val isCompactHeight: Boolean get() = heightSize == WindowHeightSize.COMPACT

    val navigationMode: NavigationMode
        get() = when {
            widthSize == WindowWidthSize.EXPANDED -> NavigationMode.DRAWER
            isLandscape || widthSize == WindowWidthSize.MEDIUM -> NavigationMode.RAIL
            else -> NavigationMode.BOTTOM_BAR
        }

    val paneMode: PaneMode
        get() = if (widthSize == WindowWidthSize.EXPANDED ||
            (isLandscape && widthSize == WindowWidthSize.MEDIUM)
        ) {
            PaneMode.TWO_PANE
        } else {
            PaneMode.SINGLE
        }

    /** Adaptive gutter instead of hardcoded 16/20 dp everywhere. */
    val gutter: Dp
        get() = when (widthSize) {
            WindowWidthSize.COMPACT -> 16.dp
            WindowWidthSize.MEDIUM -> 24.dp
            WindowWidthSize.EXPANDED -> 32.dp
        }

    /** Keeps long-form content readable on larger screens. */
    val contentMaxWidth: Dp
        get() = when (widthSize) {
            WindowWidthSize.COMPACT -> Dp.Infinity
            WindowWidthSize.MEDIUM -> 720.dp
            WindowWidthSize.EXPANDED -> 960.dp
        }

    /** Grid column count derived from the base portrait column count. */
    fun columnsFor(base: Int): Int = when (widthSize) {
        WindowWidthSize.COMPACT -> base
        WindowWidthSize.MEDIUM -> base + 1
        WindowWidthSize.EXPANDED -> base + 2
    }

    companion object {
        /** M3 breakpoints: 600/840 dp width, 480/900 dp height. */
        fun fromSize(width: Dp, height: Dp): AdaptiveLayout {
            val widthSize = when {
                width >= 840.dp -> WindowWidthSize.EXPANDED
                width >= 600.dp -> WindowWidthSize.MEDIUM
                else -> WindowWidthSize.COMPACT
            }
            val heightSize = when {
                height >= 900.dp -> WindowHeightSize.EXPANDED
                height >= 480.dp -> WindowHeightSize.MEDIUM
                else -> WindowHeightSize.COMPACT
            }
            return AdaptiveLayout(
                widthDp = width,
                heightDp = height,
                widthSize = widthSize,
                heightSize = heightSize,
                isLandscape = width > height,
            )
        }
    }
}

/** Default = portrait phone, so existing screens behave identically until provided. */
val LocalAdaptiveLayout = compositionLocalOf {
    AdaptiveLayout.fromSize(360.dp, 800.dp)
}

val LocalAdaptiveGutter = compositionLocalOf { 16.dp }
val LocalContentMaxWidth = compositionLocalOf<Dp> { Dp.Infinity }

/** Computes [AdaptiveLayout] from the Compose window and exposes its tokens. */
@Composable
fun ProvideAdaptiveLayout(content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val container = LocalWindowInfo.current.containerSize
    val widthDp = with(density) { container.width.toDp() }
    val heightDp = with(density) { container.height.toDp() }
    val layout = remember(widthDp, heightDp) {
        AdaptiveLayout.fromSize(widthDp, heightDp)
    }
    CompositionLocalProvider(
        LocalAdaptiveLayout provides layout,
        LocalAdaptiveGutter provides layout.gutter,
        LocalContentMaxWidth provides layout.contentMaxWidth,
        content = content,
    )
}
