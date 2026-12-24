package com.sofi.music.feature.library

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sofi.music.core.common.formatDuration
import com.sofi.music.core.designsystem.components.EqualizerBars
import com.sofi.music.core.designsystem.components.GlassPresets
import com.sofi.music.core.designsystem.components.GlassSurface
import com.sofi.music.core.designsystem.theme.FavoriteRed
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalAdaptiveGutter
import com.sofi.music.core.designsystem.theme.LocalAdaptiveLayout
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.model.Album
import com.sofi.music.core.model.Artist
import com.sofi.music.core.model.DownloadStatus
import com.sofi.music.core.model.GridSize
import com.sofi.music.core.model.Song
import com.sofi.music.core.ui.components.CoverImage
import com.sofi.music.core.ui.components.DownloadBadge
import kotlinx.coroutines.launch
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
    val adaptive = LocalAdaptiveLayout.current
    val compact = adaptive.isCompactHeight
    val columns = adaptive.columnsFor(2) + if (compact) 1 else 0
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        contentPadding = PaddingValues(start = LocalAdaptiveGutter.current, end = LocalAdaptiveGutter.current, top = if (compact) 6.dp else 16.dp, bottom = bottomPadding + 24.dp),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 16.dp),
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
        contentPadding = PaddingValues(start = LocalAdaptiveGutter.current, end = LocalAdaptiveGutter.current, top = 16.dp, bottom = bottomPadding + 24.dp),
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
        contentPadding = PaddingValues(start = LocalAdaptiveGutter.current, end = LocalAdaptiveGutter.current, top = 16.dp, bottom = bottomPadding + 24.dp),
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
    downloadStatuses: Map<String, DownloadStatus> = emptyMap(),
    downloadInfos: Map<String, com.sofi.music.core.providers.DownloadRepository.DownloadInfo> = emptyMap(),
) {
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // Letter → first list index. Built from the same normalized key that
    // sorts the list, so a jump always lands on the section start.
    val buckets = remember(songs) {
        buildMap<Char, Int> {
            songs.forEachIndexed { index, song ->
                getOrPut(indexBucket(song.title)) { index }
            }
        }
    }
    val letters = remember(buckets) {
        ('A'..'Z').filter { it in buckets } + if ('#' in buckets) listOf('#') else emptyList()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 28.dp,
                top = 8.dp,
                bottom = bottomPadding + 24.dp,
            ),
        ) {
            itemsIndexed(songs, key = { _, s -> s.id }) { index, song ->
                // Home-style row: cover, title/artist, duration, badge and menu.
                val isCurrent = song.id == nowPlayingTrackId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .combinedClickable(
                            onClick = { onPlayAt(index) },
                            onLongClick = { onActions(song) },
                        )
                        .padding(vertical = 6.dp),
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
                    Column(Modifier.weight(1f)) {
                        Text(
                            song.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (isCurrent) accent else colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (isCurrent) {
                                EqualizerBars(barCount = 3, color = accent, maxHeight = 10.dp)
                                Spacer(modifier = Modifier.width(5.dp))
                            }
                            Text(
                                song.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isCurrent) accent else colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Text(
                        formatDuration(song.duration),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    val info = downloadInfos[song.id]
                    DownloadBadge(
                        status = info?.status ?: downloadStatuses[song.id],
                        kind = info?.kind,
                    )
                    IconButton(onClick = { onActions(song) }) {
                        Icon(Icons.Default.MoreVert, "Más acciones", tint = colors.textSecondary)
                    }
                }
            }
        }

        if (letters.size > 1) {
            AlphabetIndex(
                letters = letters,
                onLetterSelected = { letter ->
                    buckets[letter]?.let { index ->
                        scope.launch { listState.scrollToItem(index) }
                    }
                },
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 2.dp),
            )
        }
    }
}

/**
 * First index letter of a title. Skips leading symbols/quotes so
 * "(Fuck a) Silver Lining" indexes as F, folds accents (Á → A) and sends
 * digits / non-letters to the "#" bucket.
 */
internal fun indexBucket(title: String): Char {
    val first = title.trim().firstOrNull { it.isLetterOrDigit() } ?: return '#'
    if (!first.isLetter()) return '#'
    return normalizeLetter(first)
}

/** Sorting key that matches [indexBucket] (leading symbols stripped). */
internal fun indexSortKey(title: String): String {
    val trimmed = title.trim()
    val stripped = trimmed.dropWhile { !it.isLetterOrDigit() }
    return stripped.ifEmpty { trimmed }.lowercase()
}

private fun normalizeLetter(c: Char): Char = when (c.uppercaseChar()) {
    'Á', 'À', 'Ä', 'Â', 'Ã' -> 'A'
    'É', 'È', 'Ë', 'Ê' -> 'E'
    'Í', 'Ì', 'Ï', 'Î' -> 'I'
    'Ó', 'Ò', 'Ö', 'Ô', 'Õ' -> 'O'
    'Ú', 'Ù', 'Ü', 'Û' -> 'U'
    'Ñ' -> 'N'
    'Ç' -> 'C'
    else -> c.uppercaseChar()
}

/** Vertical A-Z strip on the right edge; tap or scrub to jump. */
@Composable
private fun AlphabetIndex(
    letters: List<Char>,
    onLetterSelected: (Char) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    var active by remember { mutableStateOf<Char?>(null) }
    Box(
        modifier = modifier
            .width(24.dp)
            .fillMaxHeight()
            .pointerInput(letters) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    fun pick(y: Float): Char {
                        val slot = (y / size.height * letters.size).toInt()
                        return letters[slot.coerceIn(letters.indices)]
                    }
                    var letter = pick(down.position.y)
                    active = letter
                    onLetterSelected(letter)
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (!change.pressed) break
                        val next = pick(change.position.y)
                        if (next != letter) {
                            letter = next
                            active = next
                            onLetterSelected(next)
                        }
                        change.consume()
                    }
                    active = null
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(verticalArrangement = Arrangement.Center) {
            letters.forEach { letter ->
                Text(
                    text = letter.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    color = if (active == letter) accent else colors.textSecondary,
                    modifier = Modifier.padding(vertical = 1.dp),
                )
            }
        }
    }
}

@Composable
internal fun GenreList(genres: List<com.sofi.music.core.model.Genre>, bottomPadding: Dp, onGenreClick: (com.sofi.music.core.model.Genre) -> Unit = {}) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 140.dp),
        contentPadding = PaddingValues(start = LocalAdaptiveGutter.current, end = LocalAdaptiveGutter.current, top = 16.dp, bottom = bottomPadding + 24.dp),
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
            modifier = Modifier.fillMaxSize().padding(horizontal = LocalAdaptiveGutter.current),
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
