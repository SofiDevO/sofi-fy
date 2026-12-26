package com.sofi.music.core.ui.jam

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.sofi.music.core.designsystem.components.SheetAction
import kotlinx.coroutines.flow.StateFlow

/**
 * Bridge from song action menus to an active LAN Jam guest session.
 * Implemented by feature-jam and provided by the app shell so every
 * feature module can offer "Agregar a Jam" without depending on Jam.
 */
interface JamGuestActions {
    /** True while this device is a connected guest allowed to add tracks. */
    val canAddToJam: StateFlow<Boolean>

    /**
     * Sends the Navidrome track to the host so it lands in the shared queue.
     * [providerId] is the registered provider when known (Song menus), used
     * to reject tracks from another Navidrome server before sending.
     */
    fun addToJam(trackId: String, providerId: String? = null)
}

val LocalJamGuestActions = staticCompositionLocalOf<JamGuestActions?> { null }

/**
 * Returns the "Agregar a Jam" sheet row while this device is a connected
 * guest with permission to add tracks; null otherwise.
 */
@Composable
fun rememberJamAddAction(trackId: String, providerId: String? = null): SheetAction? {
    val guest = LocalJamGuestActions.current ?: return null
    val canAdd by guest.canAddToJam.collectAsState()
    if (!canAdd) return null
    return SheetAction(
        label = "Agregar a Jam",
        icon = Icons.Default.Groups,
        onClick = { guest.addToJam(trackId, providerId) },
    )
}
