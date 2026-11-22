package com.sofi.music.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Operations that must be replayed against the server (optimistic UI, UC-05).
 * To be processed FIFO by the Phase 5 `PlaylistSyncWorker` with exponential
 * backoff; failures increment [attempts] and keep the row for retry until
 * manually cleared.
 */
@Entity(
    tableName = "sync_queue",
    indices = [Index("status"), Index("operation"), Index(value = ["priority", "createdAt"])],
)
data class SyncQueueEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val operation: String,          // SYNC_* constant
    val payload: String,            // JSON (kotlinx-serialization)
    @ColumnInfo(defaultValue = "PENDING")
    val status: String = "PENDING", // PENDING, SYNCING, FAILED
    @ColumnInfo(defaultValue = "0")
    val attempts: Int = 0,
    val error: String? = null,
    @ColumnInfo(defaultValue = "0")
    val priority: Int = 0,          // lower = sooner
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

/**
 * Smart playlists: rules stored as a single JSON blob (simpler and
 * sufficient for the Phase 5 scope; full relational rules could be
 * normalised in a later revision without breaking the API).
 *
 * Rules are evaluated against the local Room cache by the Phase 5
 * `SmartPlaylistEngine` in core-providers — never against the remote provider,
 * since smart playlists are a **local** construct (UC-05).
 */
@Entity(
    tableName = "smart_playlists",
    indices = [Index("name")],
)
data class SmartPlaylistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String? = null,
    val rulesJson: String,          // List<SmartRule>
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)
