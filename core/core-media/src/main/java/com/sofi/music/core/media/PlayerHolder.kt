package com.sofi.music.core.media

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.ShuffleOrder
import kotlin.random.Random
import com.sofi.music.core.model.PlayableTrack
import com.sofi.music.core.model.PlaybackSource
import com.sofi.music.core.model.STREAM_SCHEME
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient

/**
 * Shared ExoPlayer singleton: the UI talks to this; MusicPlaybackService wraps
 * the same instance in a MediaSession (notification + lock screen for free).
 *
 * All playback starts funnel through [loadMedia] — the single entry point
 * (polymorphic-load-media-entry-point). Nothing outside this class touches
 * [player] directly.
 */
@Singleton
@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
class PlayerHolder @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val resolver: dagger.Lazy<StreamUrlResolver>,
    private val persistence: PlaybackPersistence,
    private val serverQueueSync: dagger.Lazy<ServerQueueSync>,
) : PlaybackController {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    // ---------- Exposed state ----------

    private val _nowPlaying = MutableStateFlow<PlayableTrack?>(null)
    override val nowPlaying: StateFlow<PlayableTrack?> = _nowPlaying.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    override val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _position = MutableStateFlow(0L)
    override val position: StateFlow<Long> = _position.asStateFlow()

    private val _duration = MutableStateFlow(0L)
    override val duration: StateFlow<Long> = _duration.asStateFlow()

    private val _queue = MutableStateFlow<List<PlayableTrack>>(emptyList())
    override val queue: StateFlow<List<PlayableTrack>> = _queue.asStateFlow()

    /** Timeline-space index — published from transition callbacks, never id-matched. */
    private val _currentIndex = MutableStateFlow(-1)
    override val currentIndex: StateFlow<Int> = _currentIndex.asStateFlow()

    private val _shuffleEnabled = MutableStateFlow(false)
    override val shuffleEnabled: StateFlow<Boolean> = _shuffleEnabled.asStateFlow()

    private val _repeatMode = MutableStateFlow(RepeatModeUi.OFF)
    override val repeatMode: StateFlow<RepeatModeUi> = _repeatMode.asStateFlow()

    /** Emits the trackId that just finished/advanced away (stats + scrobble). */
    private val _trackEnded = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val trackEnded: SharedFlow<String> = _trackEnded.asSharedFlow()

    /**
     * The whole queue was consumed (last track ended naturally with
     * repeat off — REPEAT_ONE/ALL loop forever so this never fires then).
     * Emits the last trackId to seed autoplay radio.
     */
    private val _queueEnded = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val queueEnded: SharedFlow<String> = _queueEnded.asSharedFlow()

    /** Artwork accent (ARGB) consumed by the media notification. */
    private val _accentArgb = MutableStateFlow<Int?>(null)
    val accentArgb: StateFlow<Int?> = _accentArgb.asStateFlow()

    private var progressJob: Job? = null
    /** Bookmark throttle for long tracks (30 s, on top of the 5 s save). */
    private var sinceBookmarkMs = 0L
    private var lastTransitionMediaId: String? = null
    private var retryCount = 0
    private val maxRetries = 3
    /** Only 10+ min tracks get bookmarks (audiobooks / long mixes). */
    private val LONG_TRACK_MS = 10L * 60L * 1_000L

    // ---------- Player ----------

    val player: ExoPlayer by lazy { buildPlayer() }

    private fun buildPlayer(): ExoPlayer {
        val okHttp = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()

        val defaultFactory = DefaultDataSource.Factory(appContext, OkHttpDataSource.Factory(okHttp))

        // Lazy resolution: sofi://stream/<id> → real provider URL at read time,
        // so long queues never reuse stale auth params. The resolver runs on
        // Media3's loading thread during open, never on the main thread, so
        // bridging to the suspend resolver here is safe.
        val resolvingFactory = ResolvingDataSource.Factory(defaultFactory) { dataSpec ->
            val uri = dataSpec.uri.toString()
            if (uri.startsWith(STREAM_SCHEME)) {
                val songId = uri.removePrefix(STREAM_SCHEME)
                when (val res = runBlocking { resolver.get().resolve(songId, dataSpec.position) }) {
                    is Resolution.Direct -> dataSpec.buildUpon().setUri(res.url).build()
                    is Resolution.Failure -> throw IOException("Stream resolve failed: ${res.message}")
                }
            } else {
                dataSpec
            }
        }

        // Generous buffers so brief network cuts never stall playback and the
        // next tracks preload for gapless playback.
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 30_000,
                /* maxBufferMs = */ 120_000,
                /* bufferForPlaybackMs = */ 5_000,
                /* bufferForPlaybackAfterRebufferMs = */ 10_000,
            )
            .build()

        return ExoPlayer.Builder(appContext)
            .setMediaSourceFactory(DefaultMediaSourceFactory(resolvingFactory))
            .setLoadControl(loadControl)
            .setSeekBackIncrementMs(5_000)
            .setSeekForwardIncrementMs(10_000)
            .build().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .build(),
                    /* handleAudioFocus = */ true,
                )
                setHandleAudioBecomingNoisy(true)
                setWakeMode(C.WAKE_MODE_NETWORK)
                addListener(playerListener)
            }
    }

    private val playerListener = object : Player.Listener {

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val previousId = lastTransitionMediaId
            val currentId = mediaItem?.mediaId
            // Outgoing track finished/advanced → count + scrobble.
            // REPEAT_ONE: same id, reason AUTO — it WAS heard again, still record it
            // (guard-on-every-trigger-path lesson).
            if (previousId != null && currentId != null &&
                (previousId != currentId || reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)
            ) {
                _trackEnded.tryEmit(previousId)
            }
            lastTransitionMediaId = currentId

            _currentIndex.value = player.currentMediaItemIndex
            _nowPlaying.value = _queue.value.getOrNull(player.currentMediaItemIndex)
            _position.value = 0L
            publishDuration(player.contentDuration)

            heavySave()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _isPlaying.value = isPlaying
            if (isPlaying) {
                retryCount = 0  // Successful playback resets the retry counter.
                startProgressLoop()
            } else {
                stopProgressLoop()
                heavySave()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_READY -> publishDuration(player.duration)
                Player.STATE_ENDED -> {
                    _isPlaying.value = false
                    stopProgressLoop()
                    // Stats + scrobble always; queue-ended seeds radio autoplay.
                    // REPEAT_ONE loops instead of ending, so no double handling.
                    lastTransitionMediaId?.let {
                        _trackEnded.tryEmit(it)
                        if (player.repeatMode == Player.REPEAT_MODE_OFF) _queueEnded.tryEmit(it)
                    }
                    lastTransitionMediaId = null
                }
                else -> Unit
            }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _shuffleEnabled.value = shuffleModeEnabled
        }

        // Handle playback errors with automatic retry.
        // Stream URLs expire (Subsonic random salt) or network drops mid-song;
        // without this handler the player enters error state and never recovers.
        override fun onPlayerError(error: PlaybackException) {
            when (error.errorCode) {
                // Transient errors: re-resolve URL and retry.
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
                PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE -> {
                    if (retryCount < maxRetries) {
                        retryCount++
                        retryCurrentItem()
                    } else {
                        retryCount = 0
                        // Out of retries: skip to next track to keep music playing.
                        player.seekToNext()
                    }
                }
                // Unrecoverable: skip to next track.
                else -> {
                    retryCount = 0
                    player.seekToNext()
                }
            }
        }
    }

    /** Re-resolve the stream URL and retry the current item. */
    private fun retryCurrentItem() {
        val index = player.currentMediaItemIndex
        if (index < 0 || index >= _queue.value.size) return
        val track = _queue.value[index]
        val mediaItem = track.toMediaItem()
        // replaceMediaItem triggers ResolvingDataSource to fetch a fresh URL.
        player.replaceMediaItem(index, mediaItem)
        player.prepare()
        player.playWhenReady = true
    }

    /** Duration guard: engine may report C.TIME_UNSET while parsing containers. */
    private fun publishDuration(candidate: Long) {
        if (candidate > 0L) _duration.value = candidate
    }

    // ---------- Progress loop (single job; light save rides it) ----------

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            var sinceSaveMs = 0L
            while (isActive) {
                // 200ms (5Hz) instead of 100ms (10Hz) — half the
                // recompositions with no perceptible UI difference.
                delay(200)
                _position.value = player.contentPosition
                publishDuration(player.contentDuration)
                sinceSaveMs += 200
                if (sinceSaveMs >= 5_000L) {
                    sinceSaveMs = 0
                    val id = player.currentMediaItem?.mediaId
                    val pos = player.contentPosition
                    // Snapshot main-thread-only player state BEFORE
                    // hopping to IO — Media3 kills the app ("Player is
                    // accessed on the wrong thread") if touched off-main.
                    val index = player.currentMediaItemIndex
                    scope.launch(Dispatchers.IO) {
                        persistence.savePosition(id, pos)
                        // Bookmark only long tracks (audiobook-like) and
                        // at most every 30 s — a server bookmark per 5 s would
                        // be abusive. Failures are swallowed in the sink.
                        sinceBookmarkMs += 5_000L
                        val track = _queue.value.getOrNull(index)
                        if (id != null && track != null &&
                            track.durationMs >= LONG_TRACK_MS && sinceBookmarkMs >= 30_000L
                        ) {
                            sinceBookmarkMs = 0L
                            serverQueueSync.get().saveBookmark(id, pos)
                        }
                    }
                }
            }
        }
    }

    private fun stopProgressLoop() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun heavySave() {
        val tracks = _queue.value
        if (tracks.isEmpty()) return
        val id = player.currentMediaItem?.mediaId
        val pos = player.contentPosition
        scope.launch(Dispatchers.IO) {
            persistence.saveQueue(tracks, id, pos)
            // Mirror the queue at lifecycle edges (track change/pause).
            // The sink dedupes identical snapshots and never throws.
            serverQueueSync.get().saveQueue(tracks, id, pos)
        }
    }

    // ---------- PlaybackController: the single entry point ----------

    override fun loadMedia(
        tracks: List<PlayableTrack>,
        startIndex: Int,
        source: PlaybackSource,
        startPositionMs: Long,
    ) {
        if (tracks.isEmpty()) return
        val index = startIndex.coerceIn(0, tracks.lastIndex)

        // QUEUE_TAP operates inside the existing queue — no rebuild.
        if (source == PlaybackSource.QUEUE_TAP) {
            if (index < _queue.value.size) player.seekTo(index, 0L)
            player.play()
            return
        }

        _queue.value = tracks
        player.clearMediaItems()
        // Autoplay is derived from the discriminator, never passed ad hoc.
        val autoplay = source != PlaybackSource.RESTORE
        player.setMediaItems(tracks.map { it.toMediaItem() }, index, startPositionMs.coerceAtLeast(0L))
        // Songs loaded while shuffle is already on must keep the current item
        // first in the shuffle order, otherwise the queue can end early.
        if (player.shuffleModeEnabled) pinShuffleOrderAtCurrent()
        player.playWhenReady = autoplay
        player.prepare()

        _currentIndex.value = index
        _nowPlaying.value = tracks.getOrNull(index)
        _position.value = startPositionMs.coerceAtLeast(0L)
        publishDuration(tracks.getOrNull(index)?.durationMs ?: 0L)
        heavySave()
        if (autoplay) ensureServiceAlive()
    }

    override fun play() {
        // Ensure the player is prepared before playing. After app
        // restart, restoreIfIdle() loads items but the player may not be
        // in a playable state yet.
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        player.play()
        ensureServiceAlive()
    }

    override fun pause() = player.pause()

    override fun togglePlayPause() {
        val target = !player.isPlaying
        // Optimista: `_isPlaying` lo confirma el listener de Media3, que llega
        // de forma asíncrona. Sin esto, el widget (y cualquier observador que
        // repinte al instante) lee el valor viejo y el icono se queda "pegado".
        if (target) play() else player.pause()
        _isPlaying.value = target
    }

    override fun addToQueue(tracks: List<PlayableTrack>) {
        if (tracks.isEmpty()) return
        // Nothing loaded yet: behave like a normal play instead of an invisible
        // queue (the user pressed "add to queue" expecting sound eventually).
        if (_queue.value.isEmpty()) {
            loadMedia(tracks, 0, PlaybackSource.SONG_CLICK)
            return
        }
        player.addMediaItems(tracks.map { it.toMediaItem() })
        _queue.value = _queue.value + tracks
        heavySave()
    }

    // Changing track (next/previous, swipe or transport buttons) resumes
    // playback: skipping while paused should start the new song, not stay
    // silent. `play()` is a no-op when playback is already running.
    override fun seekToNext() {
        player.seekToNext()
        player.play()
    }

    override fun seekToPrevious() {
        if (player.contentPosition > 3_000) player.seekTo(0) else player.seekToPrevious()
        player.play()
    }

    // Swipe gestures must ALWAYS change tracks, never restart the
    // current one. seekToPrevious() restarts if >3s into the track.
    override fun nextTrack() {
        if (player.hasNextMediaItem()) {
            player.seekToNextMediaItem()
            player.play()
        }
    }

    override fun previousTrack() {
        if (player.hasPreviousMediaItem()) {
            player.seekToPreviousMediaItem()
            player.play()
        }
    }

    override fun peekNextTrack(): PlayableTrack? =
        _queue.value.getOrNull(player.nextMediaItemIndex)

    override fun peekPreviousTrack(): PlayableTrack? =
        _queue.value.getOrNull(player.previousMediaItemIndex)

    override fun seekToTimelineIndex(index: Int) {
        if (index in _queue.value.indices) player.seekTo(index, 0L)
    }

    override fun seekTo(positionMs: Long) {
        player.seekTo(positionMs)
        _position.value = positionMs
    }

    override fun removeAt(index: Int) {
        if (index !in _queue.value.indices || _queue.value.size == 1) return
        player.removeMediaItem(index)
        _queue.value = _queue.value.toMutableList().also { it.removeAt(index) }
        _currentIndex.value = player.currentMediaItemIndex
        heavySave()
    }

    override fun stopAndClearQueue() {
        player.stop()
        player.clearMediaItems()
        _queue.value = emptyList()
        _nowPlaying.value = null
        _currentIndex.value = -1
        _position.value = 0L
        _duration.value = 0L
        // Persisted session must not resurrect a removed server's track.
        scope.launch(Dispatchers.IO) { persistence.clear() }
    }

    override fun setShuffleEnabled(enabled: Boolean) {
        if (enabled && !player.shuffleModeEnabled) pinShuffleOrderAtCurrent()
        player.shuffleModeEnabled = enabled
    }

    /**
     * Media3's default shuffle order built on setShuffleModeEnabled(true) does
     * NOT pin the current item first: it can land near the tail of the shuffled
     * order, so playback ends (with repeat OFF) while most of the queue is
     * still unplayed. Pin the current timeline index first and shuffle the rest.
     */
    private fun pinShuffleOrderAtCurrent() {
        val count = player.mediaItemCount
        if (count <= 1) return
        val current = player.currentMediaItemIndex.coerceIn(0, count - 1)
        val order = intArrayOf(current) + (0 until count).filter { it != current }.shuffled().toIntArray()
        player.setShuffleOrder(ShuffleOrder.DefaultShuffleOrder(order, Random.nextLong()))
    }

    override fun setAccentArgb(argb: Int?) {
        _accentArgb.value = argb
    }

    /**
     * Full stop from the notification — halts playback, clears the queue
     * and resets the exposed state so the in-app mini player hides too.
     */
    fun stopAndClear() {
        stopProgressLoop()
        player.stop()
        player.clearMediaItems()
        _queue.value = emptyList()
        _nowPlaying.value = null
        _isPlaying.value = false
        _position.value = 0L
        _duration.value = 0L
        _currentIndex.value = -1
        _accentArgb.value = null
        lastTransitionMediaId = null
    }

    override fun cycleRepeatMode() {
        _repeatMode.value = when (player.repeatMode) {
            Player.REPEAT_MODE_OFF -> { player.repeatMode = Player.REPEAT_MODE_ALL; RepeatModeUi.ALL }
            Player.REPEAT_MODE_ALL -> { player.repeatMode = Player.REPEAT_MODE_ONE; RepeatModeUi.ONE }
            else -> { player.repeatMode = Player.REPEAT_MODE_OFF; RepeatModeUi.OFF }
        }
    }

    // ---------- Restore ----------

    /**
     * Cold-start restore (playback-position-persist-restore): snapshot FIRST,
     * then enqueue with RESTORE (no autoplay). Index must point at the saved
     * track or the whole queue shifts.
     *
     * If the player can't be prepared (e.g. stream URLs expired),
     * clear the state so the mini player hides instead of showing a dead track.
     */
    suspend fun restoreIfIdle() {
        if (player.mediaItemCount > 0) return
        val saved = persistence.load() ?: return
        val index = saved.trackId
            ?.let { id -> saved.tracks.indexOfFirst { it.trackId == id } }
            ?.takeIf { it >= 0 } ?: 0
        loadMedia(saved.tracks, index, PlaybackSource.RESTORE, saved.positionMs)
        // Verify the player actually loaded media. If not, clear state.
        if (player.mediaItemCount == 0) {
            _nowPlaying.value = null
            _queue.value = emptyList()
            _currentIndex.value = -1
        }
    }

    // ---------- Helpers ----------

    private fun PlayableTrack.toMediaItem(): MediaItem = MediaItem.Builder()
        .setMediaId(trackId)
        .setUri(streamKey)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setAlbumTitle(album)
                .setArtworkUri(coverArtUrl?.let { android.net.Uri.parse(it) })
                .build(),
        )
        .build()

    private fun ensureServiceAlive() {
        runCatching {
            // On Android 8+, foreground services must be started with
            // startForegroundService() and the service must call startForeground()
            // within 5 seconds, otherwise the system kills it and playback stops.
            val intent = Intent(appContext, MusicPlaybackService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                appContext.startForegroundService(intent)
            } else {
                appContext.startService(intent)
            }
        }
    }
}
