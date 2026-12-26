package com.sofi.music.feature.home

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import com.sofi.music.core.designsystem.components.ActionSheet
import com.sofi.music.core.designsystem.components.SheetAction
import com.sofi.music.core.designsystem.theme.LocalAdaptiveLayout
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.model.Album
import com.sofi.music.core.model.Artist
import com.sofi.music.core.model.HomeSectionType
import com.sofi.music.core.model.Playlist
import com.sofi.music.core.model.SmartPlaylist
import com.sofi.music.core.model.Song
import com.sofi.music.core.ui.components.CoverImage
import com.sofi.music.core.ui.components.PlaylistMosaic

/** Screen shown when the user taps "Ver más ›" on a Home section.
 * Displays the full content of that section instead of navigating to the
 * generic Library screen. Route: see_all/{type}.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeeAllScreen(
    navController: NavHostController,
    entry: NavBackStackEntry?,
    onAlbumClick: (String) -> Unit = {},
    onArtistClick: (String) -> Unit = {},
    onPlaylistClick: (String) -> Unit = {},
    onDownloadSong: (Song) -> Unit = {},
    onDownloadAlbum: (String) -> Unit = {},
    viewModel: SeeAllViewModel = hiltViewModel(),
) {
    // The destination route is the generic pattern see_all/{type};
    // the real section comes from the navigation argument.
    val routePath = entry?.destination?.route
    val type = resolveType(entry?.arguments?.getString("type") ?: routePath)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(type.title) },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (type) {
                HomeSectionType.FAVORITE_ALBUMS, HomeSectionType.RECENTLY_ADDED -> {
                    val albums by (if (type == HomeSectionType.FAVORITE_ALBUMS) {
                        viewModel.favoriteAlbums
                    } else {
                        viewModel.recentlyAdded
                    }).collectAsStateWithLifecycle()
                    AlbumSeeAll(
                        albums = albums,
                        onAlbumClick = onAlbumClick,
                        onPlay = { viewModel.playAlbum(it) },
                        onShuffle = { viewModel.playAlbum(it, shuffle = true) },
                        onDownload = onDownloadAlbum,
                    )
                }

                HomeSectionType.FAVORITE_ARTISTS, HomeSectionType.RANDOM_ARTISTS -> {
                    val artists by (if (type == HomeSectionType.FAVORITE_ARTISTS) {
                        viewModel.favoriteArtists
                    } else {
                        viewModel.randomArtists
                    }).collectAsStateWithLifecycle()
                    ArtistSeeAll(
                        artists = artists,
                        onArtistClick = onArtistClick,
                        onPlay = { viewModel.playArtist(it) },
                        onShuffle = { viewModel.playArtist(it, shuffle = true) },
                    )
                }

                HomeSectionType.PLAYLISTS -> {
                    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
                    PlaylistSeeAll(
                        playlists = playlists,
                        onPlaylistClick = onPlaylistClick,
                        onPlay = { viewModel.playPlaylist(it) },
                        onShuffle = { viewModel.playPlaylist(it, shuffle = true) },
                    )
                }

                HomeSectionType.TOP_SONGS, HomeSectionType.RECENTLY_PLAYED, HomeSectionType.FAVORITE_SONGS, HomeSectionType.TOP_RATED, HomeSectionType.RECOMMENDED -> {
                    val songs by when (type) {
                        HomeSectionType.TOP_SONGS -> viewModel.topSongs
                        HomeSectionType.RECENTLY_PLAYED -> viewModel.recentlyPlayed
                        HomeSectionType.FAVORITE_SONGS -> viewModel.favoriteSongs
                        HomeSectionType.TOP_RATED -> viewModel.topRatedSongs
                        HomeSectionType.RECOMMENDED -> viewModel.recommendedSongs
                        else -> viewModel.topSongs
                    }.collectAsStateWithLifecycle()
                    SongSeeAll(
                        songs = songs,
                        onPlayAt = { index -> viewModel.playSongs(songs, index) },
                        onDownload = onDownloadSong,
                    )
                }

                HomeSectionType.RANDOM_ALBUMS -> {
                    val albums by viewModel.randomAlbums.collectAsStateWithLifecycle()
                    AlbumSeeAll(
                        albums = albums,
                        onAlbumClick = onAlbumClick,
                        onPlay = { viewModel.playAlbum(it) },
                        onShuffle = { viewModel.playAlbum(it, shuffle = true) },
                        onDownload = onDownloadAlbum,
                    )
                }

                HomeSectionType.SMART_PLAYLISTS -> {
                    val smart by viewModel.smartPlaylists.collectAsStateWithLifecycle()
                    SmartPlaylistSeeAll(
                        playlists = smart,
                        onPlay = { viewModel.playSmartPlaylist(it) },
                        onShuffle = { viewModel.playSmartPlaylist(it, shuffle = true) },
                    )
                }

                else -> Unit
            }
        }
    }
}

/**
 * Resolve the section from the `type` navigation argument (e.g.
 * "recently_added"), falling back to the route pattern's last segment.
 */
