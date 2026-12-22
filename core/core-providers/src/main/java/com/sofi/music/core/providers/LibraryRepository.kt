package com.sofi.music.core.providers

import com.sofi.music.core.common.Result
import com.sofi.music.core.datastore.SettingsStore
import com.sofi.music.core.database.dao.LibraryDao
import com.sofi.music.core.database.dao.PlaylistDao
import com.sofi.music.core.database.entity.AlbumEntity
import com.sofi.music.core.database.entity.ArtistEntity
import com.sofi.music.core.database.entity.SongEntity
import com.sofi.music.core.database.mapper.remotePart
import com.sofi.music.core.database.mapper.toDomain
import com.sofi.music.core.database.mapper.toEntity
import com.sofi.music.core.media.PlaybackController
import com.sofi.music.core.model.Album
import com.sofi.music.core.model.Artist
import com.sofi.music.core.model.Genre
import com.sofi.music.core.model.MergeIdentity
import com.sofi.music.core.model.PlaybackSource
import com.sofi.music.core.model.PlayableTrack
import com.sofi.music.core.model.Provider
import com.sofi.music.core.model.ProviderType
import com.sofi.music.core.model.Song
import com.sofi.music.core.model.SortOption
import com.sofi.music.core.model.SortOrder
import com.sofi.music.core.model.toPlayable
import com.sofi.music.provider.api.AudioMetadata
import com.sofi.music.provider.api.Bookmark
import com.sofi.music.provider.api.MusicFolder
import com.sofi.music.provider.api.MusicProvider
import com.sofi.music.provider.api.PlayQueueSnapshot
import com.sofi.music.provider.api.RadioSeed
import com.sofi.music.provider.api.SearchResult
import com.sofi.music.provider.api.ServerCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * P0-39: providers (Subsonic getAlbumInfo2 / Jellyfin Overview) may return the
 * album notes with HTML markup. Strip tags, turn <br> into line breaks and decode
 * the basic entities so the UI never shows raw markup like `<i></i>`.
 */
fun String.stripHtmlTags(): String =
    replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("<[^>]*>"), "")
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .trim()

/**
 * Cache-first repository for the music library.
 *
 * Reads come from Room (instant + offline, database-first like Symfonium).
 * [syncProvider] refreshes Room from a provider while preserving local
 * playback stats, favorites and ratings.
 */
