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
        val input = linkInput.value.trim()
        if (input.isEmpty()) return
        viewModelScope.launch {
            val result = container.addDownload(input)
            result.fold(
                onSuccess = {
                    linkInput.value = ""
                    parsing.value = null
                    _messages.tryEmit("Added to queue")
                },
                onFailure = { error ->
                    _messages.tryEmit(error.message ?: "Could not add that link")
                },
            )
        }
    }

    fun pause(id: Long) = viewModelScope.launch { container.downloadRepository.pause(id) }

    fun resume(id: Long) = viewModelScope.launch { container.downloadRepository.resume(id) }
}
