package com.sofi.music.core.media.di

import com.sofi.music.core.media.PlayerHolder
import com.sofi.music.core.media.PlaybackController
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * The playback port is fulfilled by the app-wide [PlayerHolder]; UI modules
 * depend on the interface, never on the ExoPlayer.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class PlaybackModule {

    @Binds
    abstract fun bindPlaybackController(impl: PlayerHolder): PlaybackController
}
