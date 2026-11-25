package com.sofi.music.core.media

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.sofi.music.core.media.R
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Hosts the MediaSession around the shared PlayerHolder ExoPlayer.
 * The default notification provider drives the FGS notification and
 * transport controls automatically (actions, state, artwork from metadata).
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
        // P0-10: call startForeground() IMMEDIATELY with a placeholder notification.
        // When using startForegroundService(), Android requires startForeground()
        // within 5 seconds. If no controller connects in time, the system kills
        // the service with ForegroundServiceDidNotStartInTimeException.
        // DefaultMediaNotificationProvider will replace this when playback starts.
        startForeground(NOTIFICATION_ID, buildPlaceholderNotification())
        // Create the MediaSession eagerly so onGetSession() can return it immediately.
        ensureMediaSession()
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
        val sessionActivity = PendingIntent.getActivity(
            this,
            SESSION_ACTIVITY_CODE,
            Intent().setComponent(ComponentName(packageName, MAIN_ACTIVITY)),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(getString(R.string.playback_channel_name))
                .setContentIntent(sessionActivity)
                .setOngoing(true)
                .build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(getString(R.string.playback_channel_name))
                .setContentIntent(sessionActivity)
                .setOngoing(true)
                .build()
        }
    }

    private fun ensureMediaSession() {
        if (mediaSession == null) {
            // P0-44: custom MediaStyle notification (always visible while
            // playing, accent-colored, stop action, lock-screen public).
            setMediaNotificationProvider(
                AccentMediaNotificationProvider(this) { holder.accentArgb.value },
            )

            val sessionActivity = PendingIntent.getActivity(
                this,
                SESSION_ACTIVITY_CODE,
                Intent().setComponent(ComponentName(packageName, MAIN_ACTIVITY)),
                PendingIntent.FLAG_IMMUTABLE,
            )

            mediaSession = MediaSession.Builder(this, holder.player)
                .setSessionActivity(sessionActivity)
                .build()
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        ensureMediaSession()
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        } else {
            super.onTaskRemoved(rootIntent)
        }
    }

    /**
     * P0-44: "Detener" from the notification halts playback and stops the
     * foreground service so nothing is left running in the background.
     */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            holder.stopAndClear()
            stopSelf()
            return START_NOT_STICKY
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onDestroy() {
        mediaSession?.run {
            release()
            mediaSession = null
        }
        serviceScope.cancel()
        androidx.core.app.NotificationManagerCompat.from(this)
            .cancel(AccentMediaNotificationProvider.NOTIFICATION_ID)
        // Player is owned by PlayerHolder (app-scoped singleton) — not released here.
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "sofi_fy_playback"
        const val ACTION_STOP = "com.sofi.music.action.STOP_PLAYBACK"
        private const val NOTIFICATION_ID = 1001
        private const val SESSION_ACTIVITY_CODE = 1
        private const val MAIN_ACTIVITY = "com.sofi.music.MainActivity"
    }
}
