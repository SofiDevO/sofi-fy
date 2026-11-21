package com.sofi.music.core.model

data class Credentials(
    val providerId: String,
    val serverUrl: String?,
    val username: String?,
    val password: String?,
    val apiKey: String?,
    val authType: AuthType,
)

enum class AuthType {
    PASSWORD,
    API_KEY,
}
