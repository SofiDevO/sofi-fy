package com.sofi.music.feature.jam

import com.sofi.music.core.media.JamRuntime
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class JamModule {

    @Binds
    abstract fun bindJamRuntime(impl: JamManager): JamRuntime
}
