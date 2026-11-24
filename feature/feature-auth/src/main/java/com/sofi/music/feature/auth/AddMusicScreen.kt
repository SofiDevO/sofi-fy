package com.sofi.music.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.sofi.music.core.model.ProviderType

/**
 * P0-8 · First-run experience.
 *
 * The very first screen when the app is installed and opened: an empty Home with
 * an "Add music +" button that opens this sheet. From here the user can add a
 * Subsonic (Navidrome), Jellyfin or Local server — or go straight to Home with
 * no servers configured.
 */
@Composable
fun AddMusicScreen(
    onAddServer: (ProviderType) -> Unit,
    onSkip: () -> Unit,
    viewModel: AuthViewModel = hiltViewModel(),
) {
    val colors = MaterialTheme.colorScheme
    val accent = MaterialTheme.colorScheme.primary

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // ---- Header ----
            Text(
                text = "sofi-fy",
                style = MaterialTheme.typography.displayLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 40.sp,
                ),
                color = accent,
            )
            Text(
                text = "Add your music",
                style = MaterialTheme.typography.headlineMedium,
                color = colors.onSurface,
            )
            Text(
                text = "Connect a server or your local library to get started.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(16.dp))

            // ---- Server cards ----
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AddServerCard(
                    icon = Icons.Default.Album,
                    label = "Navidrome / Subsonic",
                    subtitle = "Your self-hosted music server",
                    accent = Color(0xFFFF6B00),
                    onClick = { onAddServer(ProviderType.NAVIDROME) },
                )
                AddServerCard(
                    icon = Icons.Default.Palette,
                    label = "Jellyfin",
                    subtitle = "Your Jellyfin media server",
                    accent = Color(0xFF00AEEF),
                    onClick = { onAddServer(ProviderType.JELLYFIN) },
                )
                AddServerCard(
                    icon = Icons.Default.LibraryMusic,
                    label = "Local library",
                    subtitle = "Music stored on this device",
                    accent = Color(0xFF8B5CF6),
                    onClick = { onAddServer(ProviderType.LOCAL) },
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            // ---- Skip button ----
            Button(
                onClick = onSkip,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.Transparent,
                    contentColor = colors.onSurfaceVariant,
                ),
            ) {
                Text(
                    text = "I'll do it later",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

/** One "add server" card with icon, label and accent color. */
@Composable
private fun AddServerCard(
    icon: ImageVector,
    label: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(112.dp)
            .background(
                Color.White.copy(alpha = 0.06f),
                RoundedCornerShape(20.dp),
            )
            .border(
                1.dp,
                Color.White.copy(alpha = 0.12f),
                RoundedCornerShape(20.dp),
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(accent.copy(alpha = 0.15f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                    maxLines = 1,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}
