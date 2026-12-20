package com.sofi.music.feature.lyrics

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sofi.music.core.designsystem.theme.InterFontFamily
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalAnimationsEnabled
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import kotlinx.coroutines.delay

/**
 * P1-LYR-1: Focus state machine for lyrics auto-scroll.
 *
 * Two modes:
 * - [AUTO_FOLLOW]: the active line is kept centered (~35-45% from top).
 * - [USER_SCROLLING]: the user scrolled manually; auto-scroll is suspended but
 *   the active index keeps updating. After [COOLDOWN_MS] of inactivity, the
 *   state returns to AUTO_FOLLOW and smoothly scrolls back to the active line.
 */
enum class LyricsScrollMode {
    AUTO_FOLLOW,
    USER_SCROLLING,
}

/** Cooldown before auto-follow resumes after manual scroll (ms). */
private const val COOLDOWN_MS = 4_000L

/** Vertical position of the active line in the viewport (0.0 = top, 1.0 = bottom). */
private const val ACTIVE_LINE_POSITION = 0.40f

/**
 * Lyrics panel with focus state machine and GPU-accelerated line rendering.
 *
 * - Sync source of truth: the playback [position] flow.
 * - Auto-scrolls to the current line while in AUTO_FOLLOW mode.
 * - Tapping a line seeks; manual scroll suspends auto-scroll for [COOLDOWN_MS].
 * - Each line renders a visual state (past/active/future) with GPU transitions.
 */
@Composable
fun LyricsScreen(
    viewModel: LyricsViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    val lyricsState by viewModel.lyrics.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val positionState by viewModel.position.collectAsStateWithLifecycle()
    val lyrics = lyricsState
    val position = positionState
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    val listState = rememberLazyListState()

    // P0-66: keep the device awake while lyrics are visible; released on close.
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    val lines: List<Pair<Long, String>> = remember(lyrics) {
        val current = lyrics ?: return@remember emptyList<Pair<Long, String>>()
        val synced = current.syncedLines
        if (synced != null) {
            synced.map { it.timestamp to it.text }
        } else {
            current.text.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .map { 0L to it }
                .toList()
        }
    }

    val currentIndex = remember(lyrics, position) { viewModel.currentLineIndex(position, lyrics) }

    // ---- P1-LYR-1: focus state machine ----
    val scrollState = remember { mutableStateOf(LyricsScrollMode.AUTO_FOLLOW) }
    val interactionSource = remember { MutableInteractionSource() }
    val isDragged by interactionSource.collectIsDraggedAsState()

    // Detect manual scroll → suspend auto-follow.
    LaunchedEffect(isDragged) {
        if (isDragged) {
            scrollState.value = LyricsScrollMode.USER_SCROLLING
        }
    }

    // Cooldown: after manual scroll ends, wait then resume auto-follow.
    LaunchedEffect(scrollState.value) {
        if (scrollState.value == LyricsScrollMode.USER_SCROLLING) {
            delay(COOLDOWN_MS)
            // Only resume if the user hasn't scrolled again during the cooldown.
            if (scrollState.value == LyricsScrollMode.USER_SCROLLING) {
                scrollState.value = LyricsScrollMode.AUTO_FOLLOW
            }
        }
    }

    // Auto-scroll when in AUTO_FOLLOW mode and the active line changes.
    LaunchedEffect(currentIndex, scrollState.value) {
        if (scrollState.value == LyricsScrollMode.AUTO_FOLLOW && currentIndex >= 0) {
            // Scroll to the active line; contentPadding handles the centering.
            listState.animateScrollToItem(currentIndex)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                // P0-40: subtle gradient from the song accent down to dark.
                Brush.verticalGradient(
                    colors = listOf(
                        accent.copy(alpha = 0.30f),
                        Color.Black.copy(alpha = 0.55f),
                        colors.background,
                    ),
                ),
            ),
    ) {
        // P0-40: soft blurred accent halos behind the text (static → cheap).
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .size(280.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.45f), Color.Transparent),
                    ),
                )
                .blur(64.dp),
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(240.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.35f), Color.Transparent),
                    ),
                )
                .blur(64.dp),
        )

        when {
            status == LyricsStatus.LOADING -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = accent)
            }

            // v1.1.6: a failed lookup (or an empty payload) no longer spins
            // forever — the user gets the agreed message.
            status == LyricsStatus.NO_LYRICS || lines.isEmpty() -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.foundation.layout.Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "Aún no tenemos estas letras",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                    androidx.compose.foundation.layout.Spacer(
                        modifier = androidx.compose.ui.Modifier.size(6.dp),
                    )
                    Text(
                        text = "Se buscó en tu biblioteca y servidores. Con «Letras en línea» activo, también en LRCLIB.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }

            else -> LyricsList(
                lines = lines,
                currentIndex = currentIndex,
                accent = accent,
                textPrimary = colors.textPrimary,
                textSecondary = colors.textSecondary,
                onSeekTo = viewModel::seekTo,
                listState = listState,
                interactionSource = interactionSource,
                scrollMode = scrollState.value,
            )
        }
    }
}

