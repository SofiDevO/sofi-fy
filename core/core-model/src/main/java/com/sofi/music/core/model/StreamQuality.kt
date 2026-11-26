package com.sofi.music.core.model

/**
 * P1-21 — streaming quality, applied to server stream URLs only.
 *
 * Downloads keep their own [AudioFormat] (Opus/MP3) so changing this never
 * invalidates an already queued/offline copy. ORIGINAL sends no transcoding
 * parameters; the other entries ask the server for a max bitrate.
 */
enum class StreamQuality(val label: String, val maxBitRateKbps: Int?) {
    ORIGINAL("Original", null),
    HIGH("320 kbps", 320),
    MEDIUM("192 kbps", 192),
    LOW("128 kbps", 128),
    ;

    companion object {
        fun from(raw: String?): StreamQuality =
            entries.firstOrNull { it.name == raw } ?: ORIGINAL
    }
}
