package com.sofi.music.feature.library

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sofi.music.core.common.formatTotalDuration
import com.sofi.music.core.designsystem.components.EqualizerBars
import com.sofi.music.core.designsystem.components.GlassIconButton
import com.sofi.music.core.designsystem.theme.FavoriteRed
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.model.Album
import com.sofi.music.core.model.Song
import com.sofi.music.core.ui.components.DownloadBadge

@Composable
internal fun AboutRow(label: String, value: String) {
    Column {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = LocalBaseThemeColors.current.textSecondary,
        )
        Text(
            value,
            style = MaterialTheme.typography.bodyLarge,
            color = LocalBaseThemeColors.current.textPrimary,
        )
    }
}

/** Disc section header — icon, "Disco N" and its total duration. */
@Composable
internal fun DiscHeader(discNumber: Int, songs: List<Song>) {
    val colors = LocalBaseThemeColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Default.Album,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            "Disco $discNumber",
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
        )
        Spacer(Modifier.weight(1f))
        Text(
            formatTotalDuration(songs.sumOf { it.duration }),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
    }
}

/** Single track row shared by flat and per-disc track lists. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AlbumTrackRow(
    song: Song,
    number: String,
    isCurrent: Boolean,
    downloadInfo: com.sofi.music.core.providers.DownloadRepository.DownloadInfo?,
    onPlay: () -> Unit,
    onFavorite: () -> Unit,
    onActions: () -> Unit,
) {
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onPlay, onLongClick = onActions)
            .padding(horizontal = 24.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (isCurrent) {
            // Animated equalizer bars instead of the static number.
            EqualizerBars(modifier = Modifier, barCount = 3, color = accent)
        } else {
            Text(
                number,
                style = MaterialTheme.typography.labelLarge,
                color = colors.textSecondary,
                modifier = Modifier.width(26.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                song.title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (isCurrent) accent else colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                song.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            downloadInfo?.let { info ->
                DownloadBadge(status = info.status, kind = info.kind)
            }
        }
        GlassIconButton(
            icon = if (song.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
            contentDescription = "Fav",
            onClick = onFavorite,
            size = 34,
            iconTint = FavoriteRed,
        )
        GlassIconButton(
            icon = Icons.Default.MoreVert,
            contentDescription = "Más acciones",
            onClick = onActions,
            size = 34,
        )
    }
}
