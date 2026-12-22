package com.sofi.music.core.model

/**
 * Composite domain ids (songs, albums, artists, playlists) use the
 * `<ProviderType>_<remoteId>` form so the owning provider type can be
 * recovered even when Room has no row (restored queues, shares, workers).
 */
object ProviderIds {
    const val LOCAL_PROVIDER_ID = "LOCAL"
    private const val SEPARATOR = "_"

    fun prefix(type: ProviderType): String = "${type.name}$SEPARATOR"

    /** Prefixes [remoteId] unless it already carries this provider's prefix. */
    fun of(type: ProviderType, remoteId: String): String {
        val prefix = prefix(type)
        return if (remoteId.startsWith(prefix)) remoteId else prefix + remoteId
    }

    /** Removes the provider prefix when present; ids without it are returned as-is. */
    fun remote(id: String, type: ProviderType): String = id.removePrefix(prefix(type))

    /** Everything after the provider prefix in a composite id. */
    fun remotePart(id: String): String = id.substringAfter(SEPARATOR)

    /** Provider type encoded in a composite id, or null when the prefix is unknown. */
    fun typeOf(id: String): ProviderType? =
        ProviderType.entries.firstOrNull { id.startsWith(prefix(it)) }

    fun belongsTo(id: String, type: ProviderType): Boolean = id.startsWith(prefix(type))
}
