package com.sofi.music.feature.share

/**
 * Text formats for shared songs (UC-08 / Fase 6).
 *
 * Only recommendation text is shared — never a streaming link, since the
 * receiver has no access to the private server.
 */
enum class ShareTextFormat(
    val label: String,
    val sample: String,
) {
    TITLE_ARTIST("Title — Artist", "Title — Artist"),
    TITLE_ARTIST_ALBUM("Title — Artist · Álbum", "Title — Artist · Album"),
    MULTILINE("Multi-línea", "Title\nArtist\nAlbum"),
    ;

    companion object {
        fun from(raw: String?): ShareTextFormat =
            entries.firstOrNull { it.name == raw } ?: TITLE_ARTIST
    }
}
