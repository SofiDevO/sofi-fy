package com.sofi.music.feature.library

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import com.sofi.music.core.designsystem.components.ActionSheet
import com.sofi.music.core.designsystem.components.GlassIconButton
import com.sofi.music.core.designsystem.components.RatingStars
import com.sofi.music.core.designsystem.components.SheetAction
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.designsystem.theme.LocalPlayerBottomPadding
import com.sofi.music.core.model.Album
import com.sofi.music.core.model.Song
import com.sofi.music.core.ui.components.CoverImage

/**
 * P1-14: album detail with the WHOLE page scrollable (header + tracks +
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
    val moreAlbums by viewModel.moreAlbums.collectAsStateWithLifecycle()
    val bottomPadding = LocalPlayerBottomPadding.current
    var actionSong by remember { mutableStateOf<Song?>(null) }

    Scaffold(modifier = Modifier.fillMaxSize()) { padding ->
        if (state.album == null) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }
            return@Scaffold
        }
        val album = state.album!!

        // Single LazyColumn: the whole page scrolls together.
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = bottomPadding + 24.dp),
        ) {
            // ---- Header: back row ----
            item(key = "header-bar") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack, size = 38)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        album.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = LocalBaseThemeColors.current.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // ---- Cover ----
            item(key = "cover") {
                CoverImage(
                    url = album.coverArtUrl,
                    contentDescription = album.name,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .padding(horizontal = 48.dp)
                        .clip(RoundedCornerShape(12.dp)),
                )
            }

            // ---- Title + metadata + actions ----
            item(key = "title") {
                Column(modifier = Modifier.padding(horizontal = 24.dp)) {
                    Spacer(modifier = Modifier.height(20.dp))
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

                    Spacer(modifier = Modifier.height(12.dp))

                    // Action row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlassIconButton(
                            icon = Icons.Default.PlayArrow,
                            contentDescription = "Play all",
                            onClick = { viewModel.playAt(0) },
                            size = 48,
                            filled = true,
                        )
                        GlassIconButton(
                            icon = Icons.Default.Shuffle,
                            contentDescription = "Shuffle",
                            onClick = { viewModel.shufflePlay() },
                            size = 44,
                        )
                        GlassIconButton(
                            icon = Icons.Default.Download,
                            contentDescription = "Download album",
                            onClick = onDownloadAlbum,
                            size = 44,
                        )
                        GlassIconButton(
                            icon = if (album.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Favorite",
                            onClick = { viewModel.toggleFavorite() },
                            size = 44,
                            filled = album.isFavorite,
                        )
                        GlassIconButton(
                            icon = Icons.Default.MoreVert,
                            contentDescription = "More",
                            onClick = { viewModel.toggleFavorite() },
                            size = 44,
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

            // ---- Tracks ----
            itemsIndexed(songs, key = { _, s -> "track-${s.id}" }) { index, song ->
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
                    Text(
                        song.trackNumber?.toString() ?: "–",
                        style = MaterialTheme.typography.labelLarge,
                        color = LocalBaseThemeColors.current.textSecondary,
                        modifier = Modifier.width(26.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            song.title,
                            style = MaterialTheme.typography.bodyLarge,
                            color = LocalBaseThemeColors.current.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            song.artist,
                            style = MaterialTheme.typography.bodyMedium,
                            color = LocalBaseThemeColors.current.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    GlassIconButton(
                        icon = if (song.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "Fav",
                        onClick = { viewModel.toggleSongFavorite(song.id) },
                        size = 34,
                    )
                    GlassIconButton(
                        icon = Icons.Default.MoreVert,
                        contentDescription = "Más acciones",
                        onClick = { actionSong = song },
                        size = 34,
                    )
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
                        AboutRow(label = "Duración", value = formatDuration(dur))
                    }
                }
            }
        }
    }

    // ---- Song actions ----
    actionSong?.let { song ->
        ActionSheet(
            visible = true,
            title = song.title,
            onDismissRequest = { actionSong = null },
            actions = listOf(
                SheetAction("Reproducir", Icons.Default.PlayArrow) {
                    viewModel.playSong(song)
                },
                SheetAction("Agregar a la cola", Icons.AutoMirrored.Filled.QueueMusic) {
                    viewModel.addToQueue(song)
                },
                SheetAction("Descargar", Icons.Default.Download) { onDownloadSong(song.id) },
                SheetAction(
                    "Ir al artista",
                    Icons.Default.Person,
                    enabled = song.artistId != null,
                ) { song.artistId?.let(onArtistClick) },
            ),
        )
    }
}

@Composable
private fun AboutRow(label: String, value: String) {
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

private fun formatDuration(ms: Long): String {
    val totalSec = ms / 1000
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}
