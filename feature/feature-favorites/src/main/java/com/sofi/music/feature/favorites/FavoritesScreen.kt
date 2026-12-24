package com.sofi.music.feature.favorites

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sofi.music.core.designsystem.components.GlassChip
import com.sofi.music.core.designsystem.components.GlassIconButton
import com.sofi.music.core.designsystem.components.GlassSurface
import com.sofi.music.core.designsystem.theme.FavoriteRed
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.designsystem.theme.LocalAdaptiveGutter
import com.sofi.music.core.designsystem.theme.LocalAdaptiveLayout
import com.sofi.music.core.designsystem.theme.LocalPlayerBottomPadding
import com.sofi.music.core.ui.components.CoverImage

private enum class FavoriteTab { SONGS, ALBUMS, ARTISTS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesScreen(
    onBack: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: FavoritesViewModel = hiltViewModel(),
) {
    val songs by viewModel.songs.collectAsStateWithLifecycle()
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val artists by viewModel.artists.collectAsStateWithLifecycle()
    val colors = LocalBaseThemeColors.current
    val bottomPadding = LocalPlayerBottomPadding.current
    var tab by remember { mutableIntStateOf(FavoriteTab.SONGS.ordinal) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Favorite,
                            contentDescription = null,
                            tint = FavoriteRed,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Favorites", color = colors.textPrimary)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = colors.textPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = LocalAdaptiveGutter.current),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FavoriteTab.entries.forEach { entry ->
                    GlassChip(
                        label = entry.name.lowercase().replaceFirstChar { it.uppercase() },
                        selected = tab == entry.ordinal,
                        onClick = { tab = entry.ordinal },
                    )
                }
            }
            Spacer(Modifier.size(8.dp))
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = bottomPadding + 24.dp),
            ) {
                when (tab) {
                    FavoriteTab.SONGS.ordinal -> {
                        item {
                            GlassIconButton(
                                icon = Icons.Default.PlayArrow,
                                contentDescription = "Play favorites",
                                onClick = { viewModel.playSongs() },
                                filled = true,
                            )
                        }
                        itemsIndexed(songs, key = { _, song -> song.id }) { index, song ->
                            GlassSurface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.playSongs(index) },
                            ) {
                                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    CoverImage(
                                        song.coverArtUrl,
                                        song.title,
                                        modifier = Modifier.size(48.dp),
                                        cornerRadius = 10,
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(song.title, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(song.artist, color = colors.textSecondary, style = MaterialTheme.typography.bodySmall)
                                    }
                                    IconButton(onClick = { viewModel.toggleSong(song) }) {
                                        Icon(Icons.Default.Favorite, "Remove from favorites", tint = FavoriteRed)
                                    }
                                }
                            }
                        }
                    }
                    FavoriteTab.ALBUMS.ordinal -> itemsIndexed(albums, key = { _, album -> album.id }) { _, album ->
                        GlassSurface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenAlbum(album.id) },
                        ) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                CoverImage(album.coverArtUrl, album.name, modifier = Modifier.size(56.dp), cornerRadius = 12)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(album.name, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(album.artist, color = colors.textSecondary, style = MaterialTheme.typography.bodySmall)
                                }
                                IconButton(onClick = { viewModel.toggleAlbum(album) }) {
                                    Icon(Icons.Default.Favorite, "Remove from favorites", tint = FavoriteRed)
                                }
                            }
                        }
                    }
                    else -> itemsIndexed(artists, key = { _, artist -> artist.id }) { _, artist ->
                        GlassSurface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenArtist(artist.id) },
                        ) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                CoverImage(artist.coverArtUrl, artist.name, modifier = Modifier.size(56.dp), cornerRadius = 12)
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    artist.name,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(onClick = { viewModel.toggleArtist(artist) }) {
                                    Icon(Icons.Default.Favorite, "Remove from favorites", tint = FavoriteRed)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
