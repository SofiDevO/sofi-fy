package com.sofi.music.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sofi.music.core.designsystem.components.GlassIconButton
import com.sofi.music.core.designsystem.components.SectionHeader
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalAdaptiveGutter
import com.sofi.music.core.designsystem.theme.LocalAdaptiveLayout
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.model.Album
import com.sofi.music.core.model.Artist
import com.sofi.music.core.model.DownloadStatus
import com.sofi.music.core.model.Genre
import com.sofi.music.core.model.HomeSectionStyle
import com.sofi.music.core.model.Playlist
import com.sofi.music.core.model.Song
import com.sofi.music.core.providers.DownloadRepository.DownloadInfo
import com.sofi.music.core.ui.components.DownloadBadge
import com.sofi.music.core.model.SmartPlaylist

// ---------------------------------------------------------------------------
// Header
// ---------------------------------------------------------------------------

@Composable
internal fun HomeHeader(
    greeting: String,
    userName: String?,
    offline: Boolean,
    onToggleOffline: () -> Unit,
    onSearch: () -> Unit,
) {
    val colors = LocalBaseThemeColors.current
    val compactHeader = LocalAdaptiveLayout.current.isCompactHeight
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = LocalAdaptiveGutter.current, vertical = if (compactHeader) 2.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                greeting,
                style = if (compactHeader) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
            )
            Text(
                userName?.take(18) ?: "there",
                style = if (compactHeader) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // Quick offline toggle (mirrors Settings → Conexión).
        GlassIconButton(
            icon = if (offline) Icons.Default.CloudOff else Icons.Default.Cloud,
            contentDescription = "Modo offline",
            onClick = onToggleOffline,
            size = 42,
            filled = offline,
        )
        Spacer(Modifier.width(8.dp))
        // Editor moved to Settings → "Página de inicio".
        GlassIconButton(
            icon = Icons.Default.Search,
            contentDescription = "Search",
            onClick = onSearch,
            size = 42,
        )
    }
}

// ---------------------------------------------------------------------------
// Sections
// ---------------------------------------------------------------------------

internal fun androidx.compose.foundation.lazy.LazyListScope.SectionAlbums(
    key: String,
    title: String,
    style: HomeSectionStyle,
    size: com.sofi.music.core.model.HomeSectionSize,
    albums: List<Album>,
    onAlbumClick: (String) -> Unit,
    onPlay: (String) -> Unit,
    onAlbumActions: (Album) -> Unit,
    onSeeAll: (() -> Unit)? = null,
    downloadedAlbumIds: Set<String> = emptySet(),
    adaptive: com.sofi.music.core.designsystem.theme.AdaptiveLayout = com.sofi.music.core.designsystem.theme.AdaptiveLayout.fromSize(360.dp, 800.dp),
) {
    // Hide empty sections completely (product decision).
    // Only show when there's data; user-enabled state is checked by the caller.
    if (albums.isEmpty()) return
    when (style) {
        HomeSectionStyle.BANNER -> {
            // First album as a wide banner, the rest as a carousel.
            sectionItem(key) { SectionHeader(title = title, onSeeAll = onSeeAll) }
            sectionItem(key = "$key-banner") {
                AlbumBanner(
                    album = albums.first(),
                    onClick = { onAlbumClick(albums.first().id) },
                    onPlay = { onPlay(albums.first().id) },
                )
            }
            val rest = albums.drop(1)
            if (rest.isNotEmpty()) {
                sectionItem(key = "$key-carousel") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = LocalAdaptiveGutter.current),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(rest, key = { it.id }) { album ->
                            AlbumCard(
                                album = album,
                                modifier = Modifier.width(size.cardWidthDp.dp),
                                onClick = { onAlbumClick(album.id) },
                                onPlay = { onPlay(album.id) },
                                onActions = { onAlbumActions(album) },
                                downloaded = album.id in downloadedAlbumIds,
                            )
                        }
                    }
                }
            }
        }

        HomeSectionStyle.CAROUSEL -> {
            sectionItem(key) { SectionHeader(title = title, onSeeAll = onSeeAll) }
            sectionItem(key = "$key-row") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = LocalAdaptiveGutter.current),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(albums, key = { it.id }) { album ->
                        AlbumCard(
                            album = album,
                            modifier = Modifier.width(size.cardWidthDp.dp),
                            onClick = { onAlbumClick(album.id) },
                            onPlay = { onPlay(album.id) },
                            onActions = { onAlbumActions(album) },
                            downloaded = album.id in downloadedAlbumIds,
                        )
                    }
                }
            }
        }

        HomeSectionStyle.GRID -> {
            sectionItem(key) { SectionHeader(title = title, onSeeAll = onSeeAll) }
            sectionItem(key = "$key-grid") {
                Column(
                    modifier = Modifier.padding(horizontal = LocalAdaptiveGutter.current),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    albums.take(6).chunked(adaptive.columnsFor(size.gridColumns)).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            row.forEach { album ->
                                AlbumCard(
                                    album = album,
                                    modifier = Modifier.weight(1f),
                                    onClick = { onAlbumClick(album.id) },
                                    onPlay = { onPlay(album.id) },
                                    onActions = { onAlbumActions(album) },
                                    downloaded = album.id in downloadedAlbumIds,
                                )
                            }
                            repeat(adaptive.columnsFor(size.gridColumns) - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }

        HomeSectionStyle.WIDE -> {
            sectionItem(key) { SectionHeader(title = title, onSeeAll = onSeeAll) }
            sectionItem(key = "$key-wide") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = LocalAdaptiveGutter.current),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(albums, key = { it.id }) { album ->
                        WideMediaCard(
                            title = album.name,
                            subtitle = album.artist,
                            coverUrl = album.coverArtUrl,
                            widthDp = (size.cardWidthDp * 1.7f).toInt().coerceAtMost(300),
                            onClick = { onAlbumClick(album.id) },
                            onPlay = { onPlay(album.id) },
                            onActions = { onAlbumActions(album) },
                        )
                    }
                }
            }
        }

        HomeSectionStyle.SPOTLIGHT, HomeSectionStyle.MINIMAL, HomeSectionStyle.ROUND, HomeSectionStyle.LIST -> {
            sectionItem(key) { SectionHeader(title = title, onSeeAll = onSeeAll) }
            albums.take(8).forEach { album ->
                sectionItem(key = "$key-${album.id}") {
                    AlbumRow(
                        album = album,
                        onClick = { onAlbumClick(album.id) },
                        onPlay = { onPlay(album.id) },
                        onActions = { onAlbumActions(album) },
                        coverSizeDp = size.rowCoverDp,
                        downloaded = album.id in downloadedAlbumIds,
                    )
                }
            }
        }
    }
}

