package com.sofi.music

import android.app.Application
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
        // Daily LRU maintenance for the smart cache (UC-04).
        downloadRepository.scheduleCacheMaintenance()
        // Fase B: one-shot backfill of cover art for existing downloads.
        downloadRepository.scheduleArtworkBackfill()
        // v1.1.4: warm the lyrics cache for the active song so the sheet opens
        // from memory/disk instead of waiting for a server round-trip.
        lyricsPrefetcher.start()
        // Un único refrescador coalescente: estado + progreso + acciones + fin
        // de descarga de carátula pasan todos por WidgetRefresher, evitando
        // sesiones de Glance que se cancelan entre sí (renders a los 30/50 s).
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).launch {
            combine(
                playerHolder.nowPlaying,
                playerHolder.isPlaying,
            ) { track, playing ->
                WidgetSnapshot(track?.trackId, playing)
            }
                .distinctUntilChanged()
                .collect { snapshot ->
                    android.util.Log.d("SofiWidget", "combine: track=${snapshot.trackId}, playing=${snapshot.playing}")
                    WidgetRefresher.request(this@MusicApplication)
                }
        }
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).launch {
            playerHolder.position
                .sample(5_000)
                .collect { WidgetRefresher.request(this@MusicApplication) }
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

private data class WidgetSnapshot(
    val trackId: String?,
    val playing: Boolean,
)
