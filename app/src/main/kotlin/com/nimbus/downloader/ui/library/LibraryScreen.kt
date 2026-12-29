package com.nimbus.downloader.ui.library

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nimbus.downloader.core.designsystem.components.ColumnCard
import com.nimbus.downloader.core.designsystem.components.EmptyState
import com.nimbus.downloader.core.designsystem.components.GhostButton
import com.nimbus.downloader.core.designsystem.components.IconTile
import com.nimbus.downloader.core.designsystem.components.LargeTopBar
import com.nimbus.downloader.core.designsystem.components.RoundIconButton
import com.nimbus.downloader.core.designsystem.components.PillButton
import com.nimbus.downloader.core.designsystem.components.SoftCard
import com.nimbus.downloader.core.designsystem.components.SoftChip
import com.nimbus.downloader.core.designsystem.format.Format
import com.nimbus.downloader.core.designsystem.theme.NimbusThemeValues
import com.nimbus.downloader.core.domain.model.DownloadTask
import com.nimbus.downloader.core.domain.model.DownloadType
import com.nimbus.downloader.di.appContainer
import com.nimbus.downloader.ui.components.QrCode
import com.nimbus.downloader.ui.components.accentFor
import com.nimbus.downloader.ui.components.containerFor
import com.nimbus.downloader.ui.components.typeIcon
import com.nimbus.downloader.ui.components.typeLabel
import java.io.File

@Composable
fun LibraryScreen() {
    val container = LocalContext.current.appContainer
    val viewModel: LibraryViewModel = viewModel { LibraryViewModel(container) }
    val results by viewModel.results.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val category by viewModel.category.collectAsStateWithLifecycle()
    val lanShare by viewModel.lanShare.collectAsStateWithLifecycle()
    val storage by viewModel.storage.collectAsStateWithLifecycle()
    val sweep by viewModel.sweep.collectAsStateWithLifecycle()
    val context = LocalContext.current

    Column(Modifier.fillMaxSize()) {
        LargeTopBar(title = "Library", subtitle = "${results.size} saved")

        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SearchField(value = query, onValueChange = { viewModel.query.value = it })
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LibraryCategory.entries.forEach { candidate ->
                    SoftChip(
                        label = candidate.label,
                        selected = category == candidate,
                        onClick = { viewModel.setCategory(candidate) },
                    )
                }
            }
            var openTool by remember { mutableStateOf<String?>(null) }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SoftChip(
                    label = "Share on Wi-Fi",
                    selected = openTool == "share",
                    onClick = { openTool = if (openTool == "share") null else "share" },
                )
                SoftChip(
                    label = "Storage",
                    selected = openTool == "storage",
                    onClick = { openTool = if (openTool == "storage") null else "storage" },
                )
                SoftChip(
                    label = "Integrity",
                    selected = openTool == "integrity",
                    onClick = { openTool = if (openTool == "integrity") null else "integrity" },
                )
            }
            when (openTool) {
                "share" -> LanShareCard(
                    state = lanShare,
                    onStart = viewModel::startSharing,
                    onStop = viewModel::stopSharing,
                )
                "storage" -> StorageCard(stats = storage, onClean = viewModel::cleanCompleted)
                "integrity" -> IntegrityCard(state = sweep, onSweep = viewModel::runIntegritySweep)
            }
        }

        if (results.isEmpty()) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                EmptyState(
                    icon = Icons.Rounded.VideoLibrary,
                    title = "Library is empty",
                    body = "Finished downloads land here, ready to open.",
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 12.dp,
                    bottom = 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(results, key = { it.id }) { task ->
                    LibraryCard(
                        task = task,
                        onClick = { openSavedFile(context, task) },
                    )
                }
            }
        }
    }
}

