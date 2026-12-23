package com.sofi.music.feature.player

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sofi.music.core.common.formatTime
import com.sofi.music.core.designsystem.components.NeonBorder
import com.sofi.music.core.designsystem.components.RatingStars
import com.sofi.music.core.designsystem.components.WaveformTrack
import com.sofi.music.core.designsystem.theme.FavoriteRed
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalAnimationsEnabled
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.model.PlayableTrack
import com.sofi.music.core.ui.components.CoverImage
import com.sofi.music.core.ui.components.preloadCover
import kotlin.math.abs
import kotlinx.coroutines.launch

@Composable
internal fun FavoriteButton(viewModel: PlayerViewModel) {
    // Local-first optimistic toggle: Room write, provider sync behind.
    val current by viewModel.nowPlaying.collectAsStateWithLifecycle()
    var favorite by remember { mutableStateOf(false) }
    LaunchedEffect(current?.trackId) {
        current?.let { favorite = viewModel.isFavorite(it.trackId) }
    }
    IconButton(onClick = {
        current?.let {
            favorite = !favorite
            viewModel.toggleFavorite(it.trackId, favorite)
        }
    }) {
        Icon(
            imageVector = if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
            contentDescription = "Favorite",
            tint = FavoriteRed,
            modifier = Modifier.size(28.dp),
        )
    }
}

/** Rating is optimistic: local Room write first, Subsonic sync behind. */
@Composable
internal fun RatingControl(viewModel: PlayerViewModel, modifier: Modifier = Modifier) {
    val current by viewModel.nowPlaying.collectAsStateWithLifecycle()
    var rating by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(current?.trackId) {
        current?.let { rating = viewModel.rating(it.trackId) }
    }
    RatingStars(
        rating = rating,
        onRate = { next ->
            rating = next
            current?.let { viewModel.setRating(it.trackId, next) }
        },
        modifier = modifier.then(Modifier.sizeIn(maxWidth = 180.dp)),
    )
}

/**
 * Thin (3 dp) rounded seek bar with a small thumb. A hand-rolled bar is
 * used instead of the Material slider because M3's track height isn't exposed.
 * The 28 dp tall box keeps the touch target comfortable.
 */
@Composable
internal fun SeekRow(viewModel: PlayerViewModel) {
    val position by viewModel.position.collectAsStateWithLifecycle()
    val duration by viewModel.duration.collectAsStateWithLifecycle()
    val track by viewModel.nowPlaying.collectAsStateWithLifecycle()
    val accent = LocalAccent.current
    val colors = LocalBaseThemeColors.current

    val fraction = if (duration > 0) (position.toFloat() / duration.toFloat()).coerceIn(0f, 1f) else 0f
    var barWidthPx by remember { mutableIntStateOf(0) }
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .onSizeChanged { barWidthPx = it.width }
                .pointerInput(duration) {
                    detectTapGestures { offset ->
                        if (barWidthPx > 0 && duration > 0) {
                            val f = (offset.x / barWidthPx).coerceIn(0f, 1f)
                            viewModel.seekTo((f * duration).toLong())
                        }
                    }
                }
                .pointerInput(duration) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            dragging = true
                            if (barWidthPx > 0) dragFraction = (offset.x / barWidthPx).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            if (duration > 0) viewModel.seekTo((dragFraction * duration).toLong())
                            dragging = false
                        },
                        onDragCancel = { dragging = false },
                    ) { change, _ ->
                        change.consume()
                        if (barWidthPx > 0) dragFraction = (change.position.x / barWidthPx).coerceIn(0f, 1f)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            val active = if (dragging) dragFraction else fraction
            // Compact waveform (same visual language as the lyrics timeline).
            WaveformTrack(
                progress = active,
                seed = track?.trackId?.hashCode() ?: 0,
                accent = accent,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(20.dp),
                barWidth = 2.dp,
                gap = 2.dp,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(formatTime(position), style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
            Text(formatTime(duration), style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
        }
    }
}

@Composable
internal fun QueueSheet(
    queue: List<PlayableTrack>,
    currentIndex: Int,
    onPlayIndex: (Int) -> Unit,
    onRemove: (Int) -> Unit,
) {
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    Column(modifier = Modifier.fillMaxWidth().height(480.dp)) {
        Text(
            "Queue",
            style = MaterialTheme.typography.titleLarge,
            color = colors.textPrimary,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            // absolute index comes straight from itemsIndexed (queue-index lesson)
            itemsIndexed(queue, key = { i, t -> "$i-${t.trackId}" }) { index, item ->
                val playing = index == currentIndex
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPlayIndex(index) }
                        .padding(horizontal = 24.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CoverImage(
                        url = item.coverArtUrl,
                        contentDescription = null,
                        modifier = Modifier.size(40.dp),
                        cornerRadius = 8,
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            item.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (playing) accent else colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            if (playing) "♫ Reproduciendo · ${item.artist}" else item.artist,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (playing) accent else colors.textSecondary,
                            maxLines = 1,
                        )
                    }
                    RemoveButton { onRemove(index) }
                }
            }
        }
    }
}

