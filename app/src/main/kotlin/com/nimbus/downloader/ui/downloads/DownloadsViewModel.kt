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
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class QueueFilter(val label: String) {
    ALL("All"),
    RUNNING("Running"),
    DONE("Done"),
    FAILED("Failed"),
}

class DownloadsViewModel(private val container: AppContainer) : ViewModel() {

    val filter = MutableStateFlow(QueueFilter.ALL)

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events = _events.asSharedFlow()

    private var lastRemoved: DownloadTask? = null

    val segmentFractions: StateFlow<Map<Long, List<Float>>> get() = container.coordinator.segmentFractions

    val tasks: StateFlow<List<DownloadTask>> =
        combine(container.downloadRepository.observeAll(), filter) { all, selected ->
            val visible = when (selected) {
                QueueFilter.ALL -> all
                QueueFilter.RUNNING -> all.filter {
                    it.status in setOf(
                        com.nimbus.downloader.core.domain.model.TaskStatus.QUEUED,
                        com.nimbus.downloader.core.domain.model.TaskStatus.DOWNLOADING,
                        com.nimbus.downloader.core.domain.model.TaskStatus.FETCHING_METADATA,
                        com.nimbus.downloader.core.domain.model.TaskStatus.PAUSED,
                    )
                }

                QueueFilter.DONE -> all.filter {
                    it.status == com.nimbus.downloader.core.domain.model.TaskStatus.COMPLETED
                }

                QueueFilter.FAILED -> all.filter {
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
        lastRemoved = container.downloadRepository.get(id)
        container.downloadRepository.remove(id)
        _events.tryEmit("Removed from queue")
    }

    fun undoRemove() = viewModelScope.launch {
        lastRemoved?.let { task ->
            container.downloadRepository.update(task)
            _events.tryEmit("Restored")
        }
        lastRemoved = null
    }

    fun pauseAll() = viewModelScope.launch { container.downloadRepository.pauseAll() }

    fun resumeAll() = viewModelScope.launch { container.downloadRepository.resumeAll() }

    fun reorder(ids: List<Long>) = viewModelScope.launch {
        container.downloadRepository.reorder(ids)
    }
}
