package com.nimbus.downloader.ui.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nimbus.downloader.core.domain.model.DownloadType
import com.nimbus.downloader.core.domain.repository.NewDownload
import com.nimbus.downloader.core.domain.repository.SettingsRepository
import com.nimbus.downloader.core.domain.repository.SettingsSnapshot
import com.nimbus.downloader.core.domain.repository.ThemeMode
import com.nimbus.downloader.di.AppContainer
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

class SettingsViewModel(
    private val container: AppContainer,
    private val appContext: Context,
) : ViewModel() {

    private val repository: SettingsRepository = container.settingsRepository

    val snapshot: StateFlow<SettingsSnapshot> = repository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(3_000), SettingsSnapshot())

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val _installingEngine = MutableStateFlow(false)
    val installingEngine: StateFlow<Boolean> = _installingEngine

    private val _installingFfmpeg = MutableStateFlow(false)
    val installingFfmpeg: StateFlow<Boolean> = _installingFfmpeg

    private val _webdavPasswordStored = MutableStateFlow(false)
    val webdavPasswordStored: StateFlow<Boolean> = _webdavPasswordStored.asStateFlow()

    private val _pendingYtDlpUpdate = MutableStateFlow<String?>(null)
    val pendingYtDlpUpdate: StateFlow<String?> = _pendingYtDlpUpdate.asStateFlow()

    init {
        viewModelScope.launch {
            _webdavPasswordStored.value = container.credentialRepository.read("webdav_password") != null
        }
    }

    fun installFfmpeg() = viewModelScope.launch {
        if (_installingFfmpeg.value) return@launch
        _installingFfmpeg.value = true
        _messages.tryEmit("Downloading ffmpeg (about 50 MB)...")
        val result = withContext(Dispatchers.IO) { container.ffmpegInstaller.install() }
        _installingFfmpeg.value = false
        result.fold(
            onSuccess = { binary -> _messages.tryEmit("ffmpeg ready — ${binary.name} installed") },
            onFailure = { _messages.tryEmit("ffmpeg install failed: ${it.message}") },
        )
    }

    fun installYtDlp() = viewModelScope.launch {
        if (_installingEngine.value) return@launch
        _installingEngine.value = true
        _messages.tryEmit("Downloading yt-dlp (about 40 MB)...")
        val result = withContext(Dispatchers.IO) { container.ytDlpInstaller.install() }
        _installingEngine.value = false
        result.fold(
            onSuccess = { binary -> _messages.tryEmit("yt-dlp ready \u2014 ${binary.name} installed") },
            onFailure = { _messages.tryEmit("yt-dlp install failed: ${it.message}") },
        )
    }

    fun checkEngineUpdates() = viewModelScope.launch {
        _messages.tryEmit("Checking yt-dlp against upstream...")
        val status = withContext(Dispatchers.IO) { container.engineUpdateChecker.checkYtDlp() }
        _messages.tryEmit(status.note)
        _pendingYtDlpUpdate.value = status.latestTag?.takeIf { status.updateAvailable }
    }

    fun updateYtDlp() = viewModelScope.launch {
        val tag = _pendingYtDlpUpdate.value ?: return@launch
        if (_installingEngine.value) return@launch
        _installingEngine.value = true
        _messages.tryEmit("Updating yt-dlp to $tag (about 40 MB)...")
        val result = withContext(Dispatchers.IO) { container.ytDlpInstaller.install(tag) }
        _installingEngine.value = false
        result.fold(
            onSuccess = {
                _pendingYtDlpUpdate.value = null
                _messages.tryEmit("yt-dlp updated to $tag")
            },
            onFailure = { _messages.tryEmit("yt-dlp update failed: ${it.message}") },
        )
    }

    fun setTheme(mode: ThemeMode) = viewModelScope.launch { repository.setThemeMode(mode) }

    fun setAmoled(enabled: Boolean) = viewModelScope.launch { repository.setAmoled(enabled) }

    fun setMaxConcurrent(value: Int) = viewModelScope.launch { repository.setMaxConcurrent(value) }

    fun setDefaultConnections(value: Int) = viewModelScope.launch { repository.setDefaultConnections(value) }

    fun setSpeedCap(bps: Long?) = viewModelScope.launch { repository.setGlobalSpeedCap(bps) }

    fun setClipboardDetection(enabled: Boolean) = viewModelScope.launch { repository.setClipboardDetection(enabled) }

    fun setAutoRetry(enabled: Boolean) = viewModelScope.launch { repository.setAutoRetry(enabled) }

    fun setBroadcastOnComplete(enabled: Boolean) = viewModelScope.launch {
        repository.setBroadcastOnComplete(enabled)
    }

    fun setRssAutoQueue(enabled: Boolean) = viewModelScope.launch {
        repository.setRssAutoQueue(enabled)
    }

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

    fun setNightSchedule(enabled: Boolean, startHour: Int, endHour: Int) = viewModelScope.launch {
        repository.setNightSchedule(enabled, startHour, endHour)
    }

    fun setVideoMaxHeight(height: Int?) = viewModelScope.launch {
        repository.setVideoMaxHeight(height)
    }

    fun setVideoSubtitleLang(lang: String?) = viewModelScope.launch {
        repository.setVideoSubtitleLang(lang)
    }

    fun setProxy(enabled: Boolean, host: String?, port: Int, socks: Boolean) = viewModelScope.launch {
        repository.setProxy(enabled, host, port, socks)
        _messages.tryEmit("Proxy saved \u2014 takes effect after Nimbus restarts")
    }

    fun setAccent(name: String) = viewModelScope.launch {
        repository.setAccent(name)
    }

    fun setFolderRules(enabled: Boolean, pattern: String) = viewModelScope.launch {
        repository.setFolderRules(enabled, pattern)
    }

    fun setBatterySaver(enabled: Boolean) = viewModelScope.launch {
        repository.setBatterySaver(enabled)
    }

    fun saveWebDav(
        enabled: Boolean,
        baseUrl: String?,
        username: String?,
        password: String?,
        remoteDir: String?,
    ) = viewModelScope.launch {
        if (password != null) {
            if (password.isBlank()) {
                container.credentialRepository.delete("webdav_password")
                _webdavPasswordStored.value = false
            } else {
                container.credentialRepository.store("webdav_password", password.toCharArray())
                _webdavPasswordStored.value = true
            }
        }
        repository.setWebDavTarget(enabled, baseUrl, username, remoteDir)
        if (enabled && !baseUrl.isNullOrBlank()) {
            container.downloadTarget.test().fold(
                onSuccess = { _messages.tryEmit("WebDAV server reachable") },
                onFailure = { _messages.tryEmit("WebDAV test failed: ${it.message}") },
            )
        } else {
            _messages.tryEmit("Saved")
        }
    }

    fun exportQueue(uri: Uri) = viewModelScope.launch {
        runCatching {
            val tasks = container.downloadRepository.observeAll().first()
            val settings = repository.current()
            val taskArray = JSONArray()
            tasks.forEach { task ->
                taskArray.put(
                    JSONObject()
                        .put("url", task.url)
                        .put("title", task.title)
                        .put("fileName", task.fileName.orEmpty())
                        .put("type", task.type.name)
                        .put("connections", task.connections)
                        .put("sequential", task.sequential),
                )
            }
            val root = JSONObject()
                .put("version", 1)
                .put("exportedAt", System.currentTimeMillis())
                .put("tasks", taskArray)
                .put(
                    "settings",
                    JSONObject()
                        .put("themeMode", settings.themeMode.name)
                        .put("amoled", settings.amoled)
                        .put("maxConcurrent", settings.maxConcurrent)
                        .put("defaultConnections", settings.defaultConnections)
                        .put("ytDlpPath", settings.ytDlpPath.orEmpty()),
                )
            val out = appContext.contentResolver.openOutputStream(uri) ?: error("Could not open destination")
            out.use { it.write(root.toString(2).toByteArray(Charsets.UTF_8)) }
        }.fold(
            onSuccess = { _messages.tryEmit("Queue exported") },
            onFailure = { _messages.tryEmit("Export failed: ${it.message}") },
        )
    }

    fun importQueue(uri: Uri) = viewModelScope.launch {
        runCatching {
            val text = appContext.contentResolver.openInputStream(uri)
                ?.bufferedReader()?.use { it.readText() }
                ?: error("Empty file")
            val tasks = JSONObject(text).optJSONArray("tasks") ?: JSONArray()
            var added = 0
            for (i in 0 until tasks.length()) {
                val item = tasks.optJSONObject(i) ?: continue
                val url = item.optString("url")
                if (url.isBlank()) continue
                val type = runCatching { DownloadType.valueOf(item.optString("type", "FILE")) }
                    .getOrDefault(DownloadType.FILE)
                container.downloadRepository.add(
                    NewDownload(
                        url = url,
                        title = item.optString("title"),
                        type = type,
                        fileName = item.optString("fileName").takeIf { it.isNotBlank() },
                        connections = item.optInt("connections", 16),
                        sequential = item.optBoolean("sequential", false),
                    ),
                )
                added += 1
            }
            added
        }.fold(
            onSuccess = { added -> _messages.tryEmit("Imported $added downloads") },
            onFailure = { _messages.tryEmit("Import failed: ${it.message}") },
        )
    }
}
