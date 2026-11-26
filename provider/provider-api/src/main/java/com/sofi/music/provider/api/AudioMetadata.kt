package com.sofi.music.provider.api

/**
 * P1-21 — enriched, on-demand metadata for one song.
 *
 * Everything is nullable/empty by default: providers return what the server
 * actually exposes and the UI hides rows with no value (clean degradation).
 * This is NOT persisted in Room: it is fetched when the user opens the
 * technical sheet, so a metadata change on the server is visible right away.
 */
data class AudioMetadata(
    val container: String? = null,
    val codec: String? = null,
    val bitrateKbps: Int? = null,
    val sampleRateHz: Int? = null,
    val channels: Int? = null,
    val bitDepth: Int? = null,
    val moods: List<String> = emptyList(),
    val bpm: Int? = null,
    val musicBrainzId: String? = null,
    val backdropUrl: String? = null,
    val themeSongId: String? = null,
) {
    /** True when there is at least one field worth showing. */
    fun hasDetails(): Boolean = listOf(
        container, codec, bitrateKbps?.toString(), sampleRateHz?.toString(),
        channels?.toString(), bitDepth?.toString(), bpm?.toString(), musicBrainzId,
    ).any { !it.isNullOrBlank() } || moods.isNotEmpty()
}
