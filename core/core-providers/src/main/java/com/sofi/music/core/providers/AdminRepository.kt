package com.sofi.music.core.providers

import com.sofi.music.core.common.Result
import com.sofi.music.core.datastore.SettingsStore
import com.sofi.music.core.media.PlaybackController
import com.sofi.music.core.model.ProviderType
import com.sofi.music.provider.api.MusicFolder
import com.sofi.music.provider.api.MusicProvider
import com.sofi.music.provider.api.ScanStatus
import com.sofi.music.provider.api.ServerInfo
import com.sofi.music.provider.api.ShareInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Settings-facing view of the active server's administration API.
 *
 * Every capability degrades independently: an unsupported/denied endpoint
 * leaves its field empty and the UI hides the corresponding action. Nothing
 * here mutates the library; selecting a folder only changes what the next
 * [LibraryRepository.syncAll] downloads.
 */
@Singleton
class AdminRepository @Inject constructor(
    private val providerManager: ProviderManager,
    private val playbackController: PlaybackController,
    private val settings: SettingsStore,
    private val offlineMode: OfflineModeManager,
) {
    data class AdminState(
        val serverInfo: ServerInfo? = null,
        val scanStatus: ScanStatus? = null,
        val folders: List<MusicFolder> = emptyList(),
        val shares: List<ShareInfo> = emptyList(),
        val selectedFolderId: String? = null,
        val status: String? = null,
        val busy: Boolean = false,
    )

    private val _state = MutableStateFlow(AdminState())
    val state: StateFlow<AdminState> = _state.asStateFlow()

    /** Local provider has no admin API; prefer the first connected server. */
    private fun activeServer(): MusicProvider? =
        providerManager.providers.value.firstOrNull {
            it.provider.type != ProviderType.LOCAL
        }?.instance

    /** Load everything Settings shows. Errors are reported but not fatal. */
    suspend fun refresh() = withContext(Dispatchers.IO) {
        // No server calls while offline.
        if (offlineMode.isOfflineNow()) {
            _state.value = _state.value.copy(status = "Sin conexión")
            return@withContext
        }
        _state.value = _state.value.copy(busy = true, status = null)
        val instance = activeServer()
        if (instance == null) {
            _state.value = AdminState(status = "Sin servidor conectado")
            return@withContext
        }
        val info = fetch(instance.getServerInfo(), "server")
        // Admin-gated endpoint: don't even call it for non-admin accounts.
        val scan = if (info?.isAdmin == false) null else fetch(instance.getScanStatus(), "scan")
        val folders = fetch(instance.getMusicFolders(), "folders").orEmpty()
        val shares = fetch(instance.getShares(), "shares").orEmpty()
        val selected = settings.observeMusicFolderId().first()
        val lastError = _state.value.status
        _state.value = AdminState(
            serverInfo = info,
            scanStatus = scan,
            folders = folders,
            shares = shares,
            selectedFolderId = selected?.takeIf { id -> folders.any { it.id == id } },
            status = lastError ?: if (info == null) "No se pudo leer la información del servidor" else null,
            busy = false,
        )
    }

    suspend fun startScan() = withContext(Dispatchers.IO) {
        // No scan while offline.
        if (offlineMode.isOfflineNow()) {
            _state.value = _state.value.copy(status = "Sin conexión")
            return@withContext
        }
        val instance = activeServer() ?: return@withContext noServer()
        _state.value = _state.value.copy(busy = true, status = "Escaneando…")
        when (val result = instance.startScan()) {
            is Result.Success -> {
                val status = result.data
                _state.value = _state.value.copy(
                    scanStatus = status,
                    busy = false,
                    status = if (status.scanning) "Escaneo en curso" else "Escaneo solicitado",
                )
            }
            is Result.Error -> _state.value = _state.value.copy(
                busy = false,
                status = "No se pudo iniciar el escaneo: ${result.exception.message}",
            )
            else -> Unit
        }
    }

    /** Persist the library choice; it takes effect on the next library sync. */
    suspend fun selectFolder(folderId: String?) = withContext(Dispatchers.IO) {
        settings.setMusicFolderId(folderId)
        _state.value = _state.value.copy(
            selectedFolderId = folderId,
            status = if (folderId == null) {
                "Sincronizando todas las bibliotecas"
            } else {
                "Biblioteca seleccionada; se aplicará en la próxima sincronización"
            },
        )
    }

    /**
     * Create a public link for the song that is currently playing.
     * Returns the created share so callers can copy/share its URL.
     */
    suspend fun shareCurrentTrack(description: String?, expiresAtMillis: Long?): ShareInfo? =
        withContext(Dispatchers.IO) {
            val instance = activeServer() ?: run {
                noServer()
                return@withContext null
            }
            val songId = playbackController.nowPlaying.value?.trackId
            if (songId == null) {
                _state.value = _state.value.copy(status = "Reproduce una canción para compartir su enlace")
                return@withContext null
            }
            _state.value = _state.value.copy(busy = true, status = "Creando enlace…")
            when (val result = instance.createShare(listOf(songId), description, expiresAtMillis)) {
                is Result.Success -> {
                    _state.value = _state.value.copy(
                        shares = listOf(result.data) + _state.value.shares,
                        busy = false,
                        status = "Enlace público creado",
                    )
                    result.data
                }
                is Result.Error -> {
                    _state.value = _state.value.copy(
                        busy = false,
                        status = "No se pudo crear el enlace: ${result.exception.message}",
                    )
                    null
                }
                else -> null
            }
        }

    suspend fun deleteShare(shareId: String) = withContext(Dispatchers.IO) {
        val instance = activeServer() ?: return@withContext noServer()
        _state.value = _state.value.copy(busy = true)
        when (val result = instance.deleteShare(shareId)) {
            is Result.Success -> {
                _state.value = _state.value.copy(
                    shares = _state.value.shares.filterNot { it.id == shareId },
                    busy = false,
                    status = "Enlace revocado",
                )
            }
            is Result.Error -> _state.value = _state.value.copy(
                busy = false,
                status = "No se pudo revocar el enlace: ${result.exception.message}",
            )
            else -> Unit
        }
    }

    private fun noServer() {
        _state.value = _state.value.copy(status = "Sin servidor conectado")
    }

    private suspend fun <T> fetch(result: Result<T>, what: String): T? = when (result) {
        is Result.Success -> result.data
        is Result.Error -> {
            _state.value = _state.value.copy(status = "No se pudo leer $what: ${result.exception.message}")
            null
        }
        else -> null
    }
}
