package com.sofi.music.core.providers

import kotlinx.serialization.Serializable

/** Names stored in `sync_queue.operation` (stable strings — changing them breaks queued work). */
object PlaylistSyncOps {
    const val CREATE = "SYNC_CREATE"
    const val DELETE = "SYNC_DELETE"
    const val METADATA = "SYNC_METADATA"
    const val REPLACE_SONGS = "SYNC_REPLACE_SONGS"

    /** Higher priority = processed earlier (lower value; see PlaylistDao.nextPending). */
    const val CREATE_PRIORITY = 0
    const val METADATA_PRIORITY = 1
    const val SONGS_PRIORITY = 2
    const val DELETE_PRIORITY = 3
}

/**
 * Payloads for the optimistic playlist sync queue. Kept as a sealed hierarchy
 * so the worker can exhaustively decode every operation and Room only stores
 * an opaque JSON string (no schema change when operations evolve).
 */
@Serializable
sealed interface PlaylistSyncPayload {
    val localPlaylistId: String

    @Serializable
    data class Create(
        override val localPlaylistId: String,
        val providerId: String?,
        val name: String,
        val description: String?,
    ) : PlaylistSyncPayload

    @Serializable
    data class Delete(
        override val localPlaylistId: String,
        val providerId: String?,
        val remoteId: String?,
    ) : PlaylistSyncPayload

    @Serializable
    data class Metadata(
        override val localPlaylistId: String,
        val providerId: String?,
        val name: String?,
        val comment: String?,
    ) : PlaylistSyncPayload

    /**
     * Desired full ordered list. Subsonic has no reorder endpoint and Jellyfin's
     * add/remove cannot express order either, so the worker removes every entry
     * and re-adds them in this order (local-first truth wins).
     */
    @Serializable
    data class ReplaceSongs(
        override val localPlaylistId: String,
        val providerId: String?,
        val songIds: List<String>,
    ) : PlaylistSyncPayload
}
