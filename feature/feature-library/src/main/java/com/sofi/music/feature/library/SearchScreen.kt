package com.sofi.music.feature.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sofi.music.core.common.formatDuration
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalAdaptiveGutter
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.designsystem.theme.LocalPlayerBottomPadding
import com.sofi.music.core.model.Album
import com.sofi.music.core.model.Artist
import com.sofi.music.core.model.Playlist
import com.sofi.music.core.model.Song
import com.sofi.music.core.ui.components.CoverImage

private const val SECTION_PREVIEW = 4

/**
 * Search with persisted recents, loading/empty states and Symfonium
 * result order (Artists → Albums → Playlists → Tracks), each section
 * expandable to its full list.
 */
@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onAlbumClick: (String) -> Unit,
    onArtistClick: (String) -> Unit = {},
    onPlaylistClick: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val data by viewModel.results.collectAsStateWithLifecycle()
    val searching by viewModel.isSearching.collectAsStateWithLifecycle()
    val recents by viewModel.recents.collectAsStateWithLifecycle()
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    val bottomPadding = LocalPlayerBottomPadding.current
    var artistsExpanded by remember { mutableStateOf(false) }
    var albumsExpanded by remember { mutableStateOf(false) }
    var playlistsExpanded by remember { mutableStateOf(false) }
    var songsExpanded by remember { mutableStateOf(false) }

    Scaffold(modifier = modifier.fillMaxSize()) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = LocalAdaptiveGutter.current),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver", tint = colors.textPrimary)
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = viewModel::onQueryChange,
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 8.dp),
                    placeholder = { Text("Buscar canciones, álbumes, artistas…") },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { viewModel.onQueryChange("") }) {
                                Icon(Icons.Default.Close, "Limpiar")
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { viewModel.submitSearch() }),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                )
            }

            // ---- Recents: shown while the query box is empty ----
            if (query.trim().length < 2) {
                if (recents.isEmpty()) {
                    Text(
                        "Escribe al menos 2 letras para buscar en tu biblioteca y en el servidor.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(top = 16.dp),
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Recientes",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = viewModel::clearRecents) {
                            Text("Limpiar", color = accent)
                        }
                    }
                    recents.forEach { recent ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.openRecent(recent) }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Default.History, null, tint = colors.textSecondary)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                recent,
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { viewModel.removeRecent(recent) }) {
                                Icon(Icons.Default.Close, "Borrar", tint = colors.textSecondary)
                            }
                        }
                    }
                }
                return@Scaffold
            }

            // ---- Loading ----
            if (searching && data == null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 32.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator(color = accent)
                }
                return@Scaffold
            }

            val result = data?.result
            val playlists = data?.playlists.orEmpty()
            if (result == null || (result.songs.isEmpty() && result.albums.isEmpty() && result.artists.isEmpty() && playlists.isEmpty())) {
                Text(
                    "Sin resultados para “$query”",
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(top = 24.dp),
                )
                return@Scaffold
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = bottomPadding + 24.dp),
            ) {
                // 1. Artists
                if (result.artists.isNotEmpty()) {
                    item { SectionHeader(icon = Icons.Default.Person, text = "Artistas") }
                    val shown = if (artistsExpanded) result.artists else result.artists.take(SECTION_PREVIEW)
                    itemsIndexed(shown, key = { _, a -> "artist-${a.id}" }) { _, artist ->
                        ArtistResultRow(artist = artist, onClick = { onArtistClick(artist.id) })
                    }
                    if (result.artists.size > SECTION_PREVIEW) {
                        item { ExpandRow(expanded = artistsExpanded, count = result.artists.size) { artistsExpanded = !artistsExpanded } }
                    }
                }

                // 2. Albums
                if (result.albums.isNotEmpty()) {
                    item { SectionHeader(icon = Icons.Default.Album, text = "Álbumes") }
                    val shown = if (albumsExpanded) result.albums else result.albums.take(SECTION_PREVIEW)
                    itemsIndexed(shown, key = { _, a -> "album-${a.id}" }) { _, album ->
                        AlbumResultRow(album = album, onClick = { viewModel.submitSearch(); onAlbumClick(album.id) })
                    }
                    if (result.albums.size > SECTION_PREVIEW) {
                        item { ExpandRow(expanded = albumsExpanded, count = result.albums.size) { albumsExpanded = !albumsExpanded } }
                    }
                }

                // 3. Playlists
                if (playlists.isNotEmpty()) {
                    item { SectionHeader(icon = Icons.AutoMirrored.Filled.QueueMusic, text = "Playlists") }
                    val shown = if (playlistsExpanded) playlists else playlists.take(SECTION_PREVIEW)
                    itemsIndexed(shown, key = { _, p -> "playlist-${p.id}" }) { _, playlist ->
                        PlaylistResultRow(playlist = playlist, onClick = { viewModel.submitSearch(); onPlaylistClick(playlist.id) })
                    }
                    if (playlists.size > SECTION_PREVIEW) {
                        item { ExpandRow(expanded = playlistsExpanded, count = playlists.size) { playlistsExpanded = !playlistsExpanded } }
                    }
                }

                // 4. Songs
                if (result.songs.isNotEmpty()) {
                    item { SectionHeader(icon = Icons.Default.MusicNote, text = "Pistas") }
                    val shown = if (songsExpanded) result.songs else result.songs.take(SECTION_PREVIEW)
                    itemsIndexed(shown, key = { _, s -> "song-${s.id}" }) { index, song ->
                        SongResultRow(song = song, onClick = { viewModel.playResult(result.songs.indexOf(song)) })
                    }
                    if (result.songs.size > SECTION_PREVIEW) {
                        item { ExpandRow(expanded = songsExpanded, count = result.songs.size) { songsExpanded = !songsExpanded } }
                    }
                    item { Spacer(modifier = Modifier.height(96.dp)) }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    val colors = LocalBaseThemeColors.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = LocalAccent.current, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
    }
}

