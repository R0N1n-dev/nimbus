package com.nimbus.downloader.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nimbus.downloader.core.designsystem.components.FlatLinearProgress
import com.nimbus.downloader.core.designsystem.components.SegmentBar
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
    DownloadType.FILE -> Icons.Rounded.InsertDriveFile
}

@Composable
fun TaskCard(
    task: DownloadTask,
    onClick: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
    segments: List<Float>? = null,
    dragHandleModifier: Modifier? = null,
    selected: Boolean? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    val accent = accentFor(task.type)
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(task.status) {
        if (task.status == TaskStatus.COMPLETED) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }
    val progress = if (task.totalBytes > 0) {
        (task.downloadedBytes.toFloat() / task.totalBytes).coerceIn(0f, 1f)
    } else {
        0f
    }
    val thumbnailUrl = task.videoDetails?.thumbnailUrl

    SoftCard(
        modifier = modifier.fillMaxWidth(),
        onClick = onClick,
        onLongClick = onLongClick,
        background = if (selected == true) accent.copy(alpha = 0.14f) else null,
    ) {
        if (selected != null) {
            Icon(
                imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (selected) accent else palette.inkMuted,
                modifier = Modifier
                    .padding(start = 16.dp)
                    .size(22.dp),
            )
        }
        if (thumbnailUrl != null) {
            AsyncImage(
                model = thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .padding(start = 16.dp)
                    .size(44.dp)
                    .clip(RoundedCornerShape(16.dp)),
            )
        } else {
            IconTile(
                icon = typeIcon(task.type),
                container = containerFor(task.type),
                tint = accent,
                modifier = Modifier.padding(start = 16.dp),
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Line(text = task.title, emphasized = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                val sizeText = when {
                    task.totalBytes > 0 -> "${Format.bytes(task.downloadedBytes)} / ${Format.bytes(task.totalBytes)}"
                    task.downloadedBytes > 0 -> Format.bytes(task.downloadedBytes)
                    else -> null
                }
                val etaText = if (task.status == TaskStatus.DOWNLOADING &&
                    task.speedBps > 0 && task.totalBytes > task.downloadedBytes
                ) {
                    Format.eta((task.totalBytes - task.downloadedBytes) / task.speedBps)
                } else {
                    null
                }
                Stat(
                    listOfNotNull("${typeLabel(task.type)} · ${statusLabel(task.status)}", sizeText, etaText)
                        .joinToString("  ·  "),
                    modifier = Modifier.weight(1f),
                )
                if (task.status == TaskStatus.DOWNLOADING && task.speedBps > 0) {
                    Stat(Format.speed(task.speedBps), color = accent)
                }
            }
            if (task.status == TaskStatus.DOWNLOADING && !segments.isNullOrEmpty()) {
                SegmentBar(
                    segmentFractions = segments,
                    activeColor = accent,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else if (task.status == TaskStatus.DOWNLOADING || task.status == TaskStatus.PAUSED) {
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
            if (dragHandleModifier != null && task.status == TaskStatus.QUEUED) {
                Icon(
                    imageVector = Icons.Rounded.DragHandle,
                    contentDescription = "Reorder",
                    tint = palette.inkMuted,
                    modifier = dragHandleModifier,
                )
            }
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
private fun Stat(text: String, color: Color? = null, modifier: Modifier = Modifier) {
    val palette = NimbusThemeValues.palette
    androidx.compose.material3.Text(
        text = text,
        style = NimbusThemeValues.type.label,
        color = color ?: palette.inkMuted,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}
