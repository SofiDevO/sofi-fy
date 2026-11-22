package com.sofi.music.core.providers

import com.sofi.music.core.common.Result
import com.sofi.music.core.datastore.SettingsStore
import com.sofi.music.core.media.PlaybackStatsSink
import com.sofi.music.core.media.Resolution
import com.sofi.music.core.media.StreamUrlResolver
import com.sofi.music.core.model.ProviderType
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/**
 * Resolves sofi://stream/<songId> into a real provider URL at read time.
 * ReplayGain (Fase 3 criterion): for Subsonic servers we append the
 * `replayGain=track` query param — Navidrome applies the gain
 * server-side, no client DSP needed. Jellyfin/local: no RG support
 * (documented limitation).
 */
@Singleton
class ProviderStreamResolver @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val settingsStore: SettingsStore,
) : StreamUrlResolver {

    override suspend fun resolve(songId: String): Resolution {
        val song = libraryRepository.getSong(songId)
            ?: return Resolution.Failure("Unknown track: $songId")

        return when (val result = libraryRepository.getStreamUrl(song)) {
            is Result.Success -> {
                var url = result.data
                val isNavidromeHttp = songId.startsWith("NAVIDROME_") && url.startsWith("http")
                if (isNavidromeHttp && settingsStore.observeNormalizeVolume().first()) {
                    url = if (url.contains("replayGain=")) url
                    else "$url&replayGain=track"
                }
                Resolution.Direct(url)
            }
            is Result.Error -> Resolution.Failure(result.exception.message ?: "resolve failed")
            Result.Loading -> Resolution.Failure("resolver not ready")
        }
    }
}

/**
 * Track-completion effects: local play stats (feeds Top songs / smart
 * playlists) + server scrobble where supported (Subsonic).
 */
@Singleton
class ProviderStatsSink @Inject constructor(
    private val libraryRepository: LibraryRepository,
) : PlaybackStatsSink {
    override suspend fun onTrackPlayed(songId: String) {
        libraryRepository.recordPlayback(songId)
        libraryRepository.scrobble(songId)
    }
}
