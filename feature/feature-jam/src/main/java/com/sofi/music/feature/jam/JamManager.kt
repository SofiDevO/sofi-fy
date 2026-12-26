package com.sofi.music.feature.jam

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.util.Log
import android.widget.Toast
import com.sofi.music.core.common.Result as CoreResult
import com.sofi.music.core.media.JamRuntime
import com.sofi.music.core.media.MusicPlaybackService
import com.sofi.music.core.media.PlaybackController
import com.sofi.music.core.model.PlayableTrack
import com.sofi.music.core.model.PlaybackSource
import com.sofi.music.core.model.ProviderIds
import com.sofi.music.core.model.ProviderType
import com.sofi.music.core.model.toPlayable
import com.sofi.music.core.providers.LibraryRepository
import com.sofi.music.core.providers.ProviderManager
import com.sofi.music.core.ui.jam.JamGuestActions
import com.sofi.music.feature.jam.protocol.ActionResult
import com.sofi.music.feature.jam.protocol.AddTrack
import com.sofi.music.feature.jam.protocol.HOST_GUEST_ID
import com.sofi.music.feature.jam.protocol.JAM_PROTOCOL_VERSION
import com.sofi.music.feature.jam.protocol.JAM_PROVIDER_TYPE
import com.sofi.music.feature.jam.protocol.JamMessage
import com.sofi.music.feature.jam.protocol.JamPermissionsDto
import com.sofi.music.feature.jam.protocol.JamParticipantDto
import com.sofi.music.feature.jam.protocol.JamNowPlayingDto
import com.sofi.music.feature.jam.protocol.JamQueueEntryDto
import com.sofi.music.feature.jam.protocol.JamSnapshotDto
import com.sofi.music.feature.jam.protocol.JamTrackRef
import com.sofi.music.feature.jam.protocol.JamWire
import com.sofi.music.feature.jam.protocol.JoinAccepted
import com.sofi.music.feature.jam.protocol.JoinPending
import com.sofi.music.feature.jam.protocol.JoinRejected
import com.sofi.music.feature.jam.protocol.JoinRequest
import com.sofi.music.feature.jam.protocol.Kicked
import com.sofi.music.feature.jam.protocol.LeaveJam
import com.sofi.music.feature.jam.protocol.ResumeRequest
import com.sofi.music.feature.jam.protocol.SessionEnded
import com.sofi.music.feature.jam.protocol.SnapshotMessage
import com.sofi.music.feature.jam.protocol.VoteSkip
import com.sofi.music.provider.api.MusicProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.URI
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.ceil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.java_websocket.WebSocket
import org.java_websocket.framing.CloseFrame

/**
 * LAN Jam engine: authoritative host state machine + lightweight guest
 * client + NSD discovery + foreground-service lifecycle integration.
 *
 * All mutable state is confined to the main dispatcher. WebSocket/NSD
 * callbacks enqueue events into [events], processed sequentially.
 */
