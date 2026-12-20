package com.sofi.music.feature.library

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sofi.music.core.designsystem.components.ActionSheet
import com.sofi.music.core.designsystem.components.GlassIconButton
import com.sofi.music.core.designsystem.components.SheetAction
import com.sofi.music.core.designsystem.theme.FavoriteRed
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.designsystem.theme.LocalPlayerBottomPadding
import com.sofi.music.core.model.Album
import com.sofi.music.core.providers.stripHtmlTags
import com.sofi.music.core.model.Artist
import com.sofi.music.core.model.Song
import com.sofi.music.core.ui.components.CoverImage
import com.sofi.music.core.ui.components.DownloadBadge

/**
 * P0-56: full artist page — banner with server metadata (album count, total
 * duration), favorite + transport actions, minimalist album cards, and a
 * context menu (long-press / ⋯) on every album.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ArtistDetailScreen(
    onBack: () -> Unit,
    onAlbumClick: (String) -> Unit,
    onArtistClick: (String) -> Unit = {},
    onDownloadSong: (String) -> Unit = {},
    viewModel: ArtistDetailViewModel = hiltViewModel(),
) {
    val artist by viewModel.artist.collectAsStateWithLifecycle()
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val similarArtists by viewModel.similarArtists.collectAsStateWithLifecycle()
    val topSongs by viewModel.topSongs.collectAsStateWithLifecycle()
    val downloadInfos by viewModel.downloadInfos.collectAsStateWithLifecycle()
    val nowPlaying by viewModel.nowPlaying.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val backdropUrl by viewModel.backdropUrl.collectAsStateWithLifecycle()
    val themeSong by viewModel.themeSong.collectAsStateWithLifecycle()
    val bottomPadding = LocalPlayerBottomPadding.current
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    var actionAlbum by remember { mutableStateOf<Album?>(null) }
    var actionSong by remember { mutableStateOf<Song?>(null) }
    var addSongTarget by remember { mutableStateOf<Song?>(null) }
    // The sheet clears its target on dismiss; the dialog keeps its own.
    var createSongTarget by remember { mutableStateOf<Song?>(null) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    // P1-17: radio failure notice (queue is only replaced on success).
    var radioFailed by remember { mutableStateOf(false) }
    val radioScope = rememberCoroutineScope()

    Scaffold(modifier = Modifier.fillMaxSize()) { padding ->
        val current = artist
        if (current == null) {
            Column(Modifier.fillMaxSize().padding(padding)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack, size = 38)
                }
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = accent)
                }
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = bottomPadding + 24.dp),
        ) {
            // ---- Banner: blurred/photo background + avatar + name + stats ----
            item(key = "banner") {
                ArtistBanner(
                    artistName = current.name,
                    // P1-21: real Jellyfin backdrop when available.
                    coverUrl = backdropUrl ?: current.coverArtUrl,
                    songCount = stats.tracks,
                    albumCount = stats.albums,
                    totalDurationMs = stats.durationMs,
                    onBack = onBack,
                )
            }

            // ---- Action row: play / shuffle / favorite ----
            item(key = "actions") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassIconButton(
                        icon = Icons.Default.PlayArrow,
                        contentDescription = "Reproducir",
                        onClick = viewModel::playTop,
                        size = 44,
                        filled = true,
                    )
                    GlassIconButton(
                        icon = Icons.Default.Shuffle,
                        contentDescription = "Aleatorio",
                        onClick = viewModel::playShuffle,
                        size = 38,
                    )
                    GlassIconButton(
                        icon = if (current.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "Favorito",
                        onClick = viewModel::toggleFavorite,
                        size = 38,
                        filled = current.isFavorite,
                        iconTint = FavoriteRed,
                    )
                    // P1-17: radio seeded by this artist.
                    GlassIconButton(
                        icon = Icons.Default.Radio,
                        contentDescription = "Iniciar radio",
                        onClick = {
                            radioScope.launch {
                                if (!viewModel.startArtistRadio()) radioFailed = true
                            }
                        },
                        size = 38,
                    )
                    // P1-21: theme song, only shown when the server exposes it.
                    if (themeSong != null) {
                        GlassIconButton(
                            icon = Icons.Default.MusicNote,
                            contentDescription = "Escuchar tema del artista",
                            onClick = viewModel::playTheme,
                            size = 38,
                        )
                    }
                }
            }

            // ---- Biography from the server (if any) ----
            // P0-68: clamp to 3 lines with a "Ver más" link; HTML is stripped.
            val bio = current.biography?.stripHtmlTags()?.takeIf { it.isNotBlank() }
            if (!bio.isNullOrBlank()) {
                item(key = "bio") {
                    var expanded by remember { mutableStateOf(false) }
                    var overflows by remember { mutableStateOf(false) }
                    Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)) {
                        Text(
                            bio,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                            maxLines = if (expanded) Int.MAX_VALUE else 3,
                            overflow = TextOverflow.Ellipsis,
                            onTextLayout = { result ->
                                if (!expanded) overflows = result.hasVisualOverflow
                            },
                        )
                        if (overflows || expanded) {
                            Text(
                                text = if (expanded) "Mostrar menos" else "Ver más",
                                style = MaterialTheme.typography.labelLarge,
                                color = LocalAccent.current,
                                modifier = Modifier
                                    .padding(top = 4.dp)
                                    .clickable { expanded = !expanded },
                            )
                        }
                    }
                }
            }

            // ---- P1-18: Populares (server-computed; hidden when empty) ----
            if (topSongs.isNotEmpty()) {
                item(key = "popular-header") {
                    Text(
                        "Populares",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                    )
                }
                // v1.1.2: index-qualified key — the server may repeat a song
                // in getTopSongs and duplicate keys kill the app on recompose.
                itemsIndexed(topSongs, key = { index, s -> "top-$index-${s.id}" }) { index, song ->
                    val isCurrent = nowPlaying?.trackId == song.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = { viewModel.playTopSongAt(index) },
                                onLongClick = { actionSong = song },
                            )
                            .padding(horizontal = 24.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            "${index + 1}",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isCurrent) LocalAccent.current else colors.textSecondary,
                            modifier = Modifier.width(26.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                song.title,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (isCurrent) LocalAccent.current else colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                if (isCurrent) "♫ Reproduciendo · ${song.album}" else song.album,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isCurrent) LocalAccent.current else colors.textSecondary,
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
            }

            // ---- Albums (minimalist grid, long-press menu) ----
            item(key = "albums-header") {
                Text(
                    "Álbumes",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                )
            }
            items(albums.chunked(2), key = { pair -> pair.first().id }) { row ->
                Row(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    row.forEach { album ->
                        AlbumMiniCard(
                            album = album,
                            modifier = Modifier.weight(1f),
                            onClick = { onAlbumClick(album.id) },
                            onActions = { actionAlbum = album },
                        )
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            // ---- Similar artists (P0-57, server-provided) ----
            if (similarArtists.isNotEmpty()) {
                item(key = "similar-header") {
                    Text(
                        "Artistas similares",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                    )
                }
                item(key = "similar-row") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(similarArtists, key = { "similar-${it.id}" }) { similar ->
                            Column(
                                modifier = Modifier
                                    .width(92.dp)
                                    .combinedClickable(onClick = { onArtistClick(similar.id) }),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                CoverImage(
                                    url = similar.coverArtUrl ?: similar.imageUrl,
                                    contentDescription = similar.name,
                                    modifier = Modifier.size(84.dp).clip(CircleShape),
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    similar.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // ---- Album context menu (P0-56: long-press / ⋯ on every album) ----
    actionAlbum?.let { album ->
        var fav by remember(album.id) { mutableStateOf(album.isFavorite) }
        ActionSheet(
            visible = true,
            title = album.name,
            onDismissRequest = { actionAlbum = null },
            actions = listOf(
                SheetAction("Reproducir", Icons.Default.PlayArrow) {
                    viewModel.playAlbum(album.id)
                    actionAlbum = null
                },
                SheetAction("Agregar a la cola", Icons.AutoMirrored.Filled.QueueMusic) {
                    viewModel.addAlbumToQueue(album.id)
                    actionAlbum = null
                },
                SheetAction(
                    "Descargar",
                    Icons.Default.Download,
                ) {
                    viewModel.downloadAlbum(album.id)
                    actionAlbum = null
                },
                SheetAction(
                    if (fav) "Quitar de favoritos" else "Añadir a favoritos",
                    if (fav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    tint = FavoriteRed,
                ) {
                    fav = !fav
                    viewModel.toggleAlbumFavorite(album.id, fav)
                },
            ),
        )
    }

    // ---- Populares: menú contextual (long-press) con las acciones ya existentes ----
    actionSong?.let { song ->
        ActionSheet(
            visible = true,
            title = song.title,
            onDismissRequest = { actionSong = null },
            actions = listOf(
                SheetAction("Reproducir", Icons.Default.PlayArrow) {
                    viewModel.playTopSongAt(topSongs.indexOf(song).coerceAtLeast(0))
                    actionSong = null
                },
                SheetAction("Agregar a la cola", Icons.AutoMirrored.Filled.QueueMusic) {
                    viewModel.addSongToQueue(song)
                    actionSong = null
                },
                SheetAction("Agregar a playlist", Icons.AutoMirrored.Filled.QueueMusic) {
                    addSongTarget = song
                    actionSong = null
                },
                SheetAction(
                    if (downloadInfos[song.id]?.kind == com.sofi.music.core.model.DownloadKind.PERMANENT) "Eliminar descarga" else "Descargar",
                    Icons.Default.Download,
                ) {
                    onDownloadSong(song.id)
                    actionSong = null
                },
                SheetAction("Iniciar radio", Icons.Default.Radio) {
                    actionSong = null
                    radioScope.launch {
                        if (!viewModel.startSongRadio(song)) radioFailed = true
                    }
                },
                SheetAction(
                    if (song.isFavorite) "Quitar de favoritos" else "Añadir a favoritos",
                    if (song.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    tint = FavoriteRed,
                ) {
                    viewModel.toggleSongFavorite(song)
                    actionSong = null
                },
                SheetAction(
                    "Ir al álbum",
                    Icons.Default.Album,
                    enabled = song.albumId != null,
                ) { song.albumId?.let(onAlbumClick); actionSong = null },
                SheetAction(
                    "Ir al artista",
                    Icons.Default.Person,
                    enabled = song.artistId != null,
                ) { song.artistId?.let(onArtistClick); actionSong = null },
            ),
        )
    }

    // ---- Selector de playlist para "Agregar a playlist" ----
    addSongTarget?.let { song ->
        ActionSheet(
            visible = true,
            title = "Agregar a playlist",
            onDismissRequest = { addSongTarget = null },
            actions = listOf(
                SheetAction("Crear playlist nueva", Icons.Default.Add, dismissOnClick = false) {
                    createSongTarget = song
                    addSongTarget = null
                    showCreatePlaylist = true
                },
            ) + if (playlists.isEmpty()) {
                listOf(SheetAction("No hay playlists", Icons.AutoMirrored.Filled.QueueMusic, enabled = false) {})
            } else {
                playlists.map { playlist ->
                    SheetAction(playlist.name, Icons.AutoMirrored.Filled.QueueMusic) {
                        viewModel.addToPlaylist(playlist.id, song.id)
                        addSongTarget = null
                    }
                }
            },
        )
    }

    if (showCreatePlaylist && createSongTarget != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showCreatePlaylist = false; createSongTarget = null },
            title = { Text("Nueva playlist") },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    label = { Text("Nombre") },
                    singleLine = true,
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    val name = newPlaylistName.trim()
                    createSongTarget?.let { viewModel.createPlaylistWithSong(name, it.id) }
                    newPlaylistName = ""
                    createSongTarget = null
                    showCreatePlaylist = false
                }) { Text("Crear", color = accent) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = {
                    showCreatePlaylist = false
                    createSongTarget = null
                }) {
                    Text("Cancelar")
                }
            },
        )
    }

    // ---- P1-17: radio found nothing (queue untouched) ----
    if (radioFailed) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { radioFailed = false },
            title = { Text("Sin música similar") },
            text = { Text("No se encontró música para iniciar la radio.") },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { radioFailed = false }) {
                    Text("OK", color = accent)
                }
            },
        )
    }
}

/** Banner with blurred backdrop, avatar, metadata row and stat counts. */
@Composable
private fun ArtistBanner(
    artistName: String,
    coverUrl: String?,
    songCount: Int,
    albumCount: Int,
    totalDurationMs: Long,
    onBack: () -> Unit,
) {
    val accent = LocalAccent.current
    Box(modifier = Modifier.fillMaxSize()) {
        // Full-bleed blurred backdrop.
        CoverImage(
            url = coverUrl,
            contentDescription = null,
            modifier = Modifier.fillMaxWidth().height(300.dp),
            contentScale = ContentScale.Crop,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(300.dp)
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.35f),
                        0.6f to Color.Black.copy(alpha = 0.72f),
                        1f to Color.Black.copy(alpha = 0.95f),
                    ),
                ),
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack, size = 38)
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 24.dp)
                .padding(bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // P0-64: no separate circular avatar — the banner photo IS the artist.
            Text(
                artistName,
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            val parts = buildList {
                add("$albumCount álbumes")
                if (songCount > 0) add("$songCount pistas")
                if (totalDurationMs > 0) add(formatStatsDuration(totalDurationMs))
            }
            Text(
                parts.joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.8f),
            )
        }
    }
}

/** Minimalist album card matching the Home carousel language (P0-45). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumMiniCard(
    album: Album,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onActions: () -> Unit,
) {
    val colors = LocalBaseThemeColors.current
    Column(
        modifier = modifier.combinedClickable(onClick = onClick, onLongClick = onActions),
    ) {
        CoverImage(
            url = album.coverArtUrl,
            contentDescription = album.name,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(18.dp)),
            cornerRadius = 18,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            album.name,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            "${album.songCount} pistas",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            maxLines = 1,
        )
    }
}

private fun formatStatsDuration(ms: Long): String {
    val totalSec = ms / 1000
    return if (totalSec >= 3600) {
        "%d:%02d:%02d".format(totalSec / 3600, (totalSec % 3600) / 60, totalSec % 60)
    } else {
        "%d:%02d".format(totalSec / 60, totalSec % 60)
    }
}

/** P1-18: mm:ss for Populares rows. */
private fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(totalSec / 60, totalSec % 60)
}