private fun resolveType(raw: String?): HomeSectionType {
    val segment = raw?.substringAfterLast('/')?.trim().orEmpty()
    return when (segment) {
        "albums" -> HomeSectionType.FAVORITE_ALBUMS
        "artists" -> HomeSectionType.FAVORITE_ARTISTS
        "random_artists" -> HomeSectionType.RANDOM_ARTISTS
        "recently_added" -> HomeSectionType.RECENTLY_ADDED
        "playlists" -> HomeSectionType.PLAYLISTS
        "top_songs" -> HomeSectionType.TOP_SONGS
        "recently_played" -> HomeSectionType.RECENTLY_PLAYED
        "random_albums" -> HomeSectionType.RANDOM_ALBUMS
        "favorite_songs" -> HomeSectionType.FAVORITE_SONGS
        "top_rated" -> HomeSectionType.TOP_RATED
        "recommended" -> HomeSectionType.RECOMMENDED
        "smart_playlists" -> HomeSectionType.SMART_PLAYLISTS
        else -> HomeSectionType.FAVORITE_ALBUMS
    }
}

// ---------------------------------------------------------------------------
// Albums
// ---------------------------------------------------------------------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumSeeAll(
    albums: List<Album>,
    onAlbumClick: (String) -> Unit,
    onPlay: (String) -> Unit,
    onShuffle: (String) -> Unit,
    onDownload: (String) -> Unit,
) {
    val colors = LocalBaseThemeColors.current
    var actionAlbum by remember { mutableStateOf<Album?>(null) }

    LazyVerticalGrid(
        columns = GridCells.Fixed(LocalAdaptiveLayout.current.columnsFor(2)),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(albums, key = { it.id }) { album ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = { onAlbumClick(album.id) },
                        onLongClick = { actionAlbum = album },
                    ),
            ) {
                CoverImage(
                    url = album.coverArtUrl,
                    contentDescription = album.name,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(12.dp)),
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
                    album.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    actionAlbum?.let { album ->
        ActionSheet(
            visible = true,
            title = album.name,
            onDismissRequest = { actionAlbum = null },
            actions = listOf(
                SheetAction("Ver álbum", Icons.Default.Album) { onAlbumClick(album.id) },
                SheetAction("Reproducir", Icons.Default.PlayArrow) { onPlay(album.id) },
                SheetAction("Reproducción aleatoria", Icons.Default.Shuffle) { onShuffle(album.id) },
                SheetAction("Descargar", Icons.Default.Download) { onDownload(album.id) },
                SheetAction(
                    "Ir al artista",
                    Icons.Default.Person,
                    enabled = album.artistId != null,
                ) { album.artistId?.let {} },
            ),
        )
    }
}

// ---------------------------------------------------------------------------
// Artists
// ---------------------------------------------------------------------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ArtistSeeAll(
    artists: List<Artist>,
    onArtistClick: (String) -> Unit,
    onPlay: (String) -> Unit,
    onShuffle: (String) -> Unit,
) {
    val colors = LocalBaseThemeColors.current
    var actionArtist by remember { mutableStateOf<Artist?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(artists, key = { it.id }) { artist ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = { onArtistClick(artist.id) },
                        onLongClick = { actionArtist = artist },
                    )
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CoverImage(
                    url = artist.coverArtUrl ?: artist.imageUrl,
                    contentDescription = artist.name,
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape),
                )
                Spacer(Modifier.width(14.dp))
                Text(
                    artist.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    actionArtist?.let { artist ->
        ActionSheet(
            visible = true,
            title = artist.name,
            onDismissRequest = { actionArtist = null },
            actions = listOf(
                SheetAction("Ver artista", Icons.Default.Person) { onArtistClick(artist.id) },
                SheetAction("Reproducir", Icons.Default.PlayArrow) { onPlay(artist.id) },
                SheetAction("Reproducción aleatoria", Icons.Default.Shuffle) { onShuffle(artist.id) },
            ),
        )
    }
}

// ---------------------------------------------------------------------------
// Playlists
// ---------------------------------------------------------------------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlaylistSeeAll(
    playlists: List<Playlist>,
    onPlaylistClick: (String) -> Unit,
    onPlay: (Playlist) -> Unit,
    onShuffle: (Playlist) -> Unit,
) {
    val colors = LocalBaseThemeColors.current
    var actionPlaylist by remember { mutableStateOf<Playlist?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(playlists, key = { it.id }) { playlist ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .combinedClickable(
                        onClick = { onPlaylistClick(playlist.id) },
                        onLongClick = { actionPlaylist = playlist },
                    ),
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
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${playlist.songCount} canciones",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
    }

    actionPlaylist?.let { playlist ->
        ActionSheet(
            visible = true,
            title = playlist.name,
            onDismissRequest = { actionPlaylist = null },
            actions = listOf(
                SheetAction("Abrir", Icons.AutoMirrored.Filled.QueueMusic) { onPlaylistClick(playlist.id) },
                SheetAction("Reproducir", Icons.Default.PlayArrow) { onPlay(playlist) },
                SheetAction("Reproducción aleatoria", Icons.Default.Shuffle) { onShuffle(playlist) },
            ),
        )
    }
}

// ---------------------------------------------------------------------------
// Songs
// ---------------------------------------------------------------------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SongSeeAll(
    songs: List<Song>,
    onPlayAt: (Int) -> Unit,
    onDownload: (Song) -> Unit,
) {
    val colors = LocalBaseThemeColors.current
    var actionSong by remember { mutableStateOf<Song?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        itemsIndexed(songs, key = { _, s -> s.id }) { index, song ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = { onPlayAt(index) },
                        onLongClick = { actionSong = song },
                    )
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Default.MusicNote,
                    null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(20.dp),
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
                        "${song.artist} · ${song.album}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = { actionSong = song }) {
                    Icon(Icons.Default.MoreVert, "Más acciones", tint = colors.textSecondary)
                }
            }
        }
    }

    actionSong?.let { song ->
        val jamAddAction = rememberJamAddAction(song.id, song.providerId)
        ActionSheet(
            visible = true,
            title = song.title,
            onDismissRequest = { actionSong = null },
            actions = listOfNotNull(jamAddAction) + listOf(
                SheetAction("Reproducir", Icons.Default.PlayArrow) {},
                SheetAction("Descargar", Icons.Default.Download) { onDownload(song) },
                SheetAction(
                    "Ir al álbum",
                    Icons.Default.Album,
                    enabled = song.albumId != null,
                ) { song.albumId?.let {} },
            ),
        )
    }
}


