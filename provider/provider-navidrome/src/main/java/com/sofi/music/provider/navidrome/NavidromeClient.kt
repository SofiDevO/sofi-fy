package com.sofi.music.provider.navidrome

import com.sofi.music.core.common.Result
import com.sofi.music.provider.navidrome.dto.SubsonicAlbum
import com.sofi.music.provider.navidrome.dto.SubsonicArtist
import com.sofi.music.provider.navidrome.dto.SubsonicArtistInfo2
import com.sofi.music.provider.navidrome.dto.SubsonicPlaylist
import com.sofi.music.provider.navidrome.dto.SubsonicResponse
import com.sofi.music.provider.navidrome.dto.SubsonicSong
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.http.HttpStatusCode
import java.net.URLEncoder
import java.security.MessageDigest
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

    fun updateCredentials(
        baseUrl: String,
        username: String,
        password: String,
        apiKey: String? = null,
    ) {
        this.baseUrl = baseUrl.trimEnd('/')
        this.username = username
        this.password = password
        this.apiKey = apiKey
    }

    private fun buildAuthParams(): Map<String, String> {
        val params = mutableMapOf(
            "u" to username,
            "v" to apiVersion,
            "c" to clientName,
            "f" to "json",
        )
        val currentApiKey = apiKey
        if (currentApiKey != null) {
            params["k"] = currentApiKey
        } else {
            val salt = UUID.randomUUID().toString().substring(0, 8)
            val token = md5(password + salt)
            params["t"] = token
            params["s"] = salt
        }
        return params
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
        val response = httpClient.get("$baseUrl/rest/$endpoint") {
            buildAuthParams().forEach { (key, value) -> parameter(key, value) }
            params.forEach { (key, value) -> parameter(key, value) }
        }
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

    suspend fun getAlbumList(type: String = "alphabeticalByName", size: Int = 500): List<SubsonicAlbum> {
        val response = request("getAlbumList2", mapOf("type" to type, "size" to size.toString()))
        return response.subsonicResponse.albumList2?.album.orEmpty()
    }

    suspend fun getAlbum(id: String): SubsonicAlbum? {
        val response = request("getAlbum", mapOf("id" to id))
        return response.subsonicResponse.album
    }

    /** P0-28: album overview/notes via OpenSubsonic getAlbumInfo2. */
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

    /** P0-57: biography + similar artists via OpenSubsonic getArtistInfo2. */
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

    suspend fun star(id: String): Boolean = toggleStar(id, starred = true)
    suspend fun unstar(id: String): Boolean = toggleStar(id, starred = false)

    private suspend fun toggleStar(id: String, starred: Boolean): Boolean {
        val endpoint = if (starred) "star" else "unstar"
        val response = request(endpoint, mapOf("id" to id))
        return response.subsonicResponse.status == "ok"
    }

    /**
     * OpenSubsonic `songLyrics` extension: lyrics (plain + LRC-synced lines)
     * for a track. `enhanced=true` adds word-level karaoke cues via
     * `cueLine`; line-level timing is enough for the v1 synced payload.
     */
    suspend fun getLyricsBySongId(id: String, enhanced: Boolean = false): SubsonicResponse =
        request(
            "getLyricsBySongId",
            buildMap {
                put("id", id)
                if (enhanced) put("enhanced", "true")
            },
        )

    suspend fun getGenres(): List<String> {
        val response = request("getGenres")
        return response.subsonicResponse.genres?.genre?.map { it.value }.orEmpty()
    }

    suspend fun streamUrl(songId: String, maxBitRate: Int? = null, replayGain: String? = null): String {
        val params = mutableMapOf("id" to songId)
        maxBitRate?.let { params["maxBitRate"] = it.toString() }
        replayGain?.let { params["replayGain"] = it }
        return buildUrl("stream", params)
    }

    suspend fun scrobble(songId: String): Boolean {
        val response = request("scrobble", mapOf("id" to songId, "submission" to "true"))
        return response.subsonicResponse.status == "ok"
    }

    /** OpenSubsonic extension — not implemented by every server; caller handles failure. */
    suspend fun setRating(id: String, rating: Int): Boolean {
        val response = request("setRating", mapOf("id" to id, "rating" to rating.toString()))
        return response.subsonicResponse.status == "ok"
    }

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
    }
}