@Composable
internal fun RemoveButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            imageVector = Icons.Default.Close,
            contentDescription = "Remove from queue",
            tint = LocalBaseThemeColors.current.textSecondary,
            modifier = Modifier.size(18.dp),
        )
    }
}

/**
 * Play/pause control: accent disc with a specular border and a blurred
 * accent halo behind it. `Modifier.blur` is real on API 31+; on Android 10
 * the radial gradient still reads as a soft glow.
 */
@Composable
internal fun PlayButton(
    isPlaying: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    Box(contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(110.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.75f), Color.Transparent),
                    ),
                )
                .blur(26.dp),
        )
        Box(
            modifier = Modifier
                .size(68.dp)
                .clip(CircleShape)
                .background(accent)
                .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            // Specular highlight on the upper half of the disc.
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.White.copy(alpha = 0.22f), Color.Transparent),
                        ),
                    ),
            )
            Icon(
                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = Color.White,
                modifier = Modifier.size(34.dp),
            )
        }
    }
}

/**
 * P2-1: horizontal cover carousel for the expanded player.
 *
 * At rest only the current cover is visible. Dragging left/right slides the
 * adjacent queue cover in from that edge while the current one is pushed out;
 * releasing past ~80 dp changes the track (the old swipe behavior as
 * fallback), otherwise the slide springs back. Per-frame values are read in
 * `graphicsLayer`, so dragging never recomposes the cards.
 *
 * With animations disabled only the horizontal translation is applied and
 * there is no spring back.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CoverCarousel(
    current: PlayableTrack,
    isPlaying: Boolean,
    accent: Color,
    shuffleEnabled: Boolean,
    peekNext: () -> PlayableTrack?,
    peekPrevious: () -> PlayableTrack?,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    overlay: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit = {},
) {
    val animationsEnabled = LocalAnimationsEnabled.current
    val swipeThreshold = with(LocalDensity.current) { 80.dp.toPx() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var boxWidth by remember { mutableIntStateOf(0) }
    var offset by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    var settling by remember { mutableStateOf(false) }
    // Real neighbors, peeked at drag start: playback order (shuffle/repeat)
    // lives in ExoPlayer, so queue[index ± 1] is not necessarily what plays.
    var dragNext by remember { mutableStateOf<PlayableTrack?>(null) }
    var dragPrevious by remember { mutableStateOf<PlayableTrack?>(null) }

    // Warm only the ±1 real neighbors; the queue is never preloaded wholesale.
    LaunchedEffect(current.trackId, shuffleEnabled) {
        preloadCover(context, peekNext()?.coverArtUrl)
        preloadCover(context, peekPrevious()?.coverArtUrl)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .onSizeChanged { boxWidth = it.width }
            .pointerInput(current.trackId, boxWidth) {
                detectHorizontalDragGestures(
                    onDragStart = {
                        dragging = true
                        dragNext = peekNext()
                        dragPrevious = peekPrevious()
                    },
                    onDragEnd = {
                        dragging = false
                        when {
                            offset < -swipeThreshold -> onNext()
                            offset > swipeThreshold -> onPrevious()
                        }
                        if (abs(offset) > swipeThreshold) {
                            offset = 0f
                        } else if (animationsEnabled) {
                            settling = true
                            scope.launch {
                                animate(
                                    initialValue = offset,
                                    targetValue = 0f,
                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                ) { value, _ -> offset = value }
                                settling = false
                            }
                        } else {
                            offset = 0f
                        }
                    },
                    onDragCancel = {
                        dragging = false
                        offset = 0f
                    },
                ) { change, dragAmount ->
                    change.consume()
                    val width = boxWidth.toFloat().coerceAtLeast(1f)
                    offset = (offset + dragAmount).coerceIn(-width, width)
                }
            },
    ) {
        // Entering covers sit behind the current one, only during the gesture.
        if (dragging || settling) {
            dragNext?.let { track ->
                CarouselCard(
                    track = track,
                    modifier = Modifier.matchParentSize().graphicsLayer {
                        val width = size.width.coerceAtLeast(1f)
                        val progress = (-offset / width).coerceIn(0f, 1f)
                        translationX = width * (1f - progress)
                        if (animationsEnabled) {
                            val scale = 0.92f + 0.08f * progress
                            scaleX = scale
                            scaleY = scale
                            alpha = progress
                            rotationZ = (1f - progress) * 6f
                        } else {
                            alpha = 1f
                        }
                    },
                )
            }
            dragPrevious?.let { track ->
                CarouselCard(
                    track = track,
                    modifier = Modifier.matchParentSize().graphicsLayer {
                        val width = size.width.coerceAtLeast(1f)
                        val progress = (offset / width).coerceIn(0f, 1f)
                        translationX = -width * (1f - progress)
                        if (animationsEnabled) {
                            val scale = 0.92f + 0.08f * progress
                            scaleX = scale
                            scaleY = scale
                            alpha = progress
                            rotationZ = -(1f - progress) * 6f
                        } else {
                            alpha = 1f
                        }
                    },
                )
            }
        }

        // Current cover, on top.
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer {
                    translationX = offset * 0.8f
                    val width = size.width.coerceAtLeast(1f)
                    val progress = (abs(offset) / width).coerceIn(0f, 1f)
                    if (animationsEnabled) {
                        scaleX = 1f - progress * 0.06f
                        scaleY = 1f - progress * 0.06f
                        rotationZ = (offset / width) * 3f
                    }
                }
                .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        ) {
            CoverImage(
                url = current.coverArtUrl,
                contentDescription = current.album,
                modifier = Modifier.fillMaxSize(),
                cornerRadius = 18,
                sizeHint = 1024,
            )
            if (isPlaying && !dragging) {
                NeonBorder(
                    accent = accent,
                    modifier = Modifier.matchParentSize().padding(1.dp),
                    cornerRadius = 17.dp,
                )
            }
        }

        overlay()
    }
}

@Composable
private fun CarouselCard(
    track: PlayableTrack,
    modifier: Modifier = Modifier,
) {
    CoverImage(
        url = track.coverArtUrl,
        contentDescription = null,
        modifier = modifier,
        cornerRadius = 18,
        sizeHint = 1024,
    )
}

/** Compact action for the row under the transport controls. */
@Composable
internal fun QuickAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            color = colors.textSecondary,
        )
    }
}

/**
 * Single-line title that scrolls horizontally (marquee) only when the text is
 * wider than its container; short titles stay put.
 */
@Composable
internal fun MarqueeText(
    text: String,
    style: androidx.compose.ui.text.TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    // Built-in Compose marquee — loops infinitely only when the text
    // overflows the available width, static otherwise. Handles measurement,
    // overflow detection and looping internally (replaces the broken manual
    // implementation whose conditional animateFloat violated Compose rules).
    // Static text when animations are disabled.
    val animationsEnabled = LocalAnimationsEnabled.current
    Text(
        text = text,
        style = style,
        color = color,
        maxLines = 1,
        overflow = if (animationsEnabled) {
            androidx.compose.ui.text.style.TextOverflow.Clip
        } else {
            androidx.compose.ui.text.style.TextOverflow.Ellipsis
        },
        modifier = if (animationsEnabled) {
            modifier.basicMarquee(iterations = Int.MAX_VALUE)
        } else {
            modifier
        },
    )
}
