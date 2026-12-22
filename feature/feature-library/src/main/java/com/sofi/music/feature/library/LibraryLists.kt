package com.sofi.music.feature.library

import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sofi.music.core.designsystem.components.GlassPresets
import com.sofi.music.core.designsystem.components.GlassSurface
import com.sofi.music.core.designsystem.theme.FavoriteRed
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.model.Album
import com.sofi.music.core.model.Artist
import com.sofi.music.core.model.DownloadStatus
import com.sofi.music.core.model.GridSize
import com.sofi.music.core.model.Song
import com.sofi.music.core.ui.components.CoverImage
import com.sofi.music.core.ui.components.DownloadBadge
import com.sofi.music.provider.api.MusicFolder

// ---------------------------------------------------------------------------
// Existing content components (unchanged)
// ---------------------------------------------------------------------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AlbumGrid(
    albums: List<Album>,
    gridSize: GridSize,
    bottomPadding: Dp,
    onClick: (String) -> Unit,
    onActions: (Album) -> Unit,
    downloadedAlbumIds: Set<String> = emptySet(),
) {
    // Rediseño: siempre 2 columnas → cards más grandes, mismo tamaño de texto.
    val columns = 2
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = bottomPadding + 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(albums, key = { it.id }) { album ->
            // Same minimalist card language as the Home carousels —
            // square cover with rounded corners + title/artist, no glass box.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = { onClick(album.id) },
                        onLongClick = { onActions(album) },
                    ),
            ) {
                Box {
                    CoverImage(
                        url = album.coverArtUrl,
                        contentDescription = album.name,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .border(width = 6.dp, color = MaterialTheme.colorScheme.outline),
                        cornerRadius = 18,
                    )
                    if (album.id in downloadedAlbumIds) {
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
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = LocalBaseThemeColors.current.textPrimary,
                )
                Text(
                    album.artist,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = LocalBaseThemeColors.current.textSecondary,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AlbumList(
    albums: List<Album>,
    bottomPadding: Dp,
    onClick: (String) -> Unit,
    onActions: (Album) -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = bottomPadding + 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(albums, key = { it.id }) { album ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = { onClick(album.id) },
                        onLongClick = { onActions(album) },
                    )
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
                Column(Modifier.weight(1f)) {
                    Text(
                        album.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = LocalBaseThemeColors.current.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${album.artist} · ${album.songCount} songs",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalBaseThemeColors.current.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
internal fun ArtistList(artists: List<Artist>, bottomPadding: Dp, onClick: (String) -> Unit) {
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = bottomPadding + 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        artist.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = LocalBaseThemeColors.current.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${artist.albumCount} albums",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalBaseThemeColors.current.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SongList(
    songs: List<Song>,
    bottomPadding: Dp,
    onPlayAt: (Int) -> Unit,
    onActions: (Song) -> Unit,
    nowPlayingTrackId: String? = null,
    onFavorite: (Song, Boolean) -> Unit = { _, _ -> },
    onDownload: (Song) -> Unit = {},
    downloadStatuses: Map<String, DownloadStatus> = emptyMap(),
    downloadInfos: Map<String, com.sofi.music.core.providers.DownloadRepository.DownloadInfo> = emptyMap(),
) {
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = bottomPadding + 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        itemsIndexed(songs, key = { _, s -> s.id }) { index, song ->
            // Misma fila que AlbumList: portada 56dp, título titleMedium y ⋯.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = { onPlayAt(index) },
                        onLongClick = { onActions(song) },
                    )
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CoverImage(
                    url = song.coverArtUrl,
                    contentDescription = song.title,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(12.dp)),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        song.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (song.id == nowPlayingTrackId) accent else colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (song.id == nowPlayingTrackId) "♫ Reproduciendo · ${song.artist}" else "· ${song.artist}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (song.id == nowPlayingTrackId) accent else colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val info = downloadInfos[song.id]
                DownloadBadge(
                    status = info?.status ?: downloadStatuses[song.id],
                    kind = info?.kind,
                )
                Spacer(Modifier.width(4.dp))
                // Corazón (favorito) y menú de tres puntos, igual que en la lista de álbumes.
                IconButton(onClick = { onFavorite(song, !song.isFavorite) }) {
                    Icon(
                        if (song.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = if (song.isFavorite) "Quitar de favoritos" else "Añadir a favoritos",
                        tint = FavoriteRed,
                    )
                }
                IconButton(onClick = { onActions(song) }) {
                    Icon(Icons.Default.MoreVert, "Más acciones", tint = colors.textSecondary)
                }
            }
        }
    }
}

@Composable
internal fun GenreList(genres: List<com.sofi.music.core.model.Genre>, bottomPadding: Dp, onGenreClick: (com.sofi.music.core.model.Genre) -> Unit = {}) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 140.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = bottomPadding + 24.dp),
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
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp)
                        .clickable(onClick = { onGenreClick(genre) }),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        genre.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = LocalBaseThemeColors.current.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${genre.songCount} songs",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalBaseThemeColors.current.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Replaces the empty "Archivos / Compositores" placeholder with the
 * libraries the server actually exposes (Navidrome musicFolders / Jellyfin
 * user views). Selecting one scopes the next library sync.
 */
@Composable
internal fun FolderList(
    folders: List<MusicFolder>,
    selectedId: String?,
    onSelect: (String?) -> Unit,
    bottomPadding: Dp,
) {
    if (folders.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "Este servidor no expone bibliotecas.",
                style = MaterialTheme.typography.bodyMedium,
                color = LocalBaseThemeColors.current.textSecondary,
            )
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = bottomPadding + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "ALL") {
            FolderRow(
                name = "Todas las bibliotecas",
                subtitle = "Sin filtro de carpeta",
                selected = selectedId == null,
                onClick = { onSelect(null) },
            )
        }
        items(folders, key = { it.id }) { folder ->
            FolderRow(
                name = folder.name,
                subtitle = "Biblioteca del servidor",
                selected = selectedId == folder.id,
                onClick = { onSelect(folder.id) },
            )
        }
    }
}

@Composable
internal fun FolderRow(
    name: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    GlassSurface(
        style = GlassPresets.Card,
        modifier = Modifier
            .fillMaxWidth()
            .height(76.dp)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Default.Folder,
                contentDescription = null,
                tint = if (selected) accent else colors.textSecondary,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    name,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
            if (selected) {
                Text(
                    "Activa",
                    style = MaterialTheme.typography.labelMedium,
                    color = accent,
                )
            }
        }
    }
}
