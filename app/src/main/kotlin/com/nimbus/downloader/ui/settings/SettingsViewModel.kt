package com.nimbus.downloader.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nimbus.downloader.core.domain.model.DownloadType
import com.nimbus.downloader.core.domain.repository.SettingsRepository
import com.nimbus.downloader.core.domain.repository.SettingsSnapshot
import com.nimbus.downloader.core.domain.repository.ThemeMode
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(private val repository: SettingsRepository) : ViewModel() {

    val snapshot: StateFlow<SettingsSnapshot> = repository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(3_000), SettingsSnapshot())

    fun setTheme(mode: ThemeMode) = viewModelScope.launch { repository.setThemeMode(mode) }

    fun setAmoled(enabled: Boolean) = viewModelScope.launch { repository.setAmoled(enabled) }

    fun setMaxConcurrent(value: Int) = viewModelScope.launch { repository.setMaxConcurrent(value) }

    fun setDefaultConnections(value: Int) = viewModelScope.launch { repository.setDefaultConnections(value) }

    fun setSpeedCap(bps: Long?) = viewModelScope.launch { repository.setGlobalSpeedCap(bps) }

    fun setClipboardDetection(enabled: Boolean) = viewModelScope.launch { repository.setClipboardDetection(enabled) }

    fun setAutoRetry(enabled: Boolean) = viewModelScope.launch { repository.setAutoRetry(enabled) }

    fun setAppLock(enabled: Boolean) = viewModelScope.launch { repository.setAppLock(enabled) }

    fun setSequentialByDefault(enabled: Boolean) = viewModelScope.launch { repository.setSequentialByDefault(enabled) }

    fun setTorrentWifiOnly(enabled: Boolean) = viewModelScope.launch { repository.setTorrentWifiOnly(enabled) }

    fun setDynamicColor(enabled: Boolean) = viewModelScope.launch { repository.setDynamicColor(enabled) }

    fun setYtDlpPath(path: String?) = viewModelScope.launch {
        repository.setYtDlpPath(path?.trim()?.takeIf { it.isNotEmpty() })
    }

    fun setProtocolConnections(type: DownloadType, count: Int) = viewModelScope.launch {
        repository.setProtocolConnections(type, count)
    }
}
