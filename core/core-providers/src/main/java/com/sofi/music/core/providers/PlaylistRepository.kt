package com.sofi.music.core.providers

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.sofi.music.core.common.Result
import com.sofi.music.core.database.dao.LibraryDao
import com.sofi.music.core.database.dao.PlaylistDao
import com.sofi.music.core.database.entity.PlaylistEntity
import com.sofi.music.core.database.entity.PlaylistSongEntity
import com.sofi.music.core.database.entity.SyncQueueEntry
import com.sofi.music.core.database.mapper.remotePart
import com.sofi.music.core.database.mapper.toDomain
import com.sofi.music.core.database.mapper.toEntity
import com.sofi.music.core.model.Playlist
import com.sofi.music.core.model.ProviderType
import com.sofi.music.core.model.SyncState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Cache-first, optimistic playlist repository (UC-05).
 *
 * Every mutation writes Room first and returns immediately; the remote replay
 * is a durable `sync_queue` entry drained by [PlaylistSyncWorker]. Local-only
 * playlists never enter the queue. The UI only sees domain [Playlist] objects.
 */
@Singleton
class PlaylistRepository @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val dao: PlaylistDao,
    private val libraryDao: LibraryDao,
    private val providerManager: ProviderManager,
) {
    private val json = Json { ignoreUnknownKeys = true }

    // ---------- Reactive reads ----------

    fun observePlaylists(): Flow<List<Playlist>> =
        dao.observePlaylists().map { rows -> rows.map { it.toDomain() } }

    /** P0-59: local playlist name search (playlists are local-first). */
    suspend fun searchPlaylists(query: String): List<Playlist> = withContext(Dispatchers.IO) {
        dao.searchPlaylists(query).map { it.toDomain() }
    }

    /** Songs are read through the explicit position-ordered JOIN. */
    fun observePlaylist(playlistId: String): Flow<Playlist?> = combine(
        dao.observePlaylist(playlistId),
        dao.observePlaylistSongs(playlistId),
    ) { entity, songs ->
        entity?.toDomain(songs.map { it.toDomain() })
    }

    val pendingSyncCount: Flow<Int> = dao.observePendingCount()
    val failedSyncCount: Flow<Int> = dao.observeFailedCount()

    // ---------- Remote refresh ----------

    /**
     * Pulls server playlists into Room. Playlists with local pending edits are
     * skipped so a background refresh can never overwrite optimistic state.
     */
    suspend fun refreshPlaylists(): Result<Int> = withContext(Dispatchers.IO) {
        var imported = 0
        var firstError: Result.Error? = null
        val servers = providerManager.providers.value
            .filter { it.provider.isActive && it.provider.type != ProviderType.LOCAL }

        for (registered in servers) {
            when (val remote = registered.instance.getPlaylists()) {
                is Result.Error -> {
                    // Keep refreshing the remaining servers; report the first error.
                    if (firstError == null) firstError = remote
                }
                is Result.Success -> {
                    val remoteParts = mutableSetOf<String>()
                    for (playlist in remote.data) {
                        val remotePart = playlist.id.remotePart()
                        remoteParts += remotePart

                        // Match by remote id first: an offline-created playlist
                        // keeps its LOCAL_ primary key after the create syncs.
                        val existing = dao.getPlaylistByRemoteId(registered.provider.id, remotePart)
                            ?: dao.getPlaylist(playlist.id)
                        if (existing != null && existing.syncState != SyncState.SYNCED.name) continue

                        val localId = existing?.id ?: playlist.id
                        // null = the song fetch failed; keep local crossings intact
                        // instead of wiping them with a false empty list.
                        val songs: List<com.sofi.music.core.model.Song>? = when (
                            val r = registered.instance.getPlaylistSongs(playlist.id)
                        ) {
                            is Result.Success -> r.data
                            else -> null
                        }
                        val now = System.currentTimeMillis()
                        songs?.forEach { song ->
                            if (libraryDao.getSong(song.id) == null) {
                                libraryDao.upsertSongs(listOf(song.toEntity(song.id.remotePart())))
                            }
                        }
                        dao.upsertPlaylist(
                            PlaylistEntity(
                                id = localId,
                                providerId = registered.provider.id,
                                remoteId = remotePart,
                                name = playlist.name,
                                description = playlist.description,
                                songCount = songs?.size ?: existing?.songCount ?: 0,
                                duration = songs?.sumOf { it.duration } ?: existing?.duration ?: 0L,
                                coverArtUrl = playlist.coverArtUrl,
                                isLocalOnly = false,
                                syncState = SyncState.SYNCED.name,
                                createdAt = existing?.createdAt ?: now,
                                updatedAt = now,
                            ),
                        )
                        if (songs != null) {
                            dao.replaceCrossings(
                                localId,
                                songs.mapIndexed { index, song ->
                                    PlaylistSongEntity(localId, song.id, index, now + index)
                                },
                            )
                            dao.updateStats(localId, songs.size, songs.sumOf { it.duration }, now)
                        }
                        imported++
                    }

                    // Reconcile deletions only on a trustworthy (non-empty)
                    // response, so a partial/transient empty list cannot wipe
                    // the whole local playlist table.
                    if (remote.data.isNotEmpty()) {
                        dao.getServerPlaylistsByProvider(registered.provider.id)
                            .filter { it.syncState == SyncState.SYNCED.name }
                            .filter { it.remoteId != null && it.remoteId !in remoteParts }
                            .forEach { dao.deletePlaylistCascade(it.id) }
                    }
                }
                else -> Unit
            }
        }
        firstError ?: Result.Success(imported)
    }

    // ---------- Optimistic mutations ----------

    suspend fun createPlaylist(name: String, localOnly: Boolean = false): Playlist =
        withContext(Dispatchers.IO) {
            val server = providerManager.providers.value.firstOrNull {
                it.provider.isActive && it.provider.type != ProviderType.LOCAL
            }
            val onlyLocal = localOnly || server == null
            val id = "LOCAL_${UUID.randomUUID()}"
            val now = System.currentTimeMillis()
            val entity = PlaylistEntity(
                id = id,
                providerId = if (onlyLocal) null else server.provider.id,
                remoteId = null,
                name = name,
                description = null,
                songCount = 0,
                duration = 0L,
                coverArtUrl = null,
                isLocalOnly = onlyLocal,
                syncState = if (onlyLocal) SyncState.LOCAL_ONLY.name else SyncState.PENDING_SYNC.name,
                createdAt = now,
                updatedAt = now,
            )
            dao.upsertPlaylist(entity)
            if (!onlyLocal) {
                enqueue(
                    PlaylistSyncOps.CREATE,
                    PlaylistSyncPayload.Create(id, server.provider.id, name, null),
                    PlaylistSyncOps.CREATE_PRIORITY,
                )
                scheduleSync()
            }
            entity.toDomain()
        }

    suspend fun updateMetadata(id: String, name: String? = null, description: String? = null) =
        withContext(Dispatchers.IO) {
            val entity = dao.getPlaylist(id) ?: return@withContext
            val nextName = name ?: entity.name
            val nextDescription = description ?: entity.description
            if (nextName == entity.name && nextDescription == entity.description) return@withContext

            dao.updateMetadata(id, nextName, nextDescription, System.currentTimeMillis())
            if (!entity.isLocalOnly) {
                dao.setSyncState(id, SyncState.PENDING_SYNC.name)
                enqueue(
                    PlaylistSyncOps.METADATA,
                    PlaylistSyncPayload.Metadata(id, entity.providerId, name, description),
                    PlaylistSyncOps.METADATA_PRIORITY,
                )
                scheduleSync()
            }
        }

    suspend fun addSongs(playlistId: String, songIds: List<String>) = withContext(Dispatchers.IO) {
        val current = dao.getPlaylistSongs(playlistId).map { it.id }
        rewriteSongs(playlistId, current + songIds)
    }

    suspend fun removeSongs(playlistId: String, songIds: Set<String>) = withContext(Dispatchers.IO) {
        val current = dao.getPlaylistSongs(playlistId).map { it.id }
        rewriteSongs(playlistId, current.filterNot { it in songIds })
    }

    suspend fun reorder(playlistId: String, orderedSongIds: List<String>) = withContext(Dispatchers.IO) {
        rewriteSongs(playlistId, orderedSongIds)
    }

    suspend fun deletePlaylist(playlistId: String) = withContext(Dispatchers.IO) {
        val entity = dao.getPlaylist(playlistId) ?: return@withContext
        if (!entity.isLocalOnly) {
            // Never synced: cancel the queued CREATE instead of sending a delete
            // with a null id, which would leave an orphan playlist on the server.
            val cancelledCreate = entity.remoteId == null && cancelQueuedCreate(playlistId)
            if (!cancelledCreate) {
                enqueue(
                    PlaylistSyncOps.DELETE,
                    PlaylistSyncPayload.Delete(playlistId, entity.providerId, entity.remoteId),
                    PlaylistSyncOps.DELETE_PRIORITY,
                )
                scheduleSync()
            }
        }
        dao.deletePlaylistCascade(playlistId)
    }

    /** Manual retry from the sync indicator. Exhausted entries are re-armed. */
    suspend fun retryFailed() = withContext(Dispatchers.IO) {
        dao.getAllPending()
            .filter { it.status == "FAILED" }
            .forEach { dao.retryEntry(it.id) }
        scheduleSync()
    }

    // ---------- Internals ----------

    private suspend fun rewriteSongs(playlistId: String, desiredIds: List<String>) {
        val entity = dao.getPlaylist(playlistId) ?: return
        val resolved = desiredIds.mapNotNull { libraryDao.getSong(it) }
        val now = System.currentTimeMillis()
        dao.replaceCrossings(
            playlistId,
            resolved.mapIndexed { index, song ->
                PlaylistSongEntity(playlistId, song.id, index, now + index)
            },
        )
        dao.updateStats(playlistId, resolved.size, resolved.sumOf { it.duration }, now)
        if (!entity.isLocalOnly) {
            dao.setSyncState(playlistId, SyncState.PENDING_SYNC.name)
            enqueue(
                PlaylistSyncOps.REPLACE_SONGS,
                PlaylistSyncPayload.ReplaceSongs(playlistId, entity.providerId, resolved.map { it.id }),
                PlaylistSyncOps.SONGS_PRIORITY,
            )
            scheduleSync()
        }
    }

    /**
     * Removes queued CREATE entries for a playlist that is being deleted before
     * it ever reached the server.
     *
     * @return true when at least one pending CREATE was cancelled.
     */
    private suspend fun cancelQueuedCreate(localPlaylistId: String): Boolean {
        var removed = false
        dao.getAllPending()
            .filter { it.operation == PlaylistSyncOps.CREATE }
            .forEach { entry ->
                val queued = runCatching {
                    json.decodeFromString<PlaylistSyncPayload>(entry.payload)
                }.getOrNull()
                if (queued?.localPlaylistId == localPlaylistId) {
                    dao.deleteEntry(entry.id)
                    removed = true
                }
            }
        return removed
    }

    private suspend fun enqueue(operation: String, payload: PlaylistSyncPayload, priority: Int) {
        dao.enqueue(
            SyncQueueEntry(
                operation = operation,
                payload = json.encodeToString(payload),
                priority = priority,
            ),
        )
    }

    private fun scheduleSync() {
        WorkManager.getInstance(appContext).enqueueUniqueWork(
            PlaylistSyncWorker.UNIQUE_NAME,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            OneTimeWorkRequestBuilder<PlaylistSyncWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build(),
                )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, java.util.concurrent.TimeUnit.SECONDS)
                .build(),
        )
    }
}
