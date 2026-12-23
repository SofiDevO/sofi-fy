package com.sofi.music.provider.jellyfin.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class JellyfinAuthRequest(
    val Username: String,
    val Pw: String? = null,
)

@Serializable
data class JellyfinUser(
    val Id: String,
    val Name: String,
    val ServerId: String? = null,
    val ServerName: String? = null,
    /** Permissions of the authenticated user (admin-gated endpoints need it). */
    val Policy: JellyfinUserPolicy? = null,
)

@Serializable
data class JellyfinUserPolicy(
    val IsAdministrator: Boolean? = null,
)

@Serializable
data class JellyfinAuthResponse(
    val User: JellyfinUser,
    val AccessToken: String,
    val ServerId: String,
)

@Serializable
data class JellyfinItemsResponse(
    @SerialName("Items") val items: List<JellyfinItem> = emptyList(),
    @SerialName("TotalRecordCount") val totalRecordCount: Int = 0,
)

/** Response of POST /Playlists — only the new id, not a full item. */
@Serializable
data class JellyfinPlaylistCreationResult(
    val Id: String,
)

@Serializable
data class JellyfinItem(
    val Id: String,
    val Name: String,
    val Type: String,
    val ServerId: String? = null,
    val DateCreated: String? = null,
    val ArtistItems: List<JellyfinNameId>? = null,
    val Album: String? = null,
    val AlbumId: String? = null,
    val ProductionYear: Int? = null,
    val IndexNumber: Int? = null,
    val ParentIndexNumber: Int? = null,
    val Genres: List<String>? = null,
    val RunTimeTicks: Long? = null,
    val Path: String? = null,
    val Container: String? = null,
    val Bitrate: Int? = null,
    @SerialName("ImageTags") val imageTags: Map<String, String>? = null,
    /** Full-bleed artist/album banners. */
    @SerialName("BackdropImageTags") val backdropImageTags: List<String>? = null,
    @SerialName("Tags") val tags: List<String>? = null,
    @SerialName("ProviderIds") val providerIds: Map<String, String>? = null,
    val AlbumPrimaryImageTag: String? = null,
    val UserData: JellyfinUserData? = null,
    val ChildCount: Int? = null,
    val Artist: String? = null,
    /** Album-level artist; the only artist field some libraries populate. */
    val AlbumArtist: String? = null,
    val Overview: String? = null,
    /** Playlist entry id, only present in /Playlists/{id}/Items responses. */
    val PlaylistItemId: String? = null,
)

@Serializable
data class JellyfinNameId(
    val Id: String,
    val Name: String,
)

@Serializable
data class JellyfinUserData(
    val IsFavorite: Boolean? = null,
    val PlayCount: Int? = null,
    val LastPlayedDate: String? = null,
    /** Jellyfin's 0–10 scale; divide by 2 for the app's 0–5 stars. */
    val Rating: Double? = null,
    val PlaybackPositionTicks: Long? = null,
)

// ---- Lyrics ----

@Serializable
data class JellyfinLyricsResponse(
    @SerialName("Lyrics")
    val lyrics: List<JellyfinLyric> = emptyList(),
)

@Serializable
data class JellyfinLyric(
    /** Playback position in 100ns ticks; divide by 10_000 for milliseconds. */
    val Start: Long = 0L,
    val Text: String = "",
)

// ---- Playback reporting (Sessions/Playing*) ----

/** POST /Sessions/Playing */
@Serializable
data class JellyfinPlaybackStartInfo(
    val ItemId: String,
    val PlaySessionId: String,
    val PlayMethod: String = "DirectStream",
)

/** POST /Sessions/Playing/Progress */
@Serializable
data class JellyfinPlaybackProgressInfo(
    val ItemId: String,
    val PlaySessionId: String,
    val PositionTicks: Long,
    val IsPaused: Boolean = false,
    val PlayMethod: String = "DirectStream",
)

/** POST /Sessions/Playing/Stopped */
@Serializable
data class JellyfinPlaybackStopInfo(
    val ItemId: String,
    val PlaySessionId: String,
    val PositionTicks: Long,
)

// ---- playback info (ficha técnica) ----

@Serializable
data class JellyfinPlaybackInfoRequest(
    val UserId: String,
    val MaxStreamingBitrate: Long = 140_000_000L,
    val StartTimeTicks: Long = 0L,
    val AutoOpenLiveStream: Boolean = false,
)

@Serializable
data class JellyfinPlaybackInfoResponse(
    @SerialName("MediaSources") val mediaSources: List<JellyfinMediaSource> = emptyList(),
)

@Serializable
data class JellyfinMediaSource(
    val Id: String? = null,
    val Container: String? = null,
    val Bitrate: Int? = null,
    @SerialName("MediaStreams") val mediaStreams: List<JellyfinMediaStream> = emptyList(),
)

@Serializable
data class JellyfinMediaStream(
    val Type: String? = null,
    val Codec: String? = null,
    val Channels: Int? = null,
    val SampleRate: Int? = null,
    val BitDepth: Int? = null,
    val BitRate: Int? = null,
)

// ---- server administration ----

@Serializable
data class JellyfinPublicInfo(
    val ServerName: String? = null,
    val Version: String? = null,
    val Id: String? = null,
)

/** `GET /ScheduledTasks` — the library scan task is matched by name. */
@Serializable
data class JellyfinTask(
    val Id: String,
    val Name: String? = null,
    val State: String? = null,
    val LastExecutionTime: String? = null,
)

/** `GET /Users/{userId}/Views` — CollectionType == "music" for libraries. */
@Serializable
data class JellyfinUserView(
    val Id: String,
    val Name: String,
    val CollectionType: String? = null,
)

/** `/Users/{id}/Views` answers a QueryResult wrapper (`{"Items": [...]}`) in Jellyfin 12+. */
@Serializable
data class JellyfinViewsResponse(
    @SerialName("Items") val items: List<JellyfinUserView> = emptyList(),
)

// ---- Quick Connect ----

/**
 * Jellyfin's Quick Connect state. The user-facing code is [Code] and the poll
 * reports [Authenticated]; older Emby-shaped fields (CodeName/Authorized) never
 * existed here and made deserialization fail.
 */
@Serializable
data class QuickConnectResult(
    val Secret: String,
    val Code: String = "",
    val Authenticated: Boolean = false,
    @SerialName("DeviceId") val deviceId: String? = null,
    val DeviceName: String? = null,
    val AppName: String? = null,
    val AppVersion: String? = null,
    val DateAdded: String? = null,
)
