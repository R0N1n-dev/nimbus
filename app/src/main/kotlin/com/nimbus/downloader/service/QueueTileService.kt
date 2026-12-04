package com.nimbus.downloader.service

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.nimbus.downloader.R
import com.nimbus.downloader.core.domain.model.TaskStatus
import com.nimbus.downloader.di.appContainer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class QueueTileService : TileService() {

    override fun onStartListening() {
        refresh()
    }

    override fun onClick() {
        val container = applicationContext.appContainer
        runBlocking {
            val running = container.downloadRepository.observeActive().first()
                .any { it.status == TaskStatus.DOWNLOADING || it.status == TaskStatus.QUEUED }
            if (running) {
                container.downloadRepository.pauseAll()
            } else {
                container.downloadRepository.resumeAll()
                DownloadService.start(applicationContext)
            }
        }
        refresh()
    }

    private fun refresh() {
        val tile = qsTile ?: return
        val container = applicationContext.appContainer
        runCatching {
            runBlocking {
                val active = container.downloadRepository.observeActive().first()
                    .count { it.status == TaskStatus.DOWNLOADING || it.status == TaskStatus.QUEUED }
                tile.state = if (active > 0) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = if (active > 0) {
                        getString(R.string.tile_active, active)
                    } else {
                        getString(R.string.tile_paused)
                    }
                }
            }
        }
        tile.updateTile()
    }
}
