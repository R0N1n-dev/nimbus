package com.nimbus.downloader.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.nimbus.downloader.core.domain.model.TaskStatus
import com.nimbus.downloader.di.appContainer
import com.nimbus.downloader.service.DownloadService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class QueueWidgetReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L)
        if (taskId <= 0) return
        val appContext = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = appContext.appContainer.downloadRepository
                when (intent.action) {
                    ACTION_PAUSE -> repo.pause(taskId)
                    ACTION_RESUME -> {
                        repo.resume(taskId)
                        DownloadService.start(appContext)
                    }
                }
                val tasks = runCatching {
                    repo.observeByStatus(setOf(TaskStatus.DOWNLOADING, TaskStatus.PAUSED)).first()
                }.getOrDefault(emptyList())
                QueueWidget.update(appContext, tasks)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_PAUSE = "com.nimbus.downloader.widget.action.PAUSE"
        const val ACTION_RESUME = "com.nimbus.downloader.widget.action.RESUME"
        const val EXTRA_TASK_ID = "com.nimbus.downloader.widget.extra.TASK_ID"
    }
}
