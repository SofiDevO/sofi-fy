package com.sofi.music.feature.auth

import dagger.hilt.components.SingletonComponent
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.logging.DEFAULT
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logger
import io.ktor.client.plugins.logging.Logging
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Provides fresh Ktor HttpClient instances for provider connections.
 * A new client per connection avoids stale credential headers.
 */
@Singleton
class HttpClientProvider @Inject constructor() {
    fun create(): HttpClient = HttpClient(OkHttp) {
        expectSuccess = true
        install(ContentNegotiation) {
            json(
                Json {
                    ignoreUnknownKeys = true
                    isLenient = true
                    coerceInputValues = true
                },
            )
        }
        install(io.ktor.client.plugins.logging.Logging) {
            logger = io.ktor.client.plugins.logging.Logger.DEFAULT
            level = io.ktor.client.plugins.logging.LogLevel.HEADERS
        }
    }
}