@Composable
private fun LanShareCard(
    state: LanShareState,
    onStart: () -> Unit,
    onStop: () -> Unit,
) {
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    val running = state is LanShareState.Running
    val subtitle = when (state) {
        is LanShareState.Running -> "Anyone on your network can grab ${state.urls.size} files"
        is LanShareState.Failed -> state.message
        else -> "Serve finished downloads over your local network"
    }
    ColumnCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Share on Wi-Fi", style = type.title, color = palette.ink)
                    Text(
                        text = subtitle,
                        style = type.bodySmall,
                        color = palette.inkMuted,
                    )
                }
                if (running) {
                    GhostButton(label = "Stop", onClick = onStop, contentColor = palette.roseDeep)
                } else {
                    PillButton(label = "Share", onClick = onStart, compact = true)
                }
            }
            if (state is LanShareState.Running) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    QrCode(
                        content = state.indexUrl,
                        tint = palette.ink,
                        modifier = Modifier.size(120.dp),
                    )
                    Column(
                        Modifier
                            .weight(1f)
                            .padding(start = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "Scan to open",
                            style = type.titleSmall,
                            color = palette.ink,
                        )
                        Text(
                            text = state.indexUrl,
                            style = type.bodySmall,
                            color = palette.inkMuted,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryCard(task: DownloadTask, onClick: () -> Unit) {
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    SoftCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        IconTile(
            icon = typeIcon(task.type),
            container = containerFor(task.type),
            tint = accentFor(task.type),
            modifier = Modifier.padding(start = 16.dp),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = task.fileName ?: task.title,
                style = type.title,
                color = palette.ink,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
            val completedText = task.completedAt?.let { completedAt ->
                remember(completedAt) {
                    java.text.SimpleDateFormat("MMM d", java.util.Locale.getDefault())
                        .format(java.util.Date(completedAt))
                }
            }
            Text(
                text = listOfNotNull(
                    if (task.totalBytes > 0) Format.bytes(task.totalBytes) else null,
                    completedText,
                ).joinToString(" · ").ifEmpty { task.title },
                style = type.bodySmall,
                color = palette.inkMuted,
                maxLines = 1,
            )
        }
    }
}

private fun openSavedFile(context: android.content.Context, task: DownloadTask) {
    runCatching {
        val path = task.destinationPath ?: return
        if (path.startsWith("content://")) {
            context.startActivity(
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(android.net.Uri.parse(path), task.mimeType ?: "*/*")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } else {
            val file = File(path)
            if (!file.exists()) return
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
            context.startActivity(
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, task.mimeType ?: "*/*")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}

@Composable
private fun StorageCard(stats: StorageStats, onClean: () -> Unit) {
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    var confirmClean by remember { mutableStateOf(false) }

    SoftCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Storage",
                        style = type.title,
                        color = palette.ink,
                    )
                    Text(
                        text = "${Format.bytes(stats.totalBytes)} across ${stats.completedCount} finished downloads",
                        style = type.bodySmall,
                        color = palette.inkMuted,
                    )
                }
                GhostButton(
                    label = if (confirmClean) "Confirm" else "Clean up",
                    enabled = stats.completedCount > 0,
                    onClick = {
                        if (confirmClean) {
                            onClean()
                            confirmClean = false
                        } else {
                            confirmClean = true
                        }
                    },
                )
            }
            val typeOrder = listOf(
                DownloadType.VIDEO,
                DownloadType.FILE,
                DownloadType.TORRENT,
            )
            typeOrder.forEach { downloadType ->
                val bytes = stats.perTypeBytes[downloadType]
                if (bytes != null && bytes > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = typeIcon(downloadType),
                            contentDescription = null,
                            tint = accentFor(downloadType),
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = typeLabel(downloadType),
                            style = type.bodySmall,
                            color = palette.inkMuted,
                            modifier = Modifier
                                .padding(start = 8.dp)
                                .weight(1f),
                        )
                        Text(
                            text = Format.bytes(bytes),
                            style = type.titleSmall,
                            color = palette.ink,
                        )
                    }
                }
            }
            if (stats.biggest.isNotEmpty()) {
                Text(
                    text = "Biggest: " + stats.biggest.joinToString(", ") { it.title.ifEmpty { it.fileName.orEmpty() } },
                    style = type.bodySmall,
                    color = palette.inkMuted,
                    maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun IntegrityCard(
    state: SweepState,
    onSweep: () -> Unit,
) {
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    SoftCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Integrity",
                        style = type.title,
                        color = palette.ink,
                    )
                    Text(
                        text = when {
                            state.running ->
                                if (state.total > 0) {
                                    "Sweeping\u2026 ${state.checked}/${state.total}"
                                } else {
                                    "Starting sweep\u2026"
                                }
                            state.failedTitles.isEmpty() && state.checked > 0 ->
                                "${state.checked} files verified, all checksums match"
                            state.failedTitles.isNotEmpty() ->
                                "${state.checked - state.failedTitles.size}/${state.checked} passed \u00b7 " +
                                    state.failedTitles.take(2).joinToString(", ")
                            else -> "Re-verify checksums of finished downloads"
                        },
                        style = type.bodySmall,
                        color = palette.inkMuted,
                    )
                }
                PillButton(
                    label = if (state.running) "Sweeping" else "Sweep",
                    enabled = !state.running,
                    onClick = onSweep,
                )
            }
        }
    }
}

@Composable
private fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
) {
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(palette.surface),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = palette.inkMuted,
            modifier = Modifier
                .padding(start = 18.dp)
                .size(20.dp),
        )
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(
                    text = "Search your downloads",
                    style = type.body,
                    color = palette.inkFaint,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                textStyle = type.body.copy(color = palette.ink),
                cursorBrush = SolidColor(palette.mintDeep),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
            )
        }
        if (value.isNotEmpty()) {
            RoundIconButton(
                icon = Icons.Rounded.Close,
                contentDescription = "Clear search",
                tint = palette.inkMuted,
                container = Color.Transparent,
                modifier = Modifier.padding(end = 8.dp),
                onClick = { onValueChange("") },
            )
        }
    }
}
