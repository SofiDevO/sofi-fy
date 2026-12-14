package com.sofi.music.feature.share

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sofi.music.core.designsystem.components.GlassChip
import com.sofi.music.core.designsystem.components.GlassSurface
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.model.PlayableTrack
import com.sofi.music.core.ui.components.CoverImage

/**
 * Share sheet content (UC-08 / Fase 6): lets the user pick the text format,
 * previews what will be sent, and fires the system chooser.
 */
@Composable
fun ShareSheet(
    viewModel: ShareViewModel = hiltViewModel(),
    track: PlayableTrack,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val format by viewModel.shareTextFormat.collectAsStateWithLifecycle()
    val shareState by viewModel.state.collectAsStateWithLifecycle()
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    val previewText = remember(track, format) { viewModel.previewText(track, format) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(320.dp)
            .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 8.dp),
    ) {
        Text(
            text = "Compartir",
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
        )
        shareState.error?.let { error ->
            Text(
                text = error,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Spacer(modifier = Modifier.height(12.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ShareTextFormat.entries.forEach { entry ->
                GlassChip(
                    label = entry.label,
                    selected = format == entry,
                    onClick = { viewModel.setShareTextFormat(entry) },
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        GlassSurface(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = androidx.compose.ui.Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CoverImage(
                    url = track.coverArtUrl,
                    contentDescription = track.title,
                    modifier = Modifier.size(56.dp),
                    cornerRadius = 12,
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = previewText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary,
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onDismissRequest) {
                Text("Cancelar", color = colors.textSecondary)
            }
            Spacer(modifier = Modifier.weight(1f))
            TextButton(
                enabled = !shareState.isSharing,
                onClick = {
                    viewModel.share(track) { shared -> if (shared) onDismissRequest() }
                },
            ) {
                if (shareState.isSharing) {
                    CircularProgressIndicator(Modifier.size(18.dp), color = accent, strokeWidth = 2.dp)
                } else {
                    Text("Compartir", color = accent)
                }
            }
        }
    }
}
