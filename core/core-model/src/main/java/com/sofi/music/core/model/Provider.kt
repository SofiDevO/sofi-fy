package com.sofi.music.core.model

enum class ProviderType {
    NAVIDROME,
    JELLYFIN,
    LOCAL,
}

data class Provider(
    val id: String,
    val type: ProviderType,
    val name: String,
    val serverUrl: String?,
    val userId: String?,
    val isActive: Boolean,
)
