package com.sofi.music.feature.lyrics

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sofi.music.core.common.formatTime
import com.sofi.music.core.designsystem.components.WaveformTrack
import com.sofi.music.core.designsystem.theme.InterFontFamily
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalAdaptiveLayout
import com.sofi.music.core.designsystem.theme.LocalAnimationsEnabled
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.ui.components.CoverImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Focus state machine for lyrics auto-scroll.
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

/**
 * Lyrics panel with focus state machine and GPU-accelerated line rendering.
 *
 * - Sync source of truth: the playback [position] flow.
 * - Auto-scrolls to the current line while in AUTO_FOLLOW mode.
 * - Tapping a line seeks; manual scroll suspends auto-scroll for [COOLDOWN_MS].
 * - Each line renders a visual state (past/active/future) with GPU transitions.
 *
 * Visual redesign (glass note 22): blurred cover backdrop tinted with the
 * accent, accent rails per line and a seekable waveform timeline. The backdrop
 * blur is done on the bitmap (Coil transformation), so it also works on the
 * Android 10 device where `Modifier.blur` is a no-op.
 */
@Composable
fun LyricsScreen(
    viewModel: LyricsViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
    /** Called when the handle is tapped or dragged down far enough. */
    onCollapse: () -> Unit = {},
) {
    val lyricsState by viewModel.lyrics.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val positionState by viewModel.position.collectAsStateWithLifecycle()
    val duration by viewModel.duration.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val track by viewModel.currentTrack.collectAsStateWithLifecycle()
    val lyrics = lyricsState
    val position = positionState
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    val listState = rememberLazyListState()

    // Whole-panel drag to dismiss: the panel follows the finger, not only the
    // handle pill. Springing back respects the app's animations switch.
    val animationsEnabled = LocalAnimationsEnabled.current
    var panelDrag by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()

    // Keep the device awake while lyrics are visible; released on close.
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

    // ---- focus state machine ----
    val scrollMode = remember { mutableStateOf(LyricsScrollMode.AUTO_FOLLOW) }
    // True while the programmatic auto-scroll animation runs, so it is not
    // mistaken for a manual scroll.
    var autoScrolling by remember { mutableStateOf(false) }

    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (scrolling && !autoScrolling) {
                scrollMode.value = LyricsScrollMode.USER_SCROLLING
            }
        }
    }

    // Cooldown: after manual scroll ends, wait then resume auto-follow.
    LaunchedEffect(scrollMode.value) {
        if (scrollMode.value == LyricsScrollMode.USER_SCROLLING) {
            delay(COOLDOWN_MS)
            // Only resume if the user hasn't scrolled again during the cooldown.
            if (scrollMode.value == LyricsScrollMode.USER_SCROLLING) {
                scrollMode.value = LyricsScrollMode.AUTO_FOLLOW
            }
        }
    }

    // Auto-scroll when in AUTO_FOLLOW mode and the active line changes.
    LaunchedEffect(currentIndex, scrollMode.value) {
        if (scrollMode.value == LyricsScrollMode.AUTO_FOLLOW && currentIndex >= 0) {
            // Scroll to the active line; contentPadding handles the centering.
            autoScrolling = true
            try {
                listState.animateScrollToItem(currentIndex)
            } finally {
                autoScrolling = false
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { translationY = panelDrag },
    ) {
        LyricsBackdrop(
            coverUrl = track?.coverArtUrl,
            accent = accent,
            background = colors.background,
        )

        Column(modifier = Modifier.fillMaxSize()) {
            // Drag handle painted over our own backdrop (the sheet itself is
            // window-transparent and edge-to-edge, so the status bar strip is
            // no longer a raw hole showing the screen behind).
            // The whole 44 dp strip is the drag target: the 4 dp pill alone
            // was impossible to grab, so the gesture ended up scrolling the
            // lyrics or pulling the system notification shade instead.
            val collapseThresholdPx = with(LocalDensity.current) { 64.dp.toPx() }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(44.dp)
                    .pointerInput(onCollapse) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                if (panelDrag > collapseThresholdPx) {
                                    onCollapse()
                                } else if (animationsEnabled) {
                                    scope.launch {
                                        animate(
                                            initialValue = panelDrag,
                                            targetValue = 0f,
                                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                        ) { value, _ -> panelDrag = value }
                                    }
                                } else {
                                    panelDrag = 0f
                                }
                            },
                            onDragCancel = { panelDrag = 0f },
                        ) { change, dragAmount ->
                            change.consume()
                            panelDrag = (panelDrag + dragAmount).coerceAtLeast(0f)
                        }
                    }
                    .pointerInput(onCollapse) {
                        detectTapGestures { onCollapse() }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .width(40.dp)
                        .height(4.dp)
                        .background(
                            color = Color.White.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(2.dp),
                        ),
                )
            }

            val lyricsContent: @Composable () -> Unit = {
                when {
                    status == LyricsStatus.LOADING -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = accent)
                    }

                    status == LyricsStatus.NO_LYRICS || lines.isEmpty() -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "Aún no tenemos estas letras",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Se buscó en tu biblioteca y servidores. Con «Letras en línea» activo, también en LRCLIB.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 32.dp),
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
                        contentPadding = if (LocalAdaptiveLayout.current.isLandscape) {
                            // Landscape: the lyrics column is beside the
                            // timeline/controls, so keep the list near the
                            // top instead of the portrait centering padding.
                            PaddingValues(top = 24.dp, bottom = 24.dp)
                        } else {
                            PaddingValues(top = 300.dp, bottom = 280.dp)
                        },
                    )
                }
            }

            val timelineAndControls: @Composable () -> Unit = {
                if (lines.isNotEmpty()) {
                    LyricsTimeline(
                        position = position,
                        duration = duration,
                        accent = accent,
                        trackId = track?.trackId.orEmpty(),
                        onSeek = viewModel::seekTo,
                    )
                }
                // P2-2: mini transport so the panel is usable without closing it.
                LyricsControls(
                    coverUrl = track?.coverArtUrl,
                    isPlaying = isPlaying,
                    accent = accent,
                    onPrevious = viewModel::previous,
                    onToggle = viewModel::togglePlayPause,
                    onNext = viewModel::next,
                )
            }

            if (LocalAdaptiveLayout.current.isLandscape) {
                // Landscape: lyrics span the full height on the left;
                // waveform timeline + transport sit on the right.
                val gutter = LocalAdaptiveLayout.current.gutter
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = gutter),
                ) {
                    Box(modifier = Modifier.weight(0.60f).fillMaxHeight()) {
                        lyricsContent()
                    }
                    Spacer(modifier = Modifier.width(gutter))
                    Column(
                        modifier = Modifier
                            .weight(0.40f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        timelineAndControls()
                    }
                }
            } else {
                Box(modifier = Modifier.weight(1f)) {
                    lyricsContent()
                }
                timelineAndControls()
            }
        }
    }
}

