package com.sofi.music.core.providers

import com.sofi.music.core.database.dao.LibraryDao
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * Fase C: one offline snapshot shared by [LibraryRepository] and
 * [PlaylistRepository], so the filter is defined once and Room keeps it live.
 *
 * Visibility rule (D4): an album/artist/genre/playlist is visible offline when
 * it has **at least one** completed copy. Requiring "all" would empty the app
 * and hide partially downloaded albums that are still listenable.
 */
data class OfflineSnapshot(
    val active: Boolean,
    val songIds: Set<String>,
    val albumIds: Set<String>,
    val artistIds: Set<String>,
    val genres: Set<String>,
)

@Singleton
class OfflineGate @Inject constructor(
    private val offlineMode: OfflineModeManager,
    private val downloads: DownloadRepository,
    private val libraryDao: LibraryDao,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val snapshot: StateFlow<OfflineSnapshot> = combine(
        offlineMode.effectiveOffline,
        downloads.offlineSongIds,
        downloads.offlineAlbumIds,
        libraryDao.observeOfflineArtistIds(),
        libraryDao.observeOfflineGenres(),
    ) { active, songs, albums, artists, genres ->
        OfflineSnapshot(active, songs, albums, artists.toSet(), genres.toSet())
    }.stateIn(
        scope,
        // Eagerly: suspend consumers (search/radio) read `snapshot.value`, so it
        // must never be a cold initial value while the app is running.
        SharingStarted.Eagerly,
        OfflineSnapshot(false, emptySet(), emptySet(), emptySet(), emptySet()),
    )
}
