package com.sofi.music.provider.api

import com.sofi.music.core.common.Result
import com.sofi.music.core.model.Album
import com.sofi.music.core.model.Artist
import com.sofi.music.core.model.AudioFormat
import com.sofi.music.core.model.Lyrics
import com.sofi.music.core.model.Playlist
import com.sofi.music.core.model.ProviderType
import com.sofi.music.core.model.Song
import com.sofi.music.core.model.StreamQuality

interface MusicProvider {
    val type: ProviderType

    suspend fun authenticate(credentials: ProviderCredentials): Result<Unit>
    suspend fun validateConnection(): Result<Boolean>

    /**
     * OpenSubsonic extensions detected at authentication time. Empty by
     * default (Jellyfin/Local don't expose them). Never call an optional
     * endpoint without checking this first; fall back instead.
     */
    suspend fun capabilities(): ServerCapabilities = ServerCapabilities()
    suspend fun getAlbums(): Result<List<Album>>
    suspend fun getArtists(): Result<List<Artist>>
    suspend fun getSongs(): Result<List<Song>>

    /**
     * Resolve a single song by its composite id (or a provider-local id when
     * the caller says so). Used by LAN Jam to validate guest-supplied track
     * ids against this exact authenticated instance without trusting the
     * client's metadata. Default: provider does not support on-demand lookup.
     */
    suspend fun getSong(songId: String): Result<Song?> =
        Result.Error(NotImplementedError("getSong"))
    suspend fun getAlbum(id: String): Result<Album>
    suspend fun search(query: String): Result<SearchResult>
    suspend fun getPlaylists(): Result<List<Playlist>>
    suspend fun createPlaylist(name: String): Result<Playlist>
    suspend fun addToPlaylist(playlistId: String, songIds: List<String>): Result<Unit>

    /**
     * Ordered songs of a remote playlist. `getPlaylists()` only returns
     * metadata on both Subsonic and Jellyfin, so hydration needs a separate
     * call. The default keeps local-only providers simple.
     */
    suspend fun getPlaylistSongs(playlistId: String): Result<List<Song>> = Result.Success(emptyList())

    /** Kind of favorited item — Subsonic needs `id`/`albumId`/`artistId` per type. */
    enum class FavoriteKind { SONG, ALBUM, ARTIST }

    /** IDs of favorited items per type, or `null` if the provider doesn't expose them. */
    data class FavoriteIds(
        val songs: Set<String> = emptySet(),
        val albums: Set<String> = emptySet(),
        val artists: Set<String> = emptySet(),
    )

    suspend fun setFavorite(id: String, favorite: Boolean, kind: FavoriteKind = FavoriteKind.SONG): Result<Unit>

    /**
     * Favorite IDs per type, as reported by the server. Default `null` = provider
     * doesn't expose favorites (e.g. LocalProvider). Used by [syncProvider] to
     * restore favorites after reinstall.
     */
    suspend fun getFavoriteIds(): Result<FavoriteIds?> = Result.Success(null)

    suspend fun getArtist(id: String): Result<Artist>
    suspend fun setRating(id: String, rating: Int): Result<Unit> =
        Result.Error(NotImplementedError("setRating"))
    suspend fun scrobble(songId: String): Result<Unit> = Result.Success(Unit)

    /**
     * Sesión de reproducción (Jellyfin Sessions/Playing*). Sirve para
     * "Now Playing" en el dashboard y para la posición de reanudación.
     * Default no-op: Navidrome reporta vía scrobble y Local no reporta.
     */
    suspend fun reportPlaybackStart(songId: String, playSessionId: String): Result<Unit> =
        Result.Success(Unit)

    suspend fun reportPlaybackProgress(
        songId: String,
        playSessionId: String,
        positionMs: Long,
        paused: Boolean,
    ): Result<Unit> = Result.Success(Unit)

    suspend fun reportPlaybackStopped(
        songId: String,
        playSessionId: String,
        positionMs: Long,
    ): Result<Unit> = Result.Success(Unit)

    // ---- continuity across devices ----

    /**
     * Mirror the local queue to the server so another device can pick it up.
     * Defaults are no-ops: only Navidrome implements `savePlayQueue`; Jellyfin
     * has no server queue (its resume points come from [getBookmarks]).
     */
    suspend fun savePlayQueue(snapshot: PlayQueueSnapshot): Result<Unit> = Result.Success(Unit)

