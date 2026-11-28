package com.sofi.music.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Manifiesto de actualización en la app.
 *
 * Se publica como un JSON estático en una URL pública (por ejemplo, el
 * servidor propio) y la app lo consulta al arrancar:
 *
 * ```json
 * {
 *   "version_code": 10035,
 *   "version_name": "1.2.14",
 *   "apk_url": "https://.../sofi-fy-1.2.14.apk",
 *   "sha256": "…",
 *   "release_notes": "…"
 * }
 * ```
 *
 * No se usa la API de GitHub porque el repositorio es privado: haría falta
 * un token incrustado en el APK. Un JSON en un hosting público (o el servidor
 * propio) evita eso y además permite publicar desde GitHub Actions.
 */
@Serializable
data class AppUpdateInfo(
    @SerialName("version_code") val versionCode: Int,
    @SerialName("version_name") val versionName: String,
    @SerialName("apk_url") val apkUrl: String,
    @SerialName("sha256") val sha256: String? = null,
    @SerialName("release_notes") val releaseNotes: String? = null,
)
