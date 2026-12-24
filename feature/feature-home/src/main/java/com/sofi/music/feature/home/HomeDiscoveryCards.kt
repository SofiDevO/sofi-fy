package com.sofi.music.feature.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalAdaptiveGutter
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.model.SmartPlaylist
import com.sofi.music.core.model.Song
import com.sofi.music.core.ui.components.CoverImage
import com.sofi.music.core.ui.components.PlaylistMosaic

/**
 * Proposal A — bold spotlight card for intelligent recommendations.
 * Full-bleed artwork, measured dark scrim for legible white text, a reason
 * pill, and a high-contrast play CTA. No emojis, no decorative shadows.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun RecommendedSpotlightCard(
    song: Song,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    onActions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = LocalAccent.current
    val reason = when {
        song.isFavorite -> "DE TUS FAVORITOS"
        song.playCount > 0 -> "POR LO MÁS ESCUCHADO"
        else -> "POR TU GUSTO"
    }
    Box(
        modifier = modifier
            .width(256.dp)
            .height(184.dp)
            .clip(RoundedCornerShape(20.dp))
            .combinedClickable(onClick = onClick, onLongClick = onActions),
    ) {
        CoverImage(
            url = song.coverArtUrl,
            contentDescription = song.title,
            modifier = Modifier.fillMaxSize(),
            cornerRadius = 0,
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.10f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.88f),
                    ),
                ),
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(Color.Black.copy(alpha = 0.70f))
                .padding(horizontal = 10.dp, vertical = 5.dp),
        ) {
            Text(
                reason,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                maxLines = 1,
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                song.title,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                song.artist,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.72f))
                    .clickable(onClick = onPlay),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Default.PlayArrow,
                    contentDescription = "Reproducir ${song.title}",
                    tint = accent,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

/**
 * Proposal B — minimal, small card for smart playlists.
 * Square mosaic artwork, hairline border, essential text only, no gradient or
 * shadow. Whole card is a ≥48dp touch target.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SmartPlaylistMiniCard(
    smart: SmartPlaylist,
    onClick: () -> Unit,
    onActions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    val covers = remember(smart.songs) {
        smart.songs.mapNotNull { it.coverArtUrl }.filter { it.isNotBlank() }.distinct().take(4)
    }
    Column(
        modifier = modifier
            .width(132.dp)
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, colors.textSecondary.copy(alpha = 0.18f), RoundedCornerShape(14.dp))
            .combinedClickable(onClick = onClick, onLongClick = onActions)
            .padding(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(10.dp)),
        ) {
            PlaylistMosaic(name = smart.name, covers = covers, modifier = Modifier.fillMaxSize())
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.72f))
                    .clickable(onClick = onClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Default.PlayArrow,
                    contentDescription = "Reproducir ${smart.name}",
                    tint = accent,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            smart.name,
            style = MaterialTheme.typography.titleSmall,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            "${smart.songs.size} canciones",
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun RecommendedSpotlightCarousel(
    songs: List<Song>,
    onPlayAt: (Int) -> Unit,
    onSongActions: (Song) -> Unit,
) {
    if (songs.isEmpty()) return
    LazyRow(
        contentPadding = PaddingValues(horizontal = LocalAdaptiveGutter.current),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(songs.take(6), key = { it.id }) { song ->
            val index = songs.indexOf(song)
            RecommendedSpotlightCard(
                song = song,
                onClick = { onPlayAt(index) },
                onPlay = { onPlayAt(index) },
                onActions = { onSongActions(song) },
            )
        }
    }
}

@Composable
internal fun SmartPlaylistMiniCarousel(
    smartPlaylists: List<SmartPlaylist>,
    onPlay: (SmartPlaylist) -> Unit,
    onActions: (SmartPlaylist) -> Unit,
) {
    if (smartPlaylists.isEmpty()) return
    LazyRow(
        contentPadding = PaddingValues(horizontal = LocalAdaptiveGutter.current),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(smartPlaylists, key = { it.id }) { smart ->
            SmartPlaylistMiniCard(
                smart = smart,
                onClick = { onPlay(smart) },
                onActions = { onActions(smart) },
            )
        }
    }
}

/** Row fallback for SMART_PLAYLISTS when the user chooses the LIST style. */
@Composable
internal fun SmartPlaylistHomeRow(
    smart: SmartPlaylist,
    onPlay: () -> Unit,
    onActions: () -> Unit,
) {
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    val covers = remember(smart.songs) {
        smart.songs.mapNotNull { it.coverArtUrl }.filter { it.isNotBlank() }.distinct().take(4)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onPlay, onLongClick = onActions)
            .padding(horizontal = LocalAdaptiveGutter.current, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(12.dp))) {
            PlaylistMosaic(name = smart.name, covers = covers, modifier = Modifier.fillMaxSize())
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                smart.name,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${smart.songs.size} canciones · reglas locales",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onPlay) {
            Icon(Icons.Default.PlayArrow, "Reproducir ${smart.name}", tint = accent)
        }
        IconButton(onClick = onActions) {
            Icon(Icons.Default.MoreVert, "Acciones de ${smart.name}", tint = colors.textSecondary)
        }
    }
}
