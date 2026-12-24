package com.sofi.music.feature.playlists

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sofi.music.core.designsystem.components.GlassSurface
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.model.Playlist
import com.sofi.music.core.model.SmartPlaylist
import com.sofi.music.core.model.SyncState
import com.sofi.music.core.ui.components.CoverImage

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PlaylistRow(
    playlist: Playlist,
    onClick: () -> Unit,
    onActions: () -> Unit,
) {
    val colors = LocalBaseThemeColors.current
    GlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onActions,
            ),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.size(52.dp)) {
                CoverImage(
                    url = playlist.coverArtUrl,
                    contentDescription = playlist.name,
                    modifier = Modifier.fillMaxSize(),
                    cornerRadius = 12,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    playlist.name,
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${playlist.songCount} song(s)",
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            SyncBadge(playlist.syncState)
            IconButton(onClick = onActions) {
                Icon(Icons.Default.MoreVert, "Más acciones", tint = colors.textSecondary)
            }
        }
    }
}

/**
 * Grid card for the Playlists page: square artwork with a mini play button
 * (same language as the Home cards), name and song count.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PlaylistGridCard(
    playlist: Playlist,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    onActions: () -> Unit,
) {
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onActions),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(18.dp)),
        ) {
            PlaylistCover(playlist = playlist, modifier = Modifier.fillMaxSize())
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
                    contentDescription = "Reproducir ${playlist.name}",
                    tint = accent,
                    modifier = Modifier.size(22.dp),
                )
            }
            if (playlist.syncState != SyncState.SYNCED && playlist.syncState != SyncState.LOCAL_ONLY) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.42f)),
                    contentAlignment = Alignment.Center,
                ) {
                    SyncBadge(playlist.syncState)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            playlist.name,
            color = colors.textPrimary,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            "${playlist.songCount} canciones",
            color = colors.textSecondary,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

/**
 * Grid card for smart playlists: same visual language as [PlaylistGridCard]
 * (square artwork built from the matching songs, mini play button, name and
 * count). Actions live in the ⋯ button / long-press sheet; no server sync.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SmartPlaylistGridCard(
    smart: SmartPlaylist,
    onPlay: () -> Unit,
    onActions: () -> Unit,
) {
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    val covers = remember(smart.songs) {
        smart.songs.mapNotNull { it.coverArtUrl }
            .filter { it.isNotBlank() }
            .distinct()
            .take(4)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onPlay, onLongClick = onActions),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(18.dp)),
        ) {
            PlaylistArtwork(name = smart.name, covers = covers, modifier = Modifier.fillMaxSize())
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.42f))
                    .clickable(onClick = onActions),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Default.MoreVert,
                    contentDescription = "Acciones de ${smart.name}",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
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
                    contentDescription = "Reproducir ${smart.name}",
                    tint = accent,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            smart.name,
            color = colors.textPrimary,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            "${smart.songs.size} canciones · reglas locales",
            color = colors.textSecondary,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun SyncBadge(state: SyncState) {    val accent = LocalAccent.current
    when (state) {
        SyncState.PENDING_SYNC -> Icon(Icons.Default.CloudOff, "Waiting to sync", tint = accent, modifier = Modifier.size(18.dp))
        SyncState.SYNCING -> Icon(Icons.Default.Sync, "Syncing", tint = accent, modifier = Modifier.size(18.dp))
        SyncState.SYNC_FAILED -> Icon(Icons.Default.CloudOff, "Sync failed", tint = androidx.compose.ui.graphics.Color.Red, modifier = Modifier.size(18.dp))
        SyncState.SYNCED, SyncState.LOCAL_ONLY -> Unit
    }
}

/**
 * Playlist artwork: server cover when available, otherwise a 2×2 mosaic from
 * the matching songs (shared with smart playlists).
 */
@Composable
internal fun PlaylistCover(playlist: Playlist, modifier: Modifier = Modifier) {
    val serverCover = playlist.coverArtUrl?.takeIf { it.isNotBlank() }
    if (serverCover != null) {
        CoverImage(
            url = serverCover,
            contentDescription = playlist.name,
            modifier = modifier,
        )
        return
    }
    val covers = remember(playlist.songs) {
        playlist.songs.mapNotNull { it.coverArtUrl }
            .filter { it.isNotBlank() }
            .distinct()
            .take(4)
    }
    PlaylistArtwork(name = playlist.name, covers = covers, modifier = modifier)
}

/**
 * Shared artwork for playlists and smart playlists: single cover, 2×2 mosaic
 * from up to 4 distinct covers, or a glass placeholder with a playlist icon.
 */
@Composable
internal fun PlaylistArtwork(
    name: String,
    covers: List<String>,
    modifier: Modifier = Modifier,
) {
    when {
        covers.isEmpty() -> GlassSurface(modifier = modifier) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                    contentDescription = null,
                    tint = LocalBaseThemeColors.current.textSecondary,
                    modifier = Modifier.size(48.dp),
                )
            }
        }

        covers.size == 1 -> CoverImage(
            url = covers.first(),
            contentDescription = name,
            modifier = modifier,
        )

        else -> {
            // Repeat the available covers to fill all 4 mosaic cells.
            val cells = List(4) { index -> covers[index % covers.size] }
            Column(modifier = modifier) {
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    CoverImage(cells[0], null, Modifier.weight(1f).fillMaxHeight(), cornerRadius = 0)
                    CoverImage(cells[1], null, Modifier.weight(1f).fillMaxHeight(), cornerRadius = 0)
                }
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    CoverImage(cells[2], null, Modifier.weight(1f).fillMaxHeight(), cornerRadius = 0)
                    CoverImage(cells[3], null, Modifier.weight(1f).fillMaxHeight(), cornerRadius = 0)
                }
            }
        }
    }
}
