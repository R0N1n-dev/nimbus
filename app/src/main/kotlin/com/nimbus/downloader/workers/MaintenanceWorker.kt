package com.nimbus.downloader.workers

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.nimbus.downloader.core.domain.model.TaskStatus
import com.nimbus.downloader.di.appContainer
import com.nimbus.downloader.service.DownloadServiceRunning
import kotlinx.coroutines.flow.first

class MaintenanceWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val repo = applicationContext.appContainer.downloadRepository
        return runCatching {
            val stalled = repo
                .observeByStatus(setOf(TaskStatus.DOWNLOADING, TaskStatus.FETCHING_METADATA))
                .first()
            if (!DownloadServiceRunning.running) {
                stalled.forEach { task ->
                    repo.updateStatus(task.id, TaskStatus.PAUSED, "Paused while app was closed")
                }
            }
            val settings = applicationContext.appContainer.settingsRepository
            if (settings.current().rssAutoQueue) {
                applicationContext.appContainer.rssReader.scan()
            }
            Result.success()
        }.getOrElse { Result.retry() }
    }
}
