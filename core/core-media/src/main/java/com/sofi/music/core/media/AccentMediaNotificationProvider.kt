package com.sofi.music.core.media

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import androidx.core.app.NotificationCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.media.app.NotificationCompat.MediaStyle
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.sofi.music.core.media.R

/**
 * P0-44: system mini player — a MediaStyle notification that stays visible
 * while something is playing, shows artwork/title/artist, offers transport
 * controls plus a full **Stop** action, is public on the lock screen and takes
 * the accent color extracted from the current track's artwork.
 */
@UnstableApi
class AccentMediaNotificationProvider(
    private val context: Context,
    private val accentArgb: () -> Int?,
) : MediaNotification.Provider {

    override fun createNotification(
        mediaSession: MediaSession,
        customLayout: ImmutableList<CommandButton>,
        actionFactory: MediaNotification.ActionFactory,
        onNotificationChangedCallback: MediaNotification.Provider.Callback,
    ): MediaNotification {
        val player = mediaSession.player
        val metadata = player.mediaMetadata
        val isPlaying = player.isPlaying
        val accent = accentArgb() ?: DEFAULT_ACCENT

        val previous = actionFactory.createMediaAction(
            mediaSession,
            IconCompat.createWithResource(context, R.drawable.ic_media_previous),
            context.getString(R.string.notification_previous),
            Player.COMMAND_SEEK_TO_PREVIOUS,
        )
        val playPause = actionFactory.createMediaAction(
            mediaSession,
            IconCompat.createWithResource(
                context,
                if (isPlaying) R.drawable.ic_media_pause else R.drawable.ic_media_play,
            ),
            context.getString(
                if (isPlaying) R.string.notification_pause else R.string.notification_play,
            ),
            Player.COMMAND_PLAY_PAUSE,
        )
        val next = actionFactory.createMediaAction(
            mediaSession,
            IconCompat.createWithResource(context, R.drawable.ic_media_next),
            context.getString(R.string.notification_next),
            Player.COMMAND_SEEK_TO_NEXT,
        )

        // P0-44: "Detener" stops playback AND the foreground service so the app
        // doesn't keep running in the background.
        val stopIntent = PendingIntent.getService(
            context,
            REQUEST_STOP,
            Intent(context, MusicPlaybackService::class.java)
                .setAction(MusicPlaybackService.ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = NotificationCompat.Action.Builder(
            IconCompat.createWithResource(context, R.drawable.ic_media_stop),
            context.getString(R.string.notification_stop),
            stopIntent,
        ).build()

        val builder = NotificationCompat.Builder(context, MusicPlaybackService.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_media_play)
            .setContentTitle(metadata.title ?: context.getString(R.string.playback_channel_name))
            .setContentText(metadata.artist)
            .setContentIntent(mediaSession.sessionActivity)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setOngoing(isPlaying)
            .setColor(accent)
            .addAction(previous)
            .addAction(playPause)
            .addAction(next)
            .addAction(stop)
            .setStyle(
                MediaStyle()
                    // MediaStyle expects the compat token.
                    .setMediaSession(
                        android.support.v4.media.session.MediaSessionCompat.Token
                            .fromToken(mediaSession.platformToken),
                    )
                    // prev / play-pause / next in the compact (collapsed) view.
                    .setShowActionsInCompactView(0, 1, 2),
            )

        // Large icon when the provider gives us embedded artwork.
        metadata.artworkData?.let { data ->
            BitmapFactory.decodeByteArray(data, 0, data.size)?.let(builder::setLargeIcon)
        }

        return MediaNotification(NOTIFICATION_ID, builder.build())
    }

    override fun handleCustomCommand(
        mediaSession: MediaSession,
        action: String,
        extras: android.os.Bundle,
    ): Boolean = false

    companion object {
        const val NOTIFICATION_ID = 1001
        private const val REQUEST_STOP = 2

        /** Brand violet fallback until the artwork accent is extracted. */
        private const val DEFAULT_ACCENT = 0xFF7C4DFF.toInt()
    }
}
