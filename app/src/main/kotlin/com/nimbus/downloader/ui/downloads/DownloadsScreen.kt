package com.nimbus.downloader.ui.downloads

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
import androidx.compose.foundation.background
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nimbus.downloader.core.designsystem.components.EmptyState
import com.nimbus.downloader.core.designsystem.components.GhostButton
import com.nimbus.downloader.core.designsystem.components.LargeTopBar
import com.nimbus.downloader.core.designsystem.components.RoundIconButton
import com.nimbus.downloader.core.designsystem.components.SoftChip
import com.nimbus.downloader.core.designsystem.theme.NimbusThemeValues
import com.nimbus.downloader.core.domain.model.TaskStatus
import com.nimbus.downloader.di.appContainer
import com.nimbus.downloader.ui.components.TaskCard
import com.nimbus.downloader.ui.components.tagAccent
import com.nimbus.downloader.ui.components.tagContainer

@Composable
fun DownloadsScreen(onSelectTask: (Long) -> Unit) {
    val container = LocalContext.current.appContainer
    val viewModel: DownloadsViewModel = viewModel { DownloadsViewModel(container) }
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val segmentMap by viewModel.segmentFractions.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val selection by viewModel.selection.collectAsStateWithLifecycle()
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

        val tags by viewModel.availableTags.collectAsStateWithLifecycle()
        val activeTag by viewModel.tagFilter.collectAsStateWithLifecycle()
        if (tags.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                tags.forEach { tag ->
                    SoftChip(
                        label = tag,
                        selected = activeTag == tag,
                        container = tagContainer(tag),
                        contentColor = tagAccent(tag),
                        onClick = { viewModel.setTagFilter(if (activeTag == tag) null else tag) },
                    )
                }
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
            GhostButton(
                label = if (selection.isEmpty()) "Select" else "Cancel",
                icon = Icons.Rounded.Checklist,
                onClick = {
                    if (selection.isEmpty()) {
                        tasks.firstOrNull()?.let { viewModel.enterSelection(it.id) }
                    } else {
                        viewModel.clearSelection()
                    }
                },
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
            ReorderableQueue(
                tasks = tasks,
                segmentMap = segmentMap,
                selection = selection,
                onSelectTask = onSelectTask,
                onToggleSelect = viewModel::toggleSelected,
                onLongPress = viewModel::enterSelection,
                onPause = viewModel::pause,
                onResume = viewModel::resume,
                onRemove = viewModel::remove,
                onReorder = viewModel::reorder,
                modifier = Modifier.weight(1f),
            )
        }
        }
        if (selection.isNotEmpty()) {
            SelectionBar(
                count = selection.size,
                onPause = viewModel::pauseSelected,
                onResume = viewModel::resumeSelected,
                onRemove = viewModel::removeSelected,
                onClear = viewModel::clearSelection,
                modifier = Modifier
                    .align(androidx.compose.ui.Alignment.BottomCenter)
                    .padding(bottom = 88.dp),
            )
        }
        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(androidx.compose.ui.Alignment.BottomCenter)
                .padding(bottom = if (selection.isEmpty()) 96.dp else 152.dp),
        )
    }
}

@Composable
private fun SelectionBar(
    count: Int,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRemove: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(24.dp))
            .background(palette.ink)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = "$count selected",
            style = type.titleSmall,
            color = palette.background,
            modifier = Modifier.weight(1f),
        )
        RoundIconButton(icon = Icons.Rounded.Close, contentDescription = "Clear selection", tint = palette.background, onClick = onClear)
        RoundIconButton(icon = Icons.Rounded.Pause, contentDescription = "Pause selected", tint = palette.background, onClick = onPause)
        RoundIconButton(icon = Icons.Rounded.PlayArrow, contentDescription = "Resume selected", tint = palette.background, onClick = onResume)
        RoundIconButton(icon = Icons.Rounded.Delete, contentDescription = "Remove selected", tint = palette.background, onClick = onRemove)
    }
}