internal fun androidx.compose.foundation.lazy.LazyListScope.SectionArtists(
    key: String,
    title: String,
    style: HomeSectionStyle,
    size: com.sofi.music.core.model.HomeSectionSize,
    artists: List<Artist>,
    onArtistClick: (String) -> Unit,
    onPlay: (String) -> Unit,
    onArtistActions: (Artist) -> Unit,
    adaptive: com.sofi.music.core.designsystem.theme.AdaptiveLayout = com.sofi.music.core.designsystem.theme.AdaptiveLayout.fromSize(360.dp, 800.dp),
) {
    // Hide empty sections completely.
    if (artists.isEmpty()) return
    sectionItem(key) { SectionHeader(title = title) }
    when (style) {
        HomeSectionStyle.ROUND -> sectionItem(key = "$key-round") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = LocalAdaptiveGutter.current),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                items(artists, key = { it.id }) { artist ->
                    ArtistCircleCard(
                        artist = artist,
                        onClick = { onArtistClick(artist.id) },
                        onPlay = { onPlay(artist.id) },
                        onActions = { onArtistActions(artist) },
                        bubbleSizeDp = size.circleDp,
                    )
                }
            }
        }

        HomeSectionStyle.CAROUSEL, HomeSectionStyle.WIDE -> sectionItem(key = "$key-wide") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = LocalAdaptiveGutter.current),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(artists, key = { it.id }) { artist ->
                    WideArtistCard(
                        artist = artist,
                        onClick = { onArtistClick(artist.id) },
                        onPlay = { onPlay(artist.id) },
                        onActions = { onArtistActions(artist) },
                    )
                }
            }
        }

        HomeSectionStyle.MINIMAL, HomeSectionStyle.SPOTLIGHT, HomeSectionStyle.LIST, HomeSectionStyle.BANNER, HomeSectionStyle.GRID -> artists.take(8).forEach { artist ->
            sectionItem(key = "$key-${artist.id}") {
                ArtistRow(
                    artist = artist,
                    onClick = { onArtistClick(artist.id) },
                    onPlay = { onPlay(artist.id) },
                    onActions = { onArtistActions(artist) },
                    coverSizeDp = size.rowCoverDp,
                )
            }
        }
    }
}

