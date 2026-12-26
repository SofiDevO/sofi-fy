package com.sofi.music.feature.library

import com.sofi.music.core.ui.jam.rememberJamAddAction
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sofi.music.core.common.formatTotalDuration
import com.sofi.music.core.common.stripHtmlTags
import com.sofi.music.core.designsystem.components.ActionSheet
import com.sofi.music.core.designsystem.components.GlassIconButton
import com.sofi.music.core.designsystem.components.RatingStars
import com.sofi.music.core.designsystem.components.SheetAction
import com.sofi.music.core.designsystem.theme.FavoriteRed
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalAdaptiveGutter
import com.sofi.music.core.designsystem.theme.LocalAdaptiveLayout
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.designsystem.theme.LocalPlayerBottomPadding
import com.sofi.music.core.model.Album
import com.sofi.music.core.model.Song
import com.sofi.music.core.ui.components.CoverImage
import kotlinx.coroutines.launch

/**
 * Album detail with the WHOLE page scrollable (header + tracks +
 * "More from artist" + "About"), like Symfonium.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AlbumDetailScreen(
    albumId: String,
    onBack: () -> Unit,
    onDownloadAlbum: () -> Unit = {},
    onDownloadSong: (String) -> Unit = {},
    onAlbumClick: (String) -> Unit = {},
    onArtistClick: (String) -> Unit = {},
    viewModel: AlbumDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val songs by viewModel.songs.collectAsStateWithLifecycle()
    val downloadState by viewModel.downloadState.collectAsStateWithLifecycle()
    val downloadedCount by viewModel.downloadedCount.collectAsStateWithLifecycle()
    val downloadInfos by viewModel.downloadInfos.collectAsStateWithLifecycle()
    // Multi-disc albums render one section per disc ("Disco 1", "Disco 2"…).
    val discGroups = remember(songs) {
        songs.groupBy { it.discNumber ?: 1 }.toSortedMap()
    }
    val moreAlbums by viewModel.moreAlbums.collectAsStateWithLifecycle()
    val suggestedAlbums by viewModel.suggestedAlbums.collectAsStateWithLifecycle()
    val nowPlaying by viewModel.nowPlaying.collectAsStateWithLifecycle()
    val bottomPadding = LocalPlayerBottomPadding.current
    var actionSong by remember { mutableStateOf<Song?>(null) }
    // Album overview expansion state.
    var descriptionExpanded by remember { mutableStateOf(false) }
    var descriptionOverflows by remember { mutableStateOf(false) }
    // Playlist pickers + cover long-press menu.
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    var showCoverMenu by remember { mutableStateOf(false) }

    var addSongTarget by remember { mutableStateOf<Song?>(null) }
    var addAlbumTarget by remember { mutableStateOf(false) }
    // Sheet targets are cleared on dismiss; the dialog keeps its own targets so
    // the first tap on "Crear playlist nueva" actually opens the input.
    var createSongTarget by remember { mutableStateOf<Song?>(null) }
    var createAlbumTarget by remember { mutableStateOf(false) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    // Radio failure notice (queue is only replaced on success).
    var radioFailed by remember { mutableStateOf(false) }
    val radioScope = rememberCoroutineScope()

    Scaffold(modifier = Modifier.fillMaxSize()) { padding ->
        if (state.album == null) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }
            return@Scaffold
        }
        val album = state.album!!

        val adaptive = LocalAdaptiveLayout.current
        val header: @Composable () -> Unit = {
            Box(modifier = Modifier.fillMaxWidth()) {
                // Square, max 8dp radius, object-fit contain (no crop) + long-press menu.
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (LocalAdaptiveLayout.current.isLandscape) Modifier.aspectRatio(1f).heightIn(max = 240.dp)
                                  else Modifier.aspectRatio(1f))
                            // Bigger cover now that the back button floats over it.
                            .padding(horizontal = LocalAdaptiveGutter.current)
                            .clip(RoundedCornerShape(8.dp))
                            .combinedClickable(onLongClick = { showCoverMenu = true }) {},
                    ) {
                        CoverImage(
                            url = album.coverArtUrl,
                            contentDescription = album.name,
                            contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    GlassIconButton(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Volver",
                        onClick = onBack,
                        size = 38,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp),
                    )
                }

            // ---- Title + metadata + actions ----
                Column(modifier = Modifier.padding(horizontal = LocalAdaptiveGutter.current)) {
                    // Tighter gap between the cover and the title.
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        album.name,
                        style = MaterialTheme.typography.headlineMedium,
                        color = LocalBaseThemeColors.current.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        buildString {
                            append("${album.songCount} canciones")
                            album.year?.let { append(" · $it") }
                            album.genre?.let { append(" · $it") }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalBaseThemeColors.current.textSecondary,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        album.artist,
                        style = MaterialTheme.typography.bodyLarge,
                        color = LocalBaseThemeColors.current.textSecondary,
                        modifier = Modifier.clickable(
                            enabled = album.artistId != null,
                        ) { album.artistId?.let(onArtistClick) },
                    )

                    // Album overview — 3 lines + "mostrar más".
                    val overview = album.description
                        ?.takeIf { it.isNotBlank() }
                        ?.stripHtmlTags()
                        ?.takeIf { it.isNotBlank() }
                    if (overview != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            overview,
                            style = MaterialTheme.typography.bodyMedium,
                            color = LocalBaseThemeColors.current.textSecondary,
                            maxLines = if (descriptionExpanded) Int.MAX_VALUE else 3,
                            overflow = TextOverflow.Ellipsis,
                            onTextLayout = { result ->
                                if (!descriptionExpanded) {
                                    descriptionOverflows = result.hasVisualOverflow
                                }
                            },
                        )
                        if (descriptionOverflows || descriptionExpanded) {
                            Text(
                                text = if (descriptionExpanded) "Mostrar menos" else "Mostrar más",
                                style = MaterialTheme.typography.labelLarge,
                                color = LocalAccent.current,
                                modifier = Modifier
                                    .padding(top = 4.dp)
                                    .clickable { descriptionExpanded = !descriptionExpanded },
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Action row — smaller, minimalist sizing (play 40 / secondary 36).
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlassIconButton(
                            icon = Icons.Default.PlayArrow,
                            contentDescription = "Play all",
                            onClick = { viewModel.playAt(0) },
                            size = 40,
                            filled = true,
                        )
                        GlassIconButton(
                            icon = Icons.Default.Shuffle,
                            contentDescription = "Shuffle",
                            onClick = { viewModel.shufflePlay() },
                            size = 36,
                        )
                        // D2: dynamic download button based on state
                        when (downloadState) {
                            AlbumDownloadState.DOWNLOADING -> GlassIconButton(
                                icon = Icons.Default.Download,
                                contentDescription = "Descargando álbum",
                                onClick = onDownloadAlbum,
                                size = 36,
                                loading = true,
                            )
                            AlbumDownloadState.FULL -> GlassIconButton(
                                icon = Icons.Default.DownloadDone,
                                contentDescription = "Álbum descargado · tocar para eliminar la descarga",
                                onClick = onDownloadAlbum,
                                size = 36,
                                filled = true,
                            )
                            AlbumDownloadState.PARTIAL -> GlassIconButton(
                                icon = Icons.Default.Download,
                                contentDescription = "Download missing tracks ($downloadedCount/${songs.size})",
                                onClick = onDownloadAlbum,
                                size = 36,
                            )
                            AlbumDownloadState.NONE -> GlassIconButton(
                                icon = Icons.Default.Download,
                                contentDescription = "Download album",
                                onClick = onDownloadAlbum,
                                size = 36,
                            )
                        }
                        GlassIconButton(
                            icon = if (album.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Favorite",
                            onClick = { viewModel.toggleFavorite() },
                            size = 36,
                            filled = album.isFavorite,
                            iconTint = FavoriteRed,
                        )
                        GlassIconButton(
                            icon = Icons.Default.MoreVert,
                            contentDescription = "More",
                            onClick = { showCoverMenu = true },
                            size = 36,
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    RatingStars(
                        rating = album.rating,
                        onRate = { viewModel.setAlbumRating(it) },
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    // Track count header
                    Text(
                        "${album.songCount} pistas",
                        style = MaterialTheme.typography.titleSmall,
                        color = LocalBaseThemeColors.current.textSecondary,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
        }
        val body: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {
            // ---- Tracks (split by disc when the album has more than one) ----
            if (discGroups.size <= 1) {
                itemsIndexed(songs, key = { _, s -> "track-${s.id}" }) { index, song ->
                    AlbumTrackRow(
                        song = song,
                        number = song.trackNumber?.toString() ?: "${index + 1}",
                        isCurrent = nowPlaying?.trackId == song.id,
                        downloadInfo = downloadInfos[song.id],
                        onPlay = { viewModel.playAt(index) },
                        onFavorite = { viewModel.toggleSongFavorite(song.id) },
                        onActions = { actionSong = song },
                    )
                }
            } else {
                discGroups.forEach { (disc, discSongs) ->
                    item(key = "disc-$disc") {
                        DiscHeader(discNumber = disc, songs = discSongs)
                    }
                    itemsIndexed(discSongs, key = { _, s -> "track-${s.id}" }) { index, song ->
                        AlbumTrackRow(
                            song = song,
                            // Numbering restarts per disc, like Symfonium.
                            number = song.trackNumber?.toString() ?: "${index + 1}",
                            isCurrent = nowPlaying?.trackId == song.id,
                            downloadInfo = downloadInfos[song.id],
                            onPlay = { viewModel.playAt(songs.indexOf(song)) },
                            onFavorite = { viewModel.toggleSongFavorite(song.id) },
                            onActions = { actionSong = song },
                        )
                    }
                }
            }

            // ---- More from artist ----
            if (moreAlbums.isNotEmpty()) {
                item(key = "more-header") {
                    Text(
                        "Más de ${album.artist}",
                        style = MaterialTheme.typography.titleLarge,
                        color = LocalBaseThemeColors.current.textPrimary,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                    )
                }
                item(key = "more-carousel") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        items(moreAlbums, key = { it.id }) { other ->
                            Column(
                                modifier = Modifier
                                    .width(160.dp)
                                    .clickable { onAlbumClick(other.id) },
                            ) {
                                CoverImage(
                                    url = other.coverArtUrl,
                                    contentDescription = other.name,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(12.dp)),
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    other.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = LocalBaseThemeColors.current.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    other.year?.toString() ?: "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LocalBaseThemeColors.current.textSecondary,
                                )
                            }
                        }
                    }
                }
            }

            // ---- Suggested albums (same genre, other artists) ----
            if (suggestedAlbums.isNotEmpty()) {
                item(key = "suggested-header") {
                    Text(
                        "Álbumes sugeridos",
                        style = MaterialTheme.typography.titleLarge,
                        color = LocalBaseThemeColors.current.textPrimary,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                    )
                }
                item(key = "suggested-carousel") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(suggestedAlbums, key = { it.id }) { other ->
                            Column(
                                modifier = Modifier
                                    .width(130.dp)
                                    .clickable { onAlbumClick(other.id) },
                            ) {
                                CoverImage(
                                    url = other.coverArtUrl,
                                    contentDescription = other.name,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(12.dp)),
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    other.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = LocalBaseThemeColors.current.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    other.year?.toString() ?: other.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LocalBaseThemeColors.current.textSecondary,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            // ---- About ----
            item(key = "about") {
                Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) {
                    Text(
                        "Acerca de",
                        style = MaterialTheme.typography.titleLarge,
                        color = LocalBaseThemeColors.current.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    album.genre?.let { genre ->
                        AboutRow(label = "Géneros", value = genre)
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                    album.year?.let { year ->
                        AboutRow(label = "Año", value = year.toString())
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                    AboutRow(label = "Canciones", value = album.songCount.toString())
                    album.duration.takeIf { it > 0 }?.let { dur ->
                        Spacer(modifier = Modifier.height(10.dp))
                        AboutRow(label = "Duración", value = formatTotalDuration(dur))
                    }
                }
            }
        }

        if (adaptive.isLandscape) {
            // Landscape two-pane: artwork/metadata left · tracklist & more right.
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                Column(
                    modifier = Modifier
                        .weight(0.42f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = bottomPadding + 24.dp),
                ) {
                    header()
                }
                Spacer(modifier = Modifier.width(adaptive.gutter))
                Box(modifier = Modifier.weight(0.58f).fillMaxHeight()) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = bottomPadding + 24.dp),
                    ) {
                        body()
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(bottom = bottomPadding + 24.dp),
            ) {
                item(key = "header") { header() }
                body()
            }
        }
    }

    // ---- Song actions ----
    actionSong?.let { song ->
        val jamAddAction = rememberJamAddAction(song.id, song.providerId)
        ActionSheet(
            visible = true,
            title = song.title,
            onDismissRequest = { actionSong = null },
            actions = listOfNotNull(jamAddAction) + listOf(
                SheetAction("Reproducir", Icons.Default.PlayArrow) {
                    viewModel.playSong(song)
                },
                SheetAction("Agregar a la cola", Icons.AutoMirrored.Filled.QueueMusic) {
                    viewModel.addToQueue(song)
                },
                SheetAction("Agregar a playlist", Icons.AutoMirrored.Filled.QueueMusic) {
                    addSongTarget = song
                    actionSong = null
                },
                SheetAction(
                    if (downloadInfos[song.id]?.kind == com.sofi.music.core.model.DownloadKind.PERMANENT)
                        "Eliminar descarga" else "Descargar",
                    Icons.Default.Download,
                ) { onDownloadSong(song.id) },
                SheetAction("Iniciar radio", Icons.Default.Radio) {
                    actionSong = null
                    radioScope.launch {
                        if (!viewModel.startSongRadio(song)) radioFailed = true
                    }
                },
                SheetAction(
                    "Ir al artista",
                    Icons.Default.Person,
                    enabled = song.artistId != null,
                ) { song.artistId?.let(onArtistClick) },
            ),
        )
    }

    // ---- album cover long-press menu ----
    if (showCoverMenu) {
        ActionSheet(
            visible = true,
            title = state.album?.name ?: "",
            onDismissRequest = { showCoverMenu = false },
            actions = listOf(
                SheetAction("Ver álbum", Icons.Default.Album) { showCoverMenu = false },
                SheetAction("Reproducir", Icons.Default.PlayArrow) {
                    showCoverMenu = false
                    viewModel.playAt(0)
                },
                SheetAction("Reproducción aleatoria", Icons.Default.Shuffle) {
                    showCoverMenu = false
                    viewModel.shufflePlay()
                },
                SheetAction("Agregar a la cola", Icons.AutoMirrored.Filled.QueueMusic) {
                    showCoverMenu = false
                    viewModel.addAlbumToQueue()
                },
                SheetAction("Agregar a playlist", Icons.AutoMirrored.Filled.QueueMusic) {
                    showCoverMenu = false
                    addAlbumTarget = true
                },
                SheetAction(
                    if (downloadState == AlbumDownloadState.FULL) "Eliminar descarga" else "Descargar álbum",
                    Icons.Default.Download,
                ) {
                    showCoverMenu = false
                    onDownloadAlbum()
                },
                SheetAction("Iniciar radio", Icons.Default.Radio) {
                    showCoverMenu = false
                    radioScope.launch {
                        if (!viewModel.startAlbumRadio()) radioFailed = true
                    }
                },
                SheetAction(
                    if (state.album?.isFavorite == true) "Quitar de favoritos" else "Añadir a favoritos",
                    if (state.album?.isFavorite == true) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    tint = FavoriteRed,
                ) {
                    viewModel.toggleFavorite()
                },
                SheetAction("Ir al artista", Icons.Default.Person) {
                    showCoverMenu = false
                    state.album?.artistId?.let(onArtistClick)
                },
            ),
        )
    }

    // ---- radio found nothing (queue untouched) ----
    if (radioFailed) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { radioFailed = false },
            title = { Text("Sin música similar") },
            text = { Text("No se encontró música para iniciar la radio.") },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { radioFailed = false }) {
                    Text("OK")
                }
            },
        )
    }

    // ---- pick playlist for a single song ----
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

    // ---- pick playlist for the whole album ----
    if (addAlbumTarget) {
        ActionSheet(
            visible = true,
            title = "Agregar álbum a playlist",
            onDismissRequest = { addAlbumTarget = false },
            actions = listOf(
                SheetAction("Crear playlist nueva", Icons.Default.Add, dismissOnClick = false) {
                    createAlbumTarget = true
                    addAlbumTarget = false
                    showCreatePlaylist = true
                },
            ) + if (playlists.isEmpty()) {
                listOf(SheetAction("No hay playlists", Icons.AutoMirrored.Filled.QueueMusic, enabled = false) {})
            } else {
                playlists.map { playlist ->
                    SheetAction(playlist.name, Icons.AutoMirrored.Filled.QueueMusic) {
                        viewModel.addAlbumToPlaylist(playlist.id)
                        addAlbumTarget = false
                    }
                }
            },
        )
    }

    // ---- create playlist dialog (song or album target) ----
    if (showCreatePlaylist && (createSongTarget != null || createAlbumTarget)) {
        val dialogAccent = LocalAccent.current
        val isAlbum = createAlbumTarget
        val songTarget = createSongTarget
        androidx.compose.material3.AlertDialog(
            onDismissRequest = {
                showCreatePlaylist = false
                createSongTarget = null
                createAlbumTarget = false
            },
            title = { Text(if (isAlbum) "Nueva playlist con el álbum" else "Crear playlist nueva") },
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
                        if (isAlbum) {
                            viewModel.createPlaylistWithAlbum(newPlaylistName.trim())
                        } else {
                            songTarget?.let { viewModel.createPlaylistWithSong(newPlaylistName.trim(), it.id) }
                        }
                        newPlaylistName = ""
                        showCreatePlaylist = false
                        createSongTarget = null
                        createAlbumTarget = false
                    }
                }) { Text("Crear", color = dialogAccent) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = {
                    showCreatePlaylist = false
                    createSongTarget = null
                    createAlbumTarget = false
                }) { Text("Cancelar", color = dialogAccent) }
            },
        )
    }
}
