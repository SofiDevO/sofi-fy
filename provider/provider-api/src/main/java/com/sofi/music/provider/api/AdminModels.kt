package com.sofi.music.provider.api

import com.sofi.music.core.model.ProviderType

/**
 * Server administration data shared by all providers.
 *
 * Providers that don't expose a concept (e.g. Jellyfin public shares, Local
 * scanning) keep the interface defaults so the UI can hide the action instead
 * of firing a call that would fail.
 */

/** Identity shown in Settings → Acerca de. */
data class ServerInfo(
    val name: String,
    val version: String? = null,
    val type: ProviderType,
    val serverUrl: String? = null,
    val userName: String? = null,
    val avatarUrl: String? = null,
    /**
     * Whether the connected account can manage the server (scan, tasks,
     * libraries). `null` = the provider cannot tell (UI keeps the actions).
     */
    val isAdmin: Boolean? = null,
)

/** Library scan state (`getScanStatus` / Jellyfin scheduled task). */
data class ScanStatus(
    val scanning: Boolean,
    val count: Long = 0L,
    val lastScan: String? = null,
)

/** A music library/folder (`getMusicFolders` / Jellyfin user view). */
data class MusicFolder(
    val id: String,
    val name: String,
)

/** Public share link (Subsonic `getShares`). IDs are server-local. */
data class ShareInfo(
    val id: String,
    val url: String,
    val description: String? = null,
    val expires: String? = null,
    val created: String? = null,
    val songIds: List<String> = emptyList(),
)