internal fun androidx.compose.foundation.lazy.LazyListScope.SectionSongs(
    key: String,
    title: String,
    style: HomeSectionStyle,
    size: com.sofi.music.core.model.HomeSectionSize,
    songs: List<Song>,
    onPlayAt: (Int) -> Unit,
    onAlbumClick: (String) -> Unit,
    onSongActions: (Song) -> Unit,
    visibleCount: Int = 5,
    onSeeMore: (() -> Unit)? = null,
    downloadStatuses: Map<String, DownloadStatus> = emptyMap(),
    downloadInfos: Map<String, com.sofi.music.core.providers.DownloadRepository.DownloadInfo> = emptyMap(),
    adaptive: com.sofi.music.core.designsystem.theme.AdaptiveLayout = com.sofi.music.core.designsystem.theme.AdaptiveLayout.fromSize(360.dp, 800.dp),
) {
    // Hide empty sections completely.
    if (songs.isEmpty()) return
    sectionItem(key) { SectionHeader(title = title) }
    if (style == HomeSectionStyle.WIDE) {
        sectionItem(key = "$key-wide") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = LocalAdaptiveGutter.current),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(songs.take(visibleCount), key = { it.id }) { song ->
                    WideMediaCard(
                        title = song.title,
                        subtitle = song.artist,
                        coverUrl = song.coverArtUrl,
                        widthDp = (size.cardWidthDp * 1.7f).toInt().coerceAtMost(300),
                        onClick = { onPlayAt(songs.indexOf(song)) },
                        onPlay = { onPlayAt(songs.indexOf(song)) },
                        onActions = { onSongActions(song) },
                    )
                }
            }
        }
    } else if (style == HomeSectionStyle.CAROUSEL) {
        sectionItem(key = "$key-row") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = LocalAdaptiveGutter.current),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(songs.take(visibleCount), key = { it.id }) { song ->
                    Box {
                        SongCard(
                            song = song,
                            onPlay = { onPlayAt(songs.indexOf(song)) },
                            onActions = { onSongActions(song) },
                            widthDp = size.cardWidthDp,
                        )
                        val info = downloadInfos[song.id]
                        DownloadBadge(
                            status = info?.status ?: downloadStatuses[song.id],
                            kind = info?.kind,
                            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                        )
                    }
                }
            }
        }
    } else {
        songs.take(visibleCount).forEach { song ->
            sectionItem(key = "$key-${song.id}") {
                val rowInfo = downloadInfos[song.id]
                SongRow(
                    song = song,
                    onPlay = { onPlayAt(songs.indexOf(song)) },
                    onActions = { onSongActions(song) },
                    coverSizeDp = size.rowCoverDp,
                    downloadStatus = rowInfo?.status ?: downloadStatuses[song.id],
                    downloadKind = rowInfo?.kind,
                )
            }
        }
        // Small "Ver más" legend that lazily reveals more rows inline.
        if (songs.size > visibleCount && onSeeMore != null) {
            sectionItem(key = "$key-more") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSeeMore() }
                        .padding(horizontal = LocalAdaptiveGutter.current, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = "Ver más",
                        style = MaterialTheme.typography.labelLarge,
                        color = LocalAccent.current,
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = LocalAccent.current,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

internal fun androidx.compose.foundation.lazy.LazyListScope.SectionPlaylists(
    key: String,
    title: String,
    style: HomeSectionStyle,
    size: com.sofi.music.core.model.HomeSectionSize,
    playlists: List<Playlist>,
    onPlaylistClick: (String) -> Unit,
    onPlay: (Playlist) -> Unit,
    onPlaylistActions: (Playlist) -> Unit,
    onSeeAll: (() -> Unit)? = null,
    adaptive: com.sofi.music.core.designsystem.theme.AdaptiveLayout = com.sofi.music.core.designsystem.theme.AdaptiveLayout.fromSize(360.dp, 800.dp),
) {
    // Hide empty sections completely.
    if (playlists.isEmpty()) return
    sectionItem(key) { SectionHeader(title = title, onSeeAll = onSeeAll) }
    when (style) {
        HomeSectionStyle.GRID -> sectionItem(key = "$key-grid") {
            Column(
                modifier = Modifier.padding(horizontal = LocalAdaptiveGutter.current),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                playlists.take(6).chunked(adaptive.columnsFor(size.gridColumns)).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        row.forEach { playlist ->
                            PlaylistCard(
                                playlist = playlist,
                                modifier = Modifier.weight(1f),
                                onClick = { onPlaylistClick(playlist.id) },
                                onPlay = { onPlay(playlist) },
                                onActions = { onPlaylistActions(playlist) },
                            )
                        }
                        repeat(adaptive.columnsFor(2) - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }

        HomeSectionStyle.LIST -> playlists.take(8).forEach { playlist ->
            sectionItem(key = "$key-${playlist.id}") {
                PlaylistRow(
                    playlist = playlist,
                    onClick = { onPlaylistClick(playlist.id) },
                    onPlay = { onPlay(playlist) },
                    onActions = { onPlaylistActions(playlist) },
                    coverSizeDp = size.rowCoverDp,
                )
            }
        }

        HomeSectionStyle.WIDE -> sectionItem(key = "$key-wide") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = LocalAdaptiveGutter.current),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(playlists, key = { it.id }) { playlist ->
                    WideMediaCard(
                        title = playlist.name,
                        subtitle = "${playlist.songCount} canciones",
                        coverUrl = playlist.coverArtUrl,
                        widthDp = (size.cardWidthDp * 1.7f).toInt().coerceAtMost(300),
                        onClick = { onPlaylistClick(playlist.id) },
                        onPlay = { onPlay(playlist) },
                        onActions = { onPlaylistActions(playlist) },
                    )
                }
            }
        }

        else -> sectionItem(key = "$key-row") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = LocalAdaptiveGutter.current),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(playlists, key = { it.id }) { playlist ->
                    PlaylistCard(
                        playlist = playlist,
                        modifier = Modifier.width(size.cardWidthDp.dp),
                        onClick = { onPlaylistClick(playlist.id) },
                        onPlay = { onPlay(playlist) },
                        onActions = { onPlaylistActions(playlist) },
                    )
                }
            }
        }
    }
}

