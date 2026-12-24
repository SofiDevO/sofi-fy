package com.sofi.music.provider.api

/**
 * Enriched, on-demand metadata for one song.
 *
 * Everything is nullable/empty by default: providers return what the server
 * actually exposes and the UI hides rows with no value (clean degradation).
 * This is NOT persisted in Room: it is fetched when the user opens the
 * technical sheet, so a metadata change on the server is visible right away.
 */
data class AudioMetadata(
    val container: String? = null,
    val codec: String? = null,
    val bitrateKbps: Int? = null,
    val sampleRateHz: Int? = null,
    val channels: Int? = null,
    val bitDepth: Int? = null,
    val moods: List<String> = emptyList(),
    val bpm: Int? = null,
    val musicBrainzId: String? = null,
    val backdropUrl: String? = null,
    /** MusicBrainz IDs exposed by the server (ProviderIds on Jellyfin). */
    val musicBrainzTrackId: String? = null,
    val musicBrainzAlbumId: String? = null,
    val musicBrainzArtistId: String? = null,
    val musicBrainzReleaseGroupId: String? = null,
    /** True when the item is an audiobook (Jellyfin AudioBook / Navidrome heuristics). */
    val isAudiobook: Boolean = false,
)
