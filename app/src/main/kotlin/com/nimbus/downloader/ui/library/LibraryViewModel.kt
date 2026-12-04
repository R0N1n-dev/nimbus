package com.nimbus.downloader.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nimbus.downloader.core.data.lan.LanShareServer
import com.nimbus.downloader.core.domain.model.DownloadTask
import com.nimbus.downloader.core.domain.model.DownloadType
import com.nimbus.downloader.core.domain.model.TaskStatus
import com.nimbus.downloader.di.AppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class LibraryCategory(val label: String) {
    ALL("All"),
    VIDEO("Video"),
    FILE("Files"),
    TORRENT("Torrents"),
}

sealed interface LanShareState {
    data object Idle : LanShareState
    data class Running(val indexUrl: String, val urls: List<String>) : LanShareState
    data class Failed(val message: String) : LanShareState
}

@OptIn(FlowPreview::class)
class LibraryViewModel(private val container: AppContainer) : ViewModel() {

    val query = MutableStateFlow("")
    val category = MutableStateFlow(LibraryCategory.ALL)

    private var lanServer: LanShareServer? = null
    private val _lanShare = MutableStateFlow<LanShareState>(LanShareState.Idle)
    val lanShare: StateFlow<LanShareState> = _lanShare.asStateFlow()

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

    fun startSharing() = viewModelScope.launch {
        if (_lanShare.value is LanShareState.Running) return@launch
        _lanShare.value = LanShareState.Idle
        val shareable = withContext(Dispatchers.IO) {
            container.downloadRepository.observeAll().first()
                .filter { it.status == TaskStatus.COMPLETED }
                .mapNotNull { task ->
                    val path = task.destinationPath ?: return@mapNotNull null
                    if (path.startsWith("content://")) return@mapNotNull null
                    val file = File(path)
                    if (!file.exists() || !file.isFile) return@mapNotNull null
                    LanShareServer.Share(
                        file = file,
                        displayName = task.fileName ?: task.title.ifEmpty { file.name },
                        mimeType = task.mimeType,
                    )
                }
        }
        if (shareable.isEmpty()) {
            _lanShare.value = LanShareState.Failed("No finished downloads to share")
            return@launch
        }
        val server = LanShareServer()
        runCatching { withContext(Dispatchers.IO) { server.start(shareable) } }.fold(
            onSuccess = {
                lanServer = server
                val host = withContext(Dispatchers.IO) {
                    LanShareServer.localLanAddress()?.hostAddress ?: "127.0.0.1"
                }
                val urls = server.tokens().map { server.urlFor(it, host) }
                _lanShare.value = LanShareState.Running(
                    indexUrl = "http://$host:${server.boundPort}/",
                    urls = urls,
                )
            },
            onFailure = {
                _lanShare.value = LanShareState.Failed(it.message ?: "Could not start the share server")
            },
        )
    }

    fun stopSharing() {
        lanServer?.stop()
        lanServer = null
        _lanShare.value = LanShareState.Idle
    }

    override fun onCleared() {
        stopSharing()
    }
}
