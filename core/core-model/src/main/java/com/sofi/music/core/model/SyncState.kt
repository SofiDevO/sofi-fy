package com.sofi.music.core.model

enum class SyncState {
    PENDING_SYNC,
    SYNCING,
    SYNCED,
    SYNC_FAILED,
    LOCAL_ONLY,
}
