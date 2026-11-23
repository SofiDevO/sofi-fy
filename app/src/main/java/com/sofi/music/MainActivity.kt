package com.sofi.music

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.sofi.music.core.datastore.SettingsStore
import com.sofi.music.core.designsystem.theme.AuroraBackground
import com.sofi.music.core.designsystem.theme.BaseTheme
import com.sofi.music.core.designsystem.theme.GlassSettings
import com.sofi.music.core.designsystem.theme.LocalAccent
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

    private val appViewModel: AppViewModel by viewModels()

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
            // Custom base color (Fase 7): only applied while BaseTheme.Custom is active.
            val customBaseColor by settingsStore.observeCustomBaseColor()
                .collectAsStateWithLifecycle(initialValue = SettingsStore.DEFAULT_CUSTOM_BASE_COLOR)

            // Cold start: never flash the auth form when a provider was restored.
            val startState by appViewModel.startState.collectAsStateWithLifecycle()

            SoFiTheme(
                baseTheme = baseTheme,
                customBaseColor = if (baseTheme == BaseTheme.Custom) Color(customBaseColor.toInt()) else null,
                accent = accent,
                glassSettings = GlassSettings(
                    intensity = glassIntensity,
                    highContrast = highContrast,
                ),
            ) {
                when (startState) {
                    AppStartState.LOADING -> SplashScreen()
                    else -> MusicApp(
                        holder = playerHolder,
                        authenticated = startState == AppStartState.READY,
                    )
                }
            }
        }
    }
}

@Composable
private fun SplashScreen() {
    AuroraBackground {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = LocalAccent.current)
        }
    }
}