/**
 * Virtualized lyrics list with per-line visual states and GPU-accelerated transitions.
 *
 * Visual states (relative to activeIndex):
 * - Past: medium-high opacity, dimmed color.
 * - Active: scale 1.05x, pure white, bold.
 * - Future: reduced opacity (~0.5), progressive blur by distance.
 */
@Composable
private fun LyricsList(
    lines: List<Pair<Long, String>>,
    currentIndex: Int,
    accent: Color,
    textPrimary: Color,
    textSecondary: Color,
    onSeekTo: (Long) -> Unit,
    listState: LazyListState,
    interactionSource: MutableInteractionSource,
    scrollMode: LyricsScrollMode,
) {
    val density = LocalDensity.current

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        // Large top/bottom padding so the active line can be centered at ~35-45%.
        contentPadding = PaddingValues(top = 320.dp, bottom = 320.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        itemsIndexed(lines) { index, (timestamp, text) ->
            val relativeIndex = index - currentIndex
            val isActive = index == currentIndex
            val isPast = index < currentIndex

            // GPU-accelerated transitions for scale and opacity.
            // V1.1-3: snap to targets when animations are disabled.
            val animationsEnabled = LocalAnimationsEnabled.current
            val targetScale = if (isActive) 1.05f else 1.0f
            val scale by if (animationsEnabled) {
                animateFloatAsState(
                    targetValue = targetScale,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                    label = "lineScale",
                )
            } else {
                remember(targetScale) { mutableFloatStateOf(targetScale) }
            }

            val targetAlpha = when {
                isActive -> 1.0f
                isPast -> 0.7f
                else -> 0.45f
            }
            val alpha by if (animationsEnabled) {
                animateFloatAsState(
                    targetValue = targetAlpha,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy),
                    label = "lineAlpha",
                )
            } else {
                remember(targetAlpha) { mutableFloatStateOf(targetAlpha) }
            }

            // Progressive blur for future lines (closer = less blur).
            val targetBlur = if (!isActive && !isPast) {
                (relativeIndex * 2f).coerceIn(0f, 8f)
            } else {
                0f
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        this.alpha = alpha
                        // P0-17: removed CompositingStrategy.Offscreen — it adds
                        // GPU overhead per line without visual benefit here.
                    }
                    .then(
                        if (targetBlur > 0f) Modifier.blur(targetBlur.dp)
                        else Modifier
                    )
                    .clickable { onSeekTo(timestamp) }
                    .padding(
                        horizontal = 20.dp,
                        vertical = 14.dp,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = text,
                    // P0-40: modern bundled Inter instead of serif + larger size.
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = InterFontFamily,
                        fontSize = if (isActive) 24.sp else 20.sp,
                        lineHeight = if (isActive) 32.sp else 28.sp,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                    ),
                    color = when {
                        isActive -> Color.White
                        isPast -> textPrimary.copy(alpha = 0.85f)
                        else -> textSecondary
                    },
                )
            }
        }
    }
}
