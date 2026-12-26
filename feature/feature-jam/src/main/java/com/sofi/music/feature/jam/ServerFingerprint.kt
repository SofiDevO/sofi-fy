package com.sofi.music.feature.jam

import com.sofi.music.core.model.ProviderType
import java.net.URI
import java.security.MessageDigest
import java.util.Locale

/**
 * Canonical server identity used by LAN Jam. Only a discovery hint + matching
 * key: real authentication always happens against each device's own provider
 * instance and credentials.
 */
object ServerFingerprint {
    fun fromUrl(providerType: ProviderType, rawBaseUrl: String?): String? {
        val canonical = canonicalBaseUrl(rawBaseUrl) ?: return null
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(canonical.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return "v1:${providerType.name}:$digest"
    }

    fun canonicalBaseUrl(rawBaseUrl: String?): String? {
        val raw = rawBaseUrl?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val uri = runCatching { URI(if (raw.contains("://")) raw else "http://$raw") }.getOrNull()
            ?: return null
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: "http"
        val host = uri.host?.lowercase(Locale.ROOT)?.trimEnd('.') ?: return null
        if (host.isEmpty()) return null
        val port = when {
            uri.port <= 0 -> ""
            scheme == "http" && uri.port == 80 -> ""
            scheme == "https" && uri.port == 443 -> ""
            else -> ":${uri.port}"
        }
        val path = (uri.rawPath ?: "").trimEnd('/')
        return "$scheme://$host$port$path"
    }

    fun matches(fingerprint: String?, expected: String?): Boolean =
        !fingerprint.isNullOrBlank() && fingerprint == expected
}
