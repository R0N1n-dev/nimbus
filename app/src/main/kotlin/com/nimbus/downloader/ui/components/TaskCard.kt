package com.nimbus.downloader.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nimbus.downloader.core.designsystem.components.FlatLinearProgress
import com.nimbus.downloader.core.designsystem.components.IconTile
import com.nimbus.downloader.core.designsystem.components.RoundIconButton
import com.nimbus.downloader.core.designsystem.components.SoftCard
import com.nimbus.downloader.core.designsystem.format.Format
import com.nimbus.downloader.core.designsystem.theme.NimbusThemeValues
import com.nimbus.downloader.core.domain.model.DownloadTask
import com.nimbus.downloader.core.domain.model.DownloadType
import com.nimbus.downloader.core.domain.model.TaskStatus

@Composable
fun typeIcon(type: DownloadType) = when (type) {
    DownloadType.VIDEO -> Icons.Rounded.Videocam
    DownloadType.TORRENT -> Icons.Rounded.Link
    DownloadType.FILE -> Icons.Rounded.Close
}

@Composable
fun TaskCard(
    task: DownloadTask,
    onClick: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    val accent = accentFor(task.type)
    val progress = if (task.totalBytes > 0) {
        (task.downloadedBytes.toFloat() / task.totalBytes).coerceIn(0f, 1f)
    } else {
        0f
    }

    SoftCard(modifier = modifier.fillMaxWidth(), onClick = onClick) {
        IconTile(
            icon = typeIcon(task.type),
            container = containerFor(task.type),
            tint = accent,
            modifier = Modifier.padding(start = 16.dp),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Line(text = task.title, emphasized = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Stat("${typeLabel(task.type)} · ${statusLabel(task.status)}")
                if (task.totalBytes > 0) {
                    Stat("${Format.bytes(task.downloadedBytes)} / ${Format.bytes(task.totalBytes)}")
                } else if (task.downloadedBytes > 0) {
                    Stat(Format.bytes(task.downloadedBytes))
                }
                if (task.status == TaskStatus.DOWNLOADING && task.speedBps > 0) {
                    Stat(Format.speed(task.speedBps), color = accent)
                }
            }
            if (task.status == TaskStatus.DOWNLOADING || task.status == TaskStatus.PAUSED) {
                FlatLinearProgress(
                    progress = progress,
                    color = accent,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (task.status == TaskStatus.FAILED && task.error != null) {
                Line(text = task.error!!, emphasized = false, color = palette.roseDeep)
            }
        }
        Row(
            modifier = Modifier.padding(end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when (task.status) {
                TaskStatus.DOWNLOADING, TaskStatus.FETCHING_METADATA -> RoundIconButton(
                    icon = Icons.Rounded.Pause,
                    contentDescription = "Pause",
                    onClick = onPause,
                )

                TaskStatus.PAUSED, TaskStatus.QUEUED -> RoundIconButton(
                    icon = Icons.Rounded.PlayArrow,
                    contentDescription = "Resume",
                    onClick = onResume,
                )

                TaskStatus.FAILED -> RoundIconButton(
                    icon = Icons.Rounded.Refresh,
                    contentDescription = "Retry",
                    onClick = onResume,
                )

                TaskStatus.COMPLETED -> RoundIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Remove",
                    onClick = onRemove,
                )
            }
        }
    }
}

@Composable
private fun Line(
    text: String,
    emphasized: Boolean,
    color: Color? = null,
) {
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    androidx.compose.material3.Text(
        text = text,
        style = if (emphasized) type.title else type.bodySmall,
        color = color ?: (if (emphasized) palette.ink else palette.inkMuted),
        maxLines = if (emphasized) 1 else 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun Stat(text: String, color: Color? = null) {
    val palette = NimbusThemeValues.palette
    androidx.compose.material3.Text(
        text = text,
        style = NimbusThemeValues.type.label,
        color = color ?: palette.inkFaint,
        maxLines = 1,
    )
}