@Singleton
class JamManager @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val providerManager: ProviderManager,
    private val libraryRepository: LibraryRepository,
    private val playback: PlaybackController,
) : JamRuntime, JamGuestActions {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val events = Channel<JamEvent>(Channel.UNLIMITED)
    private val secureRandom = SecureRandom()
    private val hostBroadcastMutex = Mutex()

    private val _state = MutableStateFlow(JamUiState())
    val state: StateFlow<JamUiState> = _state.asStateFlow()

    /** Request ids started from song long-press menus (global Toast feedback). */
    private val menuResultToasts = mutableSetOf<Int>()

    override val canAddToJam: StateFlow<Boolean> = state
        .map { it.mode == JamMode.GUEST_CONNECTED && it.permissions.allowGuestAdd }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.Eagerly, false)

    private var discoveryFingerprint: String? = null

    private val nsd = JamNsd(
        context = appContext,
        onHostsChanged = { hosts ->
            val fp = discoveryFingerprint
            val filtered = hosts.filter { it.fingerprint == fp }
            _state.update { it.copy(discoveredHosts = filtered) }
        },
        onDiscoveryError = { message ->
            _state.update { it.copy(message = message) }
        },
    )

    // ---------- host state ----------

    private var hostServer: JamHostServer? = null
    private var hostProviderId: String? = null
    private var hostProvider: MusicProvider? = null
    private var hostFingerprint: String? = null
    private var hostName: String = ""
    private var hostPin: String = ""
    private var hostAddress: String? = null
    private var hostPort: Int = 0
    private var hostRevision: Long = 0L
    private var hostClosing = false
    private var hostPermissions = JamPermissionsDto()
    private var hostTickerJob: Job? = null
    private var lastCurrentEntryId: String? = null

    private val hostConnections = mutableMapOf<WebSocket, HostConn>()
    private val pendingGuests = LinkedHashMap<String, PendingGuest>()
    private val participants = LinkedHashMap<String, Participant>()
    private val votesByGuest = mutableMapOf<String, String>()
    private val rateLimits = mutableMapOf<String, MutableList<Long>>()
    private val pinFailures = mutableMapOf<String, PinFailure>()
    private val addedByByTrackId = mutableMapOf<String, AddedBy>()
    private val trackOwnerCache = mutableMapOf<String, String>()

    // ---------- guest state ----------

    private var guestClient: JamGuestClient? = null
    private var guestProviderId: String? = null
    private var guestProvider: MusicProvider? = null
    private var guestFingerprint: String? = null
    private var guestHostName: String = ""
    private var guestHostAddress: String = ""
    private var guestHostPort: Int = 0
    private var guestPin: String = ""
    private var guestDisplayName: String = ""
    private var guestId: String? = null
    private var guestToken: String? = null
    private val guestRequestIds = AtomicInteger(1)
    private var guestExperimentalStarted = false
    private val guestResolvedTracks = mutableMapOf<String, PlayableTrack>()

    // ---------- system resources ----------

    private var wifiLock: WifiManager.WifiLock? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    private val connectivityManager: ConnectivityManager?
        get() = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    init {
        scope.launch {
            for (event in events) {
                runCatching { handleEvent(event) }
                    .onFailure { Log.w(TAG, "Jam event failed", it) }
            }
        }
        // Host playback observer: state changes broadcast immediately.
        scope.launch {
            combine(
                playback.nowPlaying,
                playback.isPlaying,
                playback.queue,
                playback.currentIndex,
            ) { track, playing, queue, index ->
                // Never map the whole queue (it can hold thousands of
                // restored tracks on every emission); head/tail/size are
                // enough to detect queue changes for snapshot broadcasts.
                HostPlaybackKey(
                    nowId = track?.trackId,
                    playing = playing,
                    queueSize = queue.size,
                    queueFirstId = queue.firstOrNull()?.trackId,
                    queueLastId = queue.lastOrNull()?.trackId,
                    index = index,
                )
            }
                .distinctUntilChanged()
                .collect {
                    if (_state.value.mode == JamMode.HOSTING) broadcastHostSnapshot()
                }
        }
    }

    // =====================================================================
    // Public UI API
    // =====================================================================

    fun startHost(providerId: String, displayName: String) {
        scope.launch {
            val mode = _state.value.mode
            if (mode != JamMode.IDLE && mode != JamMode.ENDED) return@launch
            stopDiscoveryInternal()
            releaseMulticastLock()
            val registered = providerManager.providers.value.firstOrNull {
                it.provider.id == providerId && it.provider.type == ProviderType.NAVIDROME
            }
            if (registered == null) {
                _state.update { it.copy(error = "Selecciona un servidor Navidrome configurado.") }
                return@launch
            }
            val serverUrl = resolveProviderUrl(registered)
            val fingerprint = ServerFingerprint.fromUrl(ProviderType.NAVIDROME, serverUrl)
            if (fingerprint == null) {
                _state.update { it.copy(error = "El servidor Navidrome no tiene una URL válida.") }
                return@launch
            }
            val address = findLanAddress()
            if (address == null) {
                _state.update {
                    it.copy(error = "Conéctate a una red Wi-Fi o LAN para iniciar la Jam.")
                }
                return@launch
            }
            val port = findFreePort()
            val server = JamHostServer(
                bindAddress = address,
                port = port,
                onText = { ws, text -> sendEvent(JamEvent.HostWsMessage(ws, text)) },
                onClosed = { ws -> sendEvent(JamEvent.HostWsClosed(ws)) },
                onServerError = { error -> sendEvent(JamEvent.HostServerError(error)) },
            )
            val started = runCatching { server.start() }.isSuccess
            if (!started) {
                _state.update { it.copy(error = "No se pudo iniciar el servidor Jam.") }
                return@launch
            }
            resetHostSession()
            hostServer = server
            hostProviderId = registered.provider.id
            hostProvider = registered.instance
            hostFingerprint = fingerprint
            hostName = sanitizeName(displayName, "Anfitrión")
            hostPin = generatePin()
            hostAddress = address.hostAddress ?: return@launch
            hostPort = port
            hostRevision = 0L
            hostPermissions = JamPermissionsDto()
            _state.value = JamUiState(
                mode = JamMode.HOSTING,
                serverFingerprint = fingerprint,
                hostName = hostName,
                pin = hostPin,
                hostAddress = hostAddress,
                hostPort = hostPort,
                permissions = hostPermissions,
            )
            acquireWifiLock()
            acquireMulticastLock()
            ensureForegroundService()
            registerNetworkCallback()
            nsd.advertise(
                serviceName = "sofi-jam-${sanitizeSlug(hostName)}-${JamNsd.nextServiceSuffix()}",
                port = port,
                fingerprint = fingerprint,
                hostName = hostName,
            )
            startHostTicker()
            broadcastHostSnapshot()
        }
    }

    fun approveGuest(pendingId: String) {
        scope.launch {
            if (_state.value.mode != JamMode.HOSTING) return@launch
            val pending = pendingGuests.remove(pendingId) ?: return@launch
            val conn = hostConnections[pending.ws]
            if (conn == null || !pending.ws.isOpen) {
                updateHostMeta()
                return@launch
            }
            if (participants.size >= MAX_GUESTS) {
                sendHostMessage(pending.ws, JoinRejected("La Jam está llena."))
                closeHostSoon(pending.ws)
                updateHostMeta()
                return@launch
            }
            val guestId = UUID.randomUUID().toString()
            val token = randomToken()
            participants[guestId] = Participant(
                guestId = guestId,
                name = pending.name,
                token = token,
                ws = pending.ws,
                ip = pending.ip,
            )
            conn.pendingId = null
            conn.guestId = guestId
            val snapshot = buildHostSnapshot()
            sendHostMessage(
                pending.ws,
                JoinAccepted(
                    guestId = guestId,
                    token = token,
                    hostName = hostName,
                    serverFingerprint = hostFingerprint.orEmpty(),
                    snapshot = snapshot,
                ),
            )
            updateHostMeta()
            broadcastHostSnapshot()
        }
    }

    fun rejectGuest(pendingId: String) {
        scope.launch {
            if (_state.value.mode != JamMode.HOSTING) return@launch
            val pending = pendingGuests.remove(pendingId) ?: return@launch
            val conn = hostConnections[pending.ws]
            if (conn != null) conn.pendingId = null
            sendHostMessage(pending.ws, JoinRejected("El anfitrión rechazó la solicitud."))
            closeHostSoon(pending.ws)
            updateHostMeta()
        }
    }

    fun kickGuest(guestId: String) {
        scope.launch {
            if (_state.value.mode != JamMode.HOSTING) return@launch
            val participant = participants.remove(guestId) ?: return@launch
            votesByGuest.remove(guestId)
            hostConnections[participant.ws]?.guestId = null
            sendHostMessage(participant.ws, Kicked("El anfitrión te expulsó de la Jam."))
            closeHostSoon(participant.ws)
            updateHostMeta()
            broadcastHostSnapshot()
        }
    }

    fun setGuestAddAllowed(allowed: Boolean) = updatePermissions {
        hostPermissions = hostPermissions.copy(allowGuestAdd = allowed)
    }

    fun setVoteSkipAllowed(allowed: Boolean) = updatePermissions {
        hostPermissions = hostPermissions.copy(allowVoteSkip = allowed)
    }

    fun setVoteSkipThresholdPercent(percent: Int) = updatePermissions {
        hostPermissions = hostPermissions.copy(
            voteSkipThresholdPercent = percent.coerceIn(1, 100),
        )
    }

    fun hostSkipCurrent() {
        scope.launch {
            if (_state.value.mode != JamMode.HOSTING) return@launch
            votesByGuest.clear()
            playback.seekToNext()
            playback.play()
            broadcastHostSnapshot()
        }
    }

    fun startDiscovery(providerId: String) {
        scope.launch {
            if (_state.value.isActiveSession) return@launch
            val registered = providerManager.providers.value.firstOrNull {
                it.provider.id == providerId && it.provider.type == ProviderType.NAVIDROME
            }
            if (registered == null) {
                _state.update { it.copy(error = "Selecciona un servidor Navidrome configurado.") }
                return@launch
            }
            val fingerprint = ServerFingerprint.fromUrl(
                ProviderType.NAVIDROME,
                resolveProviderUrl(registered),
            )
            if (fingerprint == null) {
                _state.update { it.copy(error = "El servidor Navidrome no tiene una URL válida.") }
                return@launch
            }
            stopDiscoveryInternal()
            releaseMulticastLock()
            discoveryFingerprint = fingerprint
            _state.update {
                it.copy(
                    discovering = true,
                    discoveredHosts = emptyList(),
                    error = null,
                    message = null,
                )
            }
            acquireMulticastLock()
            nsd.startDiscovery()
        }
    }

    fun stopDiscovery() {
        scope.launch {
            stopDiscoveryInternal()
            releaseMulticastLock()
        }
    }

    fun joinHost(
        providerId: String,
        addressInput: String,
        pinInput: String,
        displayName: String,
    ) {
        scope.launch {
            if (_state.value.isActiveSession) return@launch
            val registered = providerManager.providers.value.firstOrNull {
                it.provider.id == providerId && it.provider.type == ProviderType.NAVIDROME
            }
            if (registered == null) {
                _state.update { it.copy(error = "Selecciona un servidor Navidrome configurado.") }
                return@launch
            }
            val fingerprint = ServerFingerprint.fromUrl(
                ProviderType.NAVIDROME,
                resolveProviderUrl(registered),
            )
            if (fingerprint == null) {
                _state.update { it.copy(error = "El servidor Navidrome no tiene una URL válida.") }
                return@launch
            }
            val parsed = parseHostPort(addressInput)
            if (parsed == null) {
                _state.update { it.copy(error = "Escribe la dirección como IP:puerto (ej. 192.168.1.20:8899).") }
                return@launch
            }
            val pin = pinInput.filter { it.isDigit() }
            if (pin.length != 6) {
                _state.update { it.copy(error = "El PIN debe tener 6 dígitos.") }
                return@launch
            }
            stopDiscoveryInternal()
            releaseMulticastLock()
            val (host, port) = parsed
            val uri = runCatching { URI("ws://${bracketHost(host)}:$port/") }.getOrNull()
            if (uri == null) {
                _state.update { it.copy(error = "Dirección del anfitrión inválida.") }
                return@launch
            }
            guestProviderId = registered.provider.id
            guestProvider = registered.instance
            guestFingerprint = fingerprint
            guestHostAddress = host
            guestHostPort = port
            guestHostName = ""
            guestDisplayName = sanitizeName(displayName, "Invitado")
            guestPin = pin
            guestId = null
            guestToken = null
            guestResolvedTracks.clear()
            guestExperimentalStarted = false
            val client = JamGuestClient(
                uri = uri,
                onConnected = { c -> sendEvent(JamEvent.GuestWsOpen(c)) },
                onText = { c, text -> sendEvent(JamEvent.GuestWsMessage(c, text)) },
                onDisconnected = { c, reason -> sendEvent(JamEvent.GuestWsClosed(c, reason)) },
                onFailed = { c, error -> sendEvent(JamEvent.GuestWsError(c, error)) },
            )
            guestClient = client
            _state.update {
                it.copy(
                    mode = JamMode.GUEST_JOINING,
                    serverFingerprint = fingerprint,
                    hostName = "",
                    hostAddress = host,
                    hostPort = port,
                    snapshot = null,
                    permissions = JamPermissionsDto(),
                    participants = emptyList(),
                    experimentalListen = false,
                    discovering = false,
                    discoveredHosts = emptyList(),
                    pin = null,
                    error = null,
                    message = null,
                )
            }
            acquireWifiLock()
            ensureForegroundService()
            registerNetworkCallback()
            val connected = runCatching { client.connect() }.isSuccess
            if (!connected) {
                cleanupGuestSession(
                    mode = JamMode.IDLE,
                    error = "No se pudo iniciar la conexión con el anfitrión.",
                    fromService = false,
                )
                return@launch
            }
            scope.launch {
                delay(CONNECT_TIMEOUT_MS)
                sendEvent(JamEvent.GuestConnectTimeout(client))
            }
        }
    }

    fun guestAddTrack(remoteSongId: String, notifyResult: Boolean = false) {
        val id = remoteSongId.trim()
        if (id.isEmpty() || id.length > 128) return
        val client = guestClient ?: return
        val fp = guestFingerprint ?: return
        val requestId = guestRequestIds.getAndIncrement()
        if (notifyResult) menuResultToasts.add(requestId)
        val sent = client.send(
            JamWire.encode(
                AddTrack(
                    requestId = requestId,
                    track = JamTrackRef(
                        providerType = JAM_PROVIDER_TYPE,
                        serverFingerprint = fp,
                        remoteSongId = id,
                    ),
                ),
            ),
        )
        if (!sent) {
            menuResultToasts.remove(requestId)
            _state.update { it.copy(message = "No se pudo enviar la pista al anfitrión.") }
            if (notifyResult) toast("No se pudo enviar la pista al anfitrión.")
        }
    }

    /**
     * Global "Agregar a Jam" entry point used by song long-press menus.
     * Validates the local session, permission and that the song belongs to
     * the same Navidrome provider as the Jam before sending the wire message.
     */
    override fun addToJam(trackId: String, providerId: String?) {
        val current = _state.value
        if (current.mode != JamMode.GUEST_CONNECTED) {
            toast("No estás conectado a ninguna Jam.")
            return
        }
        if (!current.permissions.allowGuestAdd) {
            toast("El anfitrión desactivó añadir pistas.")
            return
        }
        if (!ProviderIds.belongsTo(trackId, ProviderType.NAVIDROME)) {
            toast("Solo las pistas de Navidrome se pueden añadir a la Jam.")
            return
        }
        scope.launch {
            val song = libraryRepository.getSong(trackId)
            if (song == null) {
                toast("La pista ya no está disponible en tu biblioteca.")
                return@launch
            }
            val expectedProvider = guestProviderId
            if (expectedProvider != null &&
                (providerId != null && providerId != expectedProvider ||
                    song.providerId != expectedProvider)
            ) {
                toast("Esta pista pertenece a otro servidor Navidrome.")
                return@launch
            }
            guestAddTrack(
                remoteSongId = ProviderIds.remote(trackId, ProviderType.NAVIDROME),
                notifyResult = true,
            )
        }
    }

    private fun toast(message: String) {
        mainHandler.post { Toast.makeText(appContext, message, Toast.LENGTH_SHORT).show() }
    }

    fun guestVoteSkip() {
        val client = guestClient ?: return
        val entryId = _state.value.snapshot?.currentEntryId
        val requestId = guestRequestIds.getAndIncrement()
        val sent = client.send(
            JamWire.encode(VoteSkip(requestId = requestId, entryId = entryId)),
        )
        if (!sent) _state.update { it.copy(message = "No se pudo enviar el voto.") }
    }

    fun setExperimentalListening(enabled: Boolean) {
        if (_state.value.mode != JamMode.GUEST_CONNECTED) return
        _state.update { it.copy(experimentalListen = enabled) }
        scope.launch {
            if (enabled) {
                syncGuestExperimentalPlayback()
            } else if (guestExperimentalStarted) {
                guestExperimentalStarted = false
                playback.stopAndClearQueue()
                _state.update { it.copy(message = "Escucha en este dispositivo desactivada.") }
            }
        }
    }

    fun leaveOrEndSession() {
        scope.launch {
            when (_state.value.mode) {
                JamMode.HOSTING -> finishHostSession(
                    notifyPeers = true,
                    peerReason = "El anfitrión terminó la sesión de Jam.",
                    hostMessage = "Sesión de Jam finalizada.",
                )
                JamMode.GUEST_CONNECTED, JamMode.GUEST_PENDING, JamMode.GUEST_JOINING -> {
                    cleanupGuestSession(
                        mode = JamMode.ENDED,
                        message = "Has salido de la Jam.",
                        notifyLeave = true,
                        fromService = false,
                    )
                }
                else -> Unit
            }
        }
    }

    fun reset() {
        scope.launch {
            if (_state.value.isActiveSession) return@launch
            stopDiscoveryInternal()
            releaseMulticastLock()
            discoveryFingerprint = null
            _state.value = JamUiState()
        }
    }

    // =====================================================================
    // JamRuntime lifecycle hooks (called by MusicPlaybackService)
    // =====================================================================

    override fun isSessionActive(): Boolean = _state.value.isActiveSession

    override fun onPlaybackStopped() {
        mainHandler.post {
            scope.launch {
                when (_state.value.mode) {
                    JamMode.HOSTING -> finishHostSession(
                        notifyPeers = true,
                        peerReason = "El servicio de reproducción se detuvo.",
                        hostMessage = "La sesión de Jam finalizó.",
                        fromService = true,
                    )
                    JamMode.GUEST_CONNECTED, JamMode.GUEST_PENDING, JamMode.GUEST_JOINING -> {
                        cleanupGuestSession(
                            mode = JamMode.ENDED,
                            message = "La sesión de Jam finalizó.",
                            notifyLeave = true,
                            fromService = true,
                        )
                    }
                    else -> Unit
                }
            }
        }
    }

    override fun onServiceDestroyed() {
        mainHandler.post {
            scope.launch {
                when (_state.value.mode) {
                    JamMode.HOSTING -> finishHostSession(
                        notifyPeers = true,
                        peerReason = "La sesión de reproducción finalizó.",
                        hostMessage = "La sesión de reproducción finalizó.",
                        fromService = true,
                    )
                    JamMode.GUEST_CONNECTED, JamMode.GUEST_PENDING, JamMode.GUEST_JOINING -> {
                        cleanupGuestSession(
                            mode = JamMode.ENDED,
                            message = "La sesión de reproducción finalizó.",
                            notifyLeave = true,
                            fromService = true,
                        )
                    }
                    else -> Unit
                }
            }
        }
    }

    // =====================================================================
    // Event loop
    // =====================================================================

    private suspend fun handleEvent(event: JamEvent) {
        when (event) {
            is JamEvent.HostWsMessage -> handleHostWsMessage(event.ws, event.text)
            is JamEvent.HostWsClosed -> handleHostWsClosed(event.ws)
            is JamEvent.HostServerError -> {
                if (_state.value.mode == JamMode.HOSTING && !hostClosing) {
                    finishHostSession(
                        notifyPeers = false,
                        peerReason = "El servidor Jam se detuvo.",
                        hostMessage = "No se pudo iniciar el servidor Jam: ${event.error.message ?: "puerto ocupado"}",
                    )
                }
            }
            is JamEvent.PendingExpired -> {
                if (_state.value.mode == JamMode.HOSTING) {
                    val pending = pendingGuests.remove(event.pendingId) ?: return
                    hostConnections[pending.ws]?.pendingId = null
                    sendHostMessage(pending.ws, JoinRejected("La solicitud expiró."))
                    closeHostSoon(pending.ws)
                    updateHostMeta()
                }
            }
            is JamEvent.GuestWsOpen -> {
                if (event.client !== guestClient) return
                val fp = guestFingerprint ?: return
                event.client.send(
                    JamWire.encode(
                        JoinRequest(
                            version = JAM_PROTOCOL_VERSION,
                            guestName = sanitizeName(guestDisplayName, "Invitado"),
                            serverFingerprint = fp,
                            pin = guestPin,
                        ),
                    ),
                )
            }
            is JamEvent.GuestWsMessage -> {
                if (event.client !== guestClient) return
                val message = JamWire.decode(event.text) ?: return
                handleGuestMessage(message)
            }
            is JamEvent.GuestWsClosed -> {
                if (event.client !== guestClient) return
                guestClient = null
                val mode = _state.value.mode
                if (mode == JamMode.GUEST_JOINING || mode == JamMode.GUEST_PENDING) {
                    cleanupGuestSession(
                        mode = JamMode.IDLE,
                        error = "No se pudo conectar con el anfitrión. Verifica la IP, el PIN y la red.",
                        closeClient = false,
                    )
                } else if (mode == JamMode.GUEST_CONNECTED) {
                    cleanupGuestSession(
                        mode = JamMode.ENDED,
                        message = event.reason.takeIf { it.isNotBlank() && it != "Conexión cerrada" }
                            ?.let { "Conexión cerrada: $it" }
                            ?: "Se perdió la conexión con el anfitrión.",
                        closeClient = false,
                    )
                }
            }
            is JamEvent.GuestWsError -> {
                if (event.client !== guestClient) return
                guestClient = null
                val mode = _state.value.mode
                if (mode == JamMode.GUEST_JOINING || mode == JamMode.GUEST_PENDING) {
                    cleanupGuestSession(
                        mode = JamMode.IDLE,
                        error = "No se pudo conectar con el anfitrión.",
                        closeClient = true,
                    )
                } else if (mode == JamMode.GUEST_CONNECTED) {
                    cleanupGuestSession(
                        mode = JamMode.ENDED,
                        message = "Se perdió la conexión con el anfitrión.",
                        closeClient = true,
                    )
                }
            }
            is JamEvent.GuestConnectTimeout -> {
                if (event.client !== guestClient) return
                if (_state.value.mode == JamMode.GUEST_JOINING) {
                    guestClient = null
                    cleanupGuestSession(
                        mode = JamMode.IDLE,
                        error = "Tiempo de espera agotado. Revisa la IP y que estéis en la misma red.",
                        closeClient = true,
                    )
                }
            }
            is JamEvent.NetworkLost -> {
                when (_state.value.mode) {
                    JamMode.HOSTING -> finishHostSession(
                        notifyPeers = true,
                        peerReason = "Se perdió la conexión de red.",
                        hostMessage = "Se perdió la conexión de red. La Jam finalizó.",
                    )
                    JamMode.GUEST_CONNECTED, JamMode.GUEST_PENDING, JamMode.GUEST_JOINING ->
                        cleanupGuestSession(
                            mode = JamMode.ENDED,
                            message = "Se perdió la conexión de red. La Jam finalizó.",
                            notifyLeave = false,
                        )
                    else -> Unit
                }
            }
        }
    }

    // =====================================================================
    // Host protocol
    // =====================================================================

    private suspend fun handleHostWsMessage(ws: WebSocket, text: String) {
        if (_state.value.mode != JamMode.HOSTING || hostClosing) return
        val message = JamWire.decode(text) ?: return
        var conn = hostConnections[ws]
        if (conn == null) {
            if (hostConnections.size >= MAX_CONNECTIONS) {
                hostServer?.close(ws, CloseFrame.POLICY_VALIDATION, "too many connections")
                return
            }
            conn = HostConn(ws, wsIp(ws))
            hostConnections[ws] = conn
        }
        when (message) {
            is JoinRequest -> handleJoinRequest(conn, message)
            is ResumeRequest -> handleResume(conn, message)
            is AddTrack -> {
                val guestId = conn.guestId
                val participant = guestId?.let { participants[it] }
                if (participant == null) {
                    sendHostMessage(ws, JoinRejected("Primero únete a la Jam."))
                    return
                }
                handleAddTrack(participant, message)
            }
            is VoteSkip -> {
                val guestId = conn.guestId
                val participant = guestId?.let { participants[it] }
                if (participant == null) {
                    sendHostMessage(ws, JoinRejected("Primero únete a la Jam."))
                    return
                }
                handleVoteSkip(participant, message)
            }
            is LeaveJam -> {
                val guestId = conn.guestId
                if (guestId != null) {
                    val participant = participants.remove(guestId)
                    if (participant != null) {
                        votesByGuest.remove(guestId)
                        hostConnections.remove(participant.ws)
                        hostServer?.close(participant.ws)
                        updateHostMeta()
                        broadcastHostSnapshot()
                    }
                }
            }
            else -> Unit
        }
    }

    private suspend fun handleJoinRequest(conn: HostConn, message: JoinRequest) {
        if (conn.guestId != null || conn.pendingId != null) return
        if (message.version != JAM_PROTOCOL_VERSION) {
            rejectAndClose(conn.ws, "Versión incompatible. Actualiza la app.")
            return
        }
        val now = System.currentTimeMillis()
        val failure = pinFailures[conn.ip]
        if (failure != null && failure.blockedUntil > now) {
            val seconds = ((failure.blockedUntil - now) / 1000).coerceAtLeast(1)
            rejectAndClose(conn.ws, "Demasiados intentos. Espera ${seconds}s.")
            return
        }
        if (!allowRate(conn.ip, "join", JOIN_RATE_LIMIT, 60_000L)) {
            rejectAndClose(conn.ws, "Demasiadas solicitudes. Espera un momento.")
            return
        }
        if (message.serverFingerprint != hostFingerprint) {
            rejectAndClose(conn.ws, "Este anfitrión usa otro servidor Navidrome.")
            return
        }
        if (message.pin != hostPin) {
            val current = pinFailures[conn.ip] ?: PinFailure()
            current.failures += 1
            if (current.failures >= MAX_PIN_FAILURES) {
                current.blockedUntil = now + PIN_BLOCK_MS
                current.failures = 0
            }
            pinFailures[conn.ip] = current
            rejectAndClose(conn.ws, "PIN incorrecto.")
            return
        }
        if (pendingGuests.size >= MAX_PENDING) {
            rejectAndClose(conn.ws, "Hay demasiadas solicitudes pendientes.")
            return
        }
        if (participants.size >= MAX_GUESTS) {
            rejectAndClose(conn.ws, "La Jam está llena.")
            return
        }
        pinFailures.remove(conn.ip)
        val pendingId = UUID.randomUUID().toString()
        val name = sanitizeName(message.guestName, "Invitado")
        pendingGuests[pendingId] = PendingGuest(
            id = pendingId,
            name = name,
            fingerprint = message.serverFingerprint,
            ws = conn.ws,
            ip = conn.ip,
            createdAt = now,
        )
        conn.pendingId = pendingId
        sendHostMessage(conn.ws, JoinPending(hostName))
        updateHostMeta()
        scope.launch {
            delay(PENDING_TIMEOUT_MS)
            sendEvent(JamEvent.PendingExpired(pendingId))
        }
    }

    private suspend fun handleResume(conn: HostConn, message: ResumeRequest) {
        val existing = participants[message.guestId]
        if (existing == null || existing.token != message.token) {
            rejectAndClose(conn.ws, "Sesión inválida.")
            return
        }
        if (existing.ws !== conn.ws) {
            hostConnections.remove(existing.ws)
            hostServer?.close(existing.ws)
            existing.ws = conn.ws
            conn.guestId = existing.guestId
        }
        val snapshot = buildHostSnapshot()
        sendHostMessage(
            conn.ws,
            JoinAccepted(
                guestId = existing.guestId,
                token = existing.token,
                hostName = hostName,
                serverFingerprint = hostFingerprint.orEmpty(),
                snapshot = snapshot,
            ),
        )
        updateHostMeta()
        broadcastHostSnapshot()
    }

    private suspend fun handleAddTrack(participant: Participant, message: AddTrack) {
        val requestId = message.requestId
        if (!hostPermissions.allowGuestAdd) {
            sendHostMessage(
                participant.ws,
                ActionResult(requestId, false, "El anfitrión desactivó añadir pistas."),
            )
            return
        }
        if (!allowRate(participant.guestId, "add", ADD_RATE_LIMIT, 60_000L)) {
            sendHostMessage(
                participant.ws,
                ActionResult(requestId, false, "Espera un momento antes de añadir más pistas."),
            )
            return
        }
        val track = message.track
        if (track.providerType != JAM_PROVIDER_TYPE ||
            track.serverFingerprint != hostFingerprint ||
            !SAFE_REMOTE_ID.matches(track.remoteSongId)
        ) {
            sendHostMessage(participant.ws, ActionResult(requestId, false, "Pista no válida."))
            return
        }
        val provider = hostProvider
        if (provider == null) {
            sendHostMessage(participant.ws, ActionResult(requestId, false, "Servidor no disponible."))
            return
        }
        val compositeId = ProviderIds.of(ProviderType.NAVIDROME, track.remoteSongId)
        val result = runCatching { provider.getSong(compositeId) }.getOrNull()
        val song = (result as? CoreResult.Success)?.data
        if (song == null) {
            sendHostMessage(
                participant.ws,
                ActionResult(requestId, false, "La canción no existe en este servidor."),
            )
            return
        }
        if (song.providerId != hostProviderId) {
            sendHostMessage(
                participant.ws,
                ActionResult(requestId, false, "La canción no pertenece a la Jam."),
            )
            return
        }
        val playable = song.toPlayable()
        addedByByTrackId[playable.trackId] = AddedBy(participant.guestId, participant.name)
        trackOwnerCache[playable.trackId] = hostProviderId.orEmpty()
        playback.addToQueue(listOf(playable))
        sendHostMessage(
            participant.ws,
            ActionResult(requestId, true, "Añadida: ${playable.title}"),
        )
        broadcastHostSnapshot()
    }

    private suspend fun handleVoteSkip(participant: Participant, message: VoteSkip) {
        val requestId = message.requestId
        if (!hostPermissions.allowVoteSkip) {
            sendHostMessage(
                participant.ws,
                ActionResult(requestId, false, "El anfitrión desactivó votar para saltar."),
            )
            return
        }
        if (!allowRate(participant.guestId, "vote", VOTE_RATE_LIMIT, 60_000L)) {
            sendHostMessage(
                participant.ws,
                ActionResult(requestId, false, "Espera un momento antes de votar."),
            )
            return
        }
        val snapshot = buildHostSnapshot()
        val currentEntryId = snapshot.currentEntryId
        if (currentEntryId == null) {
            sendHostMessage(
                participant.ws,
                ActionResult(requestId, false, "No hay una pista de la Jam sonando."),
            )
            return
        }
        if (message.entryId != null && message.entryId != currentEntryId) {
            sendHostMessage(
                participant.ws,
                ActionResult(requestId, false, "La pista ya cambió."),
            )
            return
        }
        votesByGuest[participant.guestId] = currentEntryId
        val votes = votesByGuest.values.count { it == currentEntryId }
        val required = requiredVotes(snapshot.participants.size, hostPermissions.voteSkipThresholdPercent)
        if (required > 0 && votes >= required) {
            votesByGuest.clear()
            sendHostMessage(
                participant.ws,
                ActionResult(requestId, true, "Votos suficientes: saltando pista."),
            )
            playback.seekToNext()
            playback.play()
        } else {
            sendHostMessage(
                participant.ws,
                ActionResult(requestId, true, "Voto registrado ($votes/$required)."),
            )
        }
        broadcastHostSnapshot()
    }

    private fun handleHostWsClosed(ws: WebSocket) {
        if (_state.value.mode != JamMode.HOSTING) return
        val conn = hostConnections.remove(ws) ?: return
        var changed = false
        conn.pendingId?.let { pendingId ->
            if (pendingGuests[ pendingId ]?.ws === ws) {
                pendingGuests.remove(pendingId)
                changed = true
            }
        }
        conn.guestId?.let { guestId ->
            val participant = participants[guestId]
            if (participant != null && participant.ws === ws) {
                participants.remove(guestId)
                votesByGuest.remove(guestId)
                changed = true
                scope.launch { broadcastHostSnapshot() }
            }
        }
        if (changed) updateHostMeta()
    }

    private fun rejectAndClose(ws: WebSocket, reason: String) {
        sendHostMessage(ws, JoinRejected(reason))
        closeHostSoon(ws)
    }

    private fun closeHostSoon(ws: WebSocket) {
        scope.launch {
            delay(140)
            hostServer?.close(ws, CloseFrame.NORMAL, "closed")
        }
    }

    private fun sendHostMessage(ws: WebSocket, message: JamMessage) {
        hostServer?.send(ws, JamWire.encode(message))
    }

    private fun updatePermissions(change: () -> Unit) {
        scope.launch {
            if (_state.value.mode != JamMode.HOSTING) return@launch
            change()
            broadcastHostSnapshot()
        }
    }

    private fun updateHostMeta() {
        _state.update {
            it.copy(
                pendingRequests = pendingGuests.values.map { p -> JamPendingGuest(p.id, p.name) },
                participants = participants.values.map { p -> JamParticipantView(p.guestId, p.name) },
                permissions = hostPermissions,
            )
        }
    }

    private suspend fun broadcastHostSnapshot() {
        if (_state.value.mode != JamMode.HOSTING) return
        hostBroadcastMutex.withLock {
            if (_state.value.mode != JamMode.HOSTING) return
            val server = hostServer ?: return
            val snapshot = buildHostSnapshot()
            _state.update {
                it.copy(
                    snapshot = snapshot,
                    permissions = snapshot.permissions,
                    participants = snapshot.participants.map { p ->
                        JamParticipantView(p.guestId, p.name)
                    },
                )
            }
            val encoded = JamWire.encode(SnapshotMessage(snapshot))
            participants.values.forEach { participant ->
                server.send(participant.ws, encoded)
            }
        }
    }

    private suspend fun buildHostSnapshot(): JamSnapshotDto {
        val providerId = hostProviderId.orEmpty()
        val fullQueue = playback.queue.value
        val currentIndex = playback.currentIndex.value
        val entries = mutableListOf<JamQueueEntryDto>()
        val entryByIndex = mutableMapOf<Int, JamQueueEntryDto>()
        // Bound every snapshot: restored queues can contain thousands of
        // tracks, which would exceed the WebSocket frame cap and freeze the
        // Compose queue list. Keep a window around the current track.
        val queueSize = fullQueue.size
        val windowStart: Int
        val windowEnd: Int
        if (queueSize <= MAX_SNAPSHOT_QUEUE) {
            windowStart = 0
            windowEnd = queueSize
        } else {
            val current = currentIndex.coerceIn(0, queueSize - 1)
            var start = (current - MAX_SNAPSHOT_QUEUE / 2).coerceAtLeast(0)
            var end = start + MAX_SNAPSHOT_QUEUE
            if (end > queueSize) {
                end = queueSize
                start = (end - MAX_SNAPSHOT_QUEUE).coerceAtLeast(0)
            }
            windowStart = start
            windowEnd = end
        }
        for (index in windowStart until windowEnd) {
            val track = fullQueue[index]
            val remoteId = remoteNavidromeId(track.trackId) ?: continue
            val owner = resolveTrackOwner(track.trackId) ?: continue
            if (owner != providerId) continue
            val addedBy = addedByByTrackId[track.trackId]
            val entry = JamQueueEntryDto(
                entryId = "e$index",
                remoteSongId = remoteId,
                title = track.title.take(200),
                artist = track.artist.take(200),
                album = track.album.take(200),
                durationMs = track.durationMs,
                addedBy = addedBy?.guestId ?: HOST_GUEST_ID,
                addedByName = (addedBy?.name ?: hostName).take(64),
            )
            entries += entry
            entryByIndex[index] = entry
        }
        val nowEntry = entryByIndex[currentIndex]
        val currentEntryId = nowEntry?.entryId
        if (currentEntryId != lastCurrentEntryId) {
            votesByGuest.clear()
            lastCurrentEntryId = currentEntryId
        }
        val permissions = hostPermissions
        val participantDtos = participants.values.map {
            JamParticipantDto(guestId = it.guestId, name = it.name)
        }
        val required = requiredVotes(participantDtos.size, permissions.voteSkipThresholdPercent)
        val votes = currentEntryId?.let { id ->
            votesByGuest.values.count { it == id }
        } ?: 0
        val nowPlaying = nowEntry?.let {
            JamNowPlayingDto(
                entryId = it.entryId,
                remoteSongId = it.remoteSongId,
                title = it.title,
                artist = it.artist,
                album = it.album,
                durationMs = it.durationMs,
                addedBy = it.addedBy,
                addedByName = it.addedByName,
                positionMs = playback.position.value.coerceAtLeast(0L),
                isPlaying = playback.isPlaying.value,
                anchorAtMs = System.currentTimeMillis(),
            )
        }
        hostRevision += 1
        return JamSnapshotDto(
            revision = hostRevision,
            serverFingerprint = hostFingerprint.orEmpty(),
            hostName = hostName,
            queue = entries,
            nowPlaying = nowPlaying,
            permissions = permissions,
            participants = participantDtos,
            votes = votes,
            requiredVotes = required,
            currentEntryId = currentEntryId,
        )
    }

    private suspend fun resolveTrackOwner(trackId: String): String? {
        trackOwnerCache[trackId]?.let { return it.ifEmpty { null } }
        if (ProviderIds.typeOf(trackId) != ProviderType.NAVIDROME) {
            trackOwnerCache[trackId] = ""
            return null
        }
        val roomOwner = runCatching { libraryRepository.getSong(trackId)?.providerId }
            .getOrNull()
        if (!roomOwner.isNullOrBlank()) {
            trackOwnerCache[trackId] = roomOwner
            return roomOwner
        }
        val provider = hostProvider
        val found = if (provider != null) {
            (runCatching { provider.getSong(trackId) }.getOrNull() as? CoreResult.Success)?.data
        } else {
            null
        }
        val owner = if (found != null) hostProviderId.orEmpty() else ""
        trackOwnerCache[trackId] = owner
        return owner.ifEmpty { null }
    }

    private suspend fun finishHostSession(
        notifyPeers: Boolean,
        peerReason: String,
        hostMessage: String,
        fromService: Boolean = false,
    ) {
        if (hostClosing || _state.value.mode != JamMode.HOSTING) return
        hostClosing = true
        val server = hostServer
        val peerList = participants.values.toList()
        val waitingList = pendingGuests.values.toList()
        _state.update {
            it.copy(
                mode = JamMode.ENDED,
                pin = null,
                hostAddress = null,
                hostPort = null,
                pendingRequests = emptyList(),
                participants = emptyList(),
            )
        }
        if (notifyPeers && server != null) {
            val ended = JamWire.encode(SessionEnded(peerReason))
            val rejected = JamWire.encode(JoinRejected(peerReason))
            peerList.forEach { server.send(it.ws, ended) }
            waitingList.forEach { server.send(it.ws, rejected) }
            delay(160)
        }
        peerList.forEach { server?.close(it.ws, CloseFrame.NORMAL, "session ended") }
        waitingList.forEach { server?.close(it.ws, CloseFrame.NORMAL, "session ended") }
        server?.stop()
        hostServer = null
        nsd.stopAdvertise()
        releaseMulticastLock()
        hostTickerJob?.cancel()
        hostTickerJob = null
        unregisterNetworkCallback()
        releaseWifiLock()
        resetHostSession()
        _state.update {
            it.copy(
                mode = JamMode.ENDED,
                hostName = "",
                pin = null,
                hostAddress = null,
                hostPort = null,
                pendingRequests = emptyList(),
                participants = emptyList(),
                permissions = JamPermissionsDto(),
                snapshot = null,
                discovering = false,
                discoveredHosts = emptyList(),
                error = null,
                message = hostMessage,
            )
        }
        hostClosing = false
        if (!fromService) maybeStopIdleService()
    }

    private fun resetHostSession() {
        hostProviderId = null
        hostProvider = null
        hostFingerprint = null
        hostName = ""
        hostPin = ""
        hostAddress = null
        hostPort = 0
        hostRevision = 0L
        hostPermissions = JamPermissionsDto()
        lastCurrentEntryId = null
        hostConnections.clear()
        pendingGuests.clear()
        participants.clear()
        votesByGuest.clear()
        rateLimits.clear()
        pinFailures.clear()
        addedByByTrackId.clear()
        trackOwnerCache.clear()
    }

    private fun startHostTicker() {
        hostTickerJob?.cancel()
        hostTickerJob = scope.launch {
            while (isActive) {
                delay(1_000)
                if (_state.value.mode == JamMode.HOSTING && playback.isPlaying.value) {
                    broadcastHostSnapshot()
                }
            }
        }
    }

    // =====================================================================
    // Guest protocol
    // =====================================================================

    private suspend fun handleGuestMessage(message: JamMessage) {
        when (message) {
            is JoinPending -> {
                if (_state.value.mode == JamMode.GUEST_JOINING) {
                    guestHostName = message.hostName
                    _state.update {
                        it.copy(mode = JamMode.GUEST_PENDING, hostName = message.hostName)
                    }
                }
            }
            is JoinAccepted -> {
                val fp = guestFingerprint
                if (fp == null ||
                    message.serverFingerprint != fp ||
                    message.snapshot.serverFingerprint != fp
                ) {
                    cleanupGuestSession(
                        mode = JamMode.IDLE,
                        error = "Este anfitrión no usa tu mismo servidor Navidrome.",
                        notifyLeave = true,
                    )
                    return
                }
                guestId = message.guestId
                guestToken = message.token
                guestHostName = message.hostName
                _state.update {
                    it.copy(
                        mode = JamMode.GUEST_CONNECTED,
                        hostName = message.hostName,
                        snapshot = message.snapshot,
                        permissions = message.snapshot.permissions,
                        participants = message.snapshot.participants.map { p ->
                            JamParticipantView(p.guestId, p.name)
                        },
                        error = null,
                        message = null,
                    )
                }
                if (_state.value.experimentalListen) syncGuestExperimentalPlayback()
            }
            is SnapshotMessage -> {
                if (_state.value.mode != JamMode.GUEST_CONNECTED) return
                val fp = guestFingerprint ?: return
                val snap = message.snapshot
                if (snap.serverFingerprint != fp) return
                _state.update {
                    it.copy(
                        hostName = snap.hostName,
                        snapshot = snap,
                        permissions = snap.permissions,
                        participants = snap.participants.map { p ->
                            JamParticipantView(p.guestId, p.name)
                        },
                    )
                }
                if (_state.value.experimentalListen) syncGuestExperimentalPlayback()
            }
            is ActionResult -> {
                val text = message.message ?: if (message.ok) "Hecho" else "Acción rechazada"
                if (menuResultToasts.remove(message.requestId)) toast(text)
                _state.update {
                    it.copy(message = text)
                }
            }
            is Kicked -> {
                cleanupGuestSession(
                    mode = JamMode.ENDED,
                    message = message.reason,
                    closeClient = true,
                    stopGuestPlayback = true,
                )
            }
            is SessionEnded -> {
                cleanupGuestSession(
                    mode = JamMode.ENDED,
                    message = message.reason,
                    closeClient = true,
                    stopGuestPlayback = true,
                )
            }
            is JoinRejected -> {
                cleanupGuestSession(
                    mode = JamMode.IDLE,
                    error = message.reason,
                    closeClient = true,
                )
            }
            else -> Unit
        }
    }

    private suspend fun cleanupGuestSession(
        mode: JamMode,
        message: String? = null,
        error: String? = null,
        notifyLeave: Boolean = false,
        closeClient: Boolean = true,
        fromService: Boolean = false,
        stopGuestPlayback: Boolean = true,
    ) {
        val client = guestClient
        guestClient = null
        if (notifyLeave && client != null) {
            runCatching { client.send(JamWire.encode(LeaveJam)) }
            delay(70)
        }
        if (closeClient) client?.close()
        nsd.stopDiscovery()
        releaseMulticastLock()
        unregisterNetworkCallback()
        releaseWifiLock()
        if (stopGuestPlayback && guestExperimentalStarted) {
            guestExperimentalStarted = false
            playback.stopAndClearQueue()
        }
        guestResolvedTracks.clear()
        menuResultToasts.clear()
        guestProviderId = null
        guestProvider = null
        guestFingerprint = null
        guestHostName = ""
        guestHostAddress = ""
        guestHostPort = 0
        guestPin = ""
        guestDisplayName = ""
        guestId = null
        guestToken = null
        _state.update {
            it.copy(
                mode = mode,
                hostName = "",
                hostAddress = null,
                hostPort = null,
                pin = null,
                snapshot = null,
                permissions = JamPermissionsDto(),
                participants = emptyList(),
                pendingRequests = emptyList(),
                experimentalListen = false,
                discovering = false,
                discoveredHosts = emptyList(),
                error = error,
                message = message,
            )
        }
        if (!fromService) maybeStopIdleService()
    }

    private suspend fun syncGuestExperimentalPlayback() {
        if (!_state.value.experimentalListen || _state.value.mode != JamMode.GUEST_CONNECTED) return
        val snapshot = _state.value.snapshot ?: return
        val now = snapshot.nowPlaying
        if (now == null) {
            if (guestExperimentalStarted) playback.pause()
            return
        }
        val provider = guestProvider ?: return
        val playable = guestResolvedTracks[now.remoteSongId] ?: run {
            val result = runCatching {
                provider.getSong(ProviderIds.of(ProviderType.NAVIDROME, now.remoteSongId))
            }.getOrNull()
            val song = (result as? CoreResult.Success)?.data ?: return
            song.toPlayable().also { guestResolvedTracks[now.remoteSongId] = it }
        }
        val current = playback.nowPlaying.value
        if (current?.trackId != playable.trackId) {
            val maxStart = now.durationMs.takeIf { it > 0 } ?: Long.MAX_VALUE
            playback.loadMedia(
                tracks = listOf(playable),
                startIndex = 0,
                source = PlaybackSource.JAM,
                startPositionMs = now.positionMs.coerceIn(0L, maxStart),
            )
            if (!now.isPlaying) playback.pause()
            guestExperimentalStarted = true
            _state.update {
                it.copy(message = "Reproduciendo en este dispositivo (experimental).")
            }
        } else {
            if (playback.isPlaying.value != now.isPlaying) {
                if (now.isPlaying) playback.play() else playback.pause()
            }
            val drift = kotlin.math.abs(playback.position.value - now.positionMs)
            if (now.isPlaying && drift > 2_500L && now.positionMs < now.durationMs) {
                playback.seekTo(now.positionMs)
            }
        }
    }

    // =====================================================================
    // Helpers
    // =====================================================================

    private suspend fun resolveProviderUrl(
        registered: ProviderManager.RegisteredProvider,
    ): String? {
        val direct = registered.provider.serverUrl?.takeIf { it.isNotBlank() }
        if (direct != null) return direct
        val info = runCatching { registered.instance.getServerInfo() }.getOrNull()
        return (info as? CoreResult.Success)?.data?.serverUrl
    }

    private fun findLanAddress(): InetAddress? {
        val candidates = mutableListOf<Pair<String, InetAddress>>()
        runCatching {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty().forEach { iface ->
                if (!iface.isUp || iface.isLoopback) return@forEach
                iface.inetAddresses.toList().forEach { addr ->
                    if (addr is Inet4Address && addr.isSiteLocalAddress && !addr.isLoopbackAddress) {
                        candidates += iface.name.lowercase() to addr
                    }
                }
            }
        }
        return candidates.firstOrNull {
            val n = it.first
            n.startsWith("wlan") || n.startsWith("wifi") || n.startsWith("en") || n.startsWith("eth")
        }?.second ?: candidates.firstOrNull()?.second
    }

    private fun findFreePort(): Int =
        runCatching { ServerSocket(0).use { it.localPort } }.getOrDefault(DEFAULT_PORT)

    private fun generatePin(): String = (secureRandom.nextInt(900_000) + 100_000).toString()

    private fun randomToken(): String {
        val bytes = ByteArray(16)
        secureRandom.nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    private fun sanitizeName(raw: String?, fallback: String): String {
        val cleaned = raw.orEmpty()
            .replace(Regex("[\\p{Cntrl}]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(32)
        return cleaned.ifBlank { fallback }
    }

    private fun sanitizeSlug(raw: String): String =
        raw.lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(18)
            .ifBlank { "host" }

    private fun remoteNavidromeId(trackId: String): String? =
        if (ProviderIds.typeOf(trackId) == ProviderType.NAVIDROME) {
            ProviderIds.remote(trackId, ProviderType.NAVIDROME).takeIf { it.isNotBlank() }
        } else {
            null
        }

    private fun requiredVotes(guestCount: Int, thresholdPercent: Int): Int {
        if (guestCount <= 0) return 0
        return ceil(guestCount * thresholdPercent.coerceIn(1, 100) / 100.0)
            .toInt()
            .coerceAtLeast(1)
    }

    private fun allowRate(key: String, action: String, max: Int, windowMs: Long): Boolean {
        val now = System.currentTimeMillis()
        val bucket = rateLimits.getOrPut("$action:$key") { mutableListOf() }
        bucket.removeAll { now - it > windowMs }
        if (bucket.size >= max) return false
        bucket += now
        return true
    }

    private fun parseHostPort(input: String): Pair<String, Int>? {
        val cleaned = input.trim()
            .removePrefix("ws://")
            .removePrefix("wss://")
            .trimEnd('/')
        if (cleaned.isEmpty()) return null
        val host: String
        val portText: String
        if (cleaned.startsWith("[")) {
            val end = cleaned.indexOf(']')
            if (end <= 1) return null
            host = cleaned.substring(1, end)
            val rest = cleaned.substring(end + 1)
            if (!rest.startsWith(":")) return null
            portText = rest.substring(1)
        } else {
            val idx = cleaned.lastIndexOf(':')
            if (idx <= 0) return null
            host = cleaned.substring(0, idx).trim()
            portText = cleaned.substring(idx + 1).trim()
        }
        if (host.isEmpty()) return null
        val port = portText.toIntOrNull()?.takeIf { it in 1..65_535 } ?: return null
        return host to port
    }

    private fun bracketHost(host: String): String =
        if (host.contains(':')) "[$host]" else host

    private fun wsIp(ws: WebSocket): String =
        ws.remoteSocketAddress?.address?.hostAddress ?: "lan"

    private fun sendEvent(event: JamEvent) {
        scope.launch { events.send(event) }
    }

    private fun ensureForegroundService() {
        runCatching {
            appContext.startForegroundService(Intent(appContext, MusicPlaybackService::class.java))
        }
    }

    private fun maybeStopIdleService() {
        if (playback.nowPlaying.value == null || playback.queue.value.isEmpty()) {
            runCatching {
                appContext.stopService(Intent(appContext, MusicPlaybackService::class.java))
            }
        }
    }

    private fun acquireWifiLock() {
        if (wifiLock?.isHeld == true) return
        runCatching {
            val wifi = appContext.applicationContext
                .getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return
            wifiLock = wifi.createWifiLock(
                WifiManager.WIFI_MODE_FULL_HIGH_PERF,
                "sofi-fy:jam",
            ).apply {
                setReferenceCounted(false)
                acquire()
            }
        }
    }

    private fun releaseWifiLock() {
        runCatching { wifiLock?.let { if (it.isHeld) it.release() } }
        wifiLock = null
    }

    private fun acquireMulticastLock() {
        if (multicastLock?.isHeld == true) return
        runCatching {
            val wifi = appContext.applicationContext
                .getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return
            multicastLock = wifi.createMulticastLock("sofi-fy:jam-nsd").apply {
                setReferenceCounted(false)
                acquire()
            }
        }
    }

    private fun releaseMulticastLock() {
        runCatching { multicastLock?.let { if (it.isHeld) it.release() } }
        multicastLock = null
    }

    private fun registerNetworkCallback() {
        if (networkCallback != null) return
        val cm = connectivityManager ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onLost(network: Network) {
                mainHandler.post {
                    scope.launch {
                        delay(650)
                        if (cm.activeNetwork == null) sendEvent(JamEvent.NetworkLost)
                    }
                }
            }
        }
        networkCallback = callback
        runCatching { cm.registerDefaultNetworkCallback(callback) }
            .onFailure { networkCallback = null }
    }

    private fun unregisterNetworkCallback() {
        networkCallback?.let { callback ->
            runCatching { connectivityManager?.unregisterNetworkCallback(callback) }
        }
        networkCallback = null
    }

    private fun stopDiscoveryInternal() {
        nsd.stopDiscovery()
        discoveryFingerprint = null
        _state.update { it.copy(discovering = false, discoveredHosts = emptyList()) }
    }

    // =====================================================================
    // Internal types
    // =====================================================================

    private data class HostPlaybackKey(
        val nowId: String?,
        val playing: Boolean,
        val queueSize: Int,
        val queueFirstId: String?,
        val queueLastId: String?,
        val index: Int,
    )

    private class HostConn(
        val ws: WebSocket,
        val ip: String,
        var pendingId: String? = null,
        var guestId: String? = null,
    )

    private data class PendingGuest(
        val id: String,
        val name: String,
        val fingerprint: String,
        val ws: WebSocket,
        val ip: String,
        val createdAt: Long,
    )

    private class Participant(
        val guestId: String,
        val name: String,
        val token: String,
        var ws: WebSocket,
        val ip: String,
    )

    private class PinFailure(
        var failures: Int = 0,
        var blockedUntil: Long = 0L,
    )

    private data class AddedBy(
        val guestId: String,
        val name: String,
    )

    private sealed interface JamEvent {
        data class HostWsMessage(val ws: WebSocket, val text: String) : JamEvent
        data class HostWsClosed(val ws: WebSocket) : JamEvent
        data class HostServerError(val error: Throwable) : JamEvent
        data class PendingExpired(val pendingId: String) : JamEvent
        data class GuestWsOpen(val client: JamGuestClient) : JamEvent
        data class GuestWsMessage(val client: JamGuestClient, val text: String) : JamEvent
        data class GuestWsClosed(val client: JamGuestClient, val reason: String) : JamEvent
        data class GuestWsError(val client: JamGuestClient, val error: Throwable) : JamEvent
        data class GuestConnectTimeout(val client: JamGuestClient) : JamEvent
        data object NetworkLost : JamEvent
    }

    companion object {
        private const val TAG = "JamManager"
        private const val DEFAULT_PORT = 8899
        private const val MAX_SNAPSHOT_QUEUE = 100
        private const val MAX_GUESTS = 8
        private const val MAX_PENDING = 8
        private const val MAX_CONNECTIONS = 32
        private const val MAX_PIN_FAILURES = 5
        private const val PIN_BLOCK_MS = 30_000L
        private const val PENDING_TIMEOUT_MS = 60_000L
        private const val CONNECT_TIMEOUT_MS = 10_000L
        private const val JOIN_RATE_LIMIT = 8
        private const val ADD_RATE_LIMIT = 8
        private const val VOTE_RATE_LIMIT = 12
        private val SAFE_REMOTE_ID = Regex("^[A-Za-z0-9._-]{1,128}$")
    }
}
