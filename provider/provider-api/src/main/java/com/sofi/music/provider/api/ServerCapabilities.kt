package com.sofi.music.provider.api

/**
 * P1-19 — OpenSubsonic extension names reported by `getOpenSubsonicExtensions`.
 * Unknown names are kept as raw strings so a newer server doesn't need a client
 * update; check them with [ServerCapabilities.supports].
 */
object OpenSubsonicExtension {
    const val FORM_POST = "formPost"
    const val TRANSCODE_OFFSET = "transcodeOffset"
    const val TOP_SONGS_BY_ARTIST_ID = "topSongsByArtistId"
    const val SONG_LYRICS = "songLyrics"
    const val SONIC_SIMILARITY = "sonicSimilarity"
    const val TRANSCODING = "transcoding"
    const val INDEX_BASED_QUEUE = "indexBasedQueue"
    const val PLAYBACK_REPORT = "playbackReport"
    const val API_KEY_AUTH = "apiKeyAuthentication"
}

/**
 * Capabilities of the connected server. Empty for Jellyfin/Local (they don't
 * speak OpenSubsonic) — callers use it to hide unsupported actions instead of
 * firing calls that will fail.
 */
data class ServerCapabilities(val names: Set<String> = emptySet()) {
    fun supports(name: String): Boolean = name in names

    /** POST body instead of query params — long playlists won't hit URL limits. */
    val formPost: Boolean get() = supports(OpenSubsonicExtension.FORM_POST)

    /** `stream?timeOffset=` works on transcoded streams. */
    val transcodeOffset: Boolean get() = supports(OpenSubsonicExtension.TRANSCODE_OFFSET)

    /** `getTopSongs?id=` disambiguates artists with the same name. */
    val topSongsByArtistId: Boolean get() = supports(OpenSubsonicExtension.TOP_SONGS_BY_ARTIST_ID)

    /** Structured lyrics available (`getLyrics?songId=` / `structuredLyrics`). */
    val songLyrics: Boolean get() = supports(OpenSubsonicExtension.SONG_LYRICS)

    companion object {
        /** Human labels for Settings; unknown extensions keep their raw name. */
        fun label(name: String): String = when (name) {
            OpenSubsonicExtension.FORM_POST -> "Formularios (listas grandes)"
            OpenSubsonicExtension.TRANSCODE_OFFSET -> "Seek transcodificado"
            OpenSubsonicExtension.TOP_SONGS_BY_ARTIST_ID -> "Populares por ID"
            OpenSubsonicExtension.SONG_LYRICS -> "Letras del servidor"
            OpenSubsonicExtension.SONIC_SIMILARITY -> "Similitud sonora"
            OpenSubsonicExtension.TRANSCODING -> "Transcodificación"
            OpenSubsonicExtension.INDEX_BASED_QUEUE -> "Cola por índice"
            OpenSubsonicExtension.PLAYBACK_REPORT -> "Informe de reproducción"
            OpenSubsonicExtension.API_KEY_AUTH -> "Clave API"
            else -> name
        }
    }
}
