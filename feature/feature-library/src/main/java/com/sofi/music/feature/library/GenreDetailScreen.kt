package com.sofi.music.feature.library

import com.sofi.music.core.ui.jam.rememberJamAddAction
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sofi.music.core.designsystem.components.ActionSheet
import com.sofi.music.core.designsystem.components.EqualizerBars
import com.sofi.music.core.designsystem.components.GlassIconButton
import com.sofi.music.core.designsystem.components.SheetAction
import com.sofi.music.core.designsystem.theme.FavoriteRed
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.designsystem.theme.LocalPlayerBottomPadding
import com.sofi.music.core.model.Song

/**
 * Fix: dedicated genre page. The mobile equivalent of `/generos/rock`:
 * a route that lists the songs that belong to the selected genre.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun GenreDetailScreen(
    onBack: () -> Unit,
    onAlbumClick: (String) -> Unit = {},
    onArtistClick: (String) -> Unit = {},
    onDownloadSong: (String) -> Unit = {},
    viewModel: GenreDetailViewModel = hiltViewModel(),
) {
    val songs by viewModel.songs.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val nowPlaying by viewModel.nowPlaying.collectAsStateWithLifecycle()
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    val bottomPadding = LocalPlayerBottomPadding.current

    var actionSong by remember { mutableStateOf<Song?>(null) }
    var addSongTarget by remember { mutableStateOf<Song?>(null) }
    // Kept apart: the sheet clears addSongTarget on dismiss.
    var createSongTarget by remember { mutableStateOf<Song?>(null) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    // Radio failure notice (queue is only replaced on success).
    var radioFailed by remember { mutableStateOf(false) }
    val radioScope = rememberCoroutineScope()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        viewModel.genreName,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Volver",
                            tint = colors.textPrimary,
                        )
                    }
                },
                actions = {
                    // Radio seeded by this genre.
                    IconButton(onClick = {
                        radioScope.launch {
                            if (!viewModel.startGenreRadio()) radioFailed = true
                        }
                    }) {
                        Icon(
                            Icons.Default.Radio,
                            contentDescription = "Iniciar radio",
                            tint = colors.textPrimary,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
    ) { padding ->
        if (songs.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "No hay canciones en este género.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textSecondary,
                )
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = bottomPadding + 24.dp),
        ) {
            item(key = "count") {
                Text(
                    "${songs.size} canciones",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
            }
            itemsIndexed(songs, key = { _, s -> s.id }) { index, song ->
                // Highlight the row of the track that is currently playing.
                val isCurrentTrack = nowPlaying?.trackId == song.id
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .combinedClickable(
                            onClick = { viewModel.playAt(index) },
                            onLongClick = { actionSong = song },
                        )
                        .padding(horizontal = 24.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (isCurrentTrack) {
                        // Symfonium-style animated equalizer bars instead of the static number.
                        EqualizerBars(
                            modifier = Modifier,
                            barCount = 3,
                            color = LocalAccent.current,
                        )
                    } else {
                        Text(
                            song.trackNumber?.toString() ?: "–",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.textSecondary,
                            modifier = Modifier.width(26.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            song.title,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (isCurrentTrack) LocalAccent.current else colors.textPrimary,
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
                    }
                    GlassIconButton(
                        icon = if (song.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "Favorito",
                        onClick = { viewModel.toggleFavorite(song) },
                        size = 34,
                        iconTint = FavoriteRed,
                    )
                    GlassIconButton(
                        icon = Icons.Default.MoreVert,
                        contentDescription = "Más acciones",
                        onClick = { actionSong = song },
                        size = 34,
                    )
                }
            }
        }
    }

    // ---- Song context menu (Descargar + Agregar a playlist) ----
    actionSong?.let { song ->
        val jamAddAction = rememberJamAddAction(song.id, song.providerId)
        ActionSheet(
            visible = true,
            title = song.title,
            onDismissRequest = { actionSong = null },
            actions = listOfNotNull(jamAddAction) + listOf(
                SheetAction("Reproducir", Icons.Default.PlayArrow) {
                    viewModel.playAt(songs.indexOf(song).coerceAtLeast(0))
                },
                SheetAction("Agregar a la cola", Icons.AutoMirrored.Filled.QueueMusic) {
                    viewModel.addToQueue(song)
                },
                SheetAction("Agregar a playlist", Icons.AutoMirrored.Filled.QueueMusic) {
                    addSongTarget = song
                    actionSong = null
                },
                SheetAction("Descargar", Icons.Default.Download) { onDownloadSong(song.id) },
                // Radio seeded by this track.
                SheetAction("Iniciar radio", Icons.Default.Radio) {
                    actionSong = null
                    radioScope.launch {
                        if (!viewModel.startSongRadio(song)) radioFailed = true
                    }
                },
                SheetAction(
                    "Ir al álbum",
                    Icons.Default.Album,
                    enabled = song.albumId != null,
                ) { song.albumId?.let(onAlbumClick) },
                SheetAction(
                    "Ir al artista",
                    Icons.Default.Person,
                    enabled = song.artistId != null,
                ) { song.artistId?.let(onArtistClick) },
            ),
        )
    }

    // ---- Playlist picker ----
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

    // ---- genre radio (top bar action + failure notice) ----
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

    // ---- Create playlist dialog ----
    if (showCreatePlaylist && createSongTarget != null) {
        val song = createSongTarget!!
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showCreatePlaylist = false; createSongTarget = null },
            title = { Text("Crear playlist nueva") },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    label = { Text("Nombre de la playlist") },
                    singleLine = true,
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    if (newPlaylistName.isNotBlank()) {
                        viewModel.createPlaylistWithSong(newPlaylistName.trim(), song.id)
                        newPlaylistName = ""
                        showCreatePlaylist = false
                        createSongTarget = null
                    }
                }) { Text("Crear", color = accent) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = {
                    showCreatePlaylist = false
                    createSongTarget = null
                    newPlaylistName = ""
                }) { Text("Cancelar") }
            },
        )
    }
}