/**
 * Blurred cover art + accent gradient: the artwork stays recognizable at the
 * top and fades into the theme background behind the lyrics for legibility.
 */
@Composable
private fun BoxScope.LyricsBackdrop(
    coverUrl: String?,
    accent: Color,
    background: Color,
) {
    if (!coverUrl.isNullOrBlank()) {
        CoverImage(
            url = coverUrl,
            contentDescription = null,
            cornerRadius = 0,
            blurRadius = 30,
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer { alpha = 0.80f },
        )
    }
    Box(
        modifier = Modifier
            .matchParentSize()
            .background(
                Brush.verticalGradient(
                    0.0f to accent.copy(alpha = 0.28f),
                    0.20f to accent.copy(alpha = 0.08f),
                    0.42f to background.copy(alpha = 0.85f),
                    0.68f to background.copy(alpha = 0.98f),
                    1.0f to background,
                ),
            ),
    )
    // Soft accent halo at the top (radial gradient already reads as a blur;
    // Modifier.blur adds the real one on API 31+).
    Box(
        modifier = Modifier
            .align(Alignment.TopStart)
            .size(260.dp)
            .background(
                Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.30f), Color.Transparent),
                ),
            )
            .blur(48.dp),
    )
}

/**
 * Virtualized lyrics list with per-line visual states.
 *
 * Each line carries a vertical accent rail, as in the approved reference:
 * - Active: bright accent rail, pure white bold text.
 * - Past: dimmed accent rail, high-opacity text.
 * - Future: faint rail, reduced opacity and progressive blur by distance.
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
    contentPadding: PaddingValues,
) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        // Large top/bottom padding so the active line can be centered at ~35-45%.
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        itemsIndexed(lines) { index, (timestamp, text) ->
            val relativeIndex = index - currentIndex
            val isActive = index == currentIndex
            val isPast = index < currentIndex

            // GPU-accelerated transitions for scale and opacity.
            // Snap to targets when animations are disabled.
            val animationsEnabled = LocalAnimationsEnabled.current
            val targetAlpha = when {
                isActive -> 1.0f
                isPast -> 0.75f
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

            val railColor = when {
                isActive -> accent
                isPast -> accent.copy(alpha = 0.40f)
                else -> Color.White.copy(alpha = 0.14f)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { this.alpha = alpha }
                    .drawBehind {
                        val railWidth = 3.dp.toPx()
                        val top = 12.dp.toPx()
                        drawRoundRect(
                            color = railColor,
                            topLeft = Offset(20.dp.toPx(), top),
                            size = Size(
                                width = railWidth,
                                height = (size.height - top * 2).coerceAtLeast(railWidth),
                            ),
                            cornerRadius = CornerRadius(railWidth / 2),
                        )
                    }
                    .clickable { onSeekTo(timestamp) }
                    .padding(start = 34.dp, end = 20.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = text,
                    // Modern bundled Inter instead of serif + larger size.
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
                    modifier = if (targetBlur > 0f) {
                        Modifier.blur(targetBlur.dp)
                    } else {
                        Modifier
                    },
                )
            }
        }
    }
}

/**
 * Bottom timeline: decorative waveform (deterministic per track) whose fill
 * follows the real playback progress, plus current/total time.
 *
 * Tap or drag anywhere on the waveform to seek. The bars are stylistic: we do
 * not decode audio to compute a real waveform, but their filled portion is
 * always the true position fraction.
 */
