package com.sofi.music.feature.home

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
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
import com.sofi.music.core.designsystem.components.GlassPresets
import com.sofi.music.core.designsystem.components.GlassIconButton
import com.sofi.music.core.designsystem.components.GlassSurface
import com.sofi.music.core.designsystem.components.SectionHeader
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.model.Album
import com.sofi.music.core.model.Song
import com.sofi.music.core.ui.components.CoverImage

@Composable
fun HomeScreen(
    onAlbumClick: (String) -> Unit,
    onSeeAllAlbums: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val recentlyAdded by viewModel.recentlyAdded.collectAsStateWithLifecycle()
    val topSongs by viewModel.topSongs.collectAsStateWithLifecycle()
    val recentlyPlayed by viewModel.recentlyPlayed.collectAsStateWithLifecycle()
    val featured by viewModel.featuredAlbum.collectAsStateWithLifecycle()
    val userName by viewModel.userName.collectAsStateWithLifecycle()
    val colors = LocalBaseThemeColors.current

    Scaffold(modifier = modifier) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 12.dp),
        ) {
            // ---- Greeting + avatar ----
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            viewModel.greeting,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                        )
                        Text(
                            userName?.take(16) ?: "there",
                            style = MaterialTheme.typography.headlineMedium,
                            color = colors.textPrimary,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        GlassIconButton(
                            icon = Icons.Default.Search,
                            contentDescription = "Search",
                            onClick = onSeeAllAlbums, // reuse: nav to library/search in Fase 3 wiring
                            size = 42,
                        )
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Default.Person,
                                null,
                                tint = colors.textSecondary,
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape),
                            )
                        }
                    }
                }
            }

            // ---- Featured card (hero) ----
            featured?.let { album ->
                item {
                    Spacer(modifier = Modifier.height(8.dp))
                    FeaturedAlbumCard(
                        album = album,
                        onClick = { onAlbumClick(album.id) },
                        onPlay = viewModel::playFeatured,
                    )
                }
            }

            // ---- Recently added ----
            if (recentlyAdded.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = "Recently added",
                        onSeeAll = onSeeAllAlbums,
                    )
                }
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(recentlyAdded, key = { it.id }) { album ->
                            Column(
                                modifier = Modifier
                                    .width(140.dp)
                                    .clickable { onAlbumClick(album.id) },
                            ) {
                                CoverImage(
                                    url = album.coverArtUrl,
                                    contentDescription = album.name,
                                    modifier = Modifier
                                        .size(140.dp)
                                        .clip(RoundedCornerShape(16.dp)),
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    album.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    album.artist,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            // ---- Top songs ----
            if (topSongs.isNotEmpty()) {
                item {
                    SectionHeader(title = "Top songs")
                }
                items(topSongs.take(6), key = { it.id }) { song ->
                    SongRow(song = song, onPlay = { viewModel.playTopAt(topSongs.indexOf(song)) })
                }
                if (recentlyPlayed.isNotEmpty()) {
                    item { SectionHeader(title = "Recently played") }
                    items(recentlyPlayed.take(6), key = { "rp-" + it.id }) { song ->
                        SongRow(song = song, onPlay = { viewModel.playRecentlyPlayedAt(recentlyPlayed.indexOf(song)) })
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(80.dp)) }
        }
    }
}

/**
 * Hero card like the approved mockups: big artwork, title,
 * overlay controls (play, favorite, download placeholder).
 */
@Composable
private fun FeaturedAlbumCard(
    album: Album,
    onClick: () -> Unit,
    onPlay: () -> Unit,
) {
    val colors = LocalBaseThemeColors.current
    GlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .aspectRatio(1.45f)
            .clickable(onClick = onClick),
    ) {
        CoverImage(
            url = album.coverArtUrl,
            contentDescription = album.name,
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(24.dp)),
        )
        // Bottom gradient scrim + info
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
                .align(Alignment.BottomStart)
                .padding(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "Today's pick",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary,
                )
                Text(
                    album.name,
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassIconButton(
                        icon = Icons.Default.PlayArrow,
                        contentDescription = "Play",
                        onClick = onPlay,
                        size = 46,
                        filled = true,
                    )
                    Text(
                        "${album.artist} · ${album.songCount} canciones",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun SongRow(song: Song, onPlay: () -> Unit) {
    val colors = LocalBaseThemeColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp)
            .clickable(onClick = onPlay),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverImage(
            url = song.coverArtUrl,
            contentDescription = null,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(10.dp)),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                song.title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${song.artist} · ${song.playCount} plays",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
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
