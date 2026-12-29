package com.nimbus.downloader.core.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.nimbus.downloader.core.domain.model.DownloadType
import com.nimbus.downloader.core.domain.repository.SettingsRepository
import com.nimbus.downloader.core.domain.repository.SettingsSnapshot
import com.nimbus.downloader.core.domain.repository.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "nimbus_settings")

class SettingsDataStore constructor(
    private val context: Context,
) : SettingsRepository {

    private object Keys {
        val theme = androidx.datastore.preferences.core.stringPreferencesKey("theme")
        val dynamic = booleanPreferencesKey("dynamic_color")
        val amoled = booleanPreferencesKey("amoled")
        val maxConcurrent = intPreferencesKey("max_concurrent")
        val defaultConnections = intPreferencesKey("default_connections")
        val speedCap = longPreferencesKey("global_speed_cap")
        val clipboard = booleanPreferencesKey("clipboard_detection")
        val autoRetry = booleanPreferencesKey("auto_retry")
        val torrentWifiOnly = booleanPreferencesKey("torrent_wifi_only")
        val seeding = booleanPreferencesKey("seeding")
        val sequential = booleanPreferencesKey("sequential_default")
        val appLock = booleanPreferencesKey("app_lock")
        val perTaskNotifications = booleanPreferencesKey("per_task_notifications")
        val broadcastComplete = booleanPreferencesKey("broadcast_complete")
        val rssAutoQueue = booleanPreferencesKey("rss_auto_queue")
        val adBlock = booleanPreferencesKey("ad_block")
        val ytDlpPath = stringPreferencesKey("ytdlp_path")
        val onboardingDone = booleanPreferencesKey("onboarding_done")
        val connFile = intPreferencesKey("conn_file")
        val connVideo = intPreferencesKey("conn_video")
        val connTorrent = intPreferencesKey("conn_torrent")
        val nightEnabled = booleanPreferencesKey("night_enabled")
        val nightStart = intPreferencesKey("night_start")
        val nightEnd = intPreferencesKey("night_end")
        val videoMaxHeight = intPreferencesKey("video_max_height")
        val videoSubtitleLang = stringPreferencesKey("video_subtitle_lang")
        val webdavEnabled = booleanPreferencesKey("webdav_enabled")
        val webdavBaseUrl = stringPreferencesKey("webdav_base_url")
        val webdavUsername = stringPreferencesKey("webdav_username")
        val webdavRemoteDir = stringPreferencesKey("webdav_remote_dir")
        val proxyEnabled = booleanPreferencesKey("proxy_enabled")
        val proxyHost = stringPreferencesKey("proxy_host")
        val proxyPort = intPreferencesKey("proxy_port")
        val proxySocks = booleanPreferencesKey("proxy_socks")
        val accentName = stringPreferencesKey("accent_name")
        val folderRulesEnabled = booleanPreferencesKey("folder_rules_enabled")
        val folderPattern = stringPreferencesKey("folder_pattern")
        val batterySaver = booleanPreferencesKey("battery_saver")
    }

    private val defaults = SettingsSnapshot()

    override val settings: Flow<SettingsSnapshot> = context.dataStore.data.map { prefs ->
        SettingsSnapshot(
            themeMode = prefs[Keys.theme]?.let { stored ->
                runCatching { ThemeMode.valueOf(stored) }.getOrDefault(ThemeMode.SYSTEM)
            } ?: ThemeMode.SYSTEM,
            useDynamicColor = prefs[Keys.dynamic] ?: defaults.useDynamicColor,
            amoled = prefs[Keys.amoled] ?: defaults.amoled,
            accent = prefs[Keys.accentName]?.let { normalizeAccent(it) } ?: defaults.accent,
            maxConcurrent = prefs[Keys.maxConcurrent] ?: defaults.maxConcurrent,
            defaultConnections = prefs[Keys.defaultConnections] ?: defaults.defaultConnections,
            globalSpeedCapBps = prefs[Keys.speedCap],
            clipboardDetection = prefs[Keys.clipboard] ?: defaults.clipboardDetection,
            autoRetry = prefs[Keys.autoRetry] ?: defaults.autoRetry,
            torrentWifiOnly = prefs[Keys.torrentWifiOnly] ?: defaults.torrentWifiOnly,
            seedingEnabled = prefs[Keys.seeding] ?: defaults.seedingEnabled,
            sequentialByDefault = prefs[Keys.sequential] ?: defaults.sequentialByDefault,
            appLockEnabled = prefs[Keys.appLock] ?: defaults.appLockEnabled,
            notificationsPerTask = prefs[Keys.perTaskNotifications] ?: defaults.notificationsPerTask,
            broadcastOnComplete = prefs[Keys.broadcastComplete] ?: defaults.broadcastOnComplete,
            rssAutoQueue = prefs[Keys.rssAutoQueue] ?: defaults.rssAutoQueue,
            adBlockEnabled = prefs[Keys.adBlock] ?: defaults.adBlockEnabled,
            ytDlpPath = prefs[Keys.ytDlpPath]?.takeIf { it.isNotBlank() },
            onboardingDone = prefs[Keys.onboardingDone] ?: defaults.onboardingDone,
            perProtocolLimits = mapOf(
                DownloadType.FILE to (prefs[Keys.connFile] ?: defaults.defaultConnections),
                DownloadType.VIDEO to (prefs[Keys.connVideo] ?: defaults.defaultConnections),
                DownloadType.TORRENT to (prefs[Keys.connTorrent] ?: 1),
            ),
            nightScheduleEnabled = prefs[Keys.nightEnabled] ?: defaults.nightScheduleEnabled,
            nightStartHour = prefs[Keys.nightStart] ?: defaults.nightStartHour,
            nightEndHour = prefs[Keys.nightEnd] ?: defaults.nightEndHour,
            videoMaxHeight = prefs[Keys.videoMaxHeight],
            videoSubtitleLang = prefs[Keys.videoSubtitleLang]?.takeIf { it.isNotBlank() },
            webdavEnabled = prefs[Keys.webdavEnabled] ?: defaults.webdavEnabled,
            webdavBaseUrl = prefs[Keys.webdavBaseUrl]?.takeIf { it.isNotBlank() },
            webdavUsername = prefs[Keys.webdavUsername]?.takeIf { it.isNotBlank() },
            webdavRemoteDir = prefs[Keys.webdavRemoteDir]?.takeIf { it.isNotBlank() },
            proxyEnabled = prefs[Keys.proxyEnabled] ?: defaults.proxyEnabled,
            proxyHost = prefs[Keys.proxyHost]?.takeIf { it.isNotBlank() },
            proxyPort = prefs[Keys.proxyPort] ?: defaults.proxyPort,
            proxySocks = prefs[Keys.proxySocks] ?: defaults.proxySocks,
            folderRulesEnabled = prefs[Keys.folderRulesEnabled] ?: defaults.folderRulesEnabled,
            folderPattern = prefs[Keys.folderPattern]?.takeIf { it.isNotBlank() }
                ?: defaults.folderPattern,
            batterySaver = prefs[Keys.batterySaver] ?: defaults.batterySaver,
        )
    }

    override suspend fun current(): SettingsSnapshot = settings.first()

    override suspend fun setThemeMode(mode: ThemeMode) = edit { it[Keys.theme] = mode.name }
    override suspend fun setDynamicColor(enabled: Boolean) = edit { it[Keys.dynamic] = enabled }
    override suspend fun setAmoled(enabled: Boolean) = edit { it[Keys.amoled] = enabled }
    override suspend fun setAccent(name: String) =
        edit { it[Keys.accentName] = normalizeAccent(name) }
    override suspend fun setMaxConcurrent(max: Int) = edit { it[Keys.maxConcurrent] = max.coerceIn(1, 10) }
    override suspend fun setDefaultConnections(connections: Int) =
        edit { it[Keys.defaultConnections] = connections.coerceIn(1, 128) }

    override suspend fun setGlobalSpeedCap(bps: Long?) = edit { prefs ->
        if (bps == null || bps <= 0) prefs.remove(Keys.speedCap) else prefs[Keys.speedCap] = bps
    }

    override suspend fun setClipboardDetection(enabled: Boolean) = edit { it[Keys.clipboard] = enabled }
    override suspend fun setAutoRetry(enabled: Boolean) = edit { it[Keys.autoRetry] = enabled }
    override suspend fun setTorrentWifiOnly(enabled: Boolean) = edit { it[Keys.torrentWifiOnly] = enabled }
    override suspend fun setSeeding(enabled: Boolean) = edit { it[Keys.seeding] = enabled }
    override suspend fun setSequentialByDefault(enabled: Boolean) = edit { it[Keys.sequential] = enabled }
    override suspend fun setAppLock(enabled: Boolean) = edit { it[Keys.appLock] = enabled }
    override suspend fun setPerTaskNotifications(enabled: Boolean) =
        edit { it[Keys.perTaskNotifications] = enabled }

    override suspend fun setBroadcastOnComplete(enabled: Boolean) =
        edit { it[Keys.broadcastComplete] = enabled }

    override suspend fun setRssAutoQueue(enabled: Boolean) =
        edit { it[Keys.rssAutoQueue] = enabled }

    override suspend fun setAdBlock(enabled: Boolean) = edit { it[Keys.adBlock] = enabled }

    override suspend fun setYtDlpPath(path: String?) = edit { prefs ->
        if (path.isNullOrBlank()) prefs.remove(Keys.ytDlpPath) else prefs[Keys.ytDlpPath] = path.trim()
    }

    override suspend fun setOnboardingDone(done: Boolean) =
        edit { it[Keys.onboardingDone] = done }

    override suspend fun setProtocolConnections(type: DownloadType, count: Int) = edit { prefs ->
        val key = when (type) {
            DownloadType.FILE -> Keys.connFile
            DownloadType.VIDEO -> Keys.connVideo
            DownloadType.TORRENT -> Keys.connTorrent
        }
        prefs[key] = count.coerceIn(1, 128)
    }

    override suspend fun setNightSchedule(enabled: Boolean, startHour: Int, endHour: Int) = edit {
        it[Keys.nightEnabled] = enabled
        it[Keys.nightStart] = startHour.coerceIn(0, 23)
        it[Keys.nightEnd] = endHour.coerceIn(0, 23)
    }

    override suspend fun setVideoMaxHeight(height: Int?) = edit { prefs ->
        if (height == null) prefs.remove(Keys.videoMaxHeight) else prefs[Keys.videoMaxHeight] = height
    }

    override suspend fun setVideoSubtitleLang(lang: String?) = edit { prefs ->
        if (lang.isNullOrBlank()) prefs.remove(Keys.videoSubtitleLang) else prefs[Keys.videoSubtitleLang] = lang.trim()
    }

    override suspend fun setWebDavTarget(enabled: Boolean, baseUrl: String?, username: String?, remoteDir: String?) = edit {
        it[Keys.webdavEnabled] = enabled
        if (baseUrl.isNullOrBlank()) it.remove(Keys.webdavBaseUrl) else it[Keys.webdavBaseUrl] = baseUrl.trim()
        if (username.isNullOrBlank()) it.remove(Keys.webdavUsername) else it[Keys.webdavUsername] = username.trim()
        if (remoteDir.isNullOrBlank()) it.remove(Keys.webdavRemoteDir) else it[Keys.webdavRemoteDir] = remoteDir.trim()
    }

    override suspend fun setProxy(enabled: Boolean, host: String?, port: Int, socks: Boolean) = edit {
        it[Keys.proxyEnabled] = enabled
        if (host.isNullOrBlank()) it.remove(Keys.proxyHost) else it[Keys.proxyHost] = host.trim()
        it[Keys.proxyPort] = port.coerceIn(0, 65535)
        it[Keys.proxySocks] = socks
    }

    override suspend fun setFolderRules(enabled: Boolean, pattern: String) = edit {
        it[Keys.folderRulesEnabled] = enabled
        if (pattern.isBlank()) {
            it.remove(Keys.folderPattern)
        } else {
            it[Keys.folderPattern] = pattern.trim().take(120)
        }
    }

    override suspend fun setBatterySaver(enabled: Boolean) = edit {
        it[Keys.batterySaver] = enabled
    }

    private fun normalizeAccent(name: String): String {
        val allowed = setOf("mint", "lavender", "peach", "rose", "sky", "butter")
        val cleaned = name.trim().lowercase()
        return cleaned.takeIf { it in allowed } ?: "mint"
    }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.dataStore.edit { block(it) }
    }

}

