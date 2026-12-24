package com.sofi.music.feature.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sofi.music.core.common.formatDuration
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalAdaptiveGutter
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.model.Album
import com.sofi.music.core.model.Artist
import com.sofi.music.core.model.DownloadKind
import com.sofi.music.core.model.DownloadStatus
import com.sofi.music.core.model.Genre
import com.sofi.music.core.model.Playlist
import com.sofi.music.core.model.Song
import com.sofi.music.core.ui.components.CoverImage
import com.sofi.music.core.ui.components.DownloadBadge

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AlbumRow(
    album: Album,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    onActions: () -> Unit,
    coverSizeDp: Int = 52,
    downloaded: Boolean = false,
) {
    val colors = LocalBaseThemeColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onActions)
            .padding(horizontal = LocalAdaptiveGutter.current, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverImage(
            url = album.coverArtUrl,
            contentDescription = album.name,
            modifier = Modifier
                .size(coverSizeDp.dp)
                .clip(RoundedCornerShape(10.dp)),
        )
        if (downloaded) DownloadBadge(status = DownloadStatus.COMPLETED)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                album.name,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${album.artist} · ${album.songCount} canciones",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ArtistRow(
    artist: Artist,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    onActions: () -> Unit,
    coverSizeDp: Int = 52,
) {
    val colors = LocalBaseThemeColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onActions)
            .padding(horizontal = LocalAdaptiveGutter.current, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverImage(
            url = artist.coverArtUrl ?: artist.imageUrl,
            contentDescription = artist.name,
            modifier = Modifier
                .size(coverSizeDp.dp)
                .clip(CircleShape),
            cornerRadius = 26,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                artist.name,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${artist.albumCount} álbumes",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SongRow(
    song: Song,
    onPlay: () -> Unit,
    onActions: () -> Unit,
    coverSizeDp: Int = 48,
    downloadStatus: DownloadStatus? = null,
    downloadKind: DownloadKind? = null,
) {
    val colors = LocalBaseThemeColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onPlay, onLongClick = onActions)
            .padding(horizontal = LocalAdaptiveGutter.current, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverImage(
            url = song.coverArtUrl,
            contentDescription = null,
            modifier = Modifier
                .size(coverSizeDp.dp)
                .clip(RoundedCornerShape(10.dp)),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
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
        Text(
            formatDuration(song.duration),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
        Spacer(Modifier.width(8.dp))
        DownloadBadge(status = downloadStatus, kind = downloadKind)
        Spacer(Modifier.width(4.dp))
        IconButton(onClick = onActions) {
            Icon(Icons.Default.MoreVert, "Más acciones", tint = colors.textSecondary)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PlaylistRow(
    playlist: Playlist,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    onActions: () -> Unit,
    coverSizeDp: Int = 52,
) {
    val colors = LocalBaseThemeColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onActions)
            .padding(horizontal = LocalAdaptiveGutter.current, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverImage(
            url = playlist.coverArtUrl,
            contentDescription = playlist.name,
            modifier = Modifier
                .size(coverSizeDp.dp)
                .clip(RoundedCornerShape(10.dp)),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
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
        IconButton(onClick = onActions) {
            Icon(Icons.Default.MoreVert, "Más acciones", tint = colors.textSecondary)
        }
    }
}

@Composable
internal fun GenreRow(genre: Genre, onGenreClick: (Genre) -> Unit = {}) {
    val colors = LocalBaseThemeColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            genre.name,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f),
        )
        Text(
            "${genre.songCount}",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
    }
}

/** Square artwork with a floating play affordance (Symfonium-style cards). */
@Composable
internal fun ArtworkPlayable(
    coverUrl: String?,
    title: String,
    onPlay: () -> Unit,
) {
    val accent = LocalAccent.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(18.dp)),
    ) {
        CoverImage(
            url = coverUrl,
            contentDescription = title,
            modifier = Modifier.fillMaxSize(),
            cornerRadius = 18,
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(8.dp)
                .size(36.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.42f))
                .clickable(onClick = onPlay),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Default.PlayArrow,
                contentDescription = "Reproducir",
                tint = accent,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}
