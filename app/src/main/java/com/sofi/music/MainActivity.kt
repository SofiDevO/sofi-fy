package com.sofi.music

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.sofi.music.core.datastore.SettingsStore
import com.sofi.music.core.designsystem.theme.BaseTheme
import com.sofi.music.core.designsystem.theme.GlassSettings
import com.sofi.music.core.designsystem.theme.SoFiTheme
import com.sofi.music.core.media.PlayerHolder
import com.sofi.music.core.ui.color.DynamicAccentState
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var accentState: DynamicAccentState

    @Inject
    lateinit var settingsStore: SettingsStore

    @Inject
    lateinit var playerHolder: PlayerHolder

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Cold-start session restore: enqueue last queue WITHOUT autoplay
        // (playback-position-persist-restore; RESTORE policy in loadMedia).
        lifecycleScope.launch { playerHolder.restoreIfIdle() }

        setContent {
            val accent by accentState.accent.collectAsStateWithLifecycle()
            val baseThemeName by settingsStore.observeBaseThemeName()
                .collectAsStateWithLifecycle(initialValue = "Midnight")

            val baseTheme = remember(baseThemeName) {
                runCatching { BaseTheme.valueOf(baseThemeName) }.getOrDefault(BaseTheme.Midnight)
            }
            // Fase 7 (UC-09): glass intensity + high contrast are user-level and
            // must be applied from the root theme, before any surface composes.
            val glassIntensity by settingsStore.observeGlassIntensity()
                .collectAsStateWithLifecycle(initialValue = SettingsStore.DEFAULT_GLASS_INTENSITY)
            val highContrast by settingsStore.observeHighContrast()
                .collectAsStateWithLifecycle(initialValue = false)

            SoFiTheme(
                baseTheme = baseTheme,
                accent = accent,
                glassSettings = GlassSettings(
                    intensity = glassIntensity,
                    highContrast = highContrast,
                ),
            ) {
                MusicApp(holder = playerHolder)
            }
        }
    }
}
