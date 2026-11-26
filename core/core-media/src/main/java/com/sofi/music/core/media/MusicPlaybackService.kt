package com.sofi.music.core.media

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.media.app.NotificationCompat.DecoratedMediaCustomViewStyle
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
 * P0-51: the notification is posted by the service itself. Media3's own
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

    private var mediaSession: MediaSession? = null

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        // Create the notification channel (mandatory on Android 8+).
        createNotificationChannel()
        // P0-10: promote to foreground IMMEDIATELY with a placeholder notification.
        // When using startForegroundService(), Android requires startForeground()
        // within 5 seconds. If no controller connects in time, the system kills
        // the service with ForegroundServiceDidNotStartInTimeException.
        promoteToForeground(buildPlaceholderNotification())
        // Create the MediaSession eagerly so onGetSession() can return it immediately.
        ensureMediaSession()
        // P0-51: keep the media mini player in sync with the shared player.
        observePlayer()
        // Track-completion side effects (play count + server scrobble) are
        // wired once, at the service boundary — the only consumer.
        serviceScope.launch {
            holder.trackEnded.collect { songId ->
                runCatching { statsSink.get().onTrackPlayed(songId) }
            }
        }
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
     * P0-51: rebuild the mini player on every player state change. Posting it
     * here (instead of waiting for Media3's manager) guarantees it replaces
     * the placeholder as soon as there is a track.
     */
    @OptIn(FlowPreview::class)
    private fun observePlayer() {
        serviceScope.launch {
            combine(
                holder.nowPlaying,
                holder.isPlaying,
                holder.accentArgb,
                // P0-61: 1 Hz progress ticks so the thin bar moves; state
                // changes (track/play/accent) still repost immediately.
                holder.position.sample(1_000),
            ) { track, playing, accent, position ->
                TrackState(track, playing, accent, position)
            }.collect { (track, playing, accent, position) ->
                if (track == null) {
                    NotificationManagerCompat.from(this@MusicPlaybackService)
                        .cancel(MEDIA_NOTIFICATION_ID)
                    return@collect
                }
                val cover = withContext(Dispatchers.IO) { fetchArtwork(track.coverArtUrl) }
                val notification = buildMediaNotification(
                    track = track,
                    isPlaying = playing,
                    accentArgb = accent,
                    cover = cover,
                    positionMs = position,
                    durationMs = holder.duration.value,
                )
                // Same id as the placeholder → seamless replacement.
                promoteToForeground(notification)
            }
        }
    }

    private data class TrackState(
        val track: PlayableTrack?,
        val playing: Boolean,
        val accent: Int?,
        val positionMs: Long,
    )

    /** P0-61: small in-memory artwork cache for the notification cover. */
    private val artworkCache = object : LinkedHashMap<String, android.graphics.Bitmap>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, android.graphics.Bitmap>): Boolean =
            size > 12
    }

    private fun fetchArtwork(url: String?): android.graphics.Bitmap? {
        if (url.isNullOrBlank()) return null
        if (url.startsWith("content://") || url.startsWith("file://")) {
            return runCatching {
                android.graphics.BitmapFactory.decodeFile(url.removePrefix("file://"))
            }.getOrNull()
        }
        synchronized(artworkCache) { artworkCache[url]?.let { return it } }
        val bitmap = runCatching {
            val connection = java.net.URL(url).openConnection()
            connection.connectTimeout = 8_000
            connection.readTimeout = 8_000
            connection.getInputStream().use { input ->
                android.graphics.BitmapFactory.decodeStream(
                    input,
                    null,
                    android.graphics.BitmapFactory.Options().apply { inSampleSize = 2 },
                )
            }
        }.getOrNull() ?: return null
        synchronized(artworkCache) { artworkCache[url] = bitmap }
        return bitmap
    }

    private fun servicePendingIntent(action: String, requestCode: Int): PendingIntent =
        PendingIntent.getService(
            this,
            requestCode,
            Intent(this, MusicPlaybackService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    /**
     * P0-60: single choke point for (re)asserting foreground, with the
     * explicit mediaPlayback type on Q+ and a guard against background-start
     * crashes on S+.
     */
    private fun promoteToForeground(notification: Notification) {
        runCatching {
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
    }

    private fun buildMediaNotification(
        track: PlayableTrack,
        isPlaying: Boolean,
        accentArgb: Int?,
        cover: android.graphics.Bitmap?,
        positionMs: Long,
        durationMs: Long,
    ): Notification {
        fun action(icon: Int, title: String, action: String, requestCode: Int): NotificationCompat.Action {
            val intent = Intent(this, MusicPlaybackService::class.java).setAction(action)
            val pending = PendingIntent.getService(
                this,
                requestCode,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            return NotificationCompat.Action.Builder(
                IconCompat.createWithResource(this, icon),
                title,
                pending,
            ).build()
        }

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
            .setColor(accentArgb ?: DEFAULT_ACCENT)
            .addAction(
                action(R.drawable.ic_media_previous, getString(R.string.notification_previous), ACTION_PREVIOUS, 11),
            )
            .addAction(
                action(
                    if (isPlaying) R.drawable.ic_media_pause else R.drawable.ic_media_play,
                    getString(if (isPlaying) R.string.notification_pause else R.string.notification_play),
                    ACTION_TOGGLE_PLAYBACK,
                    12,
                ),
            )
            .addAction(
                action(R.drawable.ic_media_next, getString(R.string.notification_next), ACTION_NEXT, 13),
            )
            .addAction(
                action(R.drawable.ic_media_stop, getString(R.string.notification_stop), ACTION_STOP, 14),
            )

        // Attach the session token when available: enables lock-screen controls
        // and the system media output picker.
        val style = androidx.media.app.NotificationCompat.DecoratedMediaCustomViewStyle()
        runCatching {
            mediaSession?.platformToken?.let { token ->
                style.setMediaSession(
                    android.support.v4.media.session.MediaSessionCompat.Token.fromToken(token),
                )
            }
        }

        builder.setStyle(style)
        builder.setCustomContentView(buildCompactView(track, isPlaying, accentArgb ?: DEFAULT_ACCENT, cover))
        builder.setCustomBigContentView(
            buildBigView(track, isPlaying, accentArgb ?: DEFAULT_ACCENT, cover, positionMs, durationMs),
        )

        return builder.build()
    }

    /** P0-61: black card + accent edge + artwork + transport (no solid wash). */
    private fun buildCompactView(
        track: PlayableTrack,
        isPlaying: Boolean,
        accent: Int,
        cover: android.graphics.Bitmap?,
    ): android.widget.RemoteViews {
        val views = android.widget.RemoteViews(packageName, R.layout.notification_player)
        views.setTextViewText(R.id.title, track.title)
        views.setTextViewText(R.id.artist, track.artist)
        views.setInt(R.id.accent_strip, "setColorFilter", accent)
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
        views.setTextViewText(R.id.title, track.title)
        views.setTextViewText(R.id.artist, track.artist)
        views.setInt(R.id.accent_strip, "setColorFilter", accent)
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
        // Thin determinate bar; no thumb pin by design.
        if (durationMs > 0) {
            val progress = ((positionMs.toFloat() / durationMs) * 1000).toInt().coerceIn(0, 1000)
            views.setProgressBar(R.id.progress, 1000, progress, false)
            views.setViewVisibility(R.id.progress, android.view.View.VISIBLE)
        } else {
            views.setViewVisibility(R.id.progress, android.view.View.INVISIBLE)
        }
        return views
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        ensureMediaSession()
        return mediaSession
    }

    /**
     * P0-60: swiping the app away must not drop the mini player while music
     * plays. Re-assert foreground explicitly (some ROMs strip it on task
     * removal even though the player singleton keeps going); when paused,
     * closing the task shuts everything down as requested.
     */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val track = holder.nowPlaying.value
        val playing = holder.isPlaying.value
        if (track != null && playing && holder.player.mediaItemCount > 0) {
            val cover = fetchArtwork(track.coverArtUrl)
            runCatching {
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
            }
        } else {
            // Closed while paused (or nothing loaded): full close.
            holder.stopAndClear()
            NotificationManagerCompat.from(this).cancel(MEDIA_NOTIFICATION_ID)
            stopSelf()
        }
    }

    /** Transport + stop actions dispatched from the notification. */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // P0-60: super first — MediaSessionService routes controller intents here.
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_STOP -> {
                // Full stop: clears playback and stops the foreground service.
                holder.stopAndClear()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_PLAYBACK -> holder.togglePlayPause()
            ACTION_NEXT -> holder.seekToNext()
            ACTION_PREVIOUS -> holder.seekToPrevious()
            else -> Unit
        }
        // P0-60: sticky so a killed service restarts and observePlayer
        // reposts the mini player from the replayed state.
        return START_STICKY
    }

    override fun onDestroy() {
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

        private const val MEDIA_NOTIFICATION_ID = 1001
        private const val SESSION_ACTIVITY_CODE = 1
        private const val MAIN_ACTIVITY = "com.sofi.music.MainActivity"

        /** Brand violet until the artwork accent arrives. */
        private const val DEFAULT_ACCENT = 0xFF7C4DFF.toInt()
    }
}
