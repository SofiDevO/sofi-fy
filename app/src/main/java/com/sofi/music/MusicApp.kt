package com.sofi.music

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.sofi.music.feature.auth.AuthNavGraph
import com.sofi.music.ui.theme.MusicStreamingAppTheme

@Composable
fun MusicApp() {
    MusicStreamingAppTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            AuthNavGraph()
        }
    }
}
