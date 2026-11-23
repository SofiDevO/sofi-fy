package com.sofi.music.feature.library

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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sofi.music.core.designsystem.components.GlassIconButton
import com.sofi.music.core.designsystem.components.GlassSurface
import com.sofi.music.core.designsystem.components.RatingStars
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.designsystem.theme.LocalPlayerBottomPadding
import com.sofi.music.core.ui.components.CoverImage

@Composable
fun AlbumDetailScreen(
    albumId: String,
    onBack: () -> Unit,
    onDownloadAlbum: () -> Unit = {},
    onDownloadSong: (String) -> Unit = {},
    viewModel: AlbumDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val songs by viewModel.songs.collectAsStateWithLifecycle()
    val bottomPadding = LocalPlayerBottomPadding.current

    Scaffold(
        modifier = Modifier.fillMaxSize(),
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack, size = 38)
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    state.album?.name ?: "",
                    style = MaterialTheme.typography.titleLarge,
                    color = LocalBaseThemeColors.current.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (state.album == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                return@Scaffold
            }

            val album = state.album ?: return@Scaffold

            // Cover with dynamic accent extraction from THIS album's artwork
            CoverImage(
                url = album.coverArtUrl,
                contentDescription = album.name,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .padding(horizontal = 48.dp)
                    .clip(RoundedCornerShape(24.dp)),
            )

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        album.name,
                        style = MaterialTheme.typography.headlineMedium,
                        color = LocalBaseThemeColors.current.textPrimary,
                    )
                    Text(
                        "${album.artist} · ${album.songCount} canciones · ${album.year ?: ""}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalBaseThemeColors.current.textSecondary,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        icon = Icons.Default.PlayArrow,
                        contentDescription = "Play all",
                        onClick = { viewModel.playAt(0) },
                        size = 52,
                        filled = true,
                    )
                }
                RatingStars(
                    rating = album.rating,
                    onRate = { viewModel.setAlbumRating(it) },
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            LazyColumn(
                contentPadding = PaddingValues(
                    start = 24.dp, end = 24.dp, top = 4.dp, bottom = bottomPadding + 24.dp,
                ),
            ) {
                itemsIndexed(songs, key = { _, s -> s.id }) { index, song ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.playAt(index) }
                            .padding(vertical = 10.dp),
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
                            )
                        }
                        GlassIconButton(
                            icon = if (song.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Fav",
                            onClick = { viewModel.toggleSongFavorite(song.id) },
                            size = 34,
                        )
                        GlassIconButton(
                            icon = Icons.Default.Download,
                            contentDescription = "Download song",
                            onClick = { onDownloadSong(song.id) },
                            size = 34,
                        )
                    }
                }
            }
        }
    }
}
