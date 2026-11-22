package com.sofi.music.provider.jellyfin

import com.sofi.music.provider.jellyfin.dto.JellyfinAuthRequest
import com.sofi.music.provider.jellyfin.dto.JellyfinAuthResponse
import com.sofi.music.provider.jellyfin.dto.JellyfinItem
import com.sofi.music.provider.jellyfin.dto.JellyfinItemsResponse
import com.sofi.music.provider.jellyfin.dto.JellyfinPlaylistCreationResult
import com.sofi.music.provider.jellyfin.dto.QuickConnectResult
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import java.util.UUID

/**
 * Jellyfin REST API client.
 * Docs: https://api.jellyfin.org/
 */
class JellyfinClient(
    private val httpClient: HttpClient,
    private var baseUrl: String = "",
    private var userId: String = "",
    private var accessToken: String? = null,
) {
    private val deviceId = "sofi-fy-" + UUID.randomUUID().toString().take(8)

    fun updateConnection(
        baseUrl: String,
        userId: String,
        accessToken: String?,
    ) {
        this.baseUrl = baseUrl.trimEnd('/')
        this.userId = userId
        this.accessToken = accessToken
    }

    val hasAuth: Boolean get() = accessToken != null && baseUrl.isNotBlank()

    private fun authHeader(): String =
        """MediaBrowser Client="sofi-fy", Device="Android", DeviceId="$deviceId", Version="0.1.0"""" +
            (accessToken?.let { """, Token="$it"""" } ?: "")

    private suspend inline fun <reified T> get(
        path: String,
        params: Map<String, String> = emptyMap(),
    ): T = httpClient.get("$baseUrl$path") {
        header("X-Emby-Authorization", authHeader())
        params.forEach { (k, v) -> parameter(k, v) }
    }.body()

    private suspend inline fun <reified T> post(
        path: String,
        body: Any? = null,
        params: Map<String, String> = emptyMap(),
    ): T = httpClient.post("$baseUrl$path") {
        header("X-Emby-Authorization", authHeader())
        params.forEach { (k, v) -> parameter(k, v) }
        if (body != null) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }
    }.body()

    // ---- Auth ----

    suspend fun authenticate(username: String, password: String): JellyfinAuthResponse {
        val response: JellyfinAuthResponse = post(
            "/Users/AuthenticateByName",
            JellyfinAuthRequest(Username = username, Pw = password),
        )
        baseUrl = baseUrl // unchanged
        updateConnection(baseUrl, response.User.Id, response.AccessToken)
        return response
    }

    // ---- Quick Connect ----

    /** Step 1: initiate — returns the short code the user enters in the web UI. */
    suspend fun quickConnectInit(): QuickConnectResult =
        post("/QuickConnect/Init")

    /** Step 2: poll until authorized=true with the returned Secret. */
    suspend fun quickConnectCheck(secret: String): QuickConnectResult =
        get("/QuickConnect/Connect", mapOf("secret" to secret))

    /** Step 3: exchange the authorized secret for a session token. */
    suspend fun authenticateWithQuickConnect(secret: String): JellyfinAuthResponse {
        val response: JellyfinAuthResponse =
            post("/Users/AuthenticateWithQuickConnect", QuickConnectSecretDto(Secret = secret))
        updateConnection(baseUrl, response.User.Id, response.AccessToken)
        return response
    }

    // ---- Library ----

    suspend fun getAlbums(limit: Int = 500): List<JellyfinItem> {
        val response: JellyfinItemsResponse = get(
            "/Users/$userId/Items",
            mapOf(
                "IncludeItemTypes" to "MusicAlbum",
                "Recursive" to "true",
                "SortBy" to "SortName",
                "SortOrder" to "Ascending",
                "Limit" to limit.toString(),
                "Fields" to "PrimaryImageAspectRatio,DateCreated,MediaSourceCount",
            ),
        )
        return response.items
    }

    suspend fun getArtistIndex(): List<JellyfinItem> {
        val response: JellyfinItemsResponse = get(
            "/Artists",
            mapOf("Limit" to "500", "Fields" to "PrimaryImageAspectRatio"),
        )
        return response.items
    }

    suspend fun getArtist(id: String): JellyfinItem? = try {
        get<JellyfinItem>("/Artists/$id")
    } catch (e: Exception) {
        null
    }

    suspend fun getAlbum(id: String): JellyfinItem? = try {
        get<JellyfinItem>("/Items/$id")
    } catch (e: Exception) {
        null
    }

    suspend fun getItemsOfAlbum(albumId: String): List<JellyfinItem> {
        val response: JellyfinItemsResponse = get(
            "/Users/$userId/Items",
            mapOf(
                "ParentId" to albumId,
                "IncludeItemTypes" to "Audio",
                "Recursive" to "true",
                "SortBy" to "ParentIndexNumber,IndexNumber",
                "Fields" to "PrimaryImageAspectRatio,MediaSourceCount",
            ),
        )
        return response.items
    }

    suspend fun getSongs(limit: Int = 1000): List<JellyfinItem> {
        val response: JellyfinItemsResponse = get(
            "/Users/$userId/Items",
            mapOf(
                "IncludeItemTypes" to "Audio",
                "Recursive" to "true",
                "Limit" to limit.toString(),
                "Fields" to "PrimaryImageAspectRatio,AlbumPrimaryImageTag",
            ),
        )
        return response.items
    }

    suspend fun search(query: String): JellyfinItemsResponse = get(
        "/Users/$userId/Items",
        mapOf(
            "SearchTerm" to query,
            "IncludeItemTypes" to "Audio,MusicAlbum,MusicArtist",
            "Recursive" to "true",
            "Limit" to "50",
            "Fields" to "PrimaryImageAspectRatio,AlbumPrimaryImageTag",
        ),
    )

    // ---- Genres ----

    suspend fun getGenres(): List<JellyfinItem> {
        val response: JellyfinItemsResponse = get("/MusicGenres", mapOf("Limit" to "200"))
        return response.items
    }

    // ---- Favorites / rating ----

    suspend fun markFavorite(itemId: String, favorite: Boolean) {
        if (favorite) {
            postRaw("/Users/$userId/FavoriteItems/$itemId")
        } else {
            httpClient.delete("$baseUrl/Users/$userId/FavoriteItems/$itemId") {
                header("X-Emby-Authorization", authHeader())
            }
        }
    }

    private suspend fun postRaw(path: String, params: Map<String, String> = emptyMap()) {
        httpClient.post("$baseUrl$path") {
            header("X-Emby-Authorization", authHeader())
            params.forEach { (k, v) -> parameter(k, v) }
        }
    }

    // ---- Playback ----

    fun streamUrl(itemId: String): String {
        val params = listOf(
            "Static=true",
            "api_key=$accessToken",
            "DeviceId=$deviceId",
        ).joinToString("&")
        return "$baseUrl/Audio/$itemId/universal?$params"
    }

    /**
     * Transcoded download endpoints (Jellyfin Audio stream.<container>).
     * Opus → ogg container at 128k, MP3 at 192k.
     */
    fun downloadUrl(itemId: String, container: String, bitrateKbps: Int): String {
        val params = listOf(
            "api_key=$accessToken",
            "DeviceId=$deviceId",
            "MaxStreamingBitrate=${bitrateKbps * 1000}",
        ).joinToString("&")
        return "$baseUrl/Audio/$itemId/stream.$container?$params"
    }

    fun imageUrl(itemId: String, tag: String?, size: Int = 500): String? {
        if (tag == null) return null
        return "$baseUrl/Items/$itemId/Images/Primary?tag=$tag&maxWidth=$size&quality=90"
    }

    // ---- Playlists ----

    suspend fun getPlaylists(): List<JellyfinItem> {
        val response: JellyfinItemsResponse = get(
            "/Users/$userId/Items",
            mapOf(
                "IncludeItemTypes" to "Playlist",
                "Recursive" to "true",
                "Limit" to "1000",
                "Fields" to "PrimaryImageAspectRatio",
            ),
        )
        return response.items
    }

    suspend fun createPlaylist(name: String, songIds: List<String>): String {
        val body = """{"Name":${jsonStr(name)},"Ids":[${songIds.joinToString(","){jsonStr(it)}}]}"""
        val response = httpClient.post("$baseUrl/Playlists") {
            header("X-Emby-Authorization", authHeader())
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body<JellyfinPlaylistCreationResult>()
        return response.Id
    }

    suspend fun deletePlaylist(playlistId: String) {
        httpClient.delete("$baseUrl/Items/$playlistId") {
            header("X-Emby-Authorization", authHeader())
        }
    }

    suspend fun addToPlaylist(playlistId: String, songIds: List<String>) {
        httpClient.post("$baseUrl/Playlists/$playlistId/Items?Ids=${songIds.joinToString(",")}") {
            header("X-Emby-Authorization", authHeader())
        }
    }

    /**
     * Jellyfin removes by playlist entry id (`PlaylistItemId`), not by index.
     * Callers must resolve positions with [getPlaylistItems] first.
     */
    suspend fun removeFromPlaylist(playlistId: String, entryIds: List<String>) {
        if (entryIds.isEmpty()) return
        httpClient.delete("$baseUrl/Playlists/$playlistId/Items?entryIds=${entryIds.joinToString(",")}") {
            header("X-Emby-Authorization", authHeader())
        }
    }

    suspend fun getPlaylistItems(playlistId: String): List<JellyfinItem> {
        val response: JellyfinItemsResponse = get(
            "/Playlists/$playlistId/Items",
            mapOf(
                "userId" to userId,
                "enableUserData" to "true",
                "Fields" to "PrimaryImageAspectRatio",
            ),
        )
        return response.items
    }

    /**
     * Renames a playlist through the dedicated playlist endpoint. The generic
     * `POST /Items/{id}` metadata endpoint needs elevation and overwrites many
     * fields with nulls, so it must not be used here. Jellyfin's playlist DTO
     * has no description field — descriptions stay local-only (UC-05).
     */
    suspend fun renamePlaylist(playlistId: String, name: String) {
        httpClient.post("$baseUrl/Playlists/$playlistId") {
            header("X-Emby-Authorization", authHeader())
            contentType(ContentType.Application.Json)
            setBody("""{"Name":${jsonStr(name)}}""")
        }
    }

    suspend fun getFavorites(): JellyfinItemsResponse {
        return get(
            "/Users/$userId/Items",
            mapOf(
                "Filters" to "IsFavorite",
                "Recursive" to "true",
                "IncludeItemTypes" to "Audio,MusicAlbum,MusicArtist",
                "Limit" to "10000",
                "enableUserData" to "true",
                "Fields" to "PrimaryImageAspectRatio",
            ),
        )
    }

    private fun jsonStr(s: String): String = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
}

@kotlinx.serialization.Serializable
data class QuickConnectSecretDto(val Secret: String)
