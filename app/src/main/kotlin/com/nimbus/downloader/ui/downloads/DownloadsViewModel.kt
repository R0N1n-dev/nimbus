package com.nimbus.downloader.ui.downloads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nimbus.downloader.core.domain.model.DownloadTask
import com.nimbus.downloader.di.AppContainer
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

enum class QueueFilter(val label: String) {
    ALL("All"),
    RUNNING("Running"),
    DONE("Done"),
    FAILED("Failed"),
}

class DownloadsViewModel(private val container: AppContainer) : ViewModel() {

    val filter = MutableStateFlow(QueueFilter.ALL)

    val tagFilter = MutableStateFlow<String?>(null)

    fun setTagFilter(tag: String?) {
        tagFilter.value = tag
    }

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events = _events.asSharedFlow()

    private val _selection = MutableStateFlow<Set<Long>>(emptySet())
    val selection: StateFlow<Set<Long>> = _selection.asStateFlow()

    private var lastRemoved: List<DownloadTask> = emptyList()

    val segmentFractions: StateFlow<Map<Long, List<Float>>> get() = container.coordinator.segmentFractions

    val tasks: StateFlow<List<DownloadTask>> =
        combine(
            container.downloadRepository.observeAll(),
            filter,
            tagFilter,
        ) { all, selected, tag ->
            val byTag = if (tag == null) all else all.filter { tag in it.tags }
            val visible = when (selected) {
                QueueFilter.ALL -> byTag
                QueueFilter.RUNNING -> byTag.filter {
                    it.status in setOf(
                        com.nimbus.downloader.core.domain.model.TaskStatus.QUEUED,
                        com.nimbus.downloader.core.domain.model.TaskStatus.DOWNLOADING,
                        com.nimbus.downloader.core.domain.model.TaskStatus.FETCHING_METADATA,
                        com.nimbus.downloader.core.domain.model.TaskStatus.PAUSED,
                    )
                }

                QueueFilter.DONE -> byTag.filter {
                    it.status == com.nimbus.downloader.core.domain.model.TaskStatus.COMPLETED
                }

                QueueFilter.FAILED -> byTag.filter {
                    it.status == com.nimbus.downloader.core.domain.model.TaskStatus.FAILED
                }
            }
            visible.sortedWith(
                compareByDescending<DownloadTask> { it.priority }
                    .thenByDescending { it.createdAt },
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(3_000), emptyList())

    fun setFilter(value: QueueFilter) {
        filter.value = value
    }

    fun pause(id: Long) = viewModelScope.launch { container.downloadRepository.pause(id) }

    fun resume(id: Long) = viewModelScope.launch { container.downloadRepository.resume(id) }

    fun remove(id: Long) = viewModelScope.launch {
        val removed = container.downloadRepository.get(id)
        lastRemoved = listOfNotNull(removed)
        container.downloadRepository.remove(id)
        _events.tryEmit("Removed from queue")
    }

    fun undoRemove() = viewModelScope.launch {
        if (lastRemoved.isNotEmpty()) {
            lastRemoved.forEach { container.downloadRepository.update(it) }
            _events.tryEmit("Restored")
        }
        lastRemoved = emptyList()
    }

    fun pauseAll() = viewModelScope.launch { container.downloadRepository.pauseAll() }

    fun resumeAll() = viewModelScope.launch { container.downloadRepository.resumeAll() }

    val availableTags: StateFlow<List<String>> = container.downloadRepository.observeAll()
        .map { all ->
            all.flatMap { it.tags }.distinct().sorted()
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(3_000), emptyList())

    fun reorder(ids: List<Long>) = viewModelScope.launch {
        container.downloadRepository.reorder(ids)
    }

    fun enterSelection(id: Long) {
        val current = _selection.value
        if (current.isNotEmpty()) {
            toggleSelected(id)
        } else {
            _selection.value = setOf(id)
        }
    }

    fun toggleSelected(id: Long) {
        _selection.value = if (id in _selection.value) {
            _selection.value - id
        } else {
            _selection.value + id
        }
    }

    fun clearSelection() {
        _selection.value = emptySet()
    }

    fun pauseSelected() = viewModelScope.launch {
        _selection.value.forEach { container.downloadRepository.pause(it) }
        clearSelection()
    }

    fun resumeSelected() = viewModelScope.launch {
        _selection.value.forEach { container.downloadRepository.resume(it) }
        clearSelection()
    }

    fun removeSelected() = viewModelScope.launch {
        val doomed = _selection.value
        lastRemoved = doomed.mapNotNull { container.downloadRepository.get(it) }
        doomed.forEach { container.downloadRepository.remove(it) }
        clearSelection()
        _events.tryEmit("Removed ${lastRemoved.size} downloads")
    }
}
