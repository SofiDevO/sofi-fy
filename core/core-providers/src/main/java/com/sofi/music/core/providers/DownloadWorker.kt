package com.sofi.music.core.providers

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.sofi.music.core.common.Result as CommonResult
import com.sofi.music.core.common.resultOf
import com.sofi.music.core.database.dao.DownloadDao
import com.sofi.music.core.database.dao.LibraryDao
import com.sofi.music.core.model.AudioFormat
import com.sofi.music.core.model.DownloadStatus
import com.sofi.music.core.model.ProviderType
import com.sofi.music.provider.api.MusicProvider
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Background download of one song to app storage with HTTP Range resume.
 * Unique work name per song → idempotent enqueue; cancellation keeps the
 * partial `.part` file so resume continues from its length.
 */
@HiltWorker
class DownloadWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val downloadDao: DownloadDao,
    private val libraryDao: LibraryDao,
    private val providerManager: ProviderManager,
    private val downloadRepository: DownloadRepository,
    private val offlineArtworkStore: OfflineArtworkStore,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val songId = inputData.getString(KEY_SONG_ID) ?: return@withContext failure("missing song id")
        val format = runCatching {
            AudioFormat.valueOf(inputData.getString(KEY_FORMAT) ?: AudioFormat.OPUS.name)
        }.getOrDefault(AudioFormat.OPUS)

        val entity = downloadDao.byId(songId) ?: return@withContext failure("no download row")
        if (entity.status == DownloadStatus.COMPLETED.name) return@withContext Result.success()

        val instance = providerInstance(songId)
            ?: return@withContext fail(songId, "Provider unavailable — configure it first")

        val url = when (val r = instance.getDownloadUrl(songId, format)) {
            is CommonResult.Success -> r.data
            is CommonResult.Error -> return@withContext fail(songId, r.exception.message ?: "url resolve failed")
            else -> return@withContext fail(songId, "resolver not ready")
        }

        val finalFile = File(pathOf(entity.localPath))
        val partFile = File(finalFile.path + ".part")
        finalFile.parentFile?.mkdirs()

        downloadDao.updateProgress(songId, DownloadStatus.DOWNLOADING.name, partFile.length())

        val client = httpClient

        try {
            val already = partFile.length()
            val request = Request.Builder()
                .url(url)
                .apply { if (already > 0) header("Range", "bytes=$already-") }
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful && response.code != 206) {
                    return@withContext fail(songId, "HTTP ${response.code}")
                }
                val body = response.body ?: return@withContext fail(songId, "empty body")
                val total = when {
                    response.code == 206 -> already + body.contentLength().coerceAtLeast(0L)
                    else -> body.contentLength().coerceAtLeast(0L)
                }
                if (total > 0) downloadDao.setExpectedBytes(songId, total)

                RandomAccessFile(partFile, "rw").use { raf ->
                    if (response.code != 206) raf.setLength(0) // server ignored Range → restart
                    raf.seek(if (response.code == 206) already else 0L)

                    val buffer = ByteArray(64 * 1024)
                    val stream = body.byteStream()
                    var written = if (response.code == 206) already else 0L
                    var lastReported = 0L

                    while (true) {
                        kotlinx.coroutines.currentCoroutineContext().ensureActive() // pause/cancel
                        val read = stream.read(buffer)
                        if (read == -1) break
                        raf.write(buffer, 0, read)
                        written += read
                        if (written - lastReported > 256 * 1024) {
                            lastReported = written
                            downloadDao.updateProgress(songId, DownloadStatus.DOWNLOADING.name, written)
                            setProgress(workDataOf(KEY_SONG_ID to songId, "progress" to written))
                        }
                    }
                }
            }

            // Files.move replaces an existing target (renameTo does not).
            Files.move(
                partFile.toPath(),
                finalFile.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
            )
            downloadDao.markCompleted(songId, finalFile.length())
            // Keep the cache inside its reserved size after every arrival.
            runCatching { downloadRepository.triggerCacheEviction() }
            // Fase B: persist cover art locally; a failure must not fail audio.
            runCatching { offlineArtworkStore.persistFor(entity) }
            Result.success(workDataOf(KEY_SONG_ID to songId))
        } catch (e: kotlinx.coroutines.CancellationException) {
            downloadDao.setStatus(songId, DownloadStatus.PAUSED.name)
            Result.success() // graceful: resume continues from .part via Range
        } catch (e: Exception) {
            if (isStopped) {
                downloadDao.setStatus(songId, DownloadStatus.PAUSED.name)
                Result.success()
            } else {
                fail(songId, e.message)
            }
        }
    }

    private suspend fun fail(songId: String, message: String?): Result {
        // Read BEFORE touching the row: updateProgress overwrites downloadedBytes,
        // so the previous "re-read after zero" lost the partial size the UI shows.
        val partial = downloadDao.byId(songId)?.downloadedBytes ?: 0L
        downloadDao.updateProgress(songId, DownloadStatus.FAILED.name, partial, message)
        return Result.failure(workDataOf(KEY_SONG_ID to songId, "error" to (message ?: "download error")))
    }

    private fun failure(message: String) =
        Result.failure(workDataOf("error" to message))

    private fun pathOf(localPath: String): String =
        if (localPath.startsWith("file://")) java.net.URI(localPath).path ?: localPath.removePrefix("file://")
        else localPath

    private suspend fun providerInstance(songId: String): MusicProvider? {
        // The owning instance comes from Room: two servers of the same type
        // share the id prefix, so a type-only lookup picked the wrong one.
        val ownerId = libraryDao.getSong(songId)?.providerId
        providerManager.providers.value
            .firstOrNull { it.provider.id == ownerId }
            ?.let { return it.instance }
        val type = when {
            songId.startsWith("NAVIDROME_") -> ProviderType.NAVIDROME
            songId.startsWith("JELLYFIN_") -> ProviderType.JELLYFIN
            else -> null
        } ?: return null
        return providerManager.providers.value
            .firstOrNull { it.provider.type == type }
            ?.instance
    }

    companion object {
        const val KEY_SONG_ID = "song_id"
        const val KEY_FORMAT = "format"
        const val UNIQUE_PREFIX = "sofi_dl_"

        /** Shared across workers so connections and threads are reused. */
        private val httpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .build()
        }
    }
}