@Singleton
class LibraryRepository @Inject constructor(
    private val dao: LibraryDao,
    private val playlistDao: PlaylistDao,
    private val providerManager: ProviderManager,
    private val playbackController: PlaybackController,
    private val settings: SettingsStore,
    private val offlineGate: OfflineGate,
    private val offlineMode: OfflineModeManager,
) {

    // ---------- Fase C: offline filter ----------

    /**
     * Keeps a list untouched while online; when the offline snapshot is
     * active, keeps only items whose id/name is available offline (D4: at
     * least one completed copy).
     */
    private fun <T> Flow<List<T>>.filterOffline(
        keep: (T, OfflineSnapshot) -> Boolean,
    ): Flow<List<T>> = combine(this, offlineGate.snapshot) { list, snap ->
        if (!snap.active) list else list.filter { keep(it, snap) }
    }
        // The merge/grouping happens upstream of the UI collector (Main).
        .flowOn(Dispatchers.Default)

    // ---------- Visual merge (same item on several providers) ----------
    //
    // Every copy stays in Room; the UI receives ONE entry per logical item.
    // copyIds keeps the other copies reachable for actions (favorites,
    // playlist targeting) without exposing them as duplicate rows.

    /**
     * Groups by mergeKey and, for songs, splits by duration so a studio and a
     * live version with the same title never collapse into one row.
     */
    private fun <T> clusterByDuration(items: List<T>, duration: (T) -> Long): List<List<T>> {
        val clusters = mutableListOf<MutableList<T>>()
        items.sortedBy(duration).forEach { item ->
            val itemDuration = duration(item)
            val target = clusters.firstOrNull { cluster ->
                cluster.all { MergeIdentity.durationCompatible(duration(it), itemDuration) }
            }
            if (target != null) target += item else clusters += mutableListOf(item)
        }
        return clusters
    }

    private fun mergeSongs(entities: List<SongEntity>): List<Song> =
        mergeDomainSongs(entities.map { it.toDomain() })

    /** Same merge over already-mapped songs (search mixes local + server). */
    private fun mergeDomainSongs(songs: List<Song>): List<Song> =
        songs.groupBy { MergeIdentity.songKey(it.title, it.artist) }
            .flatMap { (_, group) -> clusterByDuration(group) { it.duration } }
            .map { cluster ->
                val representative = cluster.maxByOrNull { songScore(it) } ?: cluster.first()
                val allIds = cluster.flatMap { listOf(it.id) + it.copyIds }
                representative.copy(
                    copyIds = allIds.filter { it != representative.id }.distinct(),
                )
            }

    private fun songScore(song: Song): Int =
        (if (!song.coverArtUrl.isNullOrBlank()) 4 else 0) +
            (if (song.artistId != null) 2 else 0) +
            (if (song.providerId == ProviderType.LOCAL.name) 0 else 1) +
            minOf(song.playCount, 5)

    private fun mergeDomainAlbums(albums: List<Album>): List<Album> =
        albums.groupBy { MergeIdentity.albumKey(it.name, it.artist) }
            .values.flatMap { group -> clusterAcrossProviders(group) { it.providerId } }
            .map { group ->
                val representative = group.maxByOrNull {
                    (if (!it.coverArtUrl.isNullOrBlank()) 4 else 0) +
                        (if (it.artistId != null) 2 else 0) +
                        minOf(it.songCount, 5)
                } ?: group.first()
                val allIds = group.flatMap { listOf(it.id) + it.copyIds }
                representative.copy(copyIds = allIds.filter { it != representative.id }.distinct())
            }

    private fun mergeDomainArtists(artists: List<Artist>): List<Artist> =
        artists.groupBy { MergeIdentity.artistKey(it.name) }.values.map { group ->
            val representative = group.maxByOrNull {
                (if (!it.coverArtUrl.isNullOrBlank() || !it.imageUrl.isNullOrBlank()) 4 else 0) +
                    minOf(it.songCount, 5)
            } ?: group.first()
            val allIds = group.flatMap { listOf(it.id) + it.copyIds }
            representative.copy(copyIds = allIds.filter { it != representative.id }.distinct())
        }

    private fun mergeAlbums(entities: List<AlbumEntity>): List<Album> =
        entities.groupBy { it.mergeKey.ifBlank { it.id } }
            .values.flatMap { group -> clusterAcrossProviders(group) { it.providerId } }
            .map { group ->
                val representative = group.maxByOrNull { albumScore(it) } ?: group.first()
                representative.toDomain().copy(
                    copyIds = group.map { it.id }.filter { it != representative.id },
                )
            }

    /**
     * Splits items sharing a merge key so no cluster holds two copies from the
     * same provider. A provider's own catalog is authoritative: if a server
     * lists an album and its special edition separately, they must stay apart.
     * Only copies from different providers are merged.
     */
    private fun <T> clusterAcrossProviders(items: List<T>, provider: (T) -> String): List<List<T>> {
        val clusters = mutableListOf<MutableList<T>>()
        items.forEach { item ->
            val target = clusters.firstOrNull { cluster ->
                cluster.none { provider(it) == provider(item) }
            }
            if (target != null) target += item else clusters += mutableListOf(item)
        }
        return clusters
    }

    /**
     * Copies that belong to the same visual album as [albumId]: the merge
     * cluster that contains it. Same-provider albums sharing a merge key (an
     * album and its special edition) are excluded; cross-provider copies of
     * the same album are still included.
     */
    private fun albumCluster(allCopies: List<AlbumEntity>, albumId: String): List<AlbumEntity> =
        clusterAcrossProviders(allCopies) { it.providerId }
            .firstOrNull { cluster -> cluster.any { it.id == albumId } }
            ?: allCopies.filter { it.id == albumId }

    private fun albumScore(album: AlbumEntity): Int =
        (if (!album.coverArtUrl.isNullOrBlank()) 4 else 0) +
            (if (album.artistId != null) 2 else 0) +
            (if (album.providerId == ProviderType.LOCAL.name) 0 else 1) +
            minOf(album.songCount, 5)

    private fun mergeArtists(entities: List<ArtistEntity>): List<Artist> =
        entities.groupBy { it.mergeKey.ifBlank { it.id } }.values.map { group ->
            val representative = group.maxByOrNull { artistScore(it) } ?: group.first()
            representative.toDomain().copy(
                copyIds = group.map { it.id }.filter { it != representative.id },
            )
        }

    private fun artistScore(artist: ArtistEntity): Int =
        (if (!artist.coverArtUrl.isNullOrBlank() || !artist.imageUrl.isNullOrBlank()) 4 else 0) +
            (if (artist.providerId == ProviderType.LOCAL.name) 0 else 1) +
            minOf(artist.songCount, 5)

    /**
     * Every stored copy of [songId] (same recording on other providers).
     * Used to retarget playlist adds and to replicate favorites.
     */
    suspend fun songCopies(songId: String): List<Song> = withContext(Dispatchers.IO) {
        val entity = dao.getSong(songId) ?: return@withContext emptyList()
        val key = entity.mergeKey.ifBlank { entity.id }
        dao.getSongCopies(key)
            .filter { MergeIdentity.durationCompatible(it.duration, entity.duration) }
            .map { it.toDomain() }
    }

    // ---------- Reactive reads (Room, cache-first) ----------

    fun observeAlbums(
        providerId: String? = null,
        sort: SortOption = SortOption.NAME,
        order: SortOrder = SortOrder.ASCENDING,
    ): Flow<List<Album>> {
        val flow = if (order == SortOrder.ASCENDING) {
            dao.observeAlbumsSorted(providerId, sort.name)
        } else {
            dao.observeAlbumsSortedDesc(providerId, sort.name)
        }
        return flow.map { mergeAlbums(it) }
            .filterOffline { album, snap ->
                album.id in snap.albumIds || album.copyIds.any { it in snap.albumIds }
            }
    }

    fun observeArtists(providerId: String? = null): Flow<List<Artist>> =
        dao.observeArtistsFiltered(providerId).map { mergeArtists(it) }
            .filterOffline { artist, snap ->
                artist.id in snap.artistIds || artist.copyIds.any { it in snap.artistIds }
            }

    fun observeSongs(
        providerId: String? = null,
        genre: String? = null,
        respectOffline: Boolean = true,
    ): Flow<List<Song>> {
        val flow = dao.observeSongsFiltered(providerId, genre)
            .map { mergeSongs(it) }
            .flowOn(Dispatchers.Default)
        return if (respectOffline) {
            flow.filterOffline { song, snap ->
                song.id in snap.songIds || song.copyIds.any { it in snap.songIds }
            }
        } else flow
    }

    // ---------- P0-28: on-demand album overview ----------

    /**
     * Fetches the album notes from its provider (Subsonic getAlbumInfo2 /
     * Jellyfin Overview) and caches them in Room. No-op when already present.
     */
    suspend fun refreshAlbumDescription(albumId: String): String? = withContext(Dispatchers.IO) {
        val entity = dao.getAlbum(albumId) ?: return@withContext null
        // P0-39: sanitize cached entries too (they may hold raw HTML from before).
        val cached = entity.description
        if (!cached.isNullOrBlank()) return@withContext cached.stripHtmlTags()
        val provider = providerManager.instanceFor(entity.providerId) ?: return@withContext null
        val description = (provider.getAlbumDescription(entity.remoteId) as? Result.Success)?.data
            ?.stripHtmlTags()
            ?.takeIf { it.isNotBlank() }
            ?: return@withContext null
        dao.setAlbumDescription(albumId, description)
        description
    }

    fun observeGenres(): Flow<List<Genre>> =
        dao.observeGenreStats().map { rows -> rows.map { Genre(it.name, it.songCount, it.albumCount) } }
            // Counts stay global (documented debt); visibility follows offline songs.
            .filterOffline { genre, snap -> genre.name in snap.genres }

    /**
     * Album + its songs, live. [respectOffline] = false for management tools
     * (download sheet, enqueue actions) that must see every track.
     */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun observeAlbumWithSongs(
        albumId: String,
        respectOffline: Boolean = true,
    ): Flow<Pair<Album, List<Song>>?> {
        // A merged album lives on several providers: show the union of tracks.
        val flow = dao.observeAlbum(albumId).flatMapLatest { entity ->
            if (entity == null) {
                kotlinx.coroutines.flow.flowOf(null)
            } else {
                dao.observeAlbumCopies(entity.mergeKey.ifBlank { entity.id })
                    .flatMapLatest { copies ->
                        val cluster = albumCluster(copies.ifEmpty { listOf(entity) }, entity.id)
                        dao.observeSongsOfAlbums(cluster.map { it.id }).map { songs ->
                            val mergedSongs = mergeSongs(songs)
                            val mergedAlbum = mergeAlbums(cluster).firstOrNull()
                                ?: entity.toDomain()
                            mergedAlbum.copy(songs = mergedSongs) to mergedSongs
                        }
                    }
            }
        }
        if (!respectOffline) return flow
        return combine(flow, offlineGate.snapshot) { pair, snap ->
            if (pair == null || !snap.active) {
                pair
            } else {
                val (album, songs) = pair
                val visible = songs.filter { song ->
                    song.id in snap.songIds || song.copyIds.any { it in snap.songIds }
                }
                album.copy(songs = visible) to visible
            }
        }
    }

    fun observeArtist(artistId: String): Flow<Artist?> =
        dao.observeArtist(artistId).map { it?.toDomain() }

    /** Albums of every copy of the (possibly merged) artist. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun observeAlbumsOfArtist(artistId: String): Flow<List<Album>> =
        dao.observeArtist(artistId).flatMapLatest { artist ->
            val artistIds = if (artist == null) {
                listOf(artistId)
            } else {
                dao.getArtistCopies(artist.mergeKey.ifBlank { artist.id })
                    .map { it.id }
                    .ifEmpty { listOf(artist.id) }
            }
            dao.observeAlbumsOfArtists(artistIds).map { mergeAlbums(it) }
        }
            .filterOffline { album, snap ->
                album.id in snap.albumIds || album.copyIds.any { it in snap.albumIds }
            }

    /** P0-56: all songs across the artist's albums, ordered by album then track. */
    fun observeAlbumsOfArtistSongs(artistId: String): Flow<List<Song>> =
        combine(
            observeAlbumsOfArtist(artistId),
            dao.observeSongsFiltered(null, null),
        ) { albums, songs ->
            // Include the copies of every merged album, not just the shown one.
            val albumIds = albums.flatMap { listOf(it.id) + it.copyIds }.toSet()
            mergeSongs(songs.filter { it.albumId in albumIds })
        }
            .filterOffline { song, snap ->
                song.id in snap.songIds || song.copyIds.any { it in snap.songIds }
            }

    fun observeFavoriteSongs(): Flow<List<Song>> =
        dao.observeFavoriteSongs().map { mergeSongs(it) }
            .filterOffline { song, snap ->
                song.id in snap.songIds || song.copyIds.any { it in snap.songIds }
            }

    fun observeFavoriteAlbums(): Flow<List<Album>> =
        dao.observeFavoriteAlbums().map { mergeAlbums(it) }
            .filterOffline { album, snap ->
                album.id in snap.albumIds || album.copyIds.any { it in snap.albumIds }
            }

    fun observeFavoriteArtists(): Flow<List<Artist>> =
        dao.observeFavoriteArtists().map { mergeArtists(it) }
            .filterOffline { artist, snap ->
                artist.id in snap.artistIds || artist.copyIds.any { it in snap.artistIds }
            }

    fun observeRecentlyAdded(limit: Int = 10): Flow<List<Album>> =
        dao.observeRecentlyAddedAlbums(limit).map { mergeAlbums(it) }
            .filterOffline { album, snap ->
                album.id in snap.albumIds || album.copyIds.any { it in snap.albumIds }
            }

    fun observeTopSongs(limit: Int = 10): Flow<List<Song>> =
        dao.observeTopSongs(limit).map { mergeSongs(it) }
            .filterOffline { song, snap ->
                song.id in snap.songIds || song.copyIds.any { it in snap.songIds }
            }

    fun observeRecentlyPlayed(limit: Int = 10): Flow<List<Song>> =
        dao.observeRecentlyPlayed(limit).map { mergeSongs(it) }
            .filterOffline { song, snap ->
                song.id in snap.songIds || song.copyIds.any { it in snap.songIds }
            }

    /** P0-58: home "Mejor valoradas" — always from the local rating. */
    fun observeTopRatedSongs(minRating: Int = 4): Flow<List<Song>> =
        dao.observeTopRatedSongs(minRating).map { mergeSongs(it) }
            .filterOffline { song, snap ->
                song.id in snap.songIds || song.copyIds.any { it in snap.songIds }
            }

    fun observeTopRatedAlbums(minRating: Int = 4): Flow<List<Album>> =
        dao.observeTopRatedAlbums(minRating).map { mergeAlbums(it) }
            .filterOffline { album, snap ->
                album.id in snap.albumIds || album.copyIds.any { it in snap.albumIds }
            }

    /** P0-57: similar artists from the server (not cached; section hides when empty).
     * Enriches server results with matching local image/stats when available. */
    suspend fun getSimilarArtists(artistId: String): List<Artist> = withContext(Dispatchers.IO) {
        if (offlineMode.isOfflineNow()) return@withContext emptyList()
        val entity = dao.getArtist(artistId) ?: return@withContext emptyList()
        val provider = providerManager.instanceFor(entity.providerId) ?: return@withContext emptyList()
        val remote = (provider.getSimilarArtists(entity.remoteId) as? Result.Success)?.data.orEmpty()
        if (remote.isEmpty()) return@withContext emptyList()
        val localByName = dao.getArtists().associateBy { it.name.lowercase() }
        remote.map { similar ->
            val local = localByName[similar.name.lowercase()]
            if (local == null) similar
            else similar.copy(
                imageUrl = local.imageUrl,
                coverArtUrl = local.coverArtUrl,
                isFavorite = local.isFavorite,
            )
        }
    }

    /** V1.1-1: fetch the server biography once and cache it in Room (no-op when present). */
    suspend fun refreshArtistBiography(artistId: String): String? = withContext(Dispatchers.IO) {
        val entity = dao.getArtist(artistId) ?: return@withContext null
        if (!entity.biography.isNullOrBlank()) return@withContext entity.biography
        val provider = providerManager.instanceFor(entity.providerId) ?: return@withContext null
        val bio = (provider.getArtist(entity.remoteId) as? Result.Success)?.data?.biography
            ?.takeIf { it.isNotBlank() }
            ?: return@withContext null
        dao.setArtistBiography(artistId, bio)
        bio
    }

    suspend fun getSong(songId: String): Song? = withContext(Dispatchers.IO) {
        dao.getSong(songId)?.toDomain()
    }

    // ---------- Database-first search ----------

    suspend fun searchLocal(query: String): SearchResult = withContext(Dispatchers.Default) {
        val snap = offlineGate.snapshot.value
        val offline = snap.active || offlineMode.isOfflineNow()
        SearchResult(
            songs = mergeSongs(dao.searchSongs(query))
                .filter { !offline || it.id in snap.songIds || it.copyIds.any { id -> id in snap.songIds } },
            albums = mergeAlbums(dao.searchAlbums(query))
                .filter { !offline || it.id in snap.albumIds || it.copyIds.any { id -> id in snap.albumIds } },
            artists = mergeArtists(dao.searchArtists(query))
                .filter { !offline || it.id in snap.artistIds || it.copyIds.any { id -> id in snap.artistIds } },
        )
    }

    /** Local search merged with server results (dedupe by id). Offline: local only. */
    suspend fun searchEverywhere(query: String): SearchResult {
        if (offlineMode.isOfflineNow()) return searchLocal(query)
        val local = searchLocal(query)
        val servers = providerManager.allInstances().mapNotNull {
            (it.search(query) as? Result.Success)?.data
        }
        return SearchResult(
            songs = mergeDomainSongs(local.songs + servers.flatMap { it.songs }),
            albums = mergeDomainAlbums(local.albums + servers.flatMap { it.albums }),
            artists = mergeDomainArtists(local.artists + servers.flatMap { it.artists }),
        )
    }

    // ---------- Sync (server -> Room, stats-preserving) ----------

    /** One sync per provider at a time: Home, Library and auth all trigger it. */
    private val syncMutex = kotlinx.coroutines.sync.Mutex()

    suspend fun syncProvider(provider: Provider): Result<Int> = withContext(Dispatchers.IO) {
        // Fase C: fail fast offline instead of waiting 30 s for timeouts.
        // The local library lives on the device and must keep syncing offline.
        if (provider.type != ProviderType.LOCAL && offlineMode.isOfflineNow()) {
            return@withContext Result.Error(OfflineException("Sin conexión: no se puede sincronizar"))
        }
        syncMutex.withLock {
            syncProviderLocked(provider)
        }
    }

    private suspend fun syncProviderLocked(provider: Provider): Result<Int> = withContext(Dispatchers.IO) {
        val instance = providerManager.instanceFor(provider.id)
            ?: return@withContext Result.Error(IllegalStateException("Provider not registered"))

        // P1-20: a selected library/folder only applies if THIS server exposes
        // it — a stale id from another server falls back to the full library.
        val selectedFolder = settings.observeMusicFolderId().first()?.let { folderId ->
            val exposed = (instance.getMusicFolders() as? Result.Success)?.data.orEmpty()
            folderId.takeIf { id -> exposed.any { it.id == id } }
        }
        val albumsResult = if (selectedFolder != null) {
            instance.getAlbumsInFolder(selectedFolder)
        } else instance.getAlbums()
        val artistsResult = instance.getArtists()
        val songsResult = if (selectedFolder != null) {
            instance.getSongsInFolder(selectedFolder)
        } else instance.getSongs()

        (listOf(albumsResult, artistsResult, songsResult)
            .filterIsInstance<Result.Error>().firstOrNull())
            ?.let { return@withContext it }

        val albums = (albumsResult as Result.Success).data
        val artists = (artistsResult as Result.Success).data
        val songsFromEndpoint = (songsResult as Result.Success).data

        // Server favorite IDs as the source of truth for sync (restores after reinstall).
        // Providers that don't expose favorites return `null` → keep local Room values.
        val favoriteIds: MusicProvider.FavoriteIds? = (instance.getFavoriteIds() as? Result.Success)?.data
        val favoriteSongs = favoriteIds?.songs ?: emptySet()
        val favoriteAlbums = favoriteIds?.albums ?: emptySet()
        val favoriteArtists = favoriteIds?.artists ?: emptySet()

        // Detailed songs (albums carry their tracks)
        val detailedSongs = albums.mapNotNull {
            (instance.getAlbum(it.id) as? Result.Success)?.data?.songs
        }.flatten()

        val freshSongs = distinctBy(songsFromEndpoint, detailedSongs) { it.id }

        // Merge local stats/favorites/ratings before replacing rows.
        val mergedSongs = freshSongs.map { fresh ->
            val old = dao.getSong(fresh.id)?.toDomain()
            val serverFavorite = fresh.id.remotePart() in favoriteSongs
            if (old != null) {
                fresh.copy(
                    playCount = old.playCount.coerceAtLeast(fresh.playCount),
                    lastPlayed = old.lastPlayed ?: fresh.lastPlayed,
                    rating = fresh.rating ?: old.rating,
                    isFavorite = serverFavorite || fresh.isFavorite || old.isFavorite,
                )
            } else fresh.copy(isFavorite = serverFavorite)
        }
        val mergedAlbums = albums.map { fresh ->
            val old = dao.getAlbum(fresh.id)?.toDomain()
            val serverFavorite = fresh.id.remotePart() in favoriteAlbums
            if (old != null) {
                fresh.copy(
                    rating = fresh.rating ?: old.rating,
                    isFavorite = serverFavorite || fresh.isFavorite || old.isFavorite,
                )
            } else fresh.copy(isFavorite = serverFavorite)
        }
        val mergedArtists = artists.map { fresh ->
            val old = dao.getArtist(fresh.id)?.toDomain()
            // V1.1-1: preserve the cached biography (the index carries none).
            val serverFavorite = fresh.id.remotePart() in favoriteArtists
            if (old != null) fresh.copy(
                isFavorite = serverFavorite || old.isFavorite,
                biography = fresh.biography ?: old.biography,
            ) else fresh.copy(isFavorite = serverFavorite)
        }

        dao.deleteAlbumsOfProvider(provider.id)
        dao.deleteArtistsOfProvider(provider.id)
        dao.deleteSongsOfProvider(provider.id)

        dao.upsertArtists(mergedArtists.map { it.toEntity(it.id.remotePart()) })
        dao.upsertAlbums(mergedAlbums.map { it.toEntity(it.id.remotePart()) })
        dao.upsertSongs(mergedSongs.map { it.toEntity(it.id.remotePart()) })

        // A song removed from the server leaves dangling playlist crossings.
        playlistDao.pruneOrphanCrossings()
        playlistDao.refreshPlaylistStats()
        // Playlists that became empty after pruning need their counters zeroed.
        playlistDao.resetEmptyPlaylistStats()

        Result.Success(mergedSongs.size)
    }

    /**
     * Syncs EVERY provider: one dead server must not stop the others (that
     * was why a second library never showed up when the first one failed).
     * A partial sync is a success; the first error is returned only when
     * nothing could be synced.
     */
    suspend fun syncAll(): Result<Int> {
        var total = 0
        var firstError: Result.Error? = null
        var syncedProviders = 0
        providerManager.providers.value.forEach { registered ->
            when (val r = syncProvider(registered.provider)) {
                is Result.Success -> {
                    total += r.data
                    syncedProviders++
                }
                is Result.Error -> if (firstError == null) firstError = r
                else -> Unit
            }
        }
        return if (syncedProviders == 0 && firstError != null) firstError else Result.Success(total)
    }

    /** Manual local enrichment: resyncs only the local provider(s). */
    suspend fun syncLocal(): Result<Int> {
        var total = 0
        var firstError: Result.Error? = null
        providerManager.providers.value
            .filter { it.provider.type == ProviderType.LOCAL }
            .forEach { registered ->
                when (val r = syncProvider(registered.provider)) {
                    is Result.Success -> total += r.data
                    is Result.Error -> if (firstError == null) firstError = r
                    else -> Unit
                }
            }
        return firstError ?: Result.Success(total)
    }

    /** Disconnecting a provider also drops its cached library rows. */
    suspend fun removeProviderLibrary(providerId: String) = withContext(Dispatchers.IO) {
        dao.deleteAlbumsOfProvider(providerId)
        dao.deleteArtistsOfProvider(providerId)
        dao.deleteSongsOfProvider(providerId)
        playlistDao.pruneOrphanCrossings()
        playlistDao.refreshPlaylistStats()
        playlistDao.resetEmptyPlaylistStats()
    }

    // ---------- Mutations (optimistic: Room first) ----------

    /** One visual favorite = every provider copy is updated. */
    suspend fun toggleFavorite(songId: String, favorite: Boolean) = withContext(Dispatchers.IO) {
        copiesOrSelf(songId).forEach { copyId ->
            dao.setSongFavorite(copyId, favorite)
            instanceForId(copyId)?.setFavorite(copyId, favorite, MusicProvider.FavoriteKind.SONG)
        }
    }

    suspend fun toggleAlbumFavorite(albumId: String, favorite: Boolean) = withContext(Dispatchers.IO) {
        val entity = dao.getAlbum(albumId)
        val copies = entity?.let { e -> albumCluster(dao.getAlbumCopies(e.mergeKey.ifBlank { e.id }), e.id) }
            .orEmpty()
            .ifEmpty { listOfNotNull(entity) }
        copies.forEach { copy ->
            dao.setAlbumFavorite(copy.id, favorite)
            instanceForId(copy.id)?.setFavorite(copy.id, favorite, MusicProvider.FavoriteKind.ALBUM)
        }
    }

    /** Copy ids of a merged song, falling back to the given id when unknown. */
    private suspend fun copiesOrSelf(songId: String): List<String> =
        songCopies(songId).map { it.id }.ifEmpty { listOf(songId) }

    /**
     * Variante para el widget: escribe en Room y devuelve `true` SOLO si el
     * backend confirmó (o si no hay proveedor remoto, p. ej. biblioteca local).
     * `Result.Error` del proveedor NO lanza excepción, así que `runCatching`
     * no basta para detectar el fallo: hay que inspeccionar el [Result].
     */
    suspend fun setSongFavoriteWithSync(songId: String, favorite: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            var allSynced = true
            copiesOrSelf(songId).forEach { copyId ->
                dao.setSongFavorite(copyId, favorite)
                val provider = instanceForId(copyId) ?: return@forEach
                when (provider.setFavorite(copyId, favorite, MusicProvider.FavoriteKind.SONG)) {
                    is Result.Success -> Unit
                    is Result.Error, Result.Loading -> allSynced = false
                }
            }
            allSynced
        }

    /** Revierte solo la escritura local (sin volver a llamar al backend). */
    suspend fun revertSongFavoriteLocal(songId: String, favorite: Boolean) =
        withContext(Dispatchers.IO) {
            dao.setSongFavorite(songId, favorite)
        }
    suspend fun toggleArtistFavorite(artistId: String, favorite: Boolean) = withContext(Dispatchers.IO) {
        val entity = dao.getArtist(artistId)
        val copies = entity?.let { dao.getArtistCopies(it.mergeKey.ifBlank { it.id }) }
            .orEmpty()
            .ifEmpty { listOfNotNull(entity) }
        copies.forEach { copy ->
            dao.setArtistFavorite(copy.id, favorite)
            instanceForId(copy.id)?.setFavorite(copy.id, favorite, MusicProvider.FavoriteKind.ARTIST)
        }
    }

    suspend fun setRating(songId: String, rating: Int?) = withContext(Dispatchers.IO) {
        copiesOrSelf(songId).forEach { copyId ->
            dao.setSongRating(copyId, rating)
            // Subsonic clears with rating=0; local ignores the call (Room is truth).
            instanceForId(copyId)?.setRating(copyId, rating ?: 0)
        }
    }

    suspend fun setAlbumRating(albumId: String, rating: Int?) = withContext(Dispatchers.IO) {
        val entity = dao.getAlbum(albumId)
        val copies = entity?.let { e -> albumCluster(dao.getAlbumCopies(e.mergeKey.ifBlank { e.id }), e.id) }
            .orEmpty()
            .ifEmpty { listOfNotNull(entity) }
        copies.forEach { copy ->
            dao.setAlbumRating(copy.id, rating)
            instanceForId(copy.id)?.setRating(copy.id, rating ?: 0)
        }
    }

    suspend fun recordPlayback(songId: String) = withContext(Dispatchers.IO) {
        dao.recordPlayback(songId, System.currentTimeMillis())
    }

    suspend fun scrobble(songId: String) {
        if (offlineMode.effectiveOffline.value) return
        instanceForId(songId)?.scrobble(songId)
    }

    /** P0-76: live session reporting (no-ops for providers without support). */
    suspend fun reportPlaybackStart(songId: String, playSessionId: String) {
        if (offlineMode.effectiveOffline.value) return
        instanceForId(songId)?.reportPlaybackStart(songId, playSessionId)
    }

    suspend fun reportPlaybackProgress(
        songId: String,
        playSessionId: String,
        positionMs: Long,
        paused: Boolean,
    ) {
        if (offlineMode.effectiveOffline.value) return
        instanceForId(songId)?.reportPlaybackProgress(songId, playSessionId, positionMs, paused)
    }

    suspend fun reportPlaybackStopped(songId: String, playSessionId: String, positionMs: Long) {
        if (offlineMode.effectiveOffline.value) return
        instanceForId(songId)?.reportPlaybackStopped(songId, playSessionId, positionMs)
    }

    // ---------- P1-16: continuity across devices ----------

    /** Server queue resolved to tracks already cached in Room. */
    data class ServerQueue(
        val tracks: List<PlayableTrack>,
        val currentTrackId: String?,
        val positionMs: Long,
    )

    /** Last snapshot successfully mirrored — avoids one HTTP call per transition. */
    private var lastSavedQueueSignature: String? = null

    private fun activeServerProviderRegistration(): ProviderManager.RegisteredProvider? =
        providerManager.providers.value.firstOrNull {
            it.provider.type == ProviderType.NAVIDROME || it.provider.type == ProviderType.JELLYFIN
        }

    private fun activeServerProvider(): MusicProvider? = activeServerProviderRegistration()?.instance

    /**
     * Best-effort mirror of the local queue. Only remote tracks are sent
     * (Local ids have no meaning on a server), and Jellyfin's default is a
     * no-op because it has no play-queue endpoint.
     */
    suspend fun saveServerQueue(
        tracks: List<PlayableTrack>,
        currentTrackId: String?,
        positionMs: Long,
    ) = withContext(Dispatchers.IO) {
        // Mirror to the server that owns the current track, not always the first.
        val ownerId = currentTrackId?.let { dao.getSong(it)?.providerId }
        val registered = providerManager.providers.value
            .firstOrNull { it.provider.id == ownerId }
            ?: activeServerProviderRegistration()
            ?: return@withContext
        val provider = registered.instance
        val remoteTracks = tracks.filter { track ->
            dao.getSong(track.trackId)?.providerId == registered.provider.id
        }
        if (remoteTracks.isEmpty()) return@withContext
        val snapshot = PlayQueueSnapshot(
            songIds = remoteTracks.map { it.trackId },
            currentSongId = currentTrackId?.takeIf { id -> remoteTracks.any { it.trackId == id } },
            positionMs = positionMs,
        )
        val signature = "${snapshot.songIds.joinToString(",")}|${snapshot.currentSongId}|${positionMs / 1_000L}"
        if (signature == lastSavedQueueSignature) return@withContext
        if (provider.savePlayQueue(snapshot) is Result.Success) lastSavedQueueSignature = signature
    }

    /** Navidrome bookmarks; Jellyfin's resume position is reported by P0-76. */
    suspend fun saveServerBookmark(songId: String, positionMs: Long) = withContext(Dispatchers.IO) {
        if (!songId.startsWith("NAVIDROME_")) return@withContext
        instanceForId(songId)?.saveBookmark(songId, positionMs)
    }

    /** Server resume points, or empty when unsupported / offline / no user data. */
    suspend fun getServerBookmarks(): List<Bookmark> = withContext(Dispatchers.IO) {
        (activeServerProvider()?.getBookmarks() as? Result.Success)?.data.orEmpty()
    }

    /** Used by Settings to confirm before replacing a queue that is in use. */
    fun hasActiveQueue(): Boolean = playbackController.queue.value.isNotEmpty()

    /** Read-only: the caller decides whether to overwrite an active local queue. */
    suspend fun loadServerQueue(): ServerQueue? = withContext(Dispatchers.IO) {
        val provider = activeServerProvider() ?: return@withContext null
        val snapshot = (provider.getPlayQueue() as? Result.Success)?.data ?: return@withContext null
        val tracks = snapshot.songIds.mapNotNull { id -> dao.getSong(id)?.toDomain()?.toPlayable() }
        if (tracks.isEmpty()) return@withContext null
        val current = snapshot.currentSongId?.takeIf { id -> tracks.any { it.trackId == id } }
        ServerQueue(tracks, current, snapshot.positionMs)
    }

    /**
     * Explicit user action from Settings ("Restaurar cola del servidor"): the
     * confirmation dialog is the "no pisar una cola local sin preguntar" gate.
     * Returns the number of restored tracks, or -1 when there is nothing there.
     */
    suspend fun restoreServerQueue(): Int {
        val queue = loadServerQueue() ?: return -1
        val index = queue.currentTrackId
            ?.let { id -> queue.tracks.indexOfFirst { it.trackId == id } }
            ?.takeIf { it >= 0 } ?: 0
        withContext(Dispatchers.Main) {
            playbackController.loadMedia(queue.tracks, index, PlaybackSource.RESTORE, queue.positionMs)
        }
        lastSavedQueueSignature = null
        return queue.tracks.size
    }

    /** Jump straight to a bookmark/resume point (autoplays, like a song tap). */
    suspend fun resumeBookmark(songId: String, positionMs: Long): Boolean = withContext(Dispatchers.IO) {
        val track = dao.getSong(songId)?.toDomain()?.toPlayable() ?: return@withContext false
        withContext(Dispatchers.Main) {
            playbackController.loadMedia(listOf(track), 0, PlaybackSource.SONG_CLICK, positionMs)
        }
        true
    }

    // ---------- P1-17: radio / autoplay ----------

    /**
     * Mix seeded by [seed]. Server first (InstantMix / similar / random scoped);
     * empty or failure → local weighted shuffle (rating ×2 + playCount, favorites
     * get a bonus) so the action is never dead. Never throws: returns empty only
     * when the library itself is empty.
     */
    suspend fun getRadio(seed: RadioSeed, limit: Int = 25): List<Song> = withContext(Dispatchers.IO) {
        val seedId = when (seed) {
            is RadioSeed.Song -> seed.songId
            is RadioSeed.Album -> seed.albumId
            is RadioSeed.Artist -> seed.artistId
            is RadioSeed.Genre -> null
        }
        val offline = offlineMode.isOfflineNow()
        val provider = if (offline) null else seedId?.let { instanceForId(it) } ?: activeServerProvider()
        val remote = provider?.let { (it.getRadio(seed, limit) as? Result.Success)?.data }.orEmpty()
        if (remote.isNotEmpty()) return@withContext remote.filter { it.id != seedId }.take(limit)

        // Local fallback: weighted shuffle over the cached library.
        // Fase C: offline only the downloaded copies are playable.
        val offlineIds = offlineGate.snapshot.value.songIds
        val all = dao.getAllSongs().map { it.toDomain() }
            .filter { it.id != seedId && (!offline || it.id in offlineIds) }
        if (all.isEmpty()) return@withContext emptyList()
        val seedSong = seedId?.let { id -> all.firstOrNull { it.id == id } }
        val pool = when (seed) {
            // Keep some affinity: same artist/genre first, then everything.
            is RadioSeed.Artist -> (all.filter { it.artist == seed.name } + all).distinctBy { it.id }
            is RadioSeed.Genre -> (all.filter { it.genre == seed.name } + all).distinctBy { it.id }
            is RadioSeed.Album -> seedSong?.let { s ->
                (all.filter { it.album == s.album } + all).distinctBy { it.id }
            } ?: all
            is RadioSeed.Song -> seedSong?.let { s ->
                (all.filter { it.artist == s.artist || it.genre == s.genre } + all).distinctBy { it.id }
            } ?: all
        }
        pool.shuffled()
            .sortedByDescending { (it.rating ?: 0) * 2 + minOf(it.playCount, 10) + if (it.isFavorite) 3 else 0 }
            .take(limit)
    }

    /**
     * Explicit "Iniciar radio": replaces the queue with the mix. Returns the
     * track count, or -1 when there is nothing to play.
     */
    suspend fun startRadio(seed: RadioSeed, limit: Int = 25): Int {
        val songs = getRadio(seed, limit)
        if (songs.isEmpty()) return -1
        withContext(Dispatchers.Main) {
            playbackController.loadMedia(
                songs.map { it.toPlayable() }, 0, PlaybackSource.RADIO,
            )
        }
        return songs.size
    }

    // ---------- P1-18: server-driven lists ----------

    /**
     * Albums in server order. Empty when the provider has no server
     * (Local) or the fetch fails — callers show local data instead.
     * The [providerType] selects the server; null = first active server.
     */
    suspend fun getServerAlbumsSorted(
        sort: MusicProvider.AlbumSort,
        limit: Int = 25,
        genre: String? = null,
        year: Int? = null,
        providerType: ProviderType? = null,
    ): List<Album> = withContext(Dispatchers.IO) {
        val provider = providerType
            ?.let { type -> providerManager.providers.value.firstOrNull { it.provider.type == type }?.instance }
            ?: activeServerProvider()
            ?: return@withContext emptyList()
        (provider.getAlbumsSorted(sort, limit, genre, year) as? Result.Success)?.data.orEmpty()
    }

    /** "Populares de {artista}" — server-computed, empty when unsupported. */
    suspend fun getArtistTopSongs(artistId: String, limit: Int = 10): List<Song> =
        withContext(Dispatchers.IO) {
            val provider = instanceForId(artistId) ?: return@withContext emptyList()
            // v1.1.2: servers may repeat a song in getTopSongs; dupe ids
            // crashed the Populares list (duplicate Lazy keys).
            (provider.getTopSongsOfArtist(artistId, limit) as? Result.Success)?.data
                .orEmpty().distinctBy { it.id }
        }

    /** Genre listing straight from the server (large-library escape hatch). */
    suspend fun getServerSongsByGenre(genreName: String, limit: Int = 100): List<Song> =
        withContext(Dispatchers.IO) {
            val provider = activeServerProvider() ?: return@withContext emptyList()
            (provider.getSongsByGenre(genreName, limit) as? Result.Success)?.data.orEmpty()
        }

    /**
     * Queue exhausted with autoplay on: append a mix seeded by the last track
     * and keep playing. Best-effort — a failure is silence, never an error.
     * Tracks already in the queue are skipped.
     */
    suspend fun autoplayNext(lastTrackId: String, limit: Int = 25) {
        val inQueue = withContext(Dispatchers.Main) {
            playbackController.queue.value.map { it.trackId }.toSet()
        }
        val song = withContext(Dispatchers.IO) { dao.getSong(lastTrackId)?.toDomain() }
        val seed = RadioSeed.Song(lastTrackId, song?.artist)
        val fresh = getRadio(seed, limit).filter { it.id !in inQueue }
        if (fresh.isEmpty()) return
        withContext(Dispatchers.Main) {
            playbackController.addToQueue(fresh.map { it.toPlayable() })
            playbackController.seekToNext()
            playbackController.play()
        }
    }

    /**
     * Resolves a stream for an id that is no longer cached in Room (e.g. a
     * restored queue after the library was rescanned). Local ids carry their
     * file URI, so they still play; server ids fall back to the first instance
     * of their type.
     */
    suspend fun getStreamUrlForId(songId: String, positionMs: Long = 0): Result<String> {
        val instance = instanceForId(songId)
            ?: return Result.Error(IllegalStateException("Provider unavailable"))
        val quality = settings.observeStreamQuality().first()
        return if (positionMs > 0) {
            instance.getStreamUrlAt(songId, positionMs, quality)
        } else {
            instance.getStreamUrl(songId, quality)
        }
    }

    suspend fun getStreamUrl(song: Song, positionMs: Long = 0): Result<String> {
        val instance = instanceForId(song.id)
            ?: return Result.Error(IllegalStateException("Provider unavailable"))
        // P1-21: read at resolve time so a Settings change applies to the very
        // next track without restarting. Downloads never go through here —
        // they keep their AudioFormat. DataStore.first() suspends, not blocks.
        val quality = settings.observeStreamQuality().first()
        return if (positionMs > 0) {
            instance.getStreamUrlAt(song.id, positionMs, quality)
        } else {
            instance.getStreamUrl(song.id, quality)
        }
    }

    /** P1-21: on-demand technical sheet; empty metadata degrades to a hint. */
    suspend fun getAudioMetadata(songId: String): AudioMetadata = withContext(Dispatchers.IO) {
        (instanceForId(songId)?.getAudioMetadata(songId) as? Result.Success)?.data
            ?: AudioMetadata()
    }

    /** P1-21: banner image for an artist/album page (Jellyfin backdrops). */
    suspend fun getBackdropUrl(itemId: String): String? = withContext(Dispatchers.IO) {
        (instanceForId(itemId)?.getBackdropUrl(itemId) as? Result.Success)?.data
    }

    /** P1-21: artist/album theme song, if the server exposes one. */
    suspend fun getThemeSong(itemId: String): Song? = withContext(Dispatchers.IO) {
        (instanceForId(itemId)?.getThemeSong(itemId) as? Result.Success)?.data
    }

    /** P1-21: libraries/folders exposed by the active server (Library landing). */
    suspend fun getMusicFolders(): List<MusicFolder> = withContext(Dispatchers.IO) {
        (activeServerProvider()?.getMusicFolders() as? Result.Success)?.data.orEmpty()
    }

    /** P1-19: capabilities of the server behind this song (empty if unknown). */
    suspend fun capabilitiesForSong(songId: String): ServerCapabilities =
        instanceForId(songId)?.capabilities() ?: ServerCapabilities()

    /** P1-19: capabilities of the first active server (Settings display). */
    suspend fun serverCapabilities(): ServerCapabilities =
        activeServerProvider()?.capabilities() ?: ServerCapabilities()

    /**
     * Resolve the registered instance that actually owns [id].
     *
     * The composite id only carries the provider *type*, so with two Navidrome
     * (or two Jellyfin) servers the old type-only lookup sent every request to
     * the first one. Room knows the owning provider for cached rows: use it,
     * and fall back to the type prefix only for ids not stored yet.
     */
    private suspend fun instanceForId(id: String): MusicProvider? {
        val registered = providerManager.providers.value
        val ownerId = dao.getSong(id)?.providerId
            ?: dao.getAlbum(id)?.providerId
            ?: dao.getArtist(id)?.providerId
        registered.firstOrNull { it.provider.id == ownerId }?.let { return it.instance }
        val type = when {
            id.startsWith("NAVIDROME_") -> ProviderType.NAVIDROME
            id.startsWith("JELLYFIN_") -> ProviderType.JELLYFIN
            else -> ProviderType.LOCAL
        }
        return registered.firstOrNull { it.provider.type == type }?.instance
    }

    private fun <T> distinctBy(primary: List<T>, secondary: List<T>, key: (T) -> String): List<T> =
        (primary + secondary).distinctBy(key)
}
