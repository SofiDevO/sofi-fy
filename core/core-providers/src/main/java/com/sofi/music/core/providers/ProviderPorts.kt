package com.sofi.music.core.providers

import com.sofi.music.core.common.Result
import com.sofi.music.core.datastore.SettingsStore
import com.sofi.music.core.media.Resolution
import com.sofi.music.core.media.ServerQueueSync
import com.sofi.music.core.media.StreamUrlResolver
import com.sofi.music.core.model.PlayableTrack
import com.sofi.music.core.model.ProviderIds
import com.sofi.music.core.model.ProviderType
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/**
 * Resolves sofi://stream/<songId> into a real provider URL at read time.
 *
 * LOCAL-FIRST: a completed download (permanent or smart cache) is
 * served from disk — offline playback with zero code in the player path.
 * ReplayGain: for Subsonic servers we append `replayGain=track` — the
 * server applies the gain; no client DSP. Jellyfin/local: no RG.
 */
@Singleton
class ProviderStreamResolver @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val downloadRepository: DownloadRepository,
    private val settingsStore: SettingsStore,
    private val offlineMode: OfflineModeManager,
) : StreamUrlResolver {

    /**
     * Resolve is called from the Media3 loading thread. Reading DataStore on
     * every read blocks it; cache the (rarely changed) preference in memory.
     */
    @Volatile
    private var normalizeVolumeCache: Boolean? = null

    override suspend fun resolve(songId: String, positionMs: Long): Resolution {
        // Offline-first: any completed local copy wins.
        downloadRepository.localFileUri(songId)?.let { return Resolution.Direct(it) }

        // Restored queues may reference rows that a later rescan removed (the
        // id still points at the file/provider for local and server ids).
        val song = libraryRepository.getSong(songId)
            ?: return when (val r = libraryRepository.getStreamUrlForId(songId, positionMs)) {
                is Result.Success -> Resolution.Direct(r.data)
                is Result.Error -> Resolution.Failure(
                    r.exception.message ?: "Unknown track: $songId",
                )
                Result.Loading -> Resolution.Failure("resolver not ready")
            }

        // No local copy + offline → clear failure instead of a timeout.
        // Music already on the device (local provider) plays with no network.
        if (song.providerId != ProviderType.LOCAL.name && offlineMode.isOfflineNow()) {
            return Resolution.Failure("Sin conexión y sin copia local")
        }

        return when (val result = libraryRepository.getStreamUrl(song, positionMs)) {
            is Result.Success -> {
                var url = result.data
                val isNavidromeHttp =
                    ProviderIds.belongsTo(songId, ProviderType.NAVIDROME) && url.startsWith("http")
                val normalizeVolume = normalizeVolumeCache
                    ?: settingsStore.observeNormalizeVolume().first()
                        .also { normalizeVolumeCache = it }
                if (isNavidromeHttp && normalizeVolume) {
                    url = if (url.contains("replayGain=")) url else "$url&replayGain=track"
                }
                Resolution.Direct(url)
            }
            is Result.Error -> Resolution.Failure(result.exception.message ?: "resolve failed")
            Result.Loading -> Resolution.Failure("resolver not ready")
        }
    }
}

/**
 * Track-completion effects, in order:
 * 1. local play stats (feeds Top songs / smart playlists / cache LRU)
 * 2. server scrobble where supported (Subsonic)
 * 3. lastPlayed on the download row (permanent + cache)
 * 4. smart-cache the track (silent background copy if the cache is on)
 */
@Singleton
class ProviderStatsSink @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val downloadRepository: DownloadRepository,
    private val datastoreSettings: com.sofi.music.core.datastore.SettingsStore,
) : com.sofi.music.core.media.PlaybackStatsSink {

    override suspend fun onTrackPlayed(songId: String) {
        libraryRepository.recordPlayback(songId)
        libraryRepository.scrobble(songId)
        downloadRepository.markPlayedIfCached(songId)
        libraryRepository.getSong(songId)?.let { song ->
            downloadRepository.cacheAfterPlay(song)
        }
    }

    override suspend fun onQueueEnded(lastTrackId: String) {
        if (!datastoreSettings.observeRadioAutoplay().first()) return
        runCatching { libraryRepository.autoplayNext(lastTrackId) }
    }

    override suspend fun onPlaybackStart(songId: String, playSessionId: String) {
        libraryRepository.reportPlaybackStart(songId, playSessionId)
    }

    override suspend fun onPlaybackProgress(
        songId: String,
        playSessionId: String,
        positionMs: Long,
        paused: Boolean,
    ) {
        libraryRepository.reportPlaybackProgress(songId, playSessionId, positionMs, paused)
    }

    override suspend fun onPlaybackStopped(songId: String, playSessionId: String, positionMs: Long) {
        libraryRepository.reportPlaybackStopped(songId, playSessionId, positionMs)
    }
}

/**
 * Best-effort queue/bookmark mirroring. Called from PlayerHolder on
 * lifecycle edges; a network error is swallowed so playback is never affected.
 */
@Singleton
class ProviderServerQueueSync @Inject constructor(
    private val libraryRepository: LibraryRepository,
) : ServerQueueSync {

    override suspend fun saveQueue(
        tracks: List<PlayableTrack>,
        currentTrackId: String?,
        positionMs: Long,
    ) {
        runCatching { libraryRepository.saveServerQueue(tracks, currentTrackId, positionMs) }
    }

    override suspend fun saveBookmark(songId: String, positionMs: Long) {
        runCatching { libraryRepository.saveServerBookmark(songId, positionMs) }
    }
}
