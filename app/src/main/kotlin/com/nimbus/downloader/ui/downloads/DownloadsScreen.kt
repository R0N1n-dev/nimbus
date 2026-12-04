package com.nimbus.downloader.ui.downloads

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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nimbus.downloader.core.designsystem.components.EmptyState
import com.nimbus.downloader.core.designsystem.components.GhostButton
import com.nimbus.downloader.core.designsystem.components.LargeTopBar
import com.nimbus.downloader.core.designsystem.components.SoftChip
import com.nimbus.downloader.di.appContainer
import com.nimbus.downloader.ui.components.TaskCard

@Composable
fun DownloadsScreen(onSelectTask: (Long) -> Unit) {
    val container = LocalContext.current.appContainer
    val viewModel: DownloadsViewModel = viewModel { DownloadsViewModel(container) }
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val segmentMap by viewModel.segmentFractions.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.events.collect { message ->
            val result = snackbar.showSnackbar(message, actionLabel = "Undo")
            if (result == SnackbarResult.ActionPerformed) viewModel.undoRemove()
        }
    }

    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
        LargeTopBar(
            title = "Queue",
            subtitle = "${tasks.size} shown",
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            QueueFilter.entries.forEach { candidate ->
                SoftChip(
                    label = candidate.label,
                    selected = filter == candidate,
                    onClick = { viewModel.setFilter(candidate) },
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GhostButton(
                label = "Pause all",
                icon = Icons.Rounded.Pause,
                onClick = viewModel::pauseAll,
            )
            GhostButton(
                label = "Resume all",
                icon = Icons.Rounded.PlayArrow,
                onClick = viewModel::resumeAll,
            )
        }

        if (tasks.isEmpty()) {
            Box(Modifier.weight(1f), contentAlignment = androidx.compose.ui.Alignment.Center) {
                EmptyState(
                    icon = Icons.Rounded.Download,
                    title = "Nothing here",
                    body = "Downloads you add will appear in the queue.",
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
                    top = 4.dp,
                    bottom = 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(tasks, key = { it.id }) { task ->
                    TaskCard(
                        task = task,
                        segments = segmentMap[task.id],
                        onClick = { onSelectTask(task.id) },
                        onPause = { viewModel.pause(task.id) },
                        onResume = { viewModel.resume(task.id) },
                        onRemove = { viewModel.remove(task.id) },
                    )
                }
            }
        }
        }
        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(androidx.compose.ui.Alignment.BottomCenter)
                .padding(bottom = 96.dp),
        )
    }
}
