package com.nimbus.downloader.ui.library

import android.content.Intent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nimbus.downloader.core.designsystem.components.EmptyState
import com.nimbus.downloader.core.designsystem.components.IconTile
import com.nimbus.downloader.core.designsystem.components.LargeTopBar
import com.nimbus.downloader.core.designsystem.components.SoftCard
import com.nimbus.downloader.core.designsystem.components.SoftChip
import com.nimbus.downloader.core.designsystem.format.Format
import com.nimbus.downloader.core.designsystem.theme.NimbusThemeValues
import com.nimbus.downloader.core.domain.model.DownloadTask
import com.nimbus.downloader.di.appContainer
import com.nimbus.downloader.ui.components.accentFor
import com.nimbus.downloader.ui.components.containerFor
import com.nimbus.downloader.ui.components.typeIcon
import java.io.File

@Composable
fun LibraryScreen() {
    val container = LocalContext.current.appContainer
    val viewModel: LibraryViewModel = viewModel { LibraryViewModel(container) }
    val results by viewModel.results.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val category by viewModel.category.collectAsStateWithLifecycle()
    val context = LocalContext.current

    Column(Modifier.fillMaxSize()) {
        LargeTopBar(title = "Library", subtitle = "${results.size} saved")

        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            com.nimbus.downloader.core.designsystem.components.BigPasteField(
                value = query,
                onValueChange = { viewModel.query.value = it },
                onSubmit = {},
                placeholder = "Search your downloads",
            )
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
            Text(
                text = listOfNotNull(
                    if (task.totalBytes > 0) Format.bytes(task.totalBytes) else null,
                    task.completedAt?.let {
                        java.text.SimpleDateFormat("MMM d", java.util.Locale.getDefault()).format(java.util.Date(it))
                    },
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
