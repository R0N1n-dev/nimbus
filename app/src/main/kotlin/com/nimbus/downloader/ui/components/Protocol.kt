package com.nimbus.downloader.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.nimbus.downloader.core.designsystem.theme.NimbusThemeValues
import com.nimbus.downloader.core.domain.model.DownloadType
import com.nimbus.downloader.core.domain.model.TaskStatus

@Composable
fun accentFor(type: DownloadType): Color {
    val palette = NimbusThemeValues.palette
    return when (type) {
        DownloadType.VIDEO -> palette.lavenderDeep
        DownloadType.TORRENT -> palette.peachDeep
        DownloadType.FILE -> palette.mintDeep
    }
}

@Composable
fun containerFor(type: DownloadType): Color {
    val palette = NimbusThemeValues.palette
    return when (type) {
        DownloadType.VIDEO -> palette.lavenderContainer
        DownloadType.TORRENT -> palette.peachContainer
        DownloadType.FILE -> palette.mintContainer
    }
}

@Composable
fun statusColor(status: TaskStatus): Color {
    val palette = NimbusThemeValues.palette
    return when (status) {
        TaskStatus.QUEUED -> palette.inkFaint
        TaskStatus.FETCHING_METADATA -> palette.skyDeep
        TaskStatus.DOWNLOADING -> palette.skyDeep
        TaskStatus.PAUSED -> palette.butterDeep
        TaskStatus.COMPLETED -> palette.mintDeep
        TaskStatus.FAILED -> palette.roseDeep
    }
}

fun typeLabel(type: DownloadType): String = when (type) {
    DownloadType.VIDEO -> "Video"
    DownloadType.TORRENT -> "Torrent"
    DownloadType.FILE -> "File"
}

fun statusLabel(status: TaskStatus): String = when (status) {
    TaskStatus.QUEUED -> "Queued"
    TaskStatus.FETCHING_METADATA -> "Resolving"
    TaskStatus.DOWNLOADING -> "Downloading"
    TaskStatus.PAUSED -> "Paused"
    TaskStatus.COMPLETED -> "Completed"
    TaskStatus.FAILED -> "Failed"
}

@Composable
fun tagAccent(tag: String): Color {
    val palette = NimbusThemeValues.palette
    val deeps = listOf(
        palette.mintDeep,
        palette.lavenderDeep,
        palette.peachDeep,
        palette.roseDeep,
        palette.skyDeep,
        palette.butterDeep,
    )
    return deeps[tag.lowercase().hashCode().let { if (it < 0) -it else it } % deeps.size]
}

@Composable
fun tagContainer(tag: String): Color {
    val palette = NimbusThemeValues.palette
    val containers = listOf(
        palette.mintContainer,
        palette.lavenderContainer,
        palette.peachContainer,
        palette.roseContainer,
        palette.skyContainer,
        palette.butterContainer,
    )
    return containers[tag.lowercase().hashCode().let { if (it < 0) -it else it } % containers.size]
}
