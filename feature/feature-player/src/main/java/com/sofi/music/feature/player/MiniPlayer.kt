package com.sofi.music.feature.player

import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sofi.music.core.designsystem.components.GlassPresets
import com.sofi.music.core.designsystem.components.GlassSurface
import com.sofi.music.core.designsystem.theme.FavoriteRed
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalAdaptiveGutter
import com.sofi.music.core.designsystem.theme.LocalAdaptiveLayout
import com.sofi.music.core.designsystem.theme.LocalAnimationsEnabled
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.ui.components.CoverImage

/**
 * Persistent glass pill above the bottom nav (approved mockups pattern).
 * Tap body → expand Now Playing. Position rides a leaf-scoped state read
 * (compose-performance: 10 Hz updates don't recompose the whole tree).
 */
@Composable
fun MiniPlayer(
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PlayerViewModel = hiltViewModel(),
) {
    val track by viewModel.nowPlaying.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    val isLandscape = LocalAdaptiveLayout.current.isLandscape
    val horizontalPadding = if (isLandscape) LocalAdaptiveGutter.current else 24.dp

    // Favorito de la pista actual (fuente de verdad: Room).
    val favorite by viewModel.observeFavorite(track?.trackId)
        .collectAsStateWithLifecycle(initialValue = false)

    val current = track ?: return

    // Horizontal swipe → previous/next. The tap-to-expand clickable lives
    // inside the glass surface and keeps working because drags are consumed here.
    var swipeOffset by remember { mutableFloatStateOf(0f) }
    val swipeThreshold = with(LocalDensity.current) { 80.dp.toPx() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding)
            // The pill stays in place; only the inner title/artist slide.
            // TalkBack: the horizontal swipe is exposed as explicit actions.
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction("Siguiente canción") { viewModel.next(); true },
                    CustomAccessibilityAction("Canción anterior") { viewModel.previous(); true },
                )
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        // Swipe left → next, swipe right → previous (same as buttons).
                        if (swipeOffset < -swipeThreshold) viewModel.next()
                        else if (swipeOffset > swipeThreshold) viewModel.previous()
                        swipeOffset = 0f
                    },
                    onDragCancel = { swipeOffset = 0f },
                ) { change, dragAmount ->
                    change.consume()
                    swipeOffset += dragAmount
                }
            },
    ) {
    GlassSurface(
        style = GlassPresets.Pill,
        blurBackdrop = true,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = "Abrir reproductor", onClick = onExpand),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = if (isLandscape) 4.dp else 8.dp)
                    .clipToBounds(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CoverImage(
                    url = current.coverArtUrl,
                    contentDescription = null,
                    modifier = Modifier.size(if (isLandscape) 36.dp else 42.dp),
                    cornerRadius = 10,
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(
                    modifier = Modifier
                        .weight(1f)
                        // Only the title/artist slide during the swipe.
                        .graphicsLayer {
                            translationX = swipeOffset * 0.5f
                            alpha = (1f - (kotlin.math.abs(swipeOffset) / (swipeThreshold * 2f))).coerceIn(0.4f, 1f)
                        }
                        .clipToBounds(),
                ) {
                    Text(
                        current.title,
                        // Shadow keeps the title readable when the glass
                        // backdrop is bright (or when Haze has no blur output).
                        style = MaterialTheme.typography.titleMedium.copy(
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.9f),
                                offset = Offset(0f, 1f),
                                blurRadius = 6f,
                            ),
                        ),
                        color = colors.textPrimary,
                        maxLines = 1,
                        // Infinite marquee when the title overflows.
                        // Static ellipsis when animations are disabled.
                        modifier = if (LocalAnimationsEnabled.current) {
                            Modifier.basicMarquee(iterations = Int.MAX_VALUE)
                        } else {
                            Modifier
                        },
                        overflow = if (LocalAnimationsEnabled.current) {
                            TextOverflow.Clip
                        } else {
                            TextOverflow.Ellipsis
                        },
                    )
                    Text(
                        current.artist,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.9f),
                                offset = Offset(0f, 1f),
                                blurRadius = 4f,
                            ),
                        ),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                // Favorito sin abrir el reproductor ampliado.
                IconButton(onClick = {
                    viewModel.toggleFavorite(current.trackId, !favorite)
                }) {
                    Icon(
                        imageVector = if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = if (favorite) "Quitar de favoritos" else "Añadir a favoritos",
                        tint = FavoriteRed,
                        modifier = Modifier.size(22.dp),
                    )
                }
                MiniTransportRow(
                    isPlaying = isPlaying,
                    accent = accent,
                    onToggle = viewModel::togglePlayPause,
                    onNext = viewModel::next,
                )
            }
            MiniProgressBar(viewModel = viewModel, accent = accent)
        }
    }
    }
}

/** Leaf-scope for 10 Hz position updates: only this bar recomposes. */
@Composable
private fun MiniProgressBar(viewModel: PlayerViewModel, accent: androidx.compose.ui.graphics.Color) {
    val position by viewModel.position.collectAsStateWithLifecycle()
    val duration by viewModel.duration.collectAsStateWithLifecycle()
    if (duration > 0) {
        LinearProgressIndicator(
            progress = { (position.toFloat() / duration.toFloat()).coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp),
            color = accent,
            trackColor = androidx.compose.ui.graphics.Color.Transparent,
        )
    }
}

@Composable
private fun MiniTransportRow(
    isPlaying: Boolean,
    accent: androidx.compose.ui.graphics.Color,
    onToggle: () -> Unit,
    onNext: () -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onToggle),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = accent,
                modifier = Modifier.size(24.dp),
            )
        }
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onNext),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Default.SkipNext,
                contentDescription = "Next",
                tint = LocalBaseThemeColors.current.textSecondary,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}
