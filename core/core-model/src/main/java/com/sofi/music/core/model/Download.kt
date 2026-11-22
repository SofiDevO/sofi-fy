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
