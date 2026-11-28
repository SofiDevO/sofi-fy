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
import com.sofi.music.feature.widget.preloadWidgetArtwork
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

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
        // v1.1.4: warm the lyrics cache for the active song so the sheet opens
        // from memory/disk instead of waiting for a server round-trip.
        lyricsPrefetcher.start()
        // Fase 8: keep the home widget in sync with playback.
        //
        // El `position` emite cada 200 ms mientras suena: con `debounce(400)`
        // la ventana se reiniciaba siempre y `updateAll` no llegaba a correr
        // nunca (el widget se quedaba con la canción anterior). Ahora los
        // cambios de estado se aplican al instante y el progreso se muestrea
        // cada 10 s.
        val widgetUpdates = Mutex()
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).launch {
            combine(
                playerHolder.nowPlaying,
                playerHolder.isPlaying,
                playerHolder.accentArgb,
            ) { track, playing, accent ->
                WidgetSnapshot(track?.trackId, track?.coverArtUrl, playing, accent)
            }
                .distinctUntilChanged()
                .collect { snapshot ->
                    // Descargar la carátula antes de repintar evita que la
                    // sesión de Glance se cancele a mitad de red y deje el
                    // widget con la pista anterior.
                    preloadWidgetArtwork(snapshot.coverArtUrl)
                    widgetUpdates.withLock {
                        MusicWidget().updateAll(this@MusicApplication)
                    }
                }
        }
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).launch {
            playerHolder.position
                .sample(10_000)
                .collect {
                    widgetUpdates.withLock {
                        MusicWidget().updateAll(this@MusicApplication)
                    }
                }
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
    val coverArtUrl: String?,
    val playing: Boolean,
    val accent: Int?,
)
