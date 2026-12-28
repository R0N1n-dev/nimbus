package com.nimbus.downloader.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nimbus.downloader.core.data.lan.LanShareServer
import com.nimbus.downloader.core.domain.checksum.ChecksumEngine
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
import kotlinx.coroutines.flow.map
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

data class StorageStats(
    val totalBytes: Long = 0L,
    val completedCount: Int = 0,
    val perTypeBytes: Map<DownloadType, Long> = emptyMap(),
    val biggest: List<DownloadTask> = emptyList(),
)

data class SweepState(
    val running: Boolean = false,
    val checked: Int = 0,
    val total: Int = 0,
    val failedTitles: List<String> = emptyList(),
)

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

    val storage: StateFlow<StorageStats> = container.downloadRepository.observeAll()
        .map { all ->
            val completed = all.filter { it.status == TaskStatus.COMPLETED }
            val bytesOf = { task: DownloadTask ->
                if (task.totalBytes > 0) task.totalBytes else task.downloadedBytes
            }
            StorageStats(
                totalBytes = completed.sumOf(bytesOf),
                completedCount = completed.size,
                perTypeBytes = completed.groupBy { it.type }
                    .mapValues { (_, tasks) -> tasks.sumOf(bytesOf) },
                biggest = completed.sortedByDescending(bytesOf).take(3),
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(3_000), StorageStats())

    fun cleanCompleted() = viewModelScope.launch {
        val doomed = container.downloadRepository.observeAll().first()
            .filter { it.status == TaskStatus.COMPLETED }
        withContext(Dispatchers.IO) {
            doomed.forEach { task ->
                val path = task.destinationPath ?: return@forEach
                runCatching {
                    if (path.startsWith("content://")) {
                        container.appContext.contentResolver.delete(
                            android.net.Uri.parse(path),
                            null,
                            null,
                        )
                    } else {
                        val file = File(path)
                        if (file.exists()) file.deleteRecursively()
                    }
                }
            }
        }
        container.downloadRepository.clearCompleted()
    }

    private val _sweep = MutableStateFlow(SweepState())
    val sweep: StateFlow<SweepState> = _sweep.asStateFlow()

    fun runIntegritySweep() {
        if (_sweep.value.running) return
        viewModelScope.launch {
            _sweep.value = SweepState(running = true)
            val targets = withContext(Dispatchers.IO) {
                container.downloadRepository.observeAll().first()
                    .filter { it.status == TaskStatus.COMPLETED }
                    .filter { it.checksum != null }
                    .filter { !it.destinationPath.isNullOrBlank() }
            }
            val failed = mutableListOf<String>()
            targets.forEachIndexed { index, task ->
                val checksum = task.checksum
                val path = task.destinationPath
                if (checksum == null || path == null) return@forEachIndexed
                val actual = when {
                    path.startsWith("content://") -> runCatching {
                        container.appContext.contentResolver
                            .openInputStream(android.net.Uri.parse(path))
                            ?.use { ChecksumEngine.compute(it, checksum.algorithm) }
                    }.getOrNull()
                    File(path).isFile -> runCatching {
                        File(path).inputStream().use {
                            ChecksumEngine.compute(it, checksum.algorithm)
                        }
                    }.getOrNull()
                    else -> null
                }
                val expected = checksum.expected ?: checksum.actual
                if (actual == null || !actual.equals(expected, ignoreCase = true)) {
                    failed += task.title
                }
                _sweep.value = _sweep.value.copy(checked = index + 1, total = targets.size)
            }
            _sweep.value = SweepState(
                running = false,
                checked = targets.size,
                total = targets.size,
                failedTitles = failed,
            )
        }
    }

    fun startSharing() = viewModelScope.launch {
        if (_lanShare.value is LanShareState.Running) return@launch
        _lanShare.value = LanShareState.Idle
        val shareable = withContext(Dispatchers.IO) {
            container.downloadRepository.observeAll().first()
                .filter { it.status == TaskStatus.COMPLETED }
                .mapNotNull { task ->
                    val path = task.destinationPath ?: return@mapNotNull null
                    if (path.startsWith("content://")) {
                        val uri = android.net.Uri.parse(path)
                        val resolver = container.appContext.contentResolver
                        val size = runCatching {
                            resolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
                        }.getOrNull() ?: -1L
                        if (size < 0) return@mapNotNull null
                        LanShareServer.Share(
                            displayName = task.fileName ?: task.title.ifEmpty { "download" },
                            mimeType = task.mimeType,
                            sizeBytes = size,
                        ) { runCatching { resolver.openInputStream(uri) }.getOrNull() }
                    } else {
                        val file = File(path)
                        if (!file.exists() || !file.isFile) return@mapNotNull null
                        LanShareServer.Share(
                            file = file,
                            displayName = task.fileName ?: task.title.ifEmpty { file.name },
                            mimeType = task.mimeType,
                        )
                    }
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
