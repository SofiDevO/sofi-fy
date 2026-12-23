package com.sofi.music.core.providers

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.sofi.music.core.common.Result as CommonResult
import com.sofi.music.core.database.dao.LibraryDao
import com.sofi.music.core.database.dao.PlaylistDao
import com.sofi.music.core.database.entity.SyncQueueEntry
import com.sofi.music.core.database.mapper.remotePart
import com.sofi.music.core.model.ProviderIds
import com.sofi.music.core.model.ProviderType
import com.sofi.music.core.model.SyncState
import com.sofi.music.provider.api.MusicProvider
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Drains `sync_queue` in FIFO order and replays each playlist operation on
 * its server. Local Room state is already authoritative; this worker only
 * replicates it (local-first). Failures keep the row for WorkManager's
 * exponential retry; exhausted rows become SYNC_FAILED for manual retry.
 */
@HiltWorker
class PlaylistSyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val playlistDao: PlaylistDao,
    private val libraryDao: LibraryDao,
    private val providerManager: ProviderManager,
) : CoroutineWorker(appContext, params) {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        // A process killed mid-operation would otherwise strand SYNCING rows.
        playlistDao.resetStaleSyncing(cutoff = System.currentTimeMillis() - STALE_MS)

        var processed = 0
        while (processed < MAX_BATCH) {
            val entry = playlistDao.nextPending(MAX_ATTEMPTS) ?: break
            playlistDao.markSyncing(entry.id)
            val attempts = entry.attempts + 1

            val payload = runCatching { json.decodeFromString<PlaylistSyncPayload>(entry.payload) }
                .getOrElse { error ->
                    playlistDao.markFailed(entry.id, "Invalid payload: ${error.message}")
                    return@withContext if (attempts >= MAX_ATTEMPTS) Result.success() else Result.retry()
                }

            when (val outcome = replay(entry.operation, payload)) {
                is Outcome.Success -> {
                    val now = System.currentTimeMillis()
                    if (outcome.remoteId != null) {
                        // Persist the canonical remote id (no provider prefix), the
                        // same shape used by PlaylistRepository.refreshPlaylists().
                        playlistDao.setRemoteId(
                            payload.localPlaylistId,
                            outcome.remoteId.remotePart(),
                            SyncState.SYNCED.name,
                            now,
                        )
                    } else {
                        playlistDao.setSyncState(payload.localPlaylistId, SyncState.SYNCED.name)
                    }
                    playlistDao.deleteEntry(entry.id)

                    // A delete requested while this CREATE was in flight must win.
                    // The local row is gone by now, so delete the just-created
                    // remote playlist and drop (or re-arm) the queued delete.
                    if (outcome.remoteId != null && payload is PlaylistSyncPayload.Create) {
                        val pendingDelete = findPendingDelete(payload.localPlaylistId)
                        if (pendingDelete != null) {
                            val instance = instanceFor(payload.providerId)
                            val rawRemoteId = outcome.remoteId.remotePart()
                            val deleted = instance?.deletePlaylist(rawRemoteId)
                            if (deleted is CommonResult.Success) {
                                playlistDao.deleteEntry(pendingDelete.id)
                            } else {
                                // Retry with the resolved remote id so the delete
                                // never runs again with a null target.
                                playlistDao.updatePayload(
                                    pendingDelete.id,
                                    // Explicit interface type: keeps the sealed
                                    // discriminator so the queue can decode it.
                                    json.encodeToString<PlaylistSyncPayload>(
                                        PlaylistSyncPayload.Delete(
                                            payload.localPlaylistId,
                                            payload.providerId,
                                            rawRemoteId,
                                        ),
                                    ),
                                )
                            }
                        }
                    }
                }
                is Outcome.Failure -> {
                    val remoteGone = outcome.message?.contains("not found", ignoreCase = true) == true
                    if (remoteGone) {
                        // The remote playlist was deleted elsewhere: retrying
                        // can never succeed and FIFO would block the queue
                        // forever. Drop it; the local mirror stays so it can be
                        // re-uploaded from Playlists.
                        playlistDao.deleteEntry(entry.id)
                        playlistDao.setSyncState(payload.localPlaylistId, SyncState.SYNC_FAILED.name)
                        processed++
                    } else {
                        playlistDao.markFailed(entry.id, outcome.message)
                        playlistDao.setSyncState(payload.localPlaylistId, SyncState.SYNC_FAILED.name)
                        // Keep FIFO order: do not skip ahead to newer operations.
                        return@withContext if (attempts >= MAX_ATTEMPTS) Result.success() else Result.retry()
                    }
                }
            }
            processed++
        }
        Result.success()
    }

    private suspend fun replay(operation: String, payload: PlaylistSyncPayload): Outcome {
        return try {
        when (payload) {
            is PlaylistSyncPayload.Create -> {
                if (operation != PlaylistSyncOps.CREATE) {
                    Outcome.Failure("Operation/payload mismatch: $operation")
                } else {
                    val instance = instanceFor(payload.providerId)
                        ?: return Outcome.Failure("Provider unavailable")
                    when (val created = instance.createPlaylist(payload.name)) {
                        is CommonResult.Success -> {
                            val remoteId = created.data.id
                            if (payload.description != null) {
                                val updated = instance.updatePlaylist(
                                    playlistId = remoteId,
                                    name = null,
                                    comment = payload.description,
                                    songIdsToAdd = emptyList(),
                                    indexesToRemove = emptyList(),
                                )
                                if (updated is CommonResult.Error) {
                                    return Outcome.Failure(
                                        updated.exception.message ?: "Description sync failed",
                                    )
                                }
                            }
                            Outcome.Success(remoteId)
                        }
                        is CommonResult.Error -> Outcome.Failure(
                            created.exception.message ?: "Playlist creation failed",
                        )
                        else -> Outcome.Failure("Playlist creation did not complete")
                    }
                }
            }

            is PlaylistSyncPayload.Delete -> {
                if (payload.remoteId == null) {
                    // Created and deleted while offline: cancel the queued
                    // CREATE instead of issuing a delete with a null id.
                    cancelPendingCreate(payload.localPlaylistId)
                    Outcome.Success(null)
                } else {
                    val instance = instanceFor(payload.providerId)
                        ?: return Outcome.Failure("Provider unavailable")
                    when (val deleted = instance.deletePlaylist(payload.remoteId)) {
                        is CommonResult.Success -> Outcome.Success(null)
                        is CommonResult.Error -> Outcome.Failure(
                            deleted.exception.message ?: "Playlist deletion failed",
                        )
                        else -> Outcome.Failure("Playlist deletion did not complete")
                    }
                }
            }

            is PlaylistSyncPayload.Metadata -> {
                val instance = instanceFor(payload.providerId)
                    ?: return Outcome.Failure("Provider unavailable")
                val remoteId = remoteIdOf(payload.localPlaylistId)
                    ?: return Outcome.Failure("Playlist not created on server yet")
                val updated = instance.updatePlaylist(
                    playlistId = remoteId,
                    name = payload.name,
                    comment = payload.comment,
                    songIdsToAdd = emptyList(),
                    indexesToRemove = emptyList(),
                )
                when (updated) {
                    is CommonResult.Success -> Outcome.Success(null)
                    is CommonResult.Error -> Outcome.Failure(
                        updated.exception.message ?: "Metadata sync failed",
                    )
                    else -> Outcome.Failure("Metadata sync did not complete")
                }
            }

            is PlaylistSyncPayload.ReplaceSongs -> {
                val instance = instanceFor(payload.providerId)
                    ?: return Outcome.Failure("Provider unavailable")
                val remoteId = remoteIdOf(payload.localPlaylistId)
                    ?: return Outcome.Failure("Playlist not created on server yet")
                val remoteSongs = when (val songs = instance.getPlaylistSongs(remoteId)) {
                    is CommonResult.Success -> songs.data
                    is CommonResult.Error -> return Outcome.Failure(
                        songs.exception.message ?: "Cannot read remote playlist",
                    )
                    else -> return Outcome.Failure("Remote playlist read did not complete")
                }
                // Subsonic has no reorder endpoint and Jellyfin's add/remove
                // cannot express order: remove every entry, re-add in order.
                // Only songs owned by THIS server travel to it: local files and
                // songs from another provider stay in the local mirror only.
                val desired = payload.songIds
                    .filter { songId ->
                        val owner = libraryDao.getSong(songId)?.providerId
                        if (payload.providerId != null) {
                            owner == payload.providerId
                        } else {
                            owner != null && ProviderIds.belongsTo(owner, instance.type)
                        }
                    }
                    .map { it.remotePart() }
                val updated = instance.updatePlaylist(
                    playlistId = remoteId,
                    name = null,
                    comment = null,
                    songIdsToAdd = desired,
                    indexesToRemove = remoteSongs.indices.toList(),
                )
                when (updated) {
                    is CommonResult.Success -> Outcome.Success(null)
                    is CommonResult.Error -> Outcome.Failure(
                        updated.exception.message ?: "Playlist songs sync failed",
                    )
                    else -> Outcome.Failure("Playlist songs sync did not complete")
                }
            }
        }
    } catch (e: Exception) {
        Outcome.Failure(e.message ?: e::class.simpleName ?: "Unknown sync error")
    }
    }

    private fun instanceFor(providerId: String?): MusicProvider? =
        providerId?.let { providerManager.instanceFor(it) }
            ?: providerManager.providers.value.firstOrNull {
                it.provider.isActive && it.provider.type != ProviderType.LOCAL
            }?.instance

    private suspend fun remoteIdOf(localPlaylistId: String): String? =
        playlistDao.getPlaylist(localPlaylistId)?.remoteId

    private suspend fun findPendingDelete(localPlaylistId: String): SyncQueueEntry? =
        playlistDao.getAllPending()
            .filter { it.operation == PlaylistSyncOps.DELETE }
            .firstOrNull { entry ->
                runCatching { json.decodeFromString<PlaylistSyncPayload>(entry.payload) }
                    .getOrNull()?.localPlaylistId == localPlaylistId
            }

    private suspend fun cancelPendingCreate(localPlaylistId: String) {
        playlistDao.getAllPending()
            .filter { it.operation == PlaylistSyncOps.CREATE }
            .forEach { entry ->
                val payload = runCatching {
                    json.decodeFromString<PlaylistSyncPayload>(entry.payload)
                }.getOrNull()
                if (payload?.localPlaylistId == localPlaylistId) {
                    playlistDao.deleteEntry(entry.id)
                }
            }
    }

    private sealed interface Outcome {
        data class Success(val remoteId: String? = null) : Outcome
        data class Failure(val message: String) : Outcome
    }

    companion object {
        private const val STALE_MS = 5 * 60 * 1000L
        private const val MAX_ATTEMPTS = 10
        private const val MAX_BATCH = 25
        const val UNIQUE_NAME = "playlist_sync"
    }
}
