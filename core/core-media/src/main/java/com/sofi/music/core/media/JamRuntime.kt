package com.sofi.music.core.media

/**
 * Port that lets the foreground [MusicPlaybackService] own the LAN Jam
 * session lifecycle without creating a core-media -> feature-jam dependency.
 *
 * The implementation (feature-jam) registers itself through Hilt. Every
 * [MusicPlaybackService] instance ends an active session when the service is
 * stopped or destroyed so a Jam can never outlive its foreground owner.
 */
interface JamRuntime {
    /** True while a Jam session needs the foreground service to stay alive. */
    fun isSessionActive(): Boolean = false

    /** The user pressed stop in the notification or cleared playback. */
    fun onPlaybackStopped() {}

    /** The playback service is being destroyed (task removed while idle, system kill...). */
    fun onServiceDestroyed() {}
}
