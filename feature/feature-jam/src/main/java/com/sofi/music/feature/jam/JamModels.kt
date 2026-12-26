package com.sofi.music.feature.jam

import com.sofi.music.feature.jam.protocol.JamPermissionsDto
import com.sofi.music.feature.jam.protocol.JamSnapshotDto

enum class JamMode {
    IDLE,
    HOSTING,
    GUEST_JOINING,
    GUEST_PENDING,
    GUEST_CONNECTED,
    ENDED,
}

/** A configured Navidrome registration that can host or join a Jam. */
data class JamProviderOption(
    val providerId: String,
    val name: String,
    val serverUrl: String,
    val fingerprint: String,
)

data class JamPendingGuest(
    val id: String,
    val name: String,
)

data class JamParticipantView(
    val guestId: String,
    val name: String,
)

data class DiscoveredHost(
    val serviceName: String,
    val hostName: String,
    val address: String,
    val port: Int,
    val fingerprint: String,
) {
    val addressLabel: String get() = "$address:$port"
}

data class JamUiState(
    val mode: JamMode = JamMode.IDLE,
    val serverFingerprint: String? = null,
    val hostName: String = "",
    val pin: String? = null,
    val hostAddress: String? = null,
    val hostPort: Int? = null,
    val pendingRequests: List<JamPendingGuest> = emptyList(),
    val participants: List<JamParticipantView> = emptyList(),
    val permissions: JamPermissionsDto = JamPermissionsDto(),
    val snapshot: JamSnapshotDto? = null,
    val guestProviderId: String? = null,
    val experimentalListen: Boolean = false,
    val discovering: Boolean = false,
    val discoveredHosts: List<DiscoveredHost> = emptyList(),
    val error: String? = null,
    val message: String? = null,
) {
    val isActiveSession: Boolean
        get() = mode == JamMode.HOSTING ||
            mode == JamMode.GUEST_JOINING ||
            mode == JamMode.GUEST_PENDING ||
            mode == JamMode.GUEST_CONNECTED
}
