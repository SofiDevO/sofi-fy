package com.sofi.music.feature.library

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.sofi.music.core.model.Album
import com.sofi.music.core.model.Artist
import com.sofi.music.core.model.GridSize
import com.sofi.music.core.model.Song
import com.sofi.music.core.model.ViewMode
import com.sofi.music.core.designsystem.components.GlassChip
import com.sofi.music.core.designsystem.components.GlassIconButton
import com.sofi.music.core.designsystem.components.GlassPresets
import com.sofi.music.core.designsystem.components.GlassSurface
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.ui.components.CoverImage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    onAlbumClick: (String) -> Unit,
    onArtistClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    onDownloadsClick: () -> Unit = {},
    onPlaylistsClick: () -> Unit = {},
    viewModel: LibraryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val artists by viewModel.artists.collectAsStateWithLifecycle()
    val songs by viewModel.songs.collectAsStateWithLifecycle()
    val genres by viewModel.genres.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier,
        snackbarHost = {
            uiState.message?.let { msg ->
                Snackbar(modifier = Modifier.padding(16.dp)) { Text(msg) }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            // ---- Top bar: title + actions ----
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "My Library",
                    style = MaterialTheme.typography.headlineMedium,
                    color = LocalBaseThemeColors.current.textPrimary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassIconButton(
                        icon = Icons.AutoMirrored.Filled.QueueMusic,
                        contentDescription = "Playlists",
                        onClick = onPlaylistsClick,
                        size = 38,
                    )
                    GlassIconButton(
                        icon = Icons.Default.Download,
                        contentDescription = "Downloads",
                        onClick = onDownloadsClick,
                        size = 38,
                    )
                    GlassIconButton(
                        icon = if (uiState.viewMode == ViewMode.GRID) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView,
                        contentDescription = "Toggle view",
                        onClick = viewModel::toggleViewMode,
                        size = 38,
                    )
                    GlassIconButton(
                        icon = Icons.AutoMirrored.Filled.Sort,
                        contentDescription = "Cycle sort (${uiState.sort.name})",
                        onClick = viewModel::cycleSort,
                        size = 38,
                    )
                    GlassIconButton(
                        icon = Icons.Default.Refresh,
                        contentDescription = "Sync",
                        onClick = { viewModel.sync() },
                        size = 38,
                        filled = uiState.isSyncing,
                    )
                }
            }

            // ---- Source filter chips ----
            if (uiState.providers.size > 1) {
                val labels = listOf<Pair<String, String?>>("All" to null) +
                    uiState.providers.map { it.name to it.id }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(labels, key = { it.second ?: "ALL" }) { (label, id) ->
                        GlassChip(
                            label = label,
                            selected = id == uiState.activeProviderId,
                            onClick = { viewModel.setProviderFilter(id) },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            // ---- Tabs ----
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LibraryTab.entries.forEach { tab ->
                    GlassChip(
                        label = tab.label(),
                        selected = uiState.tab == tab,
                        onClick = { viewModel.selectTab(tab) },
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            PullToRefreshBox(
                isRefreshing = uiState.isSyncing,
                onRefresh = { viewModel.sync() },
                modifier = Modifier.fillMaxSize(),
            ) {
                when (uiState.tab) {
                    LibraryTab.ALBUMS -> when (uiState.viewMode) {
                        ViewMode.GRID -> AlbumGrid(albums, uiState.gridSize, onAlbumClick)
                        ViewMode.LIST -> AlbumList(albums, onAlbumClick)
                    }
                    LibraryTab.ARTISTS -> ArtistList(artists, onArtistClick)
                    LibraryTab.SONGS -> SongList(songs) { index -> viewModel.playSongs(songs, index) }
                    LibraryTab.GENRES -> GenreList(genres)
                }
            }
        }
    }
}

private fun LibraryTab.label(): String = when (this) {
    LibraryTab.ALBUMS -> "Albums"
    LibraryTab.ARTISTS -> "Artists"
    LibraryTab.SONGS -> "Songs"
    LibraryTab.GENRES -> "Genres"
}

@Composable
private fun AlbumGrid(albums: List<Album>, gridSize: GridSize, onClick: (String) -> Unit) {
    val columns = when (gridSize) {
        GridSize.SMALL -> 3
        GridSize.MEDIUM -> 2
        GridSize.LARGE -> 1
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(albums, key = { it.id }) { album ->
            GlassSurface(
                style = GlassPresets.Card,
                modifier = Modifier
                    .aspectRatio(0.85f)
                    .clickable { onClick(album.id) },
            ) {
                Column {
                    CoverImage(
                        url = album.coverArtUrl,
                        contentDescription = album.name,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)),
                    )
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            album.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = LocalBaseThemeColors.current.textPrimary,
                        )
                        Text(
                            album.artist,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            color = LocalBaseThemeColors.current.textSecondary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AlbumList(albums: List<Album>, onClick: (String) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(albums, key = { it.id }) { album ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onClick(album.id) }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CoverImage(
                    url = album.coverArtUrl,
                    contentDescription = album.name,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(12.dp)),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        album.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = LocalBaseThemeColors.current.textPrimary,
                    )
                    Text(
                        "${album.artist} · ${album.songCount} songs",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalBaseThemeColors.current.textSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun ArtistList(artists: List<Artist>, onClick: (String) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(artists, key = { it.id }) { artist ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onClick(artist.id) }
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (artist.coverArtUrl != null) {
                        CoverImage(
                            url = artist.coverArtUrl,
                            contentDescription = artist.name,
                            modifier = Modifier.size(52.dp),
                            cornerRadius = 26,
                        )
                    } else {
                        Icon(Icons.Default.Person, null, tint = LocalBaseThemeColors.current.textSecondary)
                    }
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column {
                    Text(
                        artist.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = LocalBaseThemeColors.current.textPrimary,
                    )
                    Text(
                        "${artist.albumCount} albums",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalBaseThemeColors.current.textSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun SongList(songs: List<Song>, onPlay: (Int) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        itemsIndexed(songs, key = { _, s -> s.id }) { index, song ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPlay(index) }
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Default.MusicNote,
                    null,
                    tint = LocalBaseThemeColors.current.textSecondary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        song.title,
                        style = MaterialTheme.typography.bodyLarge,
                        color = LocalBaseThemeColors.current.textPrimary,
                        maxLines = 1,
                    )
                    Text(
                        "${song.artist} · ${song.album}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalBaseThemeColors.current.textSecondary,
                        maxLines = 1,
                    )
                }
                if (song.rating != null) {
                    Text(
                        "★ ${song.rating}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun GenreList(genres: List<com.sofi.music.core.model.Genre>) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 140.dp),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(genres, key = { it.name }) { genre ->
            GlassSurface(
                modifier = Modifier
                    .height(80.dp)
                    .fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        genre.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = LocalBaseThemeColors.current.textPrimary,
                    )
                    Text(
                        "${genre.songCount} songs",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalBaseThemeColors.current.textSecondary,
                    )
                }
            }
        }
    }
}
