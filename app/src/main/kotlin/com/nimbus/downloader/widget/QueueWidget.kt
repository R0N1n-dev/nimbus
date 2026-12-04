package com.nimbus.downloader.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.nimbus.downloader.MainActivity
import com.nimbus.downloader.R
import com.nimbus.downloader.core.domain.model.TaskStatus
import com.nimbus.downloader.di.appContainer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class QueueWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val snapshot = runCatching {
            runBlocking {
                val tasks = context.appContainer.downloadRepository.observeActive().first()
                tasks.count { it.status == TaskStatus.DOWNLOADING } to tasks.sumOf { it.speedBps }
            }
        }.getOrDefault(0 to 0L)
        update(context, snapshot.first, snapshot.second)
    }

    companion object {
        fun update(context: Context, activeCount: Int, speedBps: Long) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context) ?: return
                val views = RemoteViews(context.packageName, R.layout.widget_queue)
                views.setTextViewText(
                    R.id.widget_count,
                    if (activeCount > 0) context.getString(R.string.tile_active, activeCount) else "Nimbus",
                )
                views.setTextViewText(
                    R.id.widget_speed,
                    if (activeCount > 0) formatSpeed(speedBps) else context.getString(R.string.tile_paused),
                )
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
