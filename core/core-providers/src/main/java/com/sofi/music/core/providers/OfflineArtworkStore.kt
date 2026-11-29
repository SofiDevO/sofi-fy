package com.sofi.music.core.providers

import android.content.Context
import android.util.Log
import com.sofi.music.core.common.offlineArtFile
import com.sofi.music.core.database.dao.LibraryDao
import com.sofi.music.core.database.entity.DownloadEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Fase B: persists an explicit copy of a cover art under
 * `filesDir/offline_art` so downloaded albums render without network.
 *
 * Does not depend on Coil's opportunistic disk cache (LRU, may be evicted or
 * cleared). File naming comes from [com.sofi.music.core.common.offlineArtFile]
 * (sha256 of the stable cache key) — one file per artwork, shared by album.
 */
@Singleton
class OfflineArtworkStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val libraryDao: LibraryDao,
) {
    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Downloads [url] into the offline art directory if not already present.
     * Returns `true` when a valid local file exists afterwards.
     * Never throws: a failed artwork must not fail the audio download.
     */
    suspend fun persist(url: String?): Boolean = withContext(Dispatchers.IO) {
        if (url.isNullOrBlank()) return@withContext false
        val target = offlineArtFile(context, url) ?: return@withContext false
        if (target.exists() && target.length() > 0) return@withContext true
        target.parentFile?.mkdirs()
        val tmp = File(target.path + ".tmp")
        runCatching {
            val request = Request.Builder().url(url).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "artwork HTTP ${response.code} for ${target.name}")
                    return@withContext false
                }
                val contentType = response.header("Content-Type").orEmpty()
                if (!contentType.startsWith("image/", ignoreCase = true)) {
                    Log.w(TAG, "artwork not an image ($contentType) for ${target.name}")
                    return@withContext false
                }
                val body = response.body ?: return@withContext false
                if (body.contentLength() > MAX_BYTES) {
                    Log.w(TAG, "artwork too large (${body.contentLength()} B)")
                    return@withContext false
                }
                body.byteStream().use { input ->
                    tmp.outputStream().use { output -> input.copyTo(output) }
                }
            }
            if (tmp.length() <= 0 || tmp.length() > MAX_BYTES) return@withContext false
            // Atomic-ish publish: rename replaces on POSIX; copy as fallback.
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            true
        }.getOrElse { error ->
            Log.w(TAG, "artwork persist failed for ${target.name}", error)
            tmp.delete()
            false
        }
    }

    /**
     * Persists the song's artwork and, when different, the album's artwork
     * (Subsonic can use different ids for song vs album covers).
     */
    suspend fun persistFor(entity: DownloadEntity): Boolean {
        var ok = persist(entity.coverArtUrl)
        val albumId = entity.albumId
        if (albumId != null) {
            val albumUrl = runCatching { libraryDao.getAlbum(albumId)?.coverArtUrl }.getOrNull()
            if (!albumUrl.isNullOrBlank() && albumUrl != entity.coverArtUrl) {
                ok = persist(albumUrl) || ok
            }
        }
        return ok
    }

    companion object {
        private const val TAG = "OfflineArtwork"
        private const val MAX_BYTES = 10L * 1024 * 1024
    }
}
