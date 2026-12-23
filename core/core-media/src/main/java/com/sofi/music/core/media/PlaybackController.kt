package com.sofi.music.core.media

import com.sofi.music.core.model.PlayableTrack
import com.sofi.music.core.model.PlaybackSource
import kotlinx.coroutines.flow.StateFlow

/**
 * THE single playback entry point + read-only playback state (port for the
 * presentation layer; implemented by [PlayerHolder]).
 *
 * Every screen — home rows, album, playlist, search, queue sheet — funnels
 * through [loadMedia]; nothing outside PlayerHolder reaches ExoPlayer.
 * Autoplay policy, seeding and persistence live there, once.
 */
interface PlaybackController {

    // ---------- read-only state ----------

    val nowPlaying: StateFlow<PlayableTrack?>
    val isPlaying: StateFlow<Boolean>
    val position: StateFlow<Long>
    val duration: StateFlow<Long>
    val queue: StateFlow<List<PlayableTrack>>
    /** Timeline-space index — never derived by id-matching (shuffle-safe). */
    val currentIndex: StateFlow<Int>
    val shuffleEnabled: StateFlow<Boolean>
    val repeatMode: StateFlow<RepeatModeUi>

    // ---------- commands ----------

    /**
     * @param startIndex index into [tracks] (timeline space)
     * @param source origin discriminator — drives autoplay policy
     * @param startPositionMs snapshot read BEFORE this call (restore path only)
     */
    fun loadMedia(
        tracks: List<PlayableTrack>,
        startIndex: Int,
        source: PlaybackSource,
        startPositionMs: Long = 0L,
    )

    fun play()
    fun pause()
    fun togglePlayPause()

    /** Append tracks to the queue without restarting the current playback. */
    fun addToQueue(tracks: List<PlayableTrack>)
    fun seekToNext()
    fun seekToPrevious()

    /** Always change track (for swipe gestures). Never restarts current. */
    fun nextTrack()
    fun previousTrack()

    /**
     * Track that would play on next/previous, honouring shuffle and repeat
     * (read-only: no side effects). Used to preview the real neighbor.
     */
    fun peekNextTrack(): PlayableTrack?
    fun peekPreviousTrack(): PlayableTrack?
    fun seekToTimelineIndex(index: Int)
    fun seekTo(positionMs: Long)
    fun removeAt(index: Int)

    /** Stop playback and drop the whole queue (e.g. its server was removed). */
    fun stopAndClearQueue()
    fun setShuffleEnabled(enabled: Boolean)
    fun cycleRepeatMode()

    /**
     * Publishes the current artwork accent (ARGB) for the media
     * notification. Optional for non-PlayerHolder implementations.
     */
    fun setAccentArgb(argb: Int?) {}
}

enum class RepeatModeUi { OFF, ALL, ONE }
