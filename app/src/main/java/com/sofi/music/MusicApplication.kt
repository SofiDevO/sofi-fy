package com.sofi.music

import android.app.Application
import android.os.PowerManager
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
import com.sofi.music.feature.widget.WidgetRefresher
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.sample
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

    @OptIn(FlowPreview::class)
    override fun onCreate() {
        super.onCreate()
        // Daily LRU maintenance for the smart cache.
        downloadRepository.scheduleCacheMaintenance()
        // One-shot backfill of cover art for existing downloads.
        downloadRepository.scheduleArtworkBackfill()
        // Warm the lyrics cache for the active song so the sheet opens
        // from memory/disk instead of waiting for a server round-trip.
        lyricsPrefetcher.start()
        // El proveedor nativo RemoteViews pinta estado, acciones, progreso y
        // carátulas con una sola ruta de actualización del AppWidgetManager.
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).launch {
            combine(
                playerHolder.nowPlaying,
                playerHolder.isPlaying,
            ) { track, playing ->
                WidgetSnapshot(track?.trackId, playing)
            }
                .distinctUntilChanged()
                .collect { WidgetRefresher.request(this@MusicApplication) }
        }
        val powerManager = getSystemService(PowerManager::class.java)
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).launch {
            playerHolder.position
                .sample(5_000)
                .collect {
                    // Widget is only visible with the screen on; avoid
                    // repainting it (and parcelling bitmaps) while asleep.
                    if (powerManager?.isInteractive != false) {
                        WidgetRefresher.request(this@MusicApplication)
                    }
                }
        }
    }

    /**
     * Custom ImageLoader with generous disk cache for cover art.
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

private data class WidgetSnapshot(
    val trackId: String?,
    val playing: Boolean,
)
