package com.sofi.music.feature.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sofi.music.core.designsystem.components.GlassSurface
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalAdaptiveGutter
import com.sofi.music.core.designsystem.theme.LocalAdaptiveLayout
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.model.Album
import com.sofi.music.core.model.Artist
import com.sofi.music.core.model.DownloadStatus
import com.sofi.music.core.model.Genre
import com.sofi.music.core.model.Playlist
import com.sofi.music.core.model.Song
import com.sofi.music.core.ui.components.CoverImage
import com.sofi.music.core.ui.components.DownloadBadge

// ---------------------------------------------------------------------------
// Cards
// ---------------------------------------------------------------------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AlbumCard(
    album: Album,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    onActions: () -> Unit,
    downloaded: Boolean = false,
) {
    val colors = LocalBaseThemeColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onActions,
            ),
    ) {
        Box {
            ArtworkPlayable(
                coverUrl = album.coverArtUrl,
                title = album.name,
                onPlay = onPlay,
            )
            if (downloaded) {
                DownloadBadge(
                    status = DownloadStatus.COMPLETED,
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            album.name,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            album.artist,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun AlbumBanner(
    album: Album,
    onClick: () -> Unit,
    onPlay: () -> Unit,
) {
    val accent = LocalAccent.current
    val landscape = LocalAdaptiveLayout.current.isLandscape
    GlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = LocalAdaptiveGutter.current)
            // Wide banner in portrait; capped height in landscape so the
            // featured recommendation never overflows compact-height screens.
            .then(if (landscape) Modifier.aspectRatio(2.4f).heightIn(max = 220.dp)
                  else Modifier.aspectRatio(1.55f))
            .clickable(onClick = onClick),
    ) {
        CoverImage(
            url = album.coverArtUrl,
            contentDescription = album.name,
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(20.dp)),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.35f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.78f),
                    ),
                ),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                "Para ti",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = 0.75f),
            )
            Text(
                album.name,
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${album.artist} · ${album.songCount} canciones",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.82f),
                maxLines = 1,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(accent)
                        .clickable(onClick = onPlay),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.PlayArrow, "Play", tint = Color.White, modifier = Modifier.size(26.dp))
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    "Reproducir álbum",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.9f),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ArtistCircleCard(
    artist: Artist,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    onActions: () -> Unit,
    bubbleSizeDp: Int = 104,
) {
    val colors = LocalBaseThemeColors.current
    Column(
        modifier = Modifier
            .width(bubbleSizeDp.dp)
            .combinedClickable(onClick = onClick, onLongClick = onActions),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CoverImage(
            url = artist.coverArtUrl ?: artist.imageUrl,
            contentDescription = artist.name,
            modifier = Modifier
                .size((bubbleSizeDp - 8).dp)
                .clip(CircleShape),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            artist.name,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun WideArtistCard(
    artist: Artist,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    onActions: () -> Unit,
) {
    Box(
        modifier = Modifier
            .width(220.dp)
            .height(108.dp)
            .clip(RoundedCornerShape(20.dp))
            .combinedClickable(onClick = onClick, onLongClick = onActions),
    ) {
        CoverImage(
            url = artist.coverArtUrl ?: artist.imageUrl,
            contentDescription = artist.name,
            modifier = Modifier.fillMaxSize(),
            cornerRadius = 20,
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent),
                    ),
                ),
        )
        Text(
            artist.name,
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(14.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SongCard(
    song: Song,
    onPlay: () -> Unit,
    onActions: () -> Unit,
    widthDp: Int = 150,
) {
    val colors = LocalBaseThemeColors.current
    Column(
        modifier = Modifier
            .width(widthDp.dp)
            .combinedClickable(onClick = onPlay, onLongClick = onActions),
    ) {
        ArtworkPlayable(coverUrl = song.coverArtUrl, title = song.title, onPlay = onPlay)
        Spacer(Modifier.height(8.dp))
        Text(
            song.title,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            song.artist,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PlaylistCard(
    playlist: Playlist,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    onActions: () -> Unit,
) {
    val colors = LocalBaseThemeColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onActions),
    ) {
        ArtworkPlayable(coverUrl = playlist.coverArtUrl, title = playlist.name, onPlay = onPlay)
        Spacer(Modifier.height(8.dp))
        Text(
            playlist.name,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            "${playlist.songCount} canciones",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
    }
}

@Composable
internal fun GenreTile(genre: Genre, modifier: Modifier = Modifier, onClick: (Genre) -> Unit = {}) {
    val colors = LocalBaseThemeColors.current
    GlassSurface(modifier = modifier.clickable(onClick = { onClick(genre) })) {
        Column(Modifier.padding(16.dp)) {
            Text(
                genre.name,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${genre.songCount} canciones",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
    }
}

/**
 * Wide (landscape) card with artwork, gradient scrim and overlaid
 * title/subtitle — the Symfonium "Continuar escuchando" look.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun WideMediaCard(
    title: String,
    subtitle: String,
    coverUrl: String?,
    widthDp: Int,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    onActions: () -> Unit,
) {
    val accent = LocalAccent.current
    Box(
        modifier = Modifier
            .width(widthDp.dp)
            .height((widthDp * 0.56f).dp)
            .clip(RoundedCornerShape(18.dp))
            .combinedClickable(onClick = onClick, onLongClick = onActions),
    ) {
        CoverImage(
            url = coverUrl,
            contentDescription = title,
            modifier = Modifier.fillMaxSize(),
            cornerRadius = 18,
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.30f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.80f),
                    ),
                ),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.82f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(8.dp)
                .size(34.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.42f))
                .clickable(onClick = onPlay),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Default.PlayArrow,
                contentDescription = "Reproducir",
                tint = accent,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
