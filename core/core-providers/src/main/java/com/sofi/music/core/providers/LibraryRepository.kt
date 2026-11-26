package com.sofi.music.core.providers

import com.sofi.music.core.common.Result
import com.sofi.music.core.database.dao.LibraryDao
import com.sofi.music.core.database.dao.PlaylistDao
import com.sofi.music.core.database.mapper.remotePart
import com.sofi.music.core.database.mapper.toDomain
import com.sofi.music.core.database.mapper.toEntity
import com.sofi.music.core.model.Album
import com.sofi.music.core.model.Artist
import com.sofi.music.core.model.Genre
import com.sofi.music.core.model.Provider
import com.sofi.music.core.model.ProviderType
import com.sofi.music.core.model.Song
import com.sofi.music.core.model.SortOption
import com.sofi.music.core.model.SortOrder
import com.sofi.music.provider.api.MusicProvider
import com.sofi.music.provider.api.SearchResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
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
) {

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
        return flow.map { list -> list.map { it.toDomain() } }
    }

    fun observeArtists(providerId: String? = null): Flow<List<Artist>> =
        dao.observeArtistsFiltered(providerId).map { list -> list.map { it.toDomain() } }

    fun observeSongs(providerId: String? = null, genre: String? = null): Flow<List<Song>> =
        dao.observeSongsFiltered(providerId, genre).map { list -> list.map { it.toDomain() } }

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

    /** Album + its songs, live. */
    fun observeAlbumWithSongs(albumId: String): Flow<Pair<Album, List<Song>>?> =
        dao.observeAlbumWithSongs(albumId).map { relation ->
            relation?.let {
                val songs = it.songs.map { s -> s.toDomain() }
                it.album.toDomain().copy(songs = songs) to songs
            }
        }

    fun observeArtist(artistId: String): Flow<Artist?> =
        dao.observeArtist(artistId).map { it?.toDomain() }

    fun observeAlbumsOfArtist(artistId: String): Flow<List<Album>> =
        dao.observeAlbumsOfArtist(artistId).map { list -> list.map { it.toDomain() } }

    /** P0-56: all songs across the artist's albums, ordered by album then track. */
    fun observeAlbumsOfArtistSongs(artistId: String): Flow<List<Song>> =
        combine(
            dao.observeAlbumsOfArtist(artistId),
            dao.observeSongsFiltered(null, null),
        ) { albums, songs ->
            val albumIds = albums.map { it.id }.toSet()
            songs.filter { it.albumId in albumIds }
        }.map { list -> list.map { it.toDomain() } }

    fun observeFavoriteSongs(): Flow<List<Song>> =
        dao.observeFavoriteSongs().map { list -> list.map { it.toDomain() } }

    fun observeFavoriteAlbums(): Flow<List<Album>> =
        dao.observeFavoriteAlbums().map { list -> list.map { it.toDomain() } }

    fun observeFavoriteArtists(): Flow<List<Artist>> =
        dao.observeFavoriteArtists().map { list -> list.map { it.toDomain() } }

    fun observeRecentlyAdded(limit: Int = 10): Flow<List<Album>> =
        dao.observeRecentlyAddedAlbums(limit).map { list -> list.map { it.toDomain() } }

    fun observeTopSongs(limit: Int = 10): Flow<List<Song>> =
        dao.observeTopSongs(limit).map { list -> list.map { it.toDomain() } }

    fun observeRecentlyPlayed(limit: Int = 10): Flow<List<Song>> =
        dao.observeRecentlyPlayed(limit).map { list -> list.map { it.toDomain() } }

    /** P0-58: home "Mejor valoradas" — always from the local rating. */
    fun observeTopRatedSongs(minRating: Int = 4): Flow<List<Song>> =
        dao.observeTopRatedSongs(minRating).map { list -> list.map { it.toDomain() } }

    fun observeTopRatedAlbums(minRating: Int = 4): Flow<List<Album>> =
        dao.observeTopRatedAlbums(minRating).map { list -> list.map { it.toDomain() } }

    /** P0-57: similar artists from the server (not cached; section hides when empty).
     * Enriches server results with matching local image/stats when available. */
    suspend fun getSimilarArtists(artistId: String): List<Artist> = withContext(Dispatchers.IO) {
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
        SearchResult(
            songs = dao.searchSongs(query).map { it.toDomain() },
            albums = dao.searchAlbums(query).map { it.toDomain() },
            artists = dao.searchArtists(query).map { it.toDomain() },
        )
    }

    /** Local search merged with server results (dedupe by id). */
    suspend fun searchEverywhere(query: String): SearchResult {
        val local = searchLocal(query)
        val servers = providerManager.allInstances().mapNotNull {
            (it.search(query) as? Result.Success)?.data
        }
        return SearchResult(
            songs = distinctBy(local.songs, servers.flatMap { it.songs }) { it.id },
            albums = distinctBy(local.albums, servers.flatMap { it.albums }) { it.id },
            artists = distinctBy(local.artists, servers.flatMap { it.artists }) { it.id },
        )
    }

    // ---------- Sync (server -> Room, stats-preserving) ----------

    suspend fun syncProvider(provider: Provider): Result<Int> = withContext(Dispatchers.IO) {
        val instance = providerManager.instanceFor(provider.id)
            ?: return@withContext Result.Error(IllegalStateException("Provider not registered"))

        val albumsResult = instance.getAlbums()
        val artistsResult = instance.getArtists()
        val songsResult = instance.getSongs()

        (listOf(albumsResult, artistsResult, songsResult)
            .filterIsInstance<Result.Error>().firstOrNull())
            ?.let { return@withContext it }

        val albums = (albumsResult as Result.Success).data
        val artists = (artistsResult as Result.Success).data
        val songsFromEndpoint = (songsResult as Result.Success).data

        // Detailed songs (albums carry their tracks)
        val detailedSongs = albums.mapNotNull {
            (instance.getAlbum(it.id) as? Result.Success)?.data?.songs
        }.flatten()

        val freshSongs = distinctBy(songsFromEndpoint, detailedSongs) { it.id }

        // Merge local stats/favorites/ratings before replacing rows. Subsonic's
        // artist index has no starred flag, so artist favorites must come from
        // Room or they would be wiped on every sync (UC-06).
        val mergedSongs = freshSongs.map { fresh ->
            val old = dao.getSong(fresh.id)?.toDomain()
            if (old != null) {
                fresh.copy(
                    playCount = old.playCount.coerceAtLeast(fresh.playCount),
                    lastPlayed = old.lastPlayed ?: fresh.lastPlayed,
                    rating = fresh.rating ?: old.rating,
                    isFavorite = fresh.isFavorite || old.isFavorite,
                )
            } else fresh
        }
        val mergedAlbums = albums.map { fresh ->
            val old = dao.getAlbum(fresh.id)?.toDomain()
            if (old != null) {
                fresh.copy(
                    rating = fresh.rating ?: old.rating,
                    isFavorite = fresh.isFavorite || old.isFavorite,
                )
            } else fresh
        }
        val mergedArtists = artists.map { fresh ->
            val old = dao.getArtist(fresh.id)?.toDomain()
            // V1.1-1: preserve the cached biography (the index carries none).
            if (old != null) fresh.copy(isFavorite = old.isFavorite, biography = fresh.biography ?: old.biography) else fresh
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

    suspend fun syncAll(): Result<Int> {
        var total = 0
        providerManager.providers.value.forEach { registered ->
            when (val r = syncProvider(registered.provider)) {
                is Result.Success -> total += r.data
                is Result.Error -> return r
                else -> Unit
            }
        }
        return Result.Success(total)
    }

    // ---------- Mutations (optimistic: Room first) ----------

    suspend fun toggleFavorite(songId: String, favorite: Boolean) = withContext(Dispatchers.IO) {
        dao.setSongFavorite(songId, favorite)
        instanceForId(songId)?.setFavorite(songId, favorite)
    }

    suspend fun toggleAlbumFavorite(albumId: String, favorite: Boolean) = withContext(Dispatchers.IO) {
        dao.setAlbumFavorite(albumId, favorite)
        instanceForId(albumId)?.setFavorite(albumId, favorite)
    }

    suspend fun toggleArtistFavorite(artistId: String, favorite: Boolean) = withContext(Dispatchers.IO) {
        dao.setArtistFavorite(artistId, favorite)
        instanceForId(artistId)?.setFavorite(artistId, favorite)
    }

    suspend fun setRating(songId: String, rating: Int?) = withContext(Dispatchers.IO) {
        dao.setSongRating(songId, rating)
        // Subsonic clears with rating=0; local ignores the call (Room is truth).
        instanceForId(songId)?.setRating(songId, rating ?: 0)
    }

    suspend fun setAlbumRating(albumId: String, rating: Int?) = withContext(Dispatchers.IO) {
        dao.setAlbumRating(albumId, rating)
        instanceForId(albumId)?.setRating(albumId, rating ?: 0)
    }

    suspend fun recordPlayback(songId: String) = withContext(Dispatchers.IO) {
        dao.recordPlayback(songId, System.currentTimeMillis())
    }

    suspend fun scrobble(songId: String) {
        instanceForId(songId)?.scrobble(songId)
    }

    suspend fun getStreamUrl(song: Song): Result<String> {
        val instance = instanceForId(song.id)
            ?: return Result.Error(IllegalStateException("Provider unavailable"))
        return instance.getStreamUrl(song.id)
    }

    /** Resolve the registered instance whose type matches the id prefix. */
    private fun instanceForId(id: String): MusicProvider? {
        val type = when {
            id.startsWith("NAVIDROME_") -> ProviderType.NAVIDROME
            id.startsWith("JELLYFIN_") -> ProviderType.JELLYFIN
            else -> ProviderType.LOCAL
        }
        return providerManager.providers.value
            .firstOrNull { it.provider.type == type }
            ?.instance
    }

    private fun <T> distinctBy(primary: List<T>, secondary: List<T>, key: (T) -> String): List<T> =
        (primary + secondary).distinctBy(key)
}
