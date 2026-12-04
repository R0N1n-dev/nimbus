package com.nimbus.downloader.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.nimbus.downloader.MainActivity
import com.nimbus.downloader.R
import com.nimbus.downloader.core.domain.model.DownloadTask
import com.nimbus.downloader.core.domain.model.TaskStatus
import com.nimbus.downloader.di.appContainer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class QueueWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val tasks = runCatching {
            runBlocking { context.appContainer.downloadRepository.observeActive().first() }
        }.getOrDefault(emptyList())
        update(context, tasks.filter { it.status == TaskStatus.DOWNLOADING })
    }

    companion object {
        fun update(context: Context, active: List<DownloadTask>) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context) ?: return
                val views = RemoteViews(context.packageName, R.layout.widget_queue)
                val speedBps = active.sumOf { it.speedBps }
                views.setTextViewText(
                    R.id.widget_count,
                    if (active.isNotEmpty()) context.getString(R.string.tile_active, active.size) else "Nimbus",
                )
                views.setTextViewText(
                    R.id.widget_speed,
                    if (active.isNotEmpty()) formatSpeed(speedBps) else context.getString(R.string.tile_paused),
                )
                val rowIds = intArrayOf(R.id.widget_row1, R.id.widget_row2, R.id.widget_row3)
                val titleIds = intArrayOf(R.id.widget_title1, R.id.widget_title2, R.id.widget_title3)
                val progressIds = intArrayOf(R.id.widget_progress1, R.id.widget_progress2, R.id.widget_progress3)
                rowIds.forEachIndexed { index, rowId ->
                    val task = active.getOrNull(index)
                    if (task == null) {
                        views.setViewVisibility(rowId, View.GONE)
                    } else {
                        views.setViewVisibility(rowId, View.VISIBLE)
                        views.setTextViewText(titleIds[index], task.title.ifEmpty { task.fileName ?: task.url })
                        val percent = if (task.totalBytes > 0) {
                            ((task.downloadedBytes * 100) / task.totalBytes).toInt().coerceIn(0, 100)
                        } else {
                            0
                        }
                        views.setProgressBar(progressIds[index], 100, percent, false)
                    }
                }
                val open = PendingIntent.getActivity(
                    context,
                    0,
                    Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                views.setOnClickPendingIntent(R.id.widget_root, open)
                manager.updateAppWidget(
                    manager.getAppWidgetIds(ComponentName(context, QueueWidget::class.java)),
                    views,
                )
            }
        }

        private fun formatSpeed(bps: Long): String = when {
            bps >= 1 shl 20 -> "%.1f MB/s".format(bps / 1048576f)
            bps >= 1 shl 10 -> "%.0f KB/s".format(bps / 1024f)
            else -> "$bps B/s"
        }
    }
}