@Composable
private fun ExpandRow(expanded: Boolean, count: Int, onToggle: () -> Unit) {
    Text(
        text = if (expanded) "Ver menos" else "Ver más ($count)",
        style = MaterialTheme.typography.labelLarge,
        color = LocalAccent.current,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle() }
            .padding(vertical = 8.dp),
    )
}

@Composable
private fun ArtistResultRow(artist: Artist, onClick: () -> Unit) {
    val colors = LocalBaseThemeColors.current
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onClick() }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverImage(
            url = artist.coverArtUrl ?: artist.imageUrl,
            contentDescription = artist.name,
            modifier = Modifier.size(44.dp),
            cornerRadius = 22,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            artist.name,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AlbumResultRow(album: Album, onClick: () -> Unit) {
    val colors = LocalBaseThemeColors.current
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onClick() }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverImage(
            url = album.coverArtUrl,
            contentDescription = null,
            modifier = Modifier.size(44.dp),
            cornerRadius = 8,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                album.name,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${album.artist} · ${album.songCount} pistas",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PlaylistResultRow(playlist: Playlist, onClick: () -> Unit) {
    val colors = LocalBaseThemeColors.current
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onClick() }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverImage(
            url = playlist.coverArtUrl,
            contentDescription = null,
            modifier = Modifier.size(44.dp),
            cornerRadius = 8,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                playlist.name,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${playlist.songCount} pistas",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SongResultRow(song: Song, onClick: () -> Unit) {
    val colors = LocalBaseThemeColors.current
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onClick() }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverImage(
            url = song.coverArtUrl,
            contentDescription = null,
            modifier = Modifier.size(44.dp),
            cornerRadius = 8,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                song.title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${song.artist} · ${song.album}",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            formatDuration(song.duration),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
    }
}

