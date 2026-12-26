package com.sofi.music

import android.content.Intent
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.sofi.music.core.datastore.SettingsStore
import com.sofi.music.core.designsystem.theme.AuroraBackground
import com.sofi.music.core.designsystem.theme.BaseTheme
import com.sofi.music.core.designsystem.theme.ProvideAdaptiveLayout
import com.sofi.music.core.designsystem.theme.GlassSettings
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.SoFiTheme
import com.sofi.music.core.media.PlayerHolder
import com.sofi.music.core.ui.color.DynamicAccentState
import com.sofi.music.core.ui.jam.JamGuestActions
import com.sofi.music.update.AppUpdateHost
import com.sofi.music.update.AppUpdateManager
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

    @Inject
    lateinit var appUpdateManager: AppUpdateManager

    @Inject
    lateinit var jamGuestActions: JamGuestActions

    private val appViewModel: AppViewModel by viewModels()
    private var openPlayerRequested by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        openPlayerRequested = intent?.getBooleanExtra(EXTRA_OPEN_PLAYER, false) == true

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
            // Ronda 2 / decisión de producto: the glass strength is FIXED and no
            // longer user-configurable; only high contrast stays adjustable.
            val highContrast by settingsStore.observeHighContrast()
                .collectAsStateWithLifecycle(initialValue = false)
            // Custom base color: only applied while BaseTheme.Custom is active.
            val customBaseColor by settingsStore.observeCustomBaseColor()
                .collectAsStateWithLifecycle(initialValue = SettingsStore.DEFAULT_CUSTOM_BASE_COLOR)
            // Global animations switch.
            val animationsEnabled by settingsStore.observeAnimationsEnabled()
                .collectAsStateWithLifecycle(initialValue = true)

            // Cold start: never flash the auth form when a provider was restored.
            val startState by appViewModel.startState.collectAsStateWithLifecycle()
            val jamAvailable by appViewModel.jamAvailable.collectAsStateWithLifecycle()

            ProvideAdaptiveLayout {
                SoFiTheme(
                    baseTheme = baseTheme,
                    customBaseColor = if (baseTheme == BaseTheme.Custom) Color(customBaseColor.toInt()) else null,
                    accent = accent,
                    glassSettings = GlassSettings(highContrast = highContrast),
                    animationsEnabled = animationsEnabled,
                ) {
                    when (startState) {
                        AppStartState.LOADING -> SplashScreen()
                        else -> MusicApp(
                            holder = playerHolder,
                            authenticated = startState == AppStartState.READY,
                            openPlayerOnStart = openPlayerRequested,
                            onOpenPlayerConsumed = { openPlayerRequested = false },
                            jamAvailable = jamAvailable,
                            jamGuestActions = jamGuestActions,
                        )
                    }
                    // Comprobación de actualizaciones al abrir la app: si el
                    // manifiesto público declara una versión mayor, ofrece el APK.
                    AppUpdateHost(manager = appUpdateManager)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_PLAYER, false)) {
            openPlayerRequested = true
        }
    }

    companion object {
        const val EXTRA_OPEN_PLAYER = "com.sofi.music.extra.OPEN_PLAYER"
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
