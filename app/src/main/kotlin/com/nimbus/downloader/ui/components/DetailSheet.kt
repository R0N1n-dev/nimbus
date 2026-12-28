package com.nimbus.downloader.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.nimbus.downloader.core.designsystem.components.ColumnCard
import com.nimbus.downloader.core.designsystem.components.GhostButton
import com.nimbus.downloader.core.designsystem.components.IconTile
import com.nimbus.downloader.core.designsystem.components.PillButton
import com.nimbus.downloader.core.designsystem.components.SoftChip
import kotlinx.coroutines.launch
import com.nimbus.downloader.core.designsystem.components.StatBadge
import com.nimbus.downloader.core.designsystem.format.Format
import com.nimbus.downloader.core.designsystem.theme.NimbusThemeValues
import com.nimbus.downloader.di.appContainer
import com.nimbus.downloader.core.domain.model.DownloadTask
import com.nimbus.downloader.core.domain.model.TaskStatus
import com.nimbus.downloader.ui.components.tagAccent
import com.nimbus.downloader.ui.components.tagContainer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DetailSheet(task: DownloadTask?, onDismiss: () -> Unit) {
    if (task == null) return
    val container = LocalContext.current.appContainer
    val sheetContext = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            IconTile(
                icon = typeIcon(task.type),
                container = containerFor(task.type),
                tint = accentFor(task.type),
                size = 56.dp,
                iconSize = 26.dp,
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                androidx.compose.material3.Text(
                    text = task.title,
                    style = type.headline,
                    color = palette.ink,
                    maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatBadge(
                        text = typeLabel(task.type),
                        container = containerFor(task.type),
                        content = accentFor(task.type),
                    )
                    StatBadge(text = statusLabel(task.status))
                }
            }
        }

        HorizontalDivider(color = palette.outline)

        DetailRow("Address", task.url)
        if (task.totalBytes > 0) {
            DetailRow("Size", "${Format.bytes(task.downloadedBytes)} / ${Format.bytes(task.totalBytes)}")
        }
        if (task.speedBps > 0) DetailRow("Speed", Format.speed(task.speedBps))
        DetailRow("Connections", task.connections.toString())
        task.videoDetails?.let { video ->
            video.uploader?.let { DetailRow("Uploader", it) }
            if (video.durationSeconds != null) DetailRow("Duration", Format.duration(video.durationSeconds))
            if (video.formats.isNotEmpty()) FormatPicker(task = task, video = video)
            if (video.subtitles.isNotEmpty()) SubtitlePicker(task = task, video = video)
        }
        task.torrentDetails?.let { torrent ->
            DetailRow("Info hash", torrent.infoHash ?: "—")
            DetailRow("Peers / Seeds", "${torrent.peers} / ${torrent.seeds}")
            if (torrent.files.isNotEmpty()) DetailRow("Files", torrent.files.size.toString())
        }
        task.checksum?.let { checksum ->
            DetailRow(
                "Checksum (${checksum.algorithm.displayName})",
                if (checksum.verified) "Verified · ${checksum.actual.take(16)}…" else "Mismatch",
            )
        }
        task.destinationPath?.let { path ->
            DetailRow(
                "Saved to",
                if (path.startsWith("content://")) {
                    task.fileName ?: "MediaStore"
                } else {
                    path
                },
            )
        }
        TagsEditor(task = task)
        DetailRow(
            "Added",
            remember(task.createdAt) {
                SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(task.createdAt))
            },
        )
        task.error?.let { DetailRow("Error", it) }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            when (task.status) {
                TaskStatus.DOWNLOADING, TaskStatus.FETCHING_METADATA -> GhostButton(
                    label = "Pause",
                    icon = Icons.Rounded.Pause,
                    onClick = {
                        scope.launch { container.downloadRepository.pause(task.id) }
                    },
                )

                TaskStatus.PAUSED, TaskStatus.QUEUED, TaskStatus.FAILED -> GhostButton(
                    label = if (task.status == TaskStatus.FAILED) "Retry" else "Resume",
                    icon = Icons.Rounded.PlayArrow,
                    onClick = {
                        scope.launch { container.downloadRepository.resume(task.id) }
                    },
                )

                else -> {}
            }
            if (task.type == com.nimbus.downloader.core.domain.model.DownloadType.TORRENT) {
                PillButton(
                    label = "Preview",
                    onClick = { previewTorrent(sheetContext, task) },
                )
            }
            GhostButton(
                label = "Remove",
                icon = Icons.Rounded.Delete,
                onClick = {
                    scope.launch {
                        container.downloadRepository.remove(task.id)
                        onDismiss()
                    }
                },
            )
        }
    }
}