    /** Server queue, or `null` when the provider has no such concept / none saved. */
    suspend fun getPlayQueue(): Result<PlayQueueSnapshot?> = Result.Success(null)

    /** Persist a resume position (Navidrome bookmark; Jellyfin updates via playing progress). */
    suspend fun saveBookmark(songId: String, positionMs: Long): Result<Unit> = Result.Success(Unit)

    /** Resume points reported by the server (Navidrome bookmarks / Jellyfin Resume). */
    suspend fun getBookmarks(): Result<List<Bookmark>> = Result.Success(emptyList())

    suspend fun deleteBookmark(songId: String): Result<Unit> = Result.Success(Unit)

    // ---- server-driven lists ----

    /** Sorts for server-generated album lists (Home sections, genre/year...). */
    enum class AlbumSort { NEWEST, RECENT, FREQUENT, HIGHEST, RANDOM }

    /**
     * Albums in server order (newest / most played / random...). Defaults to
     * empty: Local has no server and Home stays cache-first by design.
     * [genre]/[year] scope `byGenre`/`byYear` where the server supports it.
     */
    suspend fun getAlbumsSorted(
        sort: AlbumSort,
        limit: Int = 25,
        genre: String? = null,
        year: Int? = null,
    ): Result<List<Album>> = Result.Success(emptyList())

    /** Server-computed top songs of an artist (Last.fm / play counts). */
    suspend fun getTopSongsOfArtist(artistId: String, limit: Int = 10): Result<List<Song>> =
        Result.Success(emptyList())

    /** Songs of a genre straight from the server (large-library escape hatch). */
    suspend fun getSongsByGenre(genreName: String, limit: Int = 100): Result<List<Song>> =
        Result.Success(emptyList())

    // ---- radio / autoplay ----

    /**
     * Tracks similar to [seed] for radio ("Iniciar radio"). Defaults to empty:
     * providers without support stay silent and the repository falls back to
     * a local weighted shuffle. Callers must never show a dead button — check
     * for an empty result and hide the action instead.
     */
    suspend fun getRadio(seed: RadioSeed, limit: Int = 25): Result<List<Song>> =
        Result.Success(emptyList())

    /**
     * OpenSubsonic `sonicSimilarity`: tracks sonically similar to [songId]
     * (AudioMuse-AI / analysis server). Defaults to empty — providers without
     * the extension keep using their classic radio fallbacks.
     */
    suspend fun getSonicSimilarTracks(songId: String, limit: Int = 25): Result<List<Song>> =
        Result.Success(emptyList())

    /**
     * OpenSubsonic `sonicSimilarity` path between two songs. Defaults to
     * empty; the UI stays hidden when the server doesn't advertise it.
     */
    suspend fun findSonicPath(
        startSongId: String,
        endSongId: String,
        count: Int = 25,
    ): Result<List<Song>> = Result.Success(emptyList())

    suspend fun getStreamUrl(songId: String): Result<String>

    /**
     * URL for a stream that must start at [positionMs]. Default ignores
     * the offset; Navidrome uses `stream?timeOffset=` when it advertises
     * `transcodeOffset` (seeking in transcoded streams).
     */
    suspend fun getStreamUrlAt(songId: String, positionMs: Long): Result<String> =
        getStreamUrl(songId)

    /**
     * URL that forces transcoding to [format] server-side (Subsonic
     * `format=`/`maxBitRate=`, Jellyfin `stream.<codec>`). Used by downloads;
     * default falls back to the original stream URL.
     */
    suspend fun getDownloadUrl(songId: String, format: AudioFormat): Result<String> =
        getStreamUrl(songId)

    /**
     * Lyrics. Sources: EMBEDDED (tag), SERVER (library) or
     * EXTERNAL (future). Local providers can answer from embedded metadata.
     */
    suspend fun getLyrics(songId: String): Result<Lyrics> = Result.Error(NotImplementedError("getLyrics"))

    /**
     * Classic Subsonic `getLyrics?artist=&title=` fallback for
     * servers without the OpenSubsonic `songLyrics` extension (no by-id
     * lookup there). Default is "not implemented"; the repository only
     * calls it when it has artist/title metadata.
     */
    suspend fun getLyricsByArtistTitle(artist: String, title: String): Result<Lyrics> =
        Result.Error(NotImplementedError("getLyricsByArtistTitle"))

