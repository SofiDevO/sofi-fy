package com.sofi.music.core.media

/**
 * Resolves a song composite id into a playable URL at read time
 * (URLs embed fresh auth params — resolved lazily so a long queue
 * never uses stale tokens).
 */
interface StreamUrlResolver {
    suspend fun resolve(songId: String): Resolution
}

/**
 * Port for side effects on track completion (play stats + server scrobble).
 * Implemented by core-providers; invoked from the playback service. Keeps
 * core-media free of a dependency on providers.
 */
interface PlaybackStatsSink {
    /** A track advanced away or ended: count + scrobble it. */
    suspend fun onTrackPlayed(songId: String)
}

sealed interface Resolution {
    data class Direct(val url: String) : Resolution
    data class Failure(val message: String) : Resolution
}
