package com.sofi.music.core.providers.di

import com.sofi.music.core.media.PlaybackStatsSink
import com.sofi.music.core.media.ServerQueueSync
import com.sofi.music.core.media.StreamUrlResolver
import com.sofi.music.core.providers.ProviderServerQueueSync
import com.sofi.music.core.providers.ProviderStatsSink
import com.sofi.music.core.providers.ProviderStreamResolver
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class PortsModule {

    @Binds
    abstract fun bindStreamUrlResolver(impl: ProviderStreamResolver): StreamUrlResolver

    @Binds
    abstract fun bindPlaybackStatsSink(impl: ProviderStatsSink): PlaybackStatsSink

    @Binds
    abstract fun bindServerQueueSync(impl: ProviderServerQueueSync): ServerQueueSync
}
