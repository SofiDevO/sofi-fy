package com.sofi.music.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import com.sofi.music.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

private const val TAG = "AppUpdate"

/**
 * Detecta, descarga e instala actualizaciones de la app.
 *
 * Flujo (igual que el de la app de referencia):
 * 1. `check()` consulta el manifiesto JSON público y compara `version_code`
 *    con el `versionCode` instalado.
 * 2. `download()` baja el APK mostrando progreso.
 * 3. `installIntent()` abre el instalador del sistema con el APK vía
 *    FileProvider (`ACTION_INSTALL_PACKAGE`).
 *
 * Android exige que el APK nuevo esté firmado con **la misma clave** que la
 * app instalada, así que un archivo manipulado no puede sustituir la app;
 * además se verifica el SHA-256 del manifest.
 */
@Singleton
class AppUpdateManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    private val json = Json { ignoreUnknownKeys = true }

    /** Devuelve la actualización si hay una más nueva; `null` si no o si falla. */
    suspend fun check(): AppUpdateInfo? = withContext(Dispatchers.IO) {
        val manifestUrl = BuildConfig.UPDATE_MANIFEST_URL
        if (manifestUrl.isBlank()) return@withContext null
        runCatching {
            val body = httpGetText(manifestUrl)
            val info = json.decodeFromString<AppUpdateInfo>(body)
            if (info.versionCode > BuildConfig.VERSION_CODE) {
                Log.d(TAG, "update available: ${info.versionName} (${info.versionCode})")
                info
            } else {
                null
            }
        }.onFailure { Log.w(TAG, "update check failed", it) }.getOrNull()
    }

    /** Descarga el APK a la caché y devuelve el archivo listo para instalar. */
    suspend fun download(
        info: AppUpdateInfo,
        onProgress: (Int) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val target = File(dir, "sofi-fy-${info.versionName}.apk")
        val connection = (URL(info.apkUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
        }
        try {
            connection.connect()
            if (connection.responseCode !in 200..299) {
                error("HTTP ${connection.responseCode} al descargar el APK")
            }
            val total = connection.contentLength
            var downloaded = 0L
            connection.inputStream.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (total > 0) {
                            onProgress(((downloaded * 100) / total).toInt().coerceIn(0, 100))
                        }
                    }
                }
            }
            info.sha256?.takeIf { it.isNotBlank() }?.let { expected ->
                val actual = sha256(target)
                if (!actual.equals(expected, ignoreCase = true)) {
                    target.delete()
                    error("SHA-256 del APK no coincide con el manifiesto")
                }
                Log.d(TAG, "APK verificado: $actual")
            }
            onProgress(100)
            target
        } finally {
            connection.disconnect()
        }
    }

    /** Intent para abrir el instalador del sistema con el APK descargado. */
    fun installIntent(file: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        return Intent(Intent.ACTION_INSTALL_PACKAGE).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    /** ¿El usuario ya permite instalar apps desconocidas para esta app? */
    fun canRequestInstall(): Boolean =
        context.packageManager.canRequestPackageInstalls()

    /** Ajustes de "instalar apps desconocidas" para esta app. */
    fun installPermissionSettingsIntent(): Intent =
        Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun httpGetText(url: String): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 8_000
            instanceFollowRedirects = true
        }
        return try {
            connection.connect()
            if (connection.responseCode !in 200..299) {
                error("HTTP ${connection.responseCode} al leer el manifiesto")
            }
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
