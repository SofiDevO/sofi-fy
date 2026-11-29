package com.sofi.music.core.providers

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.sofi.music.core.database.dao.DownloadDao
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Fase B: one-shot backfill of offline cover art for downloads completed
 * before the feature existed. Scheduled with `ExistingWorkPolicy.KEEP` so it
 * runs once; new downloads are covered by [DownloadWorker].
 */
@HiltWorker
class ArtworkBackfillWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val downloadDao: DownloadDao,
    private val offlineArtworkStore: OfflineArtworkStore,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val rows = runCatching { downloadDao.completed() }.getOrElse { return@withContext Result.retry() }
        for (entity in rows) {
            // Individual failures are tolerated: the audio copy is already fine.
            runCatching { offlineArtworkStore.persistFor(entity) }
        }
        Result.success()
    }
}
