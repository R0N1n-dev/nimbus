package com.nimbus.downloader.core.domain.repository

import com.nimbus.downloader.core.domain.model.ChecksumSpec
import com.nimbus.downloader.core.domain.model.DownloadType
import com.nimbus.downloader.core.domain.model.DownloadTask
import com.nimbus.downloader.core.domain.model.NetworkConstraint
import com.nimbus.downloader.core.domain.model.TaskStatus
import kotlinx.coroutines.flow.Flow

data class NewDownload(
    val url: String,
    val title: String,
    val type: DownloadType,
    val fileName: String? = null,
    val connections: Int = 16,
    val constraint: NetworkConstraint = NetworkConstraint.ANY,
    val checksum: ChecksumSpec? = null,
    val sequential: Boolean = false,
)

interface DownloadRepository {
    fun observeActive(): Flow<List<DownloadTask>>
    fun observeByStatus(statuses: Set<TaskStatus>): Flow<List<DownloadTask>>
    fun observeById(id: Long): Flow<DownloadTask?>
    fun observeAll(): Flow<List<DownloadTask>>
    fun search(query: String): Flow<List<DownloadTask>>
    suspend fun get(id: Long): DownloadTask?
    suspend fun add(download: NewDownload): Long
    suspend fun update(task: DownloadTask)
    suspend fun updateProgress(id: Long, downloadedBytes: Long, totalBytes: Long, speedBps: Long, connections: Int)
    suspend fun updateStatus(id: Long, status: TaskStatus, error: String? = null)
    suspend fun pause(id: Long)
    suspend fun resume(id: Long)
    suspend fun remove(id: Long)
    suspend fun setTags(id: Long, tags: List<String>)
    suspend fun pauseAll()
    suspend fun resumeAll()
    suspend fun clearCompleted()
    suspend fun reorder(ids: List<Long>)
}

data class SettingsSnapshot(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val useDynamicColor: Boolean = false,
    val accent: String = "mint",
    val amoled: Boolean = false,
    val maxConcurrent: Int = 3,
    val perProtocolLimits: Map<DownloadType, Int> = emptyMap(),
    val defaultConnections: Int = 32,
    val maxConnections: Int = 128,
    val globalSpeedCapBps: Long? = null,
    val clipboardDetection: Boolean = true,
    val autoRetry: Boolean = true,
    val torrentWifiOnly: Boolean = true,
    val seedingEnabled: Boolean = false,
    val sequentialByDefault: Boolean = false,
    val appLockEnabled: Boolean = false,
    val notificationsPerTask: Boolean = false,
    val broadcastOnComplete: Boolean = false,
    val rssAutoQueue: Boolean = false,
    val adBlockEnabled: Boolean = true,
    val ytDlpPath: String? = null,
    val onboardingDone: Boolean = false,
    val nightScheduleEnabled: Boolean = false,
    val nightStartHour: Int = 22,
    val nightEndHour: Int = 7,
    val videoMaxHeight: Int? = null,
    val videoSubtitleLang: String? = null,
    val webdavEnabled: Boolean = false,
    val webdavBaseUrl: String? = null,
    val webdavUsername: String? = null,
    val webdavRemoteDir: String? = null,
    val proxyEnabled: Boolean = false,
    val proxyHost: String? = null,
    val proxyPort: Int = 0,
    val proxySocks: Boolean = false,
    val folderRulesEnabled: Boolean = false,
    val folderPattern: String = "{type}",
    val batterySaver: Boolean = false,
)

enum class ThemeMode { SYSTEM, LIGHT, DARK }

interface SettingsRepository {
    val settings: Flow<SettingsSnapshot>
    suspend fun current(): SettingsSnapshot
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setDynamicColor(enabled: Boolean)
    suspend fun setAmoled(enabled: Boolean)
    suspend fun setAccent(name: String)
    suspend fun setMaxConcurrent(max: Int)
    suspend fun setDefaultConnections(connections: Int)
    suspend fun setGlobalSpeedCap(bps: Long?)
    suspend fun setClipboardDetection(enabled: Boolean)
    suspend fun setAutoRetry(enabled: Boolean)
    suspend fun setTorrentWifiOnly(enabled: Boolean)
    suspend fun setSeeding(enabled: Boolean)
    suspend fun setSequentialByDefault(enabled: Boolean)
    suspend fun setAppLock(enabled: Boolean)
    suspend fun setPerTaskNotifications(enabled: Boolean)
    suspend fun setBroadcastOnComplete(enabled: Boolean)
    suspend fun setRssAutoQueue(enabled: Boolean)
    suspend fun setAdBlock(enabled: Boolean)
    suspend fun setYtDlpPath(path: String?)
    suspend fun setOnboardingDone(done: Boolean)
    suspend fun setProtocolConnections(type: DownloadType, count: Int)
    suspend fun setNightSchedule(enabled: Boolean, startHour: Int, endHour: Int)
    suspend fun setVideoMaxHeight(height: Int?)
    suspend fun setVideoSubtitleLang(lang: String?)
    suspend fun setWebDavTarget(enabled: Boolean, baseUrl: String?, username: String?, remoteDir: String?)
    suspend fun setProxy(enabled: Boolean, host: String?, port: Int, socks: Boolean)
    suspend fun setFolderRules(enabled: Boolean, pattern: String)
    suspend fun setBatterySaver(enabled: Boolean)
}

interface CredentialRepository {
    suspend fun store(key: String, secret: CharArray)
    suspend fun read(key: String): CharArray?
    suspend fun delete(key: String)
}
