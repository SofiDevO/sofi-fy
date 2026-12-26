package com.sofi.music.feature.jam.protocol

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

const val JAM_PROTOCOL_VERSION = 1
const val JAM_PROVIDER_TYPE = "NAVIDROME"
const val HOST_GUEST_ID = "host"

/** Sanitized wire snapshot: never carries stream URLs, cover URLs, tokens or credentials. */
@Serializable
data class JamTrackRef(
    val providerType: String = JAM_PROVIDER_TYPE,
    val serverFingerprint: String,
    val remoteSongId: String,
)

@Serializable
data class JamPermissionsDto(
    val allowGuestAdd: Boolean = true,
    val allowVoteSkip: Boolean = true,
    val voteSkipThresholdPercent: Int = 50,
)

@Serializable
data class JamParticipantDto(
    val guestId: String,
    val name: String,
)

@Serializable
data class JamQueueEntryDto(
    val entryId: String,
    val remoteSongId: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val addedBy: String,
    val addedByName: String,
)

@Serializable
data class JamNowPlayingDto(
    val entryId: String,
    val remoteSongId: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val addedBy: String,
    val addedByName: String,
    val positionMs: Long,
    val isPlaying: Boolean,
    val anchorAtMs: Long,
)

@Serializable
data class JamSnapshotDto(
    val revision: Long,
    val serverFingerprint: String,
    val hostName: String,
    val queue: List<JamQueueEntryDto> = emptyList(),
    val nowPlaying: JamNowPlayingDto? = null,
    val permissions: JamPermissionsDto = JamPermissionsDto(),
    val participants: List<JamParticipantDto> = emptyList(),
    val votes: Int = 0,
    val requiredVotes: Int = 0,
    val currentEntryId: String? = null,
)

@Serializable
sealed interface JamMessage

@Serializable
@SerialName("joinRequest")
data class JoinRequest(
    val version: Int = JAM_PROTOCOL_VERSION,
    val guestName: String,
    val serverFingerprint: String,
    val pin: String,
) : JamMessage

@Serializable
@SerialName("joinPending")
data class JoinPending(
    val hostName: String,
) : JamMessage

@Serializable
@SerialName("joinAccepted")
data class JoinAccepted(
    val guestId: String,
    val token: String,
    val hostName: String,
    val serverFingerprint: String,
    val snapshot: JamSnapshotDto,
) : JamMessage

@Serializable
@SerialName("joinRejected")
data class JoinRejected(
    val reason: String,
) : JamMessage

@Serializable
@SerialName("resume")
data class ResumeRequest(
    val guestId: String,
    val token: String,
) : JamMessage

@Serializable
@SerialName("addTrack")
data class AddTrack(
    val requestId: Int,
    val track: JamTrackRef,
) : JamMessage

@Serializable
@SerialName("voteSkip")
data class VoteSkip(
    val requestId: Int,
    val entryId: String? = null,
) : JamMessage

@Serializable
@SerialName("leave")
data object LeaveJam : JamMessage

@Serializable
@SerialName("actionResult")
data class ActionResult(
    val requestId: Int,
    val ok: Boolean,
    val message: String? = null,
) : JamMessage

@Serializable
@SerialName("snapshot")
data class SnapshotMessage(
    val snapshot: JamSnapshotDto,
) : JamMessage

@Serializable
@SerialName("kicked")
data class Kicked(
    val reason: String,
) : JamMessage

@Serializable
@SerialName("sessionEnded")
data class SessionEnded(
    val reason: String,
) : JamMessage

object JamWire {
    val json = Json {
        classDiscriminator = "type"
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    fun encode(message: JamMessage): String = json.encodeToString(JamMessage.serializer(), message)

    fun decode(text: String): JamMessage? = runCatching {
        json.decodeFromString(JamMessage.serializer(), text)
    }.getOrNull()
}
