package com.sofi.music.feature.lyrics

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors

/**
 * Lyrics panel for the now-playing screen (UC-07 / Fase 6).
 *
 * - Sync source of truth: the playback [position] flow — the same one the seek
 *   logic derives scrubs from — so the highlighted line follows playback
 *   without wall-clock math.
 * - Auto-scrolls to the current line while playing; tapping a line seeks.
 * - Plain text fallback when the provider returned unsynced lyrics.
 */
@Composable
fun LyricsScreen(
    viewModel: LyricsViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    val lyricsState by viewModel.lyrics.collectAsStateWithLifecycle()
    val positionState by viewModel.position.collectAsStateWithLifecycle()
    val lyrics = lyricsState
    val position = positionState
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    val listState = rememberLazyListState()

    val lines: List<Pair<Long, String>> = remember(lyrics) {
        val current = lyrics ?: return@remember emptyList<Pair<Long, String>>()
        val synced = current.syncedLines
        if (synced != null) {
            synced.map { it.timestamp to it.text }
        } else {
            current.text.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .map { 0L to it }
                .toList()
        }
    }

    val currentIndex = remember(lyrics, position) { viewModel.currentLineIndex(position, lyrics) }

    LaunchedEffect(currentIndex) {
        if (currentIndex >= 0) {
            listState.animateScrollToItem(currentIndex)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        when {
            lyrics == null -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = accent)
            }

            lyrics.text.isBlank() && lyrics.syncedLines.isNullOrEmpty() -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "No se encontraron letras para esta canción.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
            }

            lines.isEmpty() -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Esta canción no tiene letras disponibles.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
            }

            else -> LyricsList(
                lines = lines,
                currentIndex = currentIndex,
                accent = accent,
                textPrimary = colors.textPrimary,
                onSeekTo = viewModel::seekTo,
                listState = listState,
            )
        }
    }
}

@Composable
private fun LyricsList(
    lines: List<Pair<Long, String>>,
    currentIndex: Int,
    accent: Color,
    textPrimary: Color,
    onSeekTo: (Long) -> Unit,
    listState: LazyListState,
) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        itemsIndexed(lines) { index, (timestamp, text) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSeekTo(timestamp) }
                    .padding(
                        horizontal = 20.dp,
                        vertical = 12.dp,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = FontFamily.Serif,
                        fontSize = 16.sp,
                    ),
                    color = if (index == currentIndex) accent else textPrimary,
                )
            }
        }
    }
}
