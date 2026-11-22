package com.sofi.music.core.model

/** Download storage formats (UC-04). Opus is the recommended default. */
enum class AudioFormat(val extension: String, val label: String, val detail: String) {
    OPUS("opus", "Opus", "Mejor calidad/tamaño · ~64-128 kbps · recomendado"),
    MP3("mp3", "MP3", "Máxima compatibilidad · 192 kbps"),
}

enum class DownloadStatus {
    PENDING, DOWNLOADING, PAUSED, COMPLETED, FAILED,
}

/**
 * Two download kinds (product decision 2026-11-21):
 * - PERMANENT: user-requested; survives until deleted manually
 *   (per item or bundle in Settings). Works offline.
 * - CACHE: automatic smart cache of streamed tracks; auto-evicted
 *   LRU when over the user's reserved cache size. Never deleted by hand
 *   one-by-one — the user manages it via the size cap.
 */
enum class DownloadKind {
    PERMANENT, CACHE,
}

/**
 * Domain view of a download — the UI consumes THIS, never the Room entity
 * (clean-architecture rule: entities don't cross the data layer boundary).
 */
data class DownloadItem(
    val songId: String,
    val songTitle: String,
    val artist: String,
    val albumId: String?,
    val coverArtUrl: String?,
    val format: AudioFormat,
    val kind: DownloadKind,
    val status: DownloadStatus,
    val downloadedBytes: Long,
    val expectedBytes: Long,
    val fileSize: Long,
    val error: String?,
)

/**
 * Where a download lands (Fase 4 interface; v2 plugs the server sink —
 * see 12_REMOTE_DIRECTORY_ANALYSIS). REMOTE is intentionally unsupported
 * until the WebDAV sink exists.
 */
enum class DownloadDestination {
    DEVICE,       // app-private files dir (default)
    REMOTE,       // v2: WebDAV/SFTP sink to scanned server folder
    ;

    fun isSupported(): Boolean = this == DEVICE
}