@Composable
private fun FormatPicker(
    task: DownloadTask,
    video: com.nimbus.downloader.core.domain.model.VideoDetails,
) {
    val container = LocalContext.current.appContainer
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        androidx.compose.material3.Text(
            text = "Format",
            style = type.label,
            color = palette.inkFaint,
        )
        val choices = video.formats.filter { it.directUrl != null }.take(10)
        if (choices.size < 2) {
            androidx.compose.material3.Text(
                text = video.formats.size.toString(),
                style = type.body,
                color = palette.ink,
            )
        } else {
            choices.forEach { format ->
                val selected = format.id == video.selectedFormatId
                com.nimbus.downloader.core.designsystem.components.SoftCard(
                    modifier = Modifier.fillMaxWidth(),
                    outlined = true,
                    onClick = {
                        scope.launch {
                            container.downloadRepository.update(
                                task.copy(videoDetails = video.copy(selectedFormatId = format.id)),
                            )
                        }
                    },
                ) {
                    androidx.compose.material3.Text(
                        text = listOf(
                            format.label,
                            format.container,
                            format.filesizeBytes?.let { Format.bytes(it) },
                            format.fps?.let { "${it.toInt()}fps" },
                        ).filterNotNull().joinToString(" · "),
                        style = type.bodySmall,
                        color = if (selected) palette.mintDeep else palette.ink,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SubtitlePicker(
    task: DownloadTask,
    video: com.nimbus.downloader.core.domain.model.VideoDetails,
) {
    val container = LocalContext.current.appContainer
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        androidx.compose.material3.Text(
            text = "Subtitles",
            style = type.label,
            color = palette.inkFaint,
        )
        val choices = listOf(null) + video.subtitles.map { it.lang }
        choices.forEach { lang ->
            val track = video.subtitles.firstOrNull { it.lang == lang }
            val selected = lang == video.selectedSubtitleLang
            val title = if (lang == null) "None" else (track?.label ?: lang)
            com.nimbus.downloader.core.designsystem.components.SoftCard(
                modifier = Modifier.fillMaxWidth(),
                outlined = true,
                onClick = {
                    scope.launch {
                        container.downloadRepository.update(
                            task.copy(videoDetails = video.copy(selectedSubtitleLang = lang)),
                        )
                    }
                },
            ) {
                androidx.compose.material3.Text(
                    text = title,
                    style = type.bodySmall,
                    color = if (selected) palette.mintDeep else palette.ink,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        androidx.compose.material3.Text(
            text = label,
            style = type.label,
            color = palette.inkFaint,
        )
        androidx.compose.material3.Text(
            text = value,
            style = type.body,
            color = palette.ink,
            maxLines = 3,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
    }
}


@Composable
private fun TagsEditor(task: DownloadTask) {
    val container = LocalContext.current.appContainer
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    var draft by remember(task.id) { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        androidx.compose.material3.Text(
            text = "Tags",
            style = type.label,
            color = palette.inkFaint,
        )
        if (task.tags.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                task.tags.forEach { tag ->
                    SoftChip(
                        label = tag,
                        selected = true,
                        container = tagContainer(tag),
                        contentColor = tagAccent(tag),
                        onClick = {
                            scope.launch {
                                container.downloadRepository.setTags(task.id, task.tags - tag)
                            }
                        },
                    )
                }
            }
        }
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ColumnCard(Modifier.weight(1f), outlined = true) {
                androidx.compose.foundation.text.BasicTextField(
                    value = draft,
                    onValueChange = { draft = it.replace(',', ' ').take(24) },
                    singleLine = true,
                    textStyle = type.bodySmall.copy(color = palette.ink),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    decorationBox = { inner ->
                        androidx.compose.foundation.layout.Box {
                            if (draft.isEmpty()) {
                                androidx.compose.material3.Text(
                                    text = "New tag",
                                    style = type.bodySmall,
                                    color = palette.inkFaint,
                                )
                            }
                            inner()
                        }
                    },
                )
            }
            PillButton(
                label = "Tag",
                compact = true,
                enabled = draft.isNotBlank() && draft.trim() !in task.tags,
                onClick = {
                    scope.launch {
                        container.downloadRepository.setTags(task.id, task.tags + draft.trim())
                    }
                    draft = ""
                },
            )
        }
    }
}

private fun previewTorrent(
    context: android.content.Context,
    task: DownloadTask,
) {
    val container = context.appContainer
    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
        val source = com.nimbus.downloader.core.domain.engine.TorrentSource.Magnet(task.url)
            .takeIf { task.url.startsWith("magnet:") }
            ?: com.nimbus.downloader.core.domain.engine.TorrentSource.TorrentFile(task.url)
        val file = runCatching {
            container.torrentEngine.previewFile(source)
        }.getOrNull()
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
            if (file == null) {
                android.widget.Toast.makeText(
                    context,
                    "Nothing to preview yet \u2014 pieces still arriving",
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
                return@withContext
            }
            val extension = file.extension.lowercase()
            val mime = android.webkit.MimeTypeMap.getSingleton()
                .getMimeTypeFromExtension(extension) ?: "video/*"
            val uri = androidx.core.content.FileProvider.getUriForFile(
                context,
                "${context.packageName}.files",
                file,
            )
            runCatching {
                context.startActivity(
                    android.content.Intent(android.content.Intent.ACTION_VIEW)
                        .setDataAndType(uri, mime)
                        .addFlags(
                            android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                                android.content.Intent.FLAG_ACTIVITY_NEW_TASK,
                        ),
                )
            }.onFailure {
                android.widget.Toast.makeText(
                    context,
                    "No player found for this file",
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }
}
