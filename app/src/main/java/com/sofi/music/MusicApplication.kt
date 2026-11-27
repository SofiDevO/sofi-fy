package com.sofi.music

import android.app.Application
import androidx.glance.appwidget.updateAll
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.request.crossfade
import okio.Path.Companion.toPath
import com.sofi.music.core.media.PlayerHolder
import com.sofi.music.core.providers.DownloadRepository
import com.sofi.music.core.providers.LyricsPrefetcher
import com.sofi.music.feature.widget.MusicWidget
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch

@HiltAndroidApp
class MusicApplication : Application(), Configuration.Provider, SingletonImageLoader.Factory {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var downloadRepository: DownloadRepository

    @Inject
    lateinit var lyricsPrefetcher: LyricsPrefetcher

    @Inject
    lateinit var playerHolder: PlayerHolder

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        // Daily LRU maintenance for the smart cache (UC-04).
        downloadRepository.scheduleCacheMaintenance()
        // v1.1.4: warm the lyrics cache for the active song so the sheet opens
        // from memory/disk instead of waiting for a server round-trip.
        lyricsPrefetcher.start()
        // Fase 8: keep the home widget in sync with playback (throttled).
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).launch {
            combine(
                playerHolder.nowPlaying,
                playerHolder.isPlaying,
                playerHolder.position,
                playerHolder.accentArgb,
            ) { track, playing, pos, accent -> listOf(track?.trackId, playing, pos / 1000, accent) }
                .debounce(400)
                .collect { MusicWidget().updateAll(this@MusicApplication) }
        }
    }

    /**
     * P0-11: custom ImageLoader with generous disk cache for cover art.
     * Default Coil disk cache is 250MB in cacheDir; we use 500MB and store
     * in filesDir so Android's cache eviction doesn't wipe artwork.
     */
    override fun newImageLoader(context: coil3.PlatformContext): ImageLoader {
        return ImageLoader.Builder(context)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(context.filesDir.resolve("cover_art_cache").absolutePath.toPath())
                    .maxSizeBytes(500L * 1024 * 1024) // 500 MB
                    .build()
            }
            .crossfade(true)
            .build()
    }
}
