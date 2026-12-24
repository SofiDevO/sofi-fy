package com.sofi.music.feature.playlists

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sofi.music.core.designsystem.theme.BaseThemeColors
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.model.Song

/**
 * Bottom-sheet song picker for adding songs to a playlist. Candidates come
 * from the library cache; songs already
 * in the playlist are filtered out. Selection → optimistic `addSongs` → sync.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongPickerSheet(
    playlistId: String,
    viewModel: PlaylistsViewModel,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val candidates by viewModel.candidates.collectAsStateWithLifecycle()
    val flow = remember(playlistId) { viewModel.playlist(playlistId) }
    val playlist by flow.collectAsStateWithLifecycle(null)
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    var selectedIds by remember(playlistId) { mutableStateOf(setOf<String>()) }

    // Match by merged copy ids so a song already in the playlist under
    // another provider's copy is not offered again.
    val existingIds: Set<String> = playlist?.songs?.flatMap { it.copyIds + it.id }?.toSet() ?: emptySet()
    val filtered = remember(candidates, existingIds) {
        candidates.filter { song -> (song.copyIds + song.id).none { it in existingIds } }
    }
    val listState = rememberLazyListState()

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surfaceBase,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.8f)
                .heightIn(max = 440.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Añadir canciones",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismissRequest) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Close",
                        tint = colors.textPrimary,
                    )
                }
            }

            Text(
                text = "Selecciona canciones de tu biblioteca",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
            )

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                itemsIndexed(filtered, key = { _, song -> song.id }) { _, song ->
                    SongPickerRow(
                        song = song,
                        selected = selectedIds.contains(song.id),
                        onToggle = { if (selectedIds.contains(song.id)) selectedIds = selectedIds - song.id else selectedIds += song.id },
                        colors = colors,
                        accent = accent,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDismissRequest) {
                    Text("Cancelar", color = colors.textSecondary)
                }
                Spacer(modifier = Modifier.weight(1f))
                TextButton(
                    onClick = {
                        viewModel.addToPlaylist(playlistId, selectedIds.toList())
                        onDismissRequest()
                    },
                ) {
                    Text("Añadir", color = accent)
                }
            }
        }
    }
}

@Composable
private fun SongPickerRow(
    song: Song,
    selected: Boolean,
    onToggle: () -> Unit,
    colors: BaseThemeColors,
    accent: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (selected) Icons.Default.Check else Icons.Default.Add,
            contentDescription = if (selected) "Selected" else "Select",
            tint = if (selected) accent else colors.textSecondary,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = song.artist,
                color = colors.textSecondary,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
