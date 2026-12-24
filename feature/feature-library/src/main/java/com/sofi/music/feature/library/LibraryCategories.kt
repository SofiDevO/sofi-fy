package com.sofi.music.feature.library

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sofi.music.core.designsystem.components.GlassChip
import com.sofi.music.core.designsystem.components.GlassPresets
import com.sofi.music.core.designsystem.components.GlassSurface
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalAdaptiveGutter
import com.sofi.music.core.designsystem.theme.LocalAdaptiveLayout
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.model.Album

// ---------------------------------------------------------------------------
// Level 1: Categories landing grid 
// ---------------------------------------------------------------------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LibraryCategories(
    modifier: Modifier = Modifier,
    onCategoryClick: (LibraryCategory) -> Unit,
    onDownloadsClick: () -> Unit = {},
    onPlaylistsClick: () -> Unit = {},
    albumsCount: Int,
    artistsCount: Int,
    genresCount: Int,
    songsCount: Int,
    playlistsCount: Int,
    librariesCount: Int,
    bottomPadding: Dp = 0.dp,
) {
    val colors = LocalBaseThemeColors.current
    val adaptive = LocalAdaptiveLayout.current
    val compact = adaptive.isCompactHeight

    Column(modifier = modifier) {
        // Compact-height landscape: inline header + chip to reclaim vertical space.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = LocalAdaptiveGutter.current, vertical = if (compact) 2.dp else 0.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "My Library",
                style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(bottom = if (compact) 0.dp else 12.dp),
            )
            GlassChip(
                label = "Descargas",
                selected = false,
                onClick = onDownloadsClick,
            )
        }
        if (!compact) Spacer(modifier = Modifier.height(4.dp))

        LazyVerticalGrid(
            columns = GridCells.Fixed(adaptive.columnsFor(2) + if (compact) 1 else 0),
            contentPadding = PaddingValues(start = LocalAdaptiveGutter.current, end = LocalAdaptiveGutter.current, top = if (compact) 4.dp else 8.dp, bottom = bottomPadding + 24.dp),
            horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 16.dp),
        ) {
            item {
                CategoryCard(
                    category = LibraryCategory.ALBUMS,
                    label = LibraryCategory.ALBUMS.label,
                    subtitle = "Álbumes · $albumsCount",
                    onClick = { onCategoryClick(LibraryCategory.ALBUMS) },
                )
            }
            item {
                CategoryCard(
                    category = LibraryCategory.ARTISTS,
                    label = LibraryCategory.ARTISTS.label,
                    subtitle = "Artistas · $artistsCount",
                    onClick = { onCategoryClick(LibraryCategory.ARTISTS) },
                )
            }
            item {
                CategoryCard(
                    category = LibraryCategory.GENRES,
                    label = LibraryCategory.GENRES.label,
                    subtitle = "Géneros · $genresCount",
                    onClick = { onCategoryClick(LibraryCategory.GENRES) },
                )
            }
            item {
                CategoryCard(
                    category = LibraryCategory.SONGS,
                    label = LibraryCategory.SONGS.label,
                    subtitle = "Pistas · $songsCount",
                    onClick = { onCategoryClick(LibraryCategory.SONGS) },
                )
            }
            item {
                CategoryCard(
                    category = LibraryCategory.PLAYLISTS,
                    label = LibraryCategory.PLAYLISTS.label,
                    subtitle = "Listas · $playlistsCount",
                    onClick = onPlaylistsClick,
                )
            }
            item {
                CategoryCard(
                    category = LibraryCategory.LIBRARIES,
                    label = LibraryCategory.LIBRARIES.label,
                    subtitle = "Bibliotecas · $librariesCount",
                    onClick = { onCategoryClick(LibraryCategory.LIBRARIES) },
                )
            }
        }
    }
}

@Composable
internal fun CategoryCard(
    category: LibraryCategory,
    label: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val colors = LocalBaseThemeColors.current
    val compact = LocalAdaptiveLayout.current.isCompactHeight
    val icon = when (category) {
        LibraryCategory.ALBUMS -> Icons.Default.Album
        LibraryCategory.ARTISTS -> Icons.Default.Person
        LibraryCategory.GENRES -> Icons.Default.Palette
        LibraryCategory.SONGS -> Icons.Default.MusicNote
        LibraryCategory.PLAYLISTS -> Icons.AutoMirrored.Filled.QueueMusic
        LibraryCategory.LIBRARIES -> Icons.Default.Folder
    }
    GlassSurface(
        style = GlassPresets.Card,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (compact) Modifier.heightIn(max = 112.dp) else Modifier.aspectRatio(0.85f))
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(if (compact) 6.dp else 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = LocalAccent.current,
                modifier = Modifier.size(if (compact) 26.dp else 48.dp),
            )
            Spacer(modifier = Modifier.height(if (compact) 4.dp else 12.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
