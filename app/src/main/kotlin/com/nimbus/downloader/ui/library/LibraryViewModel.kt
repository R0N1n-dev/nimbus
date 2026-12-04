package com.nimbus.downloader.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nimbus.downloader.core.domain.model.DownloadTask
import com.nimbus.downloader.core.domain.model.DownloadType
import com.nimbus.downloader.core.domain.model.TaskStatus
import com.nimbus.downloader.di.AppContainer
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.stateIn

enum class LibraryCategory(val label: String) {
    ALL("All"),
    VIDEO("Video"),
    FILE("Files"),
    TORRENT("Torrents"),
}

@OptIn(FlowPreview::class)
class LibraryViewModel(private val container: AppContainer) : ViewModel() {

    val query = MutableStateFlow("")
    val category = MutableStateFlow(LibraryCategory.ALL)

    val results: StateFlow<List<DownloadTask>> =
        combine(
            container.downloadRepository.observeAll(),
            query.debounce(200),
            category,
        ) { all, text, selected ->
            val completed = all.filter { it.status == TaskStatus.COMPLETED }
            val byCategory = when (selected) {
                LibraryCategory.ALL -> completed
                LibraryCategory.VIDEO -> completed.filter { it.type == DownloadType.VIDEO }
                LibraryCategory.FILE -> completed.filter { it.type == DownloadType.FILE }
                LibraryCategory.TORRENT -> completed.filter { it.type == DownloadType.TORRENT }
            }
            val trimmed = text.trim()
            if (trimmed.isEmpty()) {
                byCategory
            } else {
                byCategory.filter { task ->
                    task.title.contains(trimmed, ignoreCase = true) ||
                        (task.fileName?.contains(trimmed, ignoreCase = true) ?: false)
                }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(3_000), emptyList())

    fun setCategory(value: LibraryCategory) {
        category.value = value
    }
}
