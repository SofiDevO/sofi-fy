package com.sofi.music.provider.navidrome

import com.sofi.music.core.common.Result
import com.sofi.music.provider.api.Bookmark
import com.sofi.music.provider.api.MusicProvider
import com.sofi.music.provider.api.OpenSubsonicExtension
import com.sofi.music.provider.api.PlayQueueSnapshot
import com.sofi.music.provider.navidrome.dto.SubsonicAlbum
import com.sofi.music.provider.navidrome.dto.SubsonicStarred2
import com.sofi.music.provider.navidrome.dto.SubsonicArtist
import com.sofi.music.provider.navidrome.dto.SubsonicArtistInfo2
import com.sofi.music.provider.navidrome.dto.SubsonicPlaylist
import com.sofi.music.provider.navidrome.dto.SubsonicResponse
import com.sofi.music.provider.navidrome.dto.SubsonicScanStatus
import com.sofi.music.provider.navidrome.dto.SubsonicShare
import com.sofi.music.provider.navidrome.dto.SubsonicSong
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpStatusCode
import io.ktor.http.parameters
import java.net.URLEncoder
import java.security.MessageDigest
import java.time.Instant
import java.util.UUID

/**
 * Client for the Subsonic API used by Navidrome.
 *
 * Docs: https://www.subsonic.org/pages/api.jsp
 */
