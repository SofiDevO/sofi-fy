package com.sofi.music.core.media

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.PowerManager
import android.util.Log
import android.util.LruCache
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.media.app.NotificationCompat.MediaStyle
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.sofi.music.core.media.R
import com.sofi.music.core.model.PlayableTrack
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Hosts the MediaSession around the shared PlayerHolder ExoPlayer.
 *
 * The notification is posted by the service itself. Media3's own
 * notification manager only wires up once a MediaController connects, which
 * this app doesn't do (it drives the shared ExoPlayer directly), so relying on
 * it left the placeholder notification visible forever.
 */
@AndroidEntryPoint
@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
class MusicPlaybackService : MediaSessionService() {

    @Inject
    lateinit var holder: PlayerHolder

    @Inject
    lateinit var statsSink: dagger.Lazy<PlaybackStatsSink>

    @Inject
    lateinit var jamRuntime: dagger.Lazy<JamRuntime>

    private var mediaSession: MediaSession? = null
    private var foregroundStarted = false

    private val powerManager: PowerManager? by lazy { getSystemService(PowerManager::class.java) }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        // Create the notification channel (mandatory on Android 8+).
        createNotificationChannel()
        // Promote to foreground IMMEDIATELY with a placeholder notification.
        // When using startForegroundService(), Android requires startForeground()
        // within 5 seconds. If no controller connects in time, the system kills
        // the service with ForegroundServiceDidNotStartInTimeException.
        promoteToForeground(buildPlaceholderNotification())
        // Create the MediaSession eagerly so onGetSession() can return it immediately.
        ensureMediaSession()
        // Keep the media mini player in sync with the shared player.
        observePlayer()
        // Track-completion side effects (play count + server scrobble) are
        // wired once, at the service boundary — the only consumer.
        serviceScope.launch {
            holder.trackEnded.collect { songId ->
                runCatching { statsSink.get().onTrackPlayed(songId) }
            }
        }
        // Queue consumed → radio autoplay (the sink checks the pref).
        serviceScope.launch {
            holder.queueEnded.collect { songId ->
                runCatching { statsSink.get().onQueueEnded(songId) }
            }
        }
        // Live session reporting (dashboard Now Playing + resume).
        observePlaybackReporting()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.playback_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Playback controls and current track info"
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                enableVibration(false)
                enableLights(false)
            }
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    /** Placeholder notification to satisfy startForeground() immediately. */
    private fun buildPlaceholderNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_media_play)
            .setContentTitle(getString(R.string.playback_channel_name))
            .setContentIntent(openAppIntent())
            .setOngoing(true)
            .build()
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        this,
        SESSION_ACTIVITY_CODE,
        Intent().setComponent(ComponentName(packageName, MAIN_ACTIVITY)),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun ensureMediaSession() {
        if (mediaSession == null) {
            // Keep the Media3 provider too (used if a controller ever connects).
            setMediaNotificationProvider(
                AccentMediaNotificationProvider(this) { holder.accentArgb.value },
            )
            mediaSession = MediaSession.Builder(this, holder.player)
                .setSessionActivity(openAppIntent())
                .build()
        }
    }

    /**
     * Rebuild the mini player on player state changes. The 1 Hz position
     * sample only refreshes the playhead while the screen is interactive:
     * with the screen off nobody reads the notification, and rebuilding
     * RemoteViews with large bitmaps every second hammered the binder and
     * native heap (probable cause of the Android 13 background process kill
     * after ~2 tracks).
     * Bitmaps are cached by accent/cover, so state changes reuse them.
     */
    @OptIn(FlowPreview::class)
    private fun observePlayer() {
        serviceScope.launch {
            var lastStateKey: String? = null
            var lastProgress = -1
            var coverInitialized = false
            var coverKey: String? = null
            var cover: Bitmap? = null

            combine(
                holder.nowPlaying,
                holder.isPlaying,
                holder.accentArgb,
                // 1 Hz progress ticks so the thin bar moves while visible;
                // state changes (track/play/accent) still post immediately.
                holder.position.sample(1_000),
            ) { track, playing, accent, position ->
                TrackState(track, playing, accent, position)
            }.collect { (track, playing, accent, position) ->
                if (track == null) {
                    // While a LAN Jam session is active (hosting with no queue
                    // yet, or a guest controlling the host), keep the
                    // foreground placeholder notification instead of cancelling
                    // it under the foreground service.
                    val jamActive = runCatching { jamRuntime.get().isSessionActive() }
                        .getOrDefault(false)
                    if (!jamActive) {
                        runCatching {
                            NotificationManagerCompat.from(this@MusicPlaybackService)
                                .cancel(MEDIA_NOTIFICATION_ID)
                        }
                    }
                    lastStateKey = null
                    lastProgress = -1
                    coverInitialized = false
                    cover = null
                    return@collect
                }
                val effectiveAccent = accent ?: DEFAULT_ACCENT
                val durationMs = holder.duration.value
                val positionMs = displayPosition(track, playing, position)
                val progress = if (durationMs > 0L) {
                    ((positionMs.toFloat() / durationMs) * 1000f).toInt().coerceIn(0, 1000)
                } else {
                    0
                }
                val stateKey = "${track.trackId}|${track.title}|${track.artist}|$playing|$effectiveAccent"
                val stateChanged = stateKey != lastStateKey
                val interactive = powerManager?.isInteractive ?: true
                if (!stateChanged && (!interactive || progress == lastProgress)) return@collect

                if (!coverInitialized || track.coverArtUrl != coverKey) {
                    cover = withContext(Dispatchers.IO) { fetchArtwork(track.coverArtUrl) }
                    coverKey = track.coverArtUrl
                    coverInitialized = true
                }
                val notification = runCatching {
                    buildMediaNotification(
                        track = track,
                        isPlaying = playing,
                        accentArgb = effectiveAccent,
                        cover = cover,
                        positionMs = positionMs,
                        durationMs = durationMs,
                    )
                }.getOrElse { error ->
                    Log.w(TAG, "No se pudo construir la notificación", error)
                    return@collect
                }
                postNotification(notification, foreground = stateChanged || !foregroundStarted)
                lastStateKey = stateKey
                lastProgress = progress
            }
        }
    }

    private data class TrackState(
        val track: PlayableTrack?,
        val playing: Boolean,
        val accent: Int?,
        val positionMs: Long,
    )

    // ---------- server session reporting ----------

    private var reportSessionId: String? = null
    private var reportSongId: String? = null
    private var reportLastPosMs: Long = 0L
    private var reportWasPlaying: Boolean = false

    /**
     * One stable PlaySessionId per track. Start on track change, Progress
     * every 15 s while playing (+ paused/resumed flaps), Stopped when the
     * track is replaced or cleared. Natural completion is NOT stopped here —
     * it goes through scrobble → markPlayed (single counting path).
     * Everything is fire-and-forget: reporting never blocks playback.
     */
    private fun observePlaybackReporting() {
        serviceScope.launch {
            holder.nowPlaying.collect { track ->
                val prevId = reportSongId
                val prevSession = reportSessionId
                if (track == null) {
                    // Queue ended / cleared / manual stop: close the session.
                    if (prevId != null && prevSession != null) {
                        runCatching {
                            statsSink.get().onPlaybackStopped(prevId, prevSession, reportLastPosMs)
                        }
                    }
                    reportSongId = null
                    reportSessionId = null
                } else if (track.trackId != prevId) {
                    // New track (incl. auto-advance): the previous one is
                    // counted via scrobble → markPlayed, never Stopped here.
                    reportSongId = track.trackId
                    val session = java.util.UUID.randomUUID().toString()
                    reportSessionId = session
                    reportLastPosMs = 0L
                    runCatching { statsSink.get().onPlaybackStart(track.trackId, session) }
                }
            }
        }
        serviceScope.launch {
            while (true) {
                kotlinx.coroutines.delay(15_000)
                val id = reportSongId ?: continue
                val session = reportSessionId ?: continue
                if (!holder.isPlaying.value) continue
                val pos = holder.position.value
                reportLastPosMs = pos
                runCatching { statsSink.get().onPlaybackProgress(id, session, pos, false) }
            }
        }
        serviceScope.launch {
            holder.isPlaying.collect { playing ->
                val was = reportWasPlaying
                reportWasPlaying = playing
                val id = reportSongId ?: return@collect
                val session = reportSessionId ?: return@collect
                if (was && !playing) {
                    val pos = holder.position.value
                    reportLastPosMs = pos
                    runCatching { statsSink.get().onPlaybackProgress(id, session, pos, true) }
                } else if (!was && playing) {
                    val pos = holder.position.value
                    reportLastPosMs = pos
                    runCatching { statsSink.get().onPlaybackProgress(id, session, pos, false) }
                }
            }
        }
    }

    // Progress continuity — the player's sampled position is only used
    // for track changes/seeks; between ticks we advance from elapsed realtime.
    private var progressTrackId: String? = null
    private var progressAnchorMs = 0L
    private var progressTickMs = 0L

    private fun displayPosition(track: PlayableTrack, playing: Boolean, reportedMs: Long): Long {
        val now = android.os.SystemClock.elapsedRealtime()
        if (progressTrackId != track.trackId) {
            progressTrackId = track.trackId
            progressAnchorMs = reportedMs
            progressTickMs = now
            return reportedMs
        }
        val candidate = progressAnchorMs + if (playing) (now - progressTickMs).coerceAtLeast(0) else 0L
        // A seek (>2 s divergence) or an actual jump re-anchors the bar.
        if (kotlin.math.abs(reportedMs - candidate) > 2_000) {
            progressAnchorMs = reportedMs
            progressTickMs = now
            return reportedMs
        }
        progressAnchorMs = candidate
        progressTickMs = now
        return candidate
    }

    /** Small in-memory artwork cache for the notification cover. */
    private val artworkCache = object : LinkedHashMap<String, Bitmap>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>): Boolean =
            size > 6
    }

    /** Accent-tinted card backgrounds: one per accent instead of one per tick. */
    private val cardBackgroundCache = object : LruCache<Int, Bitmap>(4) {}

    /** Blurred covers keyed by cover URL, reused by both card layouts. */
    private val blurredCoverCache = object : LruCache<String, Bitmap>(4) {}

    private fun fetchArtwork(url: String?): Bitmap? {
        if (url.isNullOrBlank()) return null
        synchronized(artworkCache) { artworkCache[url]?.let { return it } }
        val bitmap = runCatching { decodeBoundedArtwork(url) }.getOrNull() ?: return null
        synchronized(artworkCache) { artworkCache[url] = bitmap }
        return bitmap
    }

    /** Cache-only lookup for main-thread callers (onTaskRemoved). */
    private fun cachedArtwork(url: String?): Bitmap? {
        if (url.isNullOrBlank()) return null
        return synchronized(artworkCache) { artworkCache[url] }
    }

    /**
     * Decode at most [ARTWORK_MAX_PX] on the long edge. The notification only
     * shows a 56-60 dp cover and a ~160 dp blurred backdrop; decoding the
     * original multi-megapixel art (or caching blurred copies at source size)
     * bloated the heap and binder payloads.
     */
    private fun decodeBoundedArtwork(url: String): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        var bytes: ByteArray? = null
        var filePath: String? = null
        when {
            url.startsWith("content://") -> {
                bytes = contentResolver.openInputStream(android.net.Uri.parse(url))
                    ?.use { it.readBytes() }
            }
            url.startsWith("file://") -> filePath = url.removePrefix("file://")
            else -> {
                val connection = java.net.URL(url).openConnection()
                connection.connectTimeout = 8_000
                connection.readTimeout = 8_000
                bytes = connection.getInputStream().use { it.readBytes() }
            }
        }
        if (filePath != null) {
            BitmapFactory.decodeFile(filePath, bounds)
        } else {
            val data = bytes ?: return null
            BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        while (longest / sample > ARTWORK_MAX_PX) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return if (filePath != null) {
            BitmapFactory.decodeFile(filePath, options)
        } else {
            val data = bytes ?: return null
            BitmapFactory.decodeByteArray(data, 0, data.size, options)
        }
    }

    /** Cheap blur via down/upscale (no RenderScript, no dependency). */
    private fun blurredCover(url: String?, bitmap: Bitmap?): Bitmap? {
        bitmap ?: return null
        if (!url.isNullOrBlank()) blurredCoverCache.get(url)?.let { return it }
        val w = (bitmap.width / 8).coerceAtLeast(1)
        val h = (bitmap.height / 8).coerceAtLeast(1)
        val small = Bitmap.createScaledBitmap(bitmap, w, h, true)
        val blurred = Bitmap.createScaledBitmap(small, bitmap.width, bitmap.height, true)
        if (small !== bitmap) small.recycle()
        if (!url.isNullOrBlank()) blurredCoverCache.put(url, blurred)
        return blurred
    }

    /** Muted accent used as the notification card background. */
    private fun mutedAccentBackground(accent: Int): Int =
        androidx.core.graphics.ColorUtils.blendARGB(accent, 0xFF161618.toInt(), 0.45f)

    /** Dark card when the muted accent background is dark (light text on top). */
    private fun isDarkCard(accent: Int): Boolean =
        androidx.core.graphics.ColorUtils.calculateLuminance(mutedAccentBackground(accent)) < 0.5f

    /**
     * Rounded accent-tinted background bitmap. RemoteViews cannot tint shape
     * drawables, so we generate the bitmap at runtime (fitXY scales it; corners
     * scale proportionally).
     */
    private fun cardBackgroundBitmap(
        accent: Int,
        widthPx: Int = 720,
        heightPx: Int = 276,
        radiusPx: Float = 60f,
    ): Bitmap {
        cardBackgroundCache.get(accent)?.let { return it }
        val start = androidx.core.graphics.ColorUtils.blendARGB(accent, 0xFF141416.toInt(), 0.40f)
        val end = androidx.core.graphics.ColorUtils.blendARGB(accent, 0xFF222228.toInt(), 0.55f)
        val bitmap = Bitmap.createBitmap(
            widthPx, heightPx, Bitmap.Config.ARGB_8888,
        )
        val canvas = android.graphics.Canvas(bitmap)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.LinearGradient(
                0f, 0f, widthPx.toFloat(), heightPx.toFloat(),
                start, end, android.graphics.Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(
            0f, 0f, widthPx.toFloat(), heightPx.toFloat(), radiusPx, radiusPx, paint,
        )
        cardBackgroundCache.put(accent, bitmap)
        return bitmap
    }

    /**
     * Dynamic card theme. The background is an accent-tinted
     * muted gradient (runtime bitmap) so the cover art color shows through
     * while keeping text readable. Accent stays on the edge strip and
     * transport icons.
     */
    private fun applyCardTheme(views: android.widget.RemoteViews, accent: Int): Boolean {
        val darkCard = isDarkCard(accent)
        val titleColor = if (darkCard) 0xFFF2F2F2.toInt() else 0xFF1A1A1A.toInt()
        val subtitleColor = if (darkCard) 0xFFBFBFBF.toInt() else 0xFF666666.toInt()
        views.setImageViewBitmap(R.id.card_bg, cardBackgroundBitmap(accent))
        views.setTextColor(R.id.title, titleColor)
        views.setTextColor(R.id.artist, subtitleColor)
        val iconTint = if (darkCard) titleColor else subtitleColor
        // btn_stop only exists in the big layout; it is tinted there.
        listOf(R.id.btn_prev, R.id.btn_toggle, R.id.btn_next).forEach { id ->
            views.setInt(id, "setColorFilter", iconTint)
        }
        return darkCard
    }

    private fun servicePendingIntent(action: String, requestCode: Int): PendingIntent =
        PendingIntent.getService(
            this,
            requestCode,
            Intent(this, MusicPlaybackService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    /**
     * Single choke point for (re)asserting foreground, with the
     * explicit mediaPlayback type on Q+ and a guard against background-start
     * crashes on S+. Log failures: swallowing them silently used to leave the
     * service unprotected with no clue in logcat.
     */
    private fun promoteToForeground(notification: Notification) {
        val result = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    MEDIA_NOTIFICATION_ID,
                    notification,
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
                )
            } else {
                startForeground(MEDIA_NOTIFICATION_ID, notification)
            }
        }
        result.onSuccess { foregroundStarted = true }
            .onFailure { Log.w(TAG, "startForeground falló", it) }
    }

    /**
     * State changes re-assert foreground; 1 Hz playhead ticks only notify
     * (same id) so the system isn't asked to re-promote the service every
     * second while the screen is on.
     */
    @SuppressLint("MissingPermission")
    private fun postNotification(notification: Notification, foreground: Boolean) {
        if (foreground) {
            promoteToForeground(notification)
            return
        }
        val manager = NotificationManagerCompat.from(this)
        // On Android 13+ POST_NOTIFICATIONS may be denied; notify() is a
        // no-op then (FGS promotion still happens via startForeground).
        if (!manager.areNotificationsEnabled()) return
        runCatching {
            manager.notify(MEDIA_NOTIFICATION_ID, notification)
        }.onFailure { Log.w(TAG, "No se pudo actualizar la notificación", it) }
    }

    private fun buildMediaNotification(
        track: PlayableTrack,
        isPlaying: Boolean,
        accentArgb: Int?,
        cover: android.graphics.Bitmap?,
        positionMs: Long,
        durationMs: Long,
    ): Notification {
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_media_play)
            .setContentTitle(track.title)
            .setContentText(track.artist)
            .setContentIntent(openAppIntent())
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setOngoing(isPlaying)
            // No compat actions — the custom RemoteViews own the
            // controls; mixing both duplicated the buttons in the shade.
            .setCustomContentView(buildCompactView(track, isPlaying, accentArgb ?: DEFAULT_ACCENT, cover))
            .setCustomBigContentView(
                buildBigView(track, isPlaying, accentArgb ?: DEFAULT_ACCENT, cover, positionMs, durationMs),
            )
            // Keep lock-screen media controls alive via the session token,
            // without the decorated template's extra action row. No setColor:
            // it painted a solid accent wash instead of the glass gradient.

        runCatching {
            mediaSession?.platformToken?.let { token ->
                builder.setStyle(
                    MediaStyle()
                        .setMediaSession(android.support.v4.media.session.MediaSessionCompat.Token.fromToken(token)),
                )
            }
        }

        return builder.build()
    }

    /** Black card + accent edge + artwork + transport (no solid wash). */
    private fun buildCompactView(
        track: PlayableTrack,
        isPlaying: Boolean,
        accent: Int,
        cover: android.graphics.Bitmap?,
    ): android.widget.RemoteViews {
        val views = android.widget.RemoteViews(packageName, R.layout.notification_player)
        applyCardTheme(views, accent)
        views.setTextViewText(R.id.title, track.title)
        views.setTextViewText(R.id.artist, track.artist)
        views.setInt(R.id.accent_strip, "setColorFilter", accent)
        // Symfonium look — enlarged, downsampled-blurred cover on the right.
        blurredCover(track.coverArtUrl, cover)?.let { views.setImageViewBitmap(R.id.cover_bg, it) }
        if (cover != null) {
            views.setImageViewBitmap(R.id.cover, cover)
        } else {
            views.setImageViewResource(R.id.cover, R.drawable.ic_media_play)
        }
        views.setImageViewResource(
            R.id.btn_toggle,
            if (isPlaying) R.drawable.ic_media_pause else R.drawable.ic_media_play,
        )
        views.setOnClickPendingIntent(R.id.btn_prev, servicePendingIntent(ACTION_PREVIOUS, 11))
        views.setOnClickPendingIntent(R.id.btn_toggle, servicePendingIntent(ACTION_TOGGLE_PLAYBACK, 12))
        views.setOnClickPendingIntent(R.id.btn_next, servicePendingIntent(ACTION_NEXT, 13))
        return views
    }

    private fun buildBigView(
        track: PlayableTrack,
        isPlaying: Boolean,
        accent: Int,
        cover: android.graphics.Bitmap?,
        positionMs: Long,
        durationMs: Long,
    ): android.widget.RemoteViews {
        val views = android.widget.RemoteViews(packageName, R.layout.notification_player_big)
        val darkCard = applyCardTheme(views, accent)
        // btn_stop exists only in this layout.
        views.setInt(
            R.id.btn_stop,
            "setColorFilter",
            if (darkCard) 0xFFF2F2F2.toInt() else 0xFF1A1A1A.toInt(),
        )
        views.setTextViewText(R.id.title, track.title)
        views.setTextViewText(R.id.artist, track.artist)
        views.setInt(R.id.accent_strip, "setColorFilter", accent)
        // Symfonium look — enlarged, downsampled-blurred cover on the right.
        blurredCover(track.coverArtUrl, cover)?.let { views.setImageViewBitmap(R.id.cover_bg, it) }
        if (cover != null) {
            views.setImageViewBitmap(R.id.cover, cover)
        } else {
            views.setImageViewResource(R.id.cover, R.drawable.ic_media_play)
        }
        views.setImageViewResource(
            R.id.btn_toggle,
            if (isPlaying) R.drawable.ic_media_pause else R.drawable.ic_media_play,
        )
        views.setOnClickPendingIntent(R.id.btn_prev, servicePendingIntent(ACTION_PREVIOUS, 11))
        views.setOnClickPendingIntent(R.id.btn_toggle, servicePendingIntent(ACTION_TOGGLE_PLAYBACK, 12))
        views.setOnClickPendingIntent(R.id.btn_next, servicePendingIntent(ACTION_NEXT, 13))
        views.setOnClickPendingIntent(R.id.btn_stop, servicePendingIntent(ACTION_STOP, 14))
        // Thin determinate playhead — two themed bars, only the one
        // matching the card theme is visible.
        if (durationMs > 0) {
            val progress = ((positionMs.toFloat() / durationMs) * 1000).toInt().coerceIn(0, 1000)
            views.setProgressBar(R.id.progress_light, 1000, progress, false)
            views.setProgressBar(R.id.progress_dark, 1000, progress, false)
            views.setViewVisibility(
                R.id.progress_light,
                if (darkCard) android.view.View.GONE else android.view.View.VISIBLE,
            )
            views.setViewVisibility(
                R.id.progress_dark,
                if (darkCard) android.view.View.VISIBLE else android.view.View.GONE,
            )
        } else {
            views.setViewVisibility(R.id.progress_light, android.view.View.GONE)
            views.setViewVisibility(R.id.progress_dark, android.view.View.GONE)
        }
        return views
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        ensureMediaSession()
        return mediaSession
    }

    /**
     * Swiping the app away must not drop the mini player while music
     * plays. Re-assert foreground explicitly (some ROMs strip it on task
     * removal even though the player singleton keeps going); when paused,
     * closing the task shuts everything down as requested.
     */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val track = holder.nowPlaying.value
        val playing = holder.isPlaying.value
        if (track != null && playing && holder.player.mediaItemCount > 0) {
            runCatching {
                // Never touch the network here: onTaskRemoved runs on the
                // main thread. The current track's cover was already loaded
                // by observePlayer when the track changed.
                val cover = cachedArtwork(track.coverArtUrl)
                promoteToForeground(
                    buildMediaNotification(
                        track = track,
                        isPlaying = true,
                        accentArgb = holder.accentArgb.value,
                        cover = cover,
                        positionMs = holder.position.value,
                        durationMs = holder.duration.value,
                    ),
                )
            }.onFailure { Log.w(TAG, "No se pudo reafirmar el foreground al cerrar la tarea", it) }
        } else {
            // Closed while paused (or nothing loaded): full close.
            runCatching { jamRuntime.get().onPlaybackStopped() }
            holder.stopAndClear()
            NotificationManagerCompat.from(this).cancel(MEDIA_NOTIFICATION_ID)
            stopSelf()
        }
    }

    /** Transport + stop actions dispatched from the notification. */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Super first — MediaSessionService routes controller intents here.
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_STOP -> {
                // Full stop: clears playback and stops the foreground service.
                runCatching { jamRuntime.get().onPlaybackStopped() }
                holder.stopAndClear()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_PLAYBACK -> holder.togglePlayPause()
            ACTION_NEXT -> holder.seekToNext()
            ACTION_PREVIOUS -> holder.seekToPrevious()
            else -> Unit
        }
        // Sticky so a killed service restarts and observePlayer
        // reposts the mini player from the replayed state.
        return START_STICKY
    }

    override fun onDestroy() {
        runCatching { jamRuntime.get().onServiceDestroyed() }
        mediaSession?.run {
            release()
            mediaSession = null
        }
        serviceScope.cancel()
        NotificationManagerCompat.from(this).cancel(MEDIA_NOTIFICATION_ID)
        // Player is owned by PlayerHolder (app-scoped singleton) — not released here.
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "sofi_fy_playback"
        const val ACTION_STOP = "com.sofi.music.action.STOP_PLAYBACK"
        const val ACTION_TOGGLE_PLAYBACK = "com.sofi.music.action.TOGGLE_PLAYBACK"
        const val ACTION_NEXT = "com.sofi.music.action.NEXT"
        const val ACTION_PREVIOUS = "com.sofi.music.action.PREVIOUS"

        private const val TAG = "MusicPlaybackService"
        private const val MEDIA_NOTIFICATION_ID = 1001
        private const val ARTWORK_MAX_PX = 480
        private const val SESSION_ACTIVITY_CODE = 1
        private const val MAIN_ACTIVITY = "com.sofi.music.MainActivity"

        /** Brand violet until the artwork accent arrives. */
        private const val DEFAULT_ACCENT = 0xFF7C4DFF.toInt()
    }
}
