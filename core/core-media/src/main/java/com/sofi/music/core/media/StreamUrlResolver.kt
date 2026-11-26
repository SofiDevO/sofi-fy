package com.sofi.music.core.media

import com.sofi.music.core.model.PlayableTrack

/**
 * Resolves a song composite id into a playable URL at read time
 * (URLs embed fresh auth params — resolved lazily so a long queue
 * never uses stale tokens).
 */
interface StreamUrlResolver {
    /**
     * [positionMs] is the DataSpec position on a fresh open (0 on first play,
     * >0 when ExoPlayer reopens after a seek). Used by P1-19 `transcodeOffset`.
     */
    suspend fun resolve(songId: String, positionMs: Long = 0): Resolution
}

/**
 * Port for side effects on track completion (play stats + server scrobble).
 * Implemented by core-providers; invoked from the playback service. Keeps
 * core-media free of a dependency on providers.
 */
interface PlaybackStatsSink {
    /** A track advanced away or ended: count + scrobble it. */
    suspend fun onTrackPlayed(songId: String)

    /** P1-17: the queue was consumed; append radio if autoplay is on. */
    suspend fun onQueueEnded(lastTrackId: String)

    /** P0-76: live session reporting (server "Now Playing" + resume position). */
    suspend fun onPlaybackStart(songId: String, playSessionId: String)

    suspend fun onPlaybackProgress(
        songId: String,
        playSessionId: String,
        positionMs: Long,
        paused: Boolean,
    )

    suspend fun onPlaybackStopped(songId: String, playSessionId: String, positionMs: Long)
}

/**
 * P1-16: mirror the playback session to the connected server so another
 * device can continue. Implemented in core-providers; injected as a Lazy so
 * core-media stays independent of provider implementations. Every call MUST
 * be best-effort (network failure never affects playback).
 */
interface ServerQueueSync {
    suspend fun saveQueue(tracks: List<PlayableTrack>, currentTrackId: String?, positionMs: Long)

    /** Only called for long tracks (audiobook-like); throttled by the caller. */
    suspend fun saveBookmark(songId: String, positionMs: Long)
}

sealed interface Resolution {
    data class Direct(val url: String) : Resolution
    data class Failure(val message: String) : Resolution
}
