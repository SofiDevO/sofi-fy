package com.sofi.music

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sofi.music.core.datastore.SettingsStore
import com.sofi.music.core.designsystem.theme.BaseTheme
import com.sofi.music.core.designsystem.theme.SoFiTheme
import com.sofi.music.core.ui.color.DynamicAccentState
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var accentState: DynamicAccentState

    @Inject
    lateinit var settingsStore: SettingsStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val accent by accentState.accent.collectAsStateWithLifecycle()
            val baseThemeName by settingsStore.observeBaseThemeName()
                .collectAsStateWithLifecycle(initialValue = "Midnight")

            val baseTheme = remember(baseThemeName) {
                runCatching { BaseTheme.valueOf(baseThemeName) }.getOrDefault(BaseTheme.Midnight)
            }

            SoFiTheme(
                baseTheme = baseTheme,
                accent = accent,
            ) {
                MusicApp()
            }
        }
    }
}