@Composable
private fun LyricsTimeline(
    position: Long,
    duration: Long,
    accent: Color,
    trackId: String,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val textPrimary = LocalBaseThemeColors.current.textPrimary
    val progress = if (duration > 0) {
        (position.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val shownFraction = if (dragging) dragFraction else progress
    val shownPosition = if (dragging) (dragFraction * duration.toFloat()).toLong() else position

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = 8.dp, bottom = 16.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .pointerInput(duration) {
                    if (duration <= 0L) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val width = size.width.toFloat()
                        if (width <= 0f) return@awaitEachGesture
                        dragging = true
                        dragFraction = (down.position.x / width).coerceIn(0f, 1f)
                        down.consume()
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            dragFraction = (change.position.x / width).coerceIn(0f, 1f)
                            change.consume()
                        }
                        dragging = false
                        onSeek((dragFraction * duration.toFloat()).toLong())
                    }
                },
        ) {
            WaveformTrack(
                progress = shownFraction,
                seed = trackId.hashCode(),
                accent = accent,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = formatTime(shownPosition),
                color = textPrimary,
                fontFamily = InterFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = formatTime(duration),
                color = textPrimary.copy(alpha = 0.55f),
                fontFamily = InterFontFamily,
                fontSize = 12.sp,
            )
        }
    }
}

/** P2-2: mini transport under the timeline: thumbnail + prev/play-pause/next. */
@Composable
private fun LyricsControls(
    coverUrl: String?,
    isPlaying: Boolean,
    accent: Color,
    onPrevious: () -> Unit,
    onToggle: () -> Unit,
    onNext: () -> Unit,
) {
    val textPrimary = LocalBaseThemeColors.current.textPrimary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverImage(
            url = coverUrl,
            contentDescription = null,
            modifier = Modifier.size(40.dp),
            cornerRadius = 8,
        )
        Spacer(modifier = Modifier.weight(1f))
        IconButton(onClick = onPrevious) {
            Icon(
                imageVector = Icons.Default.SkipPrevious,
                contentDescription = "Anterior",
                tint = textPrimary,
                modifier = Modifier.size(32.dp),
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(accent)
                .clickable(onClick = onToggle),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = if (isPlaying) "Pausa" else "Reproducir",
                tint = Color.White,
                modifier = Modifier.size(26.dp),
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        IconButton(onClick = onNext) {
            Icon(
                imageVector = Icons.Default.SkipNext,
                contentDescription = "Siguiente",
                tint = textPrimary,
                modifier = Modifier.size(32.dp),
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        // Balances the thumbnail so the transport stays centered.
        Spacer(modifier = Modifier.size(40.dp))
    }
}

