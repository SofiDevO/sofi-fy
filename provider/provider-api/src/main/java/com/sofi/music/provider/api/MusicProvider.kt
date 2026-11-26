package com.sofi.music.provider.api

import com.sofi.music.core.common.Result
import com.sofi.music.core.model.Album
import com.sofi.music.core.model.Artist
import com.sofi.music.core.model.AudioFormat
import com.sofi.music.core.model.Genre
import com.sofi.music.core.model.Lyrics
import com.sofi.music.core.model.Playlist
import com.sofi.music.core.model.ProviderType
import com.sofi.music.core.model.Song

interface MusicProvider {
    val type: ProviderType

    suspend fun authenticate(credentials: ProviderCredentials): Result<Unit>
    suspend fun validateConnection(): Result<Boolean>
    suspend fun getAlbums(): Result<List<Album>>
    suspend fun getArtists(): Result<List<Artist>>
    suspend fun getSongs(): Result<List<Song>>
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
    suspend fun setFavorite(id: String, favorite: Boolean): Result<Unit>
    suspend fun getArtist(id: String): Result<Artist>
    suspend fun getGenres(): Result<List<Genre>> = Result.Success(emptyList())
    suspend fun setRating(id: String, rating: Int): Result<Unit> =
        Result.Error(NotImplementedError("setRating"))
    suspend fun scrobble(songId: String): Result<Unit> = Result.Success(Unit)
    suspend fun getStreamUrl(songId: String): Result<String>

    /**
     * URL that forces transcoding to [format] server-side (Subsonic
     * `format=`/`maxBitRate=`, Jellyfin `stream.<codec>`). Used by downloads;
     * default falls back to the original stream URL.
     */
    suspend fun getDownloadUrl(songId: String, format: AudioFormat): Result<String> =
        getStreamUrl(songId)

    /**
     * Fase 6 — lyrics (UC-07). Sources: EMBEDDED (tag), SERVER (library) or
     * EXTERNAL (future). Local providers can answer from embedded metadata.
     */
    suspend fun getLyrics(songId: String): Result<Lyrics> = Result.Error(NotImplementedError("getLyrics"))

    /**
     * P0-28: album overview/notes. Subsonic `getAlbumInfo2` / Jellyfin `Overview`.
     * Providers that don't expose it keep the default (null).
     */
    suspend fun getAlbumDescription(albumId: String): Result<String?> = Result.Success(null)

    /**
     * P0-57: artists similar to the given one (Subsonic `getArtistInfo2` /
     * Jellyfin Similar endpoint). Defaults to empty — the UI hides the section.
     */
    suspend fun getSimilarArtists(artistId: String): Result<List<Artist>> = Result.Success(emptyList())

    /** Fase 5 playlist CRUD. Defaults are no-op errors; server providers override. */
    suspend fun updatePlaylist(
        playlistId: String,
        name: String?,
        comment: String?,
        songIdsToAdd: List<String>,
        indexesToRemove: List<Int>,
    ): Result<Unit> = Result.Error(NotImplementedError("updatePlaylist"))

    suspend fun deletePlaylist(playlistId: String): Result<Unit> =
        Result.Error(NotImplementedError("deletePlaylist"))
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