@Composable
private fun SmartPlaylistSeeAll(
    playlists: List<SmartPlaylist>,
    onPlay: (SmartPlaylist) -> Unit,
    onShuffle: (SmartPlaylist) -> Unit,
) {
    val colors = LocalBaseThemeColors.current
    var action by remember { mutableStateOf<SmartPlaylist?>(null) }
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(playlists, key = { it.id }) { smart ->
            val covers = remember(smart.songs) {
                smart.songs.mapNotNull { it.coverArtUrl }.filter { it.isNotBlank() }.distinct().take(4)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(onClick = { onPlay(smart) }, onLongClick = { action = smart })
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(56.dp).clip(RoundedCornerShape(12.dp))) {
                    PlaylistMosaic(name = smart.name, covers = covers, modifier = Modifier.fillMaxSize())
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(smart.name, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${smart.songs.size} canciones · reglas locales", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = { onPlay(smart) }) {
                    Icon(Icons.Default.PlayArrow, contentDescription = "Reproducir ${smart.name}", tint = colors.textPrimary)
                }
            }
        }
    }
    action?.let { smart ->
        ActionSheet(
            visible = true,
            title = smart.name,
            onDismissRequest = { action = null },
            actions = listOf(
                SheetAction("Reproducir", Icons.Default.PlayArrow) { onPlay(smart) },
                SheetAction("Reproducción aleatoria", Icons.Default.Shuffle) { onShuffle(smart) },
            ),
        )
    }
}
