package com.nimbus.downloader.di

import android.content.Context
import com.nimbus.downloader.core.data.db.DownloadDao
import com.nimbus.downloader.core.data.db.NimbusDb
import com.nimbus.downloader.core.data.engine.HlsSegmentedEngine
import com.nimbus.downloader.core.data.engine.HttpSegmentedEngine
import com.nimbus.downloader.core.data.engine.FfmpegMuxer
import com.nimbus.downloader.core.data.engine.LibTorrentEngine
import com.nimbus.downloader.core.data.engine.PluggableTorrentEngine
import com.nimbus.downloader.core.data.engine.YtDlpVideoEngine
import com.nimbus.downloader.core.data.ytdlp.EngineUpdateChecker
import com.nimbus.downloader.core.data.ytdlp.FfmpegInstaller
import com.nimbus.downloader.core.data.ytdlp.YtDlpInstaller
import com.nimbus.downloader.core.data.rss.RssFeedStore
import com.nimbus.downloader.core.data.rss.RssParser
import com.nimbus.downloader.core.data.repository.DownloadRepositoryImpl
import com.nimbus.downloader.core.data.security.KeystoreCredentialStore
import com.nimbus.downloader.core.data.settings.SettingsDataStore
import com.nimbus.downloader.core.data.storage.MediaStoreWriter
import com.nimbus.downloader.core.data.target.DownloadTarget
import com.nimbus.downloader.core.data.target.WebDavConfig
import com.nimbus.downloader.core.data.target.WebDavTarget
import com.nimbus.downloader.core.domain.engine.DirectDownloadEngine
import com.nimbus.downloader.core.domain.engine.TorrentEngine
import com.nimbus.downloader.core.domain.engine.VideoExtractionEngine
import com.nimbus.downloader.core.domain.repository.CredentialRepository
import com.nimbus.downloader.core.domain.repository.DownloadRepository
import com.nimbus.downloader.core.domain.repository.SettingsRepository
import com.nimbus.downloader.core.domain.usecase.AddDownloadUseCase
import com.nimbus.downloader.core.domain.usecase.ParseLinkUseCase
import com.nimbus.downloader.queue.BatteryWatcher
import com.nimbus.downloader.queue.ConstraintChecker
import com.nimbus.downloader.queue.DownloadCoordinator
import com.nimbus.downloader.rss.FeedReader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

class AppContainer(val appContext: Context) {

    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Pre-builds lazy singletons that would otherwise block the main thread on
     *  first use (okHttp reads the settings store behind runBlocking). Call from
     *  a background dispatcher during app startup. */
    fun warmUp() {
        okHttp
    }

    val settingsRepository: SettingsRepository by lazy {
        SettingsDataStore(appContext)
    }

    val credentialRepository: CredentialRepository by lazy {
        KeystoreCredentialStore(appContext)
    }

    private val database: NimbusDb by lazy { NimbusDb.get(appContext) }

    private val downloadDao: DownloadDao by lazy { DownloadDao(database) }

    val downloadRepository: DownloadRepository by lazy {
        DownloadRepositoryImpl(downloadDao)
    }

    val parseLink: ParseLinkUseCase by lazy { ParseLinkUseCase() }

    private val okHttp: OkHttpClient by lazy {
        val builder = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
        val proxy = runCatching {
            kotlinx.coroutines.runBlocking { settingsRepository.current() }
        }.getOrNull()?.let { snapshot ->
            if (snapshot.proxyEnabled && !snapshot.proxyHost.isNullOrBlank() &&
                snapshot.proxyPort in 1..65535
            ) {
                val type = if (snapshot.proxySocks) {
                    java.net.Proxy.Type.SOCKS
                } else {
                    java.net.Proxy.Type.HTTP
                }
                java.net.Proxy(type, java.net.InetSocketAddress(snapshot.proxyHost!!, snapshot.proxyPort))
            } else {
                null
            }
        }
        if (proxy != null) builder.proxy(proxy)
        builder.build()
    }

