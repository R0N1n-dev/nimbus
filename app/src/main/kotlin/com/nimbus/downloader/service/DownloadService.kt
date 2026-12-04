package com.nimbus.downloader.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.nimbus.downloader.MainActivity
import com.nimbus.downloader.R
import com.nimbus.downloader.core.domain.model.TaskStatus
import com.nimbus.downloader.di.appContainer
import com.nimbus.downloader.queue.DownloadCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class DownloadService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var coordinator: DownloadCoordinator? = null
    private lateinit var notificationManager: NotificationManager

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(NotificationManager::class.java)
        notificationManager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_downloads),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notif_channel_downloads_desc)
                setShowBadge(false)
            },
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startInForeground(buildNotification(0, 0L, null))
        DownloadServiceRunning.running = true
        val container = appContainer
        if (coordinator == null) {
            coordinator = container.coordinator.also { it.start() }
        }
        serviceScope.launch {
            container.downloadRepository.observeActive().collectLatest { tasks ->
                val active = tasks.filter { it.status == TaskStatus.DOWNLOADING }
                val speed = active.sumOf { it.speedBps }
                val headline = active.maxByOrNull { it.downloadedBytes }
                notificationManager.notify(
                    NOTIFICATION_ID,
                    buildNotification(active.size, speed, headline?.title),
                )
                if (active.isEmpty() && tasks.none { it.status == TaskStatus.QUEUED }) {
                    stopSelf()
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        DownloadServiceRunning.running = false
        coordinator?.stop()
        coordinator = null
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?) = null

    private fun buildNotification(activeCount: Int, speedBps: Long, headline: String?): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val title = when {
            activeCount <= 0 -> getString(R.string.notif_channel_downloads)
            headline != null && activeCount == 1 ->
                getString(R.string.notif_downloads_one, headline, formatSpeed(speedBps))

            else -> getString(R.string.notif_downloads_many, activeCount, formatSpeed(speedBps))
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle(title)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(openIntent)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun formatSpeed(bps: Long): String = when {
        bps >= 1 shl 20 -> "%.1f MB/s".format(bps / 1048576f)
        bps >= 1 shl 10 -> "%.0f KB/s".format(bps / 1024f)
        else -> "$bps B/s"
    }

    private fun startInForeground(notification: Notification) {
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            },
        )
    }

    companion object {
        private const val CHANNEL_ID = "nimbus_downloads"
        private const val NOTIFICATION_ID = 41

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, DownloadService::class.java))
        }
    }
}

internal object DownloadServiceRunning {
    @Volatile
    var running: Boolean = false
}