    /**
     * Album overview/notes. Subsonic `getAlbumInfo2` / Jellyfin `Overview`.
     * Providers that don't expose it keep the default (null).
     */
    suspend fun getAlbumDescription(albumId: String): Result<String?> = Result.Success(null)

    /**
     * Artists similar to the given one (Subsonic `getArtistInfo2` /
     * Jellyfin Similar endpoint). Defaults to empty — the UI hides the section.
     */
    suspend fun getSimilarArtists(artistId: String): Result<List<Artist>> = Result.Success(emptyList())

    /** Playlist CRUD. Defaults are no-op errors; server providers override. */
    suspend fun updatePlaylist(
        playlistId: String,
        name: String?,
        comment: String?,
        songIdsToAdd: List<String>,
        indexesToRemove: List<Int>,
    ): Result<Unit> = Result.Error(NotImplementedError("updatePlaylist"))

    suspend fun deletePlaylist(playlistId: String): Result<Unit> =
        Result.Error(NotImplementedError("deletePlaylist"))

    // ---- server administration ----

    /** Identity/version/user shown in Settings → Acerca de. */
    suspend fun getServerInfo(): Result<ServerInfo> =
        Result.Error(NotImplementedError("getServerInfo"))

    /** Current library scan state; unsupported providers keep the error default. */
    suspend fun getScanStatus(): Result<ScanStatus> =
        Result.Error(NotImplementedError("getScanStatus"))

    /** Trigger a scan and return its immediate status. */
    suspend fun startScan(): Result<ScanStatus> = getScanStatus()

    /** Library folders/views. Empty when the server has no such concept. */
    suspend fun getMusicFolders(): Result<List<MusicFolder>> = Result.Success(emptyList())

    /**
     * Scope [getSongs] to one library folder. Defaults to the unfiltered list
     * so providers without multi-library support stay correct.
     */
    suspend fun getSongsInFolder(folderId: String): Result<List<Song>> = getSongs()

    /** Scope [getAlbums] to one library folder (same default as above). */
    suspend fun getAlbumsInFolder(folderId: String): Result<List<Album>> = getAlbums()

    /** Public shares created by this user. Empty when unsupported/disabled. */
    suspend fun getShares(): Result<List<ShareInfo>> = Result.Success(emptyList())

    /**
     * Create a public link for [songIds]. [expiresAtMillis] is converted to
     * the provider's expiration format; `null` means "no expiry".
     */
    suspend fun createShare(
        songIds: List<String>,
        description: String? = null,
        expiresAtMillis: Long? = null,
    ): Result<ShareInfo> = Result.Error(NotImplementedError("createShare"))

    /** Revoke a public link. */
    suspend fun deleteShare(shareId: String): Result<Unit> =
        Result.Error(NotImplementedError("deleteShare"))

    // ---- streaming quality + enriched metadata ----

    /** Stream URL capped to [quality]. Defaults ignore the preference. */
    suspend fun getStreamUrl(songId: String, quality: StreamQuality): Result<String> =
        getStreamUrl(songId)

    /** Quality-aware variant of [getStreamUrlAt]. */
    suspend fun getStreamUrlAt(
        songId: String,
        positionMs: Long,
        quality: StreamQuality,
    ): Result<String> = getStreamUrlAt(songId, positionMs)

    /** Codec/bitrate/moods/BPM/… for the technical sheet. Empty = unsupported. */
    suspend fun getAudioMetadata(songId: String): Result<AudioMetadata> =
        Result.Success(AudioMetadata())

    /** Backdrop/banner of an artist or album (Jellyfin `BackdropImageTags`). */
    suspend fun getBackdropUrl(itemId: String): Result<String?> = Result.Success(null)

    /** Theme song of an artist or album, if the server exposes one. */
    suspend fun getThemeSong(itemId: String): Result<Song?> = Result.Success(null)
}

data class ProviderCredentials(
    val serverUrl: String,
    val username: String?,
    val password: String?,
    val apiKey: String?,
)

data class SearchResult(
    val songs: List<Song> = emptyList(),
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
)

