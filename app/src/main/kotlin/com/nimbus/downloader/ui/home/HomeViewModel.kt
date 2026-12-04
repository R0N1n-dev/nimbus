package com.nimbus.downloader.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nimbus.downloader.core.domain.link.ParsedLink
import com.nimbus.downloader.core.domain.model.DownloadTask
import com.nimbus.downloader.core.domain.model.TaskStatus
import com.nimbus.downloader.di.AppContainer
import com.nimbus.downloader.ui.SharedLinkBus
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HomeViewModel(private val container: AppContainer) : ViewModel() {

    val linkInput = MutableStateFlow("")
    val parsing = MutableStateFlow<ParsedLink?>(null)

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

    val activeTasks: StateFlow<List<DownloadTask>> = container.downloadRepository
        .observeByStatus(setOf(TaskStatus.QUEUED, TaskStatus.DOWNLOADING, TaskStatus.FETCHING_METADATA))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(3_000), emptyList())

    val recents: StateFlow<List<DownloadTask>> = container.downloadRepository
        .observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(3_000), emptyList())

    val segmentFractions: StateFlow<Map<Long, List<Float>>> get() = container.coordinator.segmentFractions

    suspend fun clipboardAllowed(): Boolean = container.settingsRepository.current().clipboardDetection

    init {
        viewModelScope.launch {
            SharedLinkBus.links.collect { link ->
                linkInput.value = link
                refreshParsing(link)
                _messages.tryEmit("Link captured — tap Add to start")
            }
        }
    }

    fun onLinkChanged(value: String) {
        linkInput.value = value
        refreshParsing(value)
    }

    private fun refreshParsing(value: String) {
        parsing.value = value.trim().takeIf { it.isNotEmpty() }?.let { container.parseLink(it) }
    }

    fun addLink() {
        val links = linkInput.value.split("\n", " ").map { it.trim() }.filter { it.isNotEmpty() }
        if (links.isEmpty()) return
        viewModelScope.launch {
            var added = 0
            var firstError: String? = null
            for (link in links) {
                container.addDownload(link).fold(
                    onSuccess = { added += 1 },
                    onFailure = { error -> if (firstError == null) firstError = error.message },
                )
            }
            if (added > 0) {
                linkInput.value = ""
                parsing.value = null
                _messages.tryEmit(
                    if (added == 1 && links.size == 1) "Added to queue"
                    else "Added $added of ${links.size} downloads",
                )
            } else {
                _messages.tryEmit(firstError ?: "Could not add that link")
            }
        }
    }

    fun pause(id: Long) = viewModelScope.launch { container.downloadRepository.pause(id) }

    fun resume(id: Long) = viewModelScope.launch { container.downloadRepository.resume(id) }
}
