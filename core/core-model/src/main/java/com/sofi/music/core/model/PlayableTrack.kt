package com.sofi.music.core.model

import kotlinx.serialization.Serializable

/**
 * Normalized internal playback shape (single entry point for all origins —
 * see polymorphic-load-media-entry-point lesson).
 * `streamKey` is a provider-resolvable identifier: "sofi://stream/<songId>"
 * for remote providers or a direct content:// URI for local files.
 */
@Serializable
data class PlayableTrack(
    val trackId: String,           // Song.id composite
    val title: String,
    val artist: String,
    val album: String,
    val artistId: String? = null,  // R2-10: enables "go to artist" from NowPlaying
    val albumId: String?,
    val coverArtUrl: String?,
    val durationMs: Long,
    val streamKey: String,
)

fun Song.toPlayable(): PlayableTrack = PlayableTrack(
    trackId = id,
    title = title,
    artist = artist,
    album = album,
    artistId = artistId,
    albumId = albumId,
    coverArtUrl = coverArtUrl,
    durationMs = duration,
    streamKey = STREAM_SCHEME + id,
)

const val STREAM_SCHEME = "sofi://stream/"
