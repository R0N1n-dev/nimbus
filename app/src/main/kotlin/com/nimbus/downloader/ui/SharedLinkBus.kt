package com.nimbus.downloader.ui

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

object SharedLinkBus {
    private val _links = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val links: SharedFlow<String> = _links

    fun push(link: String) {
        _links.tryEmit(link)
    }
}