class NavidromeClient(
    private val httpClient: HttpClient,
    private var baseUrl: String = "",
    private var username: String = "",
    private var password: String = "",
    private var apiKey: String? = null,
) {
    private val clientName = "sofi-fy"
    private val apiVersion = "1.16.1"

    /** Loaded once per authentication, cheap to refresh on reconnect. */
    @Volatile
    private var capabilities: Set<String> = emptySet()

    fun supportedExtensions(): Set<String> = capabilities

    fun supports(name: String): Boolean = name in capabilities

    /** Never throws: an old server that lacks the endpoint simply has no extras. */
    suspend fun loadCapabilities(): Set<String> {
        val names = try {
            request("getOpenSubsonicExtensions")
                .subsonicResponse.openSubsonicExtensions
                ?.map { it.name }
                ?.toSet()
                .orEmpty()
        } catch (e: Exception) {
            emptySet()
        }
        capabilities = names
        return names
    }

    fun updateCredentials(
        baseUrl: String,
        username: String,
        password: String,
        apiKey: String? = null,
    ) {
        this.baseUrl = baseUrl.trimEnd('/')
        this.username = username
        this.password = password
        this.apiKey = apiKey?.trim()?.takeIf { it.isNotEmpty() }
    }

    /**
     * Navidrome/OpenSubsonic expects `apiKey=<key>` WITHOUT `u`.
     * Mixed credentials (`u` + `k`/`apiKey`) answer error 43/44. Token/salt
     * auth keeps `u` + `t` + `s` when there is no API key.
     */
    private fun buildAuthParams(): Map<String, String> {
        val currentApiKey = apiKey
        if (currentApiKey != null) {
            return mapOf(
                "apiKey" to currentApiKey,
                "v" to apiVersion,
                "c" to clientName,
                "f" to "json",
            )
        }
        val salt = UUID.randomUUID().toString().substring(0, 8)
        val token = md5(password + salt)
        return mapOf(
            "u" to username,
            "v" to apiVersion,
            "c" to clientName,
            "f" to "json",
            "t" to token,
            "s" to salt,
        )
    }

    private suspend fun request(
        endpoint: String,
        params: Map<String, String> = emptyMap(),
    ): SubsonicResponse = requestMulti(endpoint, params.map { it.key to it.value })

    /**
     * Subsonic multi-value parameters (songId, songIdToAdd, songIndexToRemove)
     * MUST be sent as repeated query keys. Navidrome reads them with
     * `r.URL.Query()[name]`, so indexed names like `songId[0]` are ignored.
     */
    private suspend fun requestMulti(
        endpoint: String,
        params: List<Pair<String, String>>,
    ): SubsonicResponse {
        // FormPost servers take long payloads (200+ song ids) in the
        // request body — a GET query that size is rejected by many proxies.
        val response = if (shouldPost(params)) {
            httpClient.submitForm(
                url = "$baseUrl/rest/$endpoint",
                formParameters = parameters {
                    buildAuthParams().forEach { (key, value) -> append(key, value) }
                    params.forEach { (key, value) -> append(key, value) }
                },
            )
        } else {
            httpClient.get("$baseUrl/rest/$endpoint") {
                buildAuthParams().forEach { (key, value) -> parameter(key, value) }
                params.forEach { (key, value) -> parameter(key, value) }
            }
        }
        return parseResponse(endpoint, response)
    }

    /** Only opt into POST when the extension is advertised AND the URL is big. */
    internal fun shouldPost(params: List<Pair<String, String>>): Boolean =
        supports(OpenSubsonicExtension.FORM_POST) &&
            (params.size > 100 || params.sumOf { it.first.length + it.second.length + 3 } > 1_024)

    private suspend fun parseResponse(endpoint: String, response: HttpResponse): SubsonicResponse {
        if (response.status != HttpStatusCode.OK) {
            throw NavidromeException("HTTP ${response.status}")
        }
        val body = response.body<SubsonicResponse>()
        val payload = body.subsonicResponse
        if (payload.status != "ok") {
            val detail = payload.error?.message ?: "unknown Subsonic error"
            val code = payload.error?.code?.let { " ($it)" }.orEmpty()
            throw NavidromeException("$endpoint failed$code: $detail")
        }
        return body
    }

    suspend fun ping(): Boolean {
        val response = request("ping")
        return response.subsonicResponse.status == "ok"
    }

    suspend fun getAlbumList(
        type: String = "alphabeticalByName",
        size: Int = 500,
        musicFolderId: String? = null,
    ): List<SubsonicAlbum> {
        val params = mutableMapOf("type" to type, "size" to size.toString())
        musicFolderId?.let { params["musicFolderId"] = it }
        val response = request("getAlbumList2", params)
        return response.subsonicResponse.albumList2?.album.orEmpty()
    }

    suspend fun getAlbum(id: String): SubsonicAlbum? {
        val response = request("getAlbum", mapOf("id" to id))
        return response.subsonicResponse.album
    }

    /** Album overview/notes via OpenSubsonic getAlbumInfo2. */
    suspend fun getAlbumInfo(id: String): String? {
        val response = request("getAlbumInfo2", mapOf("id" to id))
        return response.subsonicResponse.albumInfo?.notes?.takeIf { it.isNotBlank() }
    }

    suspend fun getArtists(): List<SubsonicArtist> {
        val response = request("getArtists")
        return response.subsonicResponse.artists?.index
            ?.flatMap { it.artist }
            .orEmpty()
    }

    suspend fun getArtist(id: String): SubsonicArtist? {
        val response = request("getArtist", mapOf("id" to id))
        return response.subsonicResponse.artist
    }

    /** Biography + similar artists via OpenSubsonic getArtistInfo2. */
    suspend fun getArtistInfo2(id: String): SubsonicArtistInfo2? {
        val response = request("getArtistInfo2", mapOf("id" to id))
        return response.subsonicResponse.artistInfo2
    }

    suspend fun getSongsByAlbum(albumId: String): List<SubsonicSong> {
        return getAlbum(albumId)?.song.orEmpty()
    }

    suspend fun search(query: String): Triple<List<SubsonicSong>, List<SubsonicAlbum>, List<SubsonicArtist>> {
        val response = request(
            "search3",
            mapOf(
                "query" to query,
                "songCount" to "20",
                "albumCount" to "10",
                "artistCount" to "10",
            ),
        )
        val result = response.subsonicResponse.searchResult3
        return Triple(
            result?.song.orEmpty(),
            result?.album.orEmpty(),
            result?.artist.orEmpty(),
        )
    }

    suspend fun getPlaylists(): List<SubsonicPlaylist> {
        val response = request("getPlaylists")
        return response.subsonicResponse.playlists?.playlist.orEmpty()
    }

    suspend fun getPlaylist(id: String): SubsonicPlaylist? {
        val response = request("getPlaylist", mapOf("id" to id))
        return response.subsonicResponse.playlist
    }

    suspend fun createPlaylist(name: String, songIds: List<String> = emptyList()): SubsonicPlaylist? {
        val params = buildList {
            add("name" to name)
            songIds.forEach { add("songId" to it) }
        }
        val response = requestMulti("createPlaylist", params)
        return response.subsonicResponse.playlist
    }

    suspend fun updatePlaylist(
        playlistId: String,
        name: String? = null,
        comment: String? = null,
        songIdsToAdd: List<String> = emptyList(),
        songIndexesToRemove: List<Int> = emptyList(),
    ): Boolean {
        val params = buildList {
            add("playlistId" to playlistId)
            name?.let { add("name" to it) }
            comment?.let { add("comment" to it) }
            songIdsToAdd.forEach { add("songIdToAdd" to it) }
            songIndexesToRemove.forEach { add("songIndexToRemove" to it.toString()) }
        }
        val response = requestMulti("updatePlaylist", params)
        return response.subsonicResponse.status == "ok"
    }

    suspend fun deletePlaylist(id: String): Boolean {
        val response = request("deletePlaylist", mapOf("id" to id))
        return response.subsonicResponse.status == "ok"
    }

    suspend fun star(id: String, kind: MusicProvider.FavoriteKind = MusicProvider.FavoriteKind.SONG): Boolean = toggleStar(id, starred = true, kind = kind)
    suspend fun unstar(id: String, kind: MusicProvider.FavoriteKind = MusicProvider.FavoriteKind.SONG): Boolean = toggleStar(id, starred = false, kind = kind)

    private suspend fun toggleStar(id: String, starred: Boolean, kind: MusicProvider.FavoriteKind): Boolean {
        val endpoint = if (starred) "star" else "unstar"
        // Subsonic needs `id` for songs, `albumId` for albums, `artistId` for artists.
        val paramName = when (kind) {
            MusicProvider.FavoriteKind.SONG -> "id"
            MusicProvider.FavoriteKind.ALBUM -> "albumId"
            MusicProvider.FavoriteKind.ARTIST -> "artistId"
            else -> "id"
        }
        val response = request(endpoint, mapOf(paramName to id))
        return response.subsonicResponse.status == "ok"
    }

    /**
     * OpenSubsonic `getStarred2` extension: returns SubsonicStarred2 with
     * songs, albums and artists that have been starred (heart).
     * Only available on Navidrome (Subsonic 1.16.1+).
     */
    suspend fun getStarred2(): SubsonicStarred2? {
        val response = request("getStarred2")
        return response.subsonicResponse.starred2
    }

    // ---- radio (all need Last.fm data except getRandomSongs; the ----
    // ---- provider treats empty/error as "no support" and falls back.    ----

    /** Similar tracks to a song. Empty when the server has no Last.fm data. */
    suspend fun getSimilarSongs2(id: String, count: Int): List<SubsonicSong> =
        request("getSimilarSongs2", mapOf("id" to id, "count" to count.toString()))
            .subsonicResponse.similarSongs2?.song.orEmpty()

    /**
     * OpenSubsonic `getSonicSimilarTracks`. Only call when `sonicSimilarity`
     * is advertised; returns empty otherwise (caller falls back).
     */
    suspend fun getSonicSimilarTracks(id: String, count: Int): List<SubsonicSong> {
        if (!supports(OpenSubsonicExtension.SONIC_SIMILARITY)) return emptyList()
        return request(
            "getSonicSimilarTracks",
            mapOf("id" to id, "count" to count.toString()),
        ).subsonicResponse.sonicMatch?.map { it.entry }.orEmpty()
    }

    /** OpenSubsonic `findSonicPath` between two songs (capability-gated). */
    suspend fun findSonicPath(startSongId: String, endSongId: String, count: Int): List<SubsonicSong> {
        if (!supports(OpenSubsonicExtension.SONIC_SIMILARITY)) return emptyList()
        return request(
            "findSonicPath",
            mapOf(
                "startSongId" to startSongId,
                "endSongId" to endSongId,
                "count" to count.toString(),
            ),
        ).subsonicResponse.sonicMatch?.map { it.entry }.orEmpty()
    }

    /**
     * Random tracks, optionally scoped. `size` caps at 500 server-side.
     * Works without Last.fm — the universal fallback.
     */
    suspend fun getRandomSongs(
        size: Int,
        genre: String? = null,
        fromYear: Int? = null,
        toYear: Int? = null,
    ): List<SubsonicSong> {
        val params = mutableMapOf("size" to size.toString())
        genre?.let { params["genre"] = it }
        fromYear?.let { params["fromYear"] = it.toString() }
        toYear?.let { params["toYear"] = it.toString() }
        return request("getRandomSongs", params).subsonicResponse.randomSongs?.song.orEmpty()
    }

    /** Top tracks of an artist by NAME (Subsonic contract; no id variant). */
    suspend fun getTopSongs(artist: String, count: Int): List<SubsonicSong> =
        request("getTopSongs", mapOf("artist" to artist, "count" to count.toString()))
            .subsonicResponse.topSongs?.song.orEmpty()

    /**
     * OpenSubsonic `topSongsByArtistId` — same-name artists no longer
     * collide. Only call when the extension was advertised at auth time.
     */
    suspend fun getTopSongsById(artistId: String, count: Int): List<SubsonicSong> =
        request("getTopSongs", mapOf("id" to artistId, "count" to count.toString()))
            .subsonicResponse.topSongs?.song.orEmpty()

    // ---- play queue / bookmarks (ids are REMOTE here) ----

    /** `savePlayQueue` takes repeated `id` params; position is in SECONDS. */
    suspend fun savePlayQueue(snapshot: PlayQueueSnapshot) {
        val params = buildList {
            snapshot.songIds.forEach { add("id" to it) }
            snapshot.currentSongId?.let { add("current" to it) }
            add("position" to (snapshot.positionMs / 1_000L).toString())
        }
        requestMulti("savePlayQueue", params)
    }

    suspend fun getPlayQueue(): PlayQueueSnapshot? {
        val queue = request("getPlayQueue").subsonicResponse.playQueue ?: return null
        return PlayQueueSnapshot(
            songIds = queue.entry.map { it.id },
            currentSongId = queue.current,
            positionMs = queue.position * 1_000L,
        )
    }

    suspend fun createBookmark(songId: String, positionMs: Long) {
        request(
            "createBookmark",
            mapOf(
                "id" to songId,
                "position" to (positionMs / 1_000L).toString(),
                "comment" to "sofi-fy",
            ),
        )
    }

    suspend fun deleteBookmark(songId: String) {
        request("deleteBookmark", mapOf("id" to songId))
    }

    suspend fun getBookmarks(): List<Bookmark> =
        request("getBookmarks").subsonicResponse.bookmarks?.bookmark.orEmpty().map {
            Bookmark(
                songId = it.id,
                positionMs = it.position * 1_000L,
                createdAt = it.created,
            )
        }

    /** OpenSubsonic extension — not implemented by every server; caller handles failure. */
    suspend fun setRating(id: String, rating: Int): Boolean {
        val response = request("setRating", mapOf("id" to id, "rating" to rating.toString()))
        return response.subsonicResponse.status == "ok"
    }

    // ---- server-driven lists ----

    /** `getAlbumList2` with every type; `byGenre`/`byYear` need the filter. */
    suspend fun getAlbumList(
        type: String,
        size: Int,
        genre: String? = null,
        fromYear: Int? = null,
        toYear: Int? = null,
        musicFolderId: String? = null,
    ): List<SubsonicAlbum> {
        val params = mutableMapOf("type" to type, "size" to size.toString())
        genre?.let { params["genre"] = it }
        fromYear?.let { params["fromYear"] = it.toString() }
        toYear?.let { params["toYear"] = it.toString() }
        musicFolderId?.let { params["musicFolderId"] = it }
        val response = request("getAlbumList2", params)
        return response.subsonicResponse.albumList2?.album.orEmpty()
    }

    /** Songs of a genre with pagination (`size` + `offset`). */
    suspend fun getSongsByGenre(genre: String, size: Int, offset: Int = 0): List<SubsonicSong> =
        request(
            "getSongsByGenre",
            mapOf("genre" to genre, "count" to size.toString(), "offset" to offset.toString()),
        ).subsonicResponse.songsByGenre?.song.orEmpty()

    suspend fun downloadUrl(songId: String): String {
        return buildUrl("download", mapOf("id" to songId))
    }

    /** Server-side transcoded download (Subsonic format/maxBitRate params). */
    suspend fun downloadUrl(songId: String, format: String, maxBitRateKbps: Int?): String {
        val params = mutableMapOf("id" to songId, "format" to format)
        if (maxBitRateKbps != null) params["maxBitRate"] = maxBitRateKbps.toString()
        return buildUrl("stream", params)
    }

    fun coverArtUrl(coverArtId: String, size: Int? = null): String {
        val params = mutableMapOf("id" to coverArtId)
        size?.let { params["size"] = it.toString() }
        return buildUrl("getCoverArt", params)
    }

    fun avatarUrl(username: String): String {
        return buildUrl("getAvatar", mapOf("username" to username))
    }

    suspend fun scrobble(songId: String): SubsonicResponse =
        request("scrobble", mapOf("id" to songId, "submission" to "true"))

    /**
     * OpenSubsonic `reportPlayback` (`playbackReport` extension). Returns
     * false when the server doesn't advertise it so the provider can fall
     * back to its previous no-op behaviour instead of firing a 404.
     */
    suspend fun reportPlayback(
        mediaId: String,
        positionMs: Long,
        state: String,
        playbackRate: Float = 1f,
        ignoreScrobble: Boolean = false,
        mediaType: String = "song",
    ): Boolean {
        if (!supports(OpenSubsonicExtension.PLAYBACK_REPORT)) return false
        val params = mutableMapOf(
            "mediaId" to mediaId,
            "mediaType" to mediaType,
            "positionMs" to positionMs.coerceAtLeast(0L).toString(),
            "state" to state,
        )
        if (playbackRate != 1f) params["playbackRate"] = playbackRate.toString()
        if (ignoreScrobble) params["ignoreScrobble"] = "true"
        // A server that advertises the extension but still rejects the endpoint
        // degrades to the previous no-op instead of failing every progress tick.
        return runCatching {
            request("reportPlayback", params)
            true
        }.getOrDefault(false)
    }

    /**
     * OpenSubsonic `transcodeOffset` sends `timeOffset` (seconds) so a
     * seek into a transcoded stream starts at the right place. Ignored when the
     * server doesn't advertise the extension (plain HTTP Range seeking still
     * works there, so adding it unconditionally would be harmless but noisy).
     */
    suspend fun streamUrl(
        songId: String,
        timeOffsetMs: Long = 0,
        maxBitRateKbps: Int? = null,
    ): String {
        val params = mutableMapOf("id" to songId)
        if (timeOffsetMs > 0 && supports(OpenSubsonicExtension.TRANSCODE_OFFSET)) {
            params["timeOffset"] = (timeOffsetMs / 1_000L).toString()
        }
        // Cap streaming bitrate server-side. `format=mp3` guarantees a
        // playable container when the server has to transcode; ORIGINAL sends
        // neither parameter and keeps the source file untouched.
        if (maxBitRateKbps != null) {
            params["maxBitRate"] = maxBitRateKbps.toString()
            params["format"] = "mp3"
        }
        return buildUrl("stream", params)
    }

    /** Full song record — `getSong` carries bitrate/channels/moods/BPM. */
    suspend fun getSong(songId: String) =
        request("getSong", mapOf("id" to songId)).subsonicResponse.song

    /**
     * The OpenSubsonic endpoint is `getLyricsBySongId?id=` (the
     * classic `getLyrics` ignores `songId` and answers empty, which showed
     * an endless loader). Classic artist/title lives in [getLyricsClassic].
     */
    suspend fun getLyricsBySongId(songId: String): SubsonicResponse =
        request("getLyricsBySongId", mapOf("id" to songId))

    /** Classic Subsonic lyrics (no songLyrics extension on the server). */
    suspend fun getLyricsClassic(artist: String, title: String): SubsonicResponse =
        request("getLyrics", mapOf("artist" to artist, "title" to title))

    // ---- administration ----

    fun serverUrl(): String = baseUrl

    /** Real server version (`serverVersion`), falling back to the protocol one. */
    suspend fun serverVersion(): String {
        val payload = request("ping").subsonicResponse
        return payload.serverVersion ?: payload.version
    }

    /** Username from the configured credentials (getUser isn't universal). */
    fun currentUsername(): String = username

    suspend fun scanStatus(): SubsonicScanStatus? =
        request("getScanStatus").subsonicResponse.scanStatus

    suspend fun startScan(): SubsonicScanStatus? =
        request("startScan").subsonicResponse.scanStatus

    suspend fun musicFolders() =
        request("getMusicFolders").subsonicResponse.musicFolders?.musicFolder.orEmpty()

    suspend fun shares() =
        request("getShares").subsonicResponse.shares?.share.orEmpty()

    /**
     * Subsonic expects repeated `id` parameters; [requestMulti] keeps them
     * repeated (and switches to POST when `formPost` is advertised).
     */
    suspend fun createShare(
        songIds: List<String>,
        description: String?,
        expiresAtMillis: Long?,
    ): SubsonicShare? {
        val params = mutableListOf<Pair<String, String>>()
        songIds.forEach { params += "id" to it }
        description?.takeIf { it.isNotBlank() }?.let { params += "description" to it }
        expiresAtMillis?.let { params += "expires" to Instant.ofEpochMilli(it).toString() }
        return requestMulti("createShare", params).subsonicResponse.shares?.share?.firstOrNull()
    }

    suspend fun deleteShare(shareId: String) {
        request("deleteShare", mapOf("id" to shareId))
    }

    private fun buildUrl(endpoint: String, params: Map<String, String>): String {
        val authParams = buildAuthParams()
        val allParams = authParams + params
        val query = allParams.entries.joinToString("&") { (key, value) ->
            "$key=${URLEncoder.encode(value, Charsets.UTF_8.name())}"
        }
        return "$baseUrl/rest/$endpoint?$query"
    }

    class NavidromeException(message: String) : Exception(message)

    private fun md5(input: String): String {
        val bytes = MessageDigest.getInstance("MD5").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }}