    private val stagedDir: File by lazy {
        File(appContext.filesDir, "staged").apply { mkdirs() }
    }

    private val directEngine: DirectDownloadEngine by lazy {
        HlsSegmentedEngine(
            fallback = HttpSegmentedEngine(okHttp, stagedDir),
            client = okHttp,
            workDir = stagedDir,
            muxer = FfmpegMuxer { ffmpegInstaller.installedBinary()?.absolutePath },
        )
    }

    val ytDlpInstaller: YtDlpInstaller by lazy {
        YtDlpInstaller(appContext, okHttp)
    }

    val ffmpegInstaller: FfmpegInstaller by lazy {
        FfmpegInstaller(File(appContext.filesDir, "bin"), okHttp)
    }

    val engineUpdateChecker: EngineUpdateChecker by lazy {
        EngineUpdateChecker(
            okHttp,
            installedTag = { ytDlpInstaller.installedTag() },
            ffmpegInstalled = { ffmpegInstaller.installedBinary() != null },
        )
    }

    val batteryWatcher: BatteryWatcher by lazy { BatteryWatcher(appContext) }

    val videoEngine: VideoExtractionEngine by lazy {
        val muxer = FfmpegMuxer { ffmpegInstaller.installedBinary()?.absolutePath }
        YtDlpVideoEngine(
            binaryPathProvider = {
                val configured = runCatching {
                    kotlinx.coroutines.runBlocking { settingsRepository.current().ytDlpPath }
                }.getOrNull()?.takeIf { it.isNotBlank() }
                configured ?: ytDlpInstaller.installedBinary()?.absolutePath
            },
            directEngine = directEngine,
            muxer = muxer,
        )
    }

    val torrentEngine: TorrentEngine by lazy {
        runCatching {
            LibTorrentEngine(
                saveDir = File(appContext.filesDir, "torrents"),
                client = okHttp,
            )
        }.getOrElse { PluggableTorrentEngine() }
    }

    val addDownload: AddDownloadUseCase by lazy {
        AddDownloadUseCase(downloadRepository, settingsRepository)
    }

    val downloadTarget: DownloadTarget by lazy {
        WebDavTarget(okHttp) {
            val snapshot = settingsRepository.current()
            if (!snapshot.webdavEnabled || snapshot.webdavBaseUrl.isNullOrBlank()) {
                return@WebDavTarget null
            }
            WebDavConfig(
                baseUrl = snapshot.webdavBaseUrl!!,
                username = snapshot.webdavUsername,
                password = credentialRepository.read("webdav_password")?.concatToString(),
                remoteDir = snapshot.webdavRemoteDir ?: "Nimbus",
            )
        }
    }

    val rssFeedStore: RssFeedStore by lazy {
        RssFeedStore(File(appContext.filesDir, "feeds.txt"))
    }

    val rssReader: FeedReader by lazy {
        FeedReader(rssFeedStore, RssParser(), okHttp, downloadRepository, settingsRepository)
    }

    val mediaStoreWriter: MediaStoreWriter by lazy {
        MediaStoreWriter(appContext)
    }

    val coordinator: DownloadCoordinator by lazy {
        val checker = ConstraintChecker(appContext)
        DownloadCoordinator(
            scope = applicationScope,
            repository = downloadRepository,
            settings = settingsRepository,
            directEngine = directEngine,
            videoEngine = videoEngine,
            torrentEngine = torrentEngine,
            mediaStoreWriter = mediaStoreWriter,
            downloadTarget = downloadTarget,
            constraintChecker = { task -> checker(task) },
            batteryStatus = { batteryWatcher.state.value },
        )
    }
}

interface NimbusApplicationProvider {
    val container: AppContainer
}

val Context.appContainer: AppContainer
    get() = (applicationContext as NimbusApplicationProvider).container