@Composable
private fun ReorderableQueue(
    tasks: List<com.nimbus.downloader.core.domain.model.DownloadTask>,
    segmentMap: Map<Long, List<Float>>,
    selection: Set<Long>,
    onSelectTask: (Long) -> Unit,
    onToggleSelect: (Long) -> Unit,
    onLongPress: (Long) -> Unit,
    onPause: (Long) -> Unit,
    onResume: (Long) -> Unit,
    onRemove: (Long) -> Unit,
    onReorder: (List<Long>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val selecting = selection.isNotEmpty()
    var dragId by remember { mutableStateOf<Long?>(null) }
    var dragOffsetY by remember { mutableStateOf(0f) }
    var order by remember { mutableStateOf(tasks) }
    val centers = remember { mutableStateMapOf<Long, Float>() }

    LaunchedEffect(tasks) {
        if (dragId == null) order = tasks
    }

    val resolveSwaps = resolveSwaps@{
        val id = dragId ?: return@resolveSwaps
        val list = order.toMutableList()
        while (true) {
            val index = list.indexOfFirst { it.id == id }
            if (index < 0) break
            val target = if (dragOffsetY > 0) index + 1 else index - 1
            if (target !in list.indices) break
            val myCenter = centers[id] ?: break
            val neighbor = list[target]
            val neighborCenter = centers[neighbor.id] ?: break
            val visualCenter = myCenter + dragOffsetY
            val crossed = if (dragOffsetY > 0) visualCenter > neighborCenter else visualCenter < neighborCenter
            if (!crossed) break
            dragOffsetY -= neighborCenter - myCenter
            val dragged = list[index]
            list[index] = neighbor
            list[target] = dragged
        }
        order = list
        Unit
    }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 4.dp,
            bottom = 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(order, key = { it.id }) { item ->
            val task = tasks.firstOrNull { it.id == item.id } ?: item
            val dragModifier = if (task.status == TaskStatus.QUEUED && !selecting) {
                Modifier.pointerInput("reorder") {
                    detectDragGesturesAfterLongPress(
                        onDragStart = {
                            dragId = task.id
                            dragOffsetY = 0f
                            order = tasks
                        },
                        onDrag = { change, amount ->
                            change.consume()
                            dragOffsetY += amount.y
                            resolveSwaps()
                        },
                        onDragEnd = {
                            onReorder(order.map { it.id })
                            dragId = null
                            dragOffsetY = 0f
                        },
                        onDragCancel = {
                            dragId = null
                            dragOffsetY = 0f
                        },
                    )
                }
            } else {
                null
            }
            Box(
                modifier = Modifier
                    .zIndex(if (dragId == task.id) 1f else 0f)
                    .graphicsLayer {
                        translationY = if (dragId == task.id) dragOffsetY else 0f
                        shadowElevation = if (dragId == task.id) 24f else 0f
                    }
                    .onGloballyPositioned { coordinates ->
                        centers[task.id] = coordinates.positionInRoot().y + coordinates.size.height / 2f
                    },
            ) {
                TaskCard(
                    task = task,
                    segments = segmentMap[task.id],
                    onClick = {
                        if (selecting) onToggleSelect(task.id) else onSelectTask(task.id)
                    },
                    onPause = { onPause(task.id) },
                    onResume = { onResume(task.id) },
                    onRemove = { onRemove(task.id) },
                    dragHandleModifier = dragModifier?.padding(horizontal = 8.dp),
                    selected = if (selecting) task.id in selection else null,
                    // Long-press on a draggable queued card starts a reorder drag;
                    // firing selection there too would yank the screen into
                    // select mode mid-drag, so only non-draggable cards opt in.
                    onLongClick = if (dragModifier == null) {
                        { onLongPress(task.id) }
                    } else {
                        null
                    },
                )
            }
        }
    }
}