internal fun androidx.compose.foundation.lazy.LazyListScope.SectionGenres(
    key: String,
    title: String,
    style: HomeSectionStyle,
    size: com.sofi.music.core.model.HomeSectionSize,
    genres: List<Genre>,
    onGenreClick: (Genre) -> Unit = {},
    adaptive: com.sofi.music.core.designsystem.theme.AdaptiveLayout = com.sofi.music.core.designsystem.theme.AdaptiveLayout.fromSize(360.dp, 800.dp),
) {
    // Hide empty sections completely.
    if (genres.isEmpty()) return
    sectionItem(key) { SectionHeader(title = title) }
    when (style) {
        HomeSectionStyle.GRID -> sectionItem(key = "$key-grid") {
            Column(
                modifier = Modifier.padding(horizontal = LocalAdaptiveGutter.current),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                genres.take(8).chunked(adaptive.columnsFor(size.gridColumns)).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { genre -> GenreTile(genre, Modifier.weight(1f), onGenreClick) }
                        repeat(adaptive.columnsFor(2) - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }

        HomeSectionStyle.CAROUSEL -> sectionItem(key = "$key-row") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = LocalAdaptiveGutter.current),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(genres, key = { it.name }) { genre ->
                    GenreTile(genre, Modifier.width(size.cardWidthDp.dp), onGenreClick)
                }
            }
        }

        else -> genres.take(8).forEach { genre ->
            sectionItem(key = "$key-${genre.name}") { GenreRow(genre, onGenreClick) }
        }
    }
}

/** "Add music +" card shown when no providers are configured. */
@Composable
internal fun AddMusicCard(
    onClick: () -> Unit,
) {
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(200.dp)
            .background(
                Color.White.copy(alpha = 0.06f),
                androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
            )
            .border(
                1.dp,
                Color.White.copy(alpha = 0.12f),
                androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(40.dp),
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Agregar música +",
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Conecta un servidor o tu biblioteca local para comenzar.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
                maxLines = 2,
            )
        }
    }
}


internal fun androidx.compose.foundation.lazy.LazyListScope.SectionRecommended(
    key: String,
    title: String,
    style: HomeSectionStyle,
    size: com.sofi.music.core.model.HomeSectionSize,
    songs: List<Song>,
    onPlayAt: (Int) -> Unit,
    onAlbumClick: (String) -> Unit,
    onSongActions: (Song) -> Unit,
    visibleCount: Int = 6,
    onSeeMore: (() -> Unit)? = null,
    onSeeAll: (() -> Unit)? = null,
    downloadStatuses: Map<String, DownloadStatus> = emptyMap(),
    downloadInfos: Map<String, DownloadInfo> = emptyMap(),
    adaptive: com.sofi.music.core.designsystem.theme.AdaptiveLayout = com.sofi.music.core.designsystem.theme.AdaptiveLayout.fromSize(360.dp, 800.dp),
) {
    // Hide when there is no listening history / no recommendations yet.
    if (songs.isEmpty()) return
    sectionItem(key) { SectionHeader(title = title, onSeeAll = onSeeAll) }
    when (style) {
        HomeSectionStyle.SPOTLIGHT -> sectionItem(key = "$key-spotlight") {
            RecommendedSpotlightCarousel(
                songs = songs.take(visibleCount),
                onPlayAt = onPlayAt,
                onSongActions = onSongActions,
            )
        }
        HomeSectionStyle.CAROUSEL -> sectionItem(key = "$key-carousel") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = LocalAdaptiveGutter.current),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(songs.take(visibleCount), key = { it.id }) { song ->
                    Box {
                        SongCard(
                            song = song,
                            onPlay = { onPlayAt(songs.indexOf(song)) },
                            onActions = { onSongActions(song) },
                            widthDp = size.cardWidthDp,
                        )
                        val info = downloadInfos[song.id]
                        DownloadBadge(
                            status = info?.status ?: downloadStatuses[song.id],
                            kind = info?.kind,
                            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                        )
                    }
                }
            }
        }
        HomeSectionStyle.WIDE -> sectionItem(key = "$key-wide") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = LocalAdaptiveGutter.current),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(songs.take(visibleCount), key = { it.id }) { song ->
                    WideMediaCard(
                        title = song.title,
                        subtitle = song.artist,
                        coverUrl = song.coverArtUrl,
                        widthDp = (size.cardWidthDp * 1.7f).toInt().coerceAtMost(300),
                        onClick = { onPlayAt(songs.indexOf(song)) },
                        onPlay = { onPlayAt(songs.indexOf(song)) },
                        onActions = { onSongActions(song) },
                    )
                }
            }
        }
        else -> {
            songs.take(visibleCount).forEach { song ->
                sectionItem(key = "$key-${song.id}") {
                    val rowInfo = downloadInfos[song.id]
                    SongRow(
                        song = song,
                        onPlay = { onPlayAt(songs.indexOf(song)) },
                        onActions = { onSongActions(song) },
                        coverSizeDp = size.rowCoverDp,
                        downloadStatus = rowInfo?.status ?: downloadStatuses[song.id],
                        downloadKind = rowInfo?.kind,
                    )
                }
            }
            if (songs.size > visibleCount && onSeeMore != null) {
                sectionItem(key = "$key-more") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSeeMore() }
                            .padding(horizontal = LocalAdaptiveGutter.current, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Text("Ver más", style = MaterialTheme.typography.labelLarge, color = LocalAccent.current)
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.Default.ExpandMore, null, tint = LocalAccent.current, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

internal fun androidx.compose.foundation.lazy.LazyListScope.SectionSmartPlaylists(
    key: String,
    title: String,
    style: HomeSectionStyle,
    playlists: List<SmartPlaylist>,
    onPlay: (SmartPlaylist) -> Unit,
    onActions: (SmartPlaylist) -> Unit,
    onSeeAll: (() -> Unit)? = null,
    adaptive: com.sofi.music.core.designsystem.theme.AdaptiveLayout = com.sofi.music.core.designsystem.theme.AdaptiveLayout.fromSize(360.dp, 800.dp),
) {
    if (playlists.isEmpty()) return
    sectionItem(key) { SectionHeader(title = title, onSeeAll = onSeeAll) }
    when (style) {
        HomeSectionStyle.MINIMAL, HomeSectionStyle.CAROUSEL -> sectionItem(key = "$key-row") {
            SmartPlaylistMiniCarousel(
                smartPlaylists = playlists,
                onPlay = onPlay,
                onActions = onActions,
            )
        }
        HomeSectionStyle.GRID -> sectionItem(key = "$key-grid") {
            Column(
                modifier = Modifier.padding(horizontal = LocalAdaptiveGutter.current),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                playlists.take(6).chunked(adaptive.columnsFor(2)).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { smart ->
                            Box(Modifier.weight(1f)) {
                                SmartPlaylistMiniCard(
                                    smart = smart,
                                    onClick = { onPlay(smart) },
                                    onActions = { onActions(smart) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        repeat(adaptive.columnsFor(2) - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        else -> playlists.take(8).forEach { smart ->
            sectionItem(key = "$key-${smart.id}") {
                SmartPlaylistHomeRow(smart = smart, onPlay = { onPlay(smart) }, onActions = { onActions(smart) })
            }
        }
    }
}
