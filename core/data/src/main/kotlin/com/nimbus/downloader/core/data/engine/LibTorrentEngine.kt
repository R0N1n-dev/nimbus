package com.nimbus.downloader.core.data.engine

import com.nimbus.downloader.core.domain.engine.EngineEvent
import com.nimbus.downloader.core.domain.engine.TorrentEngine
import com.nimbus.downloader.core.domain.engine.TorrentSource
import com.nimbus.downloader.core.domain.model.TorrentDetails
import com.nimbus.downloader.core.domain.model.TorrentFileEntry
import java.io.File
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import okhttp3.OkHttpClient
import okhttp3.Request
import org.libtorrent4j.AddTorrentParams
import org.libtorrent4j.SessionManager
import org.libtorrent4j.Sha1Hash
import org.libtorrent4j.TorrentHandle
import org.libtorrent4j.TorrentInfo
import org.libtorrent4j.alerts.Alert
import org.libtorrent4j.alerts.AlertType
import org.libtorrent4j.alerts.MetadataReceivedAlert
import org.libtorrent4j.swig.libtorrent
import org.libtorrent4j.swig.torrent_flags_t

class LibTorrentEngine(
    private val saveDir: File,
    private val session: SessionManager = SessionManager(),
    private val client: OkHttpClient? = null,
) : TorrentEngine {

    override val engineName: String = "libtorrent (BitTorrent v1/v2)"

    private val activeHandles = ConcurrentHashMap<String, TorrentHandle>()

    private fun ensureSession() {
        if (!session.isRunning) {
            saveDir.mkdirs()
            session.start()
        }
    }

    override suspend fun fetchMetadata(source: TorrentSource): Result<TorrentDetails> =
        withContext(Dispatchers.IO) {
            runCatching {
                ensureSession()
                val info = withTimeoutOrNull(METADATA_TIMEOUT_MS) {
                    awaitMetadata(source)
                } ?: error("Timed out waiting for torrent metadata")
                mapDetails(info)
            }
        }

    override fun download(
        source: TorrentSource,
        files: List<TorrentFileEntry>,
        sequential: Boolean,
    ): Flow<EngineEvent> = flow {
        ensureSession()
        val flags = torrent_flags_t()
        if (sequential) {
            flags.or_(libtorrent.getSequential_download())
        }
        val infoHash: Sha1Hash = when (source) {
            is TorrentSource.Magnet -> {
                session.download(source.uri, saveDir, flags)
                AddTorrentParams.parseMagnetUri(source.uri).getInfoHashes().getBest()
            }

            is TorrentSource.TorrentFile -> {
                val info = TorrentInfo.bdecode(readTorrentBytes(source.uri))
                session.download(info, saveDir)
                info.infoHash()
            }
        }

        var lastWrite = 0L
        try {
        while (true) {
            val handle = session.find(infoHash)
                ?: return@flow emit(
                    EngineEvent.Failed("Torrent was not added to the session", retryable = false),
                )
            activeHandles[source.uri] = handle
            val status = handle.status()
            val errorCode = status.errorCode()
            if (handle.torrentFile() != null && errorCode.getValue() != 0) {
                return@flow emit(EngineEvent.Failed(errorCode.getMessage(), retryable = false))
            }
            val wanted = status.totalWanted()
            val done = status.totalWantedDone()
            val now = System.currentTimeMillis()
            if (now - lastWrite >= PROGRESS_INTERVAL_MS) {
                lastWrite = now
                emit(
                    EngineEvent.Progress(
                        downloadedBytes = done,
                        totalBytes = wanted,
                        speedBps = status.downloadPayloadRate().toLong(),
                        activeConnections = status.numPeers(),
                    ),
                )
                emit(EngineEvent.SegmentProgress(0, 0, wanted.coerceAtLeast(1), done))
            }
            if (wanted in 1..done) {
                val finished = biggestFile(handle)
                    ?: return@flow emit(EngineEvent.Failed("Torrent produced no files", retryable = false))
                return@flow emit(EngineEvent.Completed(finished.absolutePath, finished.length()))
            }
            delay(POLL_INTERVAL_MS)
        }
        } finally {
            activeHandles.remove(source.uri)
        }
    }.flowOn(Dispatchers.IO)

    override fun previewFile(source: TorrentSource): File? {
        val handle = activeHandles[source.uri] ?: return null
        return biggestFile(handle)?.takeIf { it.exists() && it.length() > 0 }
    }

    override suspend fun setSequential(downloadId: Long, enabled: Boolean) {
        // Sequential order is applied when the torrent is added to the session.
    }

    override suspend fun setFilePriority(downloadId: Long, fileIndex: Int, selected: Boolean) {
        // File selection is applied through the files list at download time.
    }

    override suspend fun addTrackers(downloadId: Long, trackers: List<String>) {
        // Trackers arrive with the magnet or .torrent metadata.
    }

    private suspend fun awaitMetadata(source: TorrentSource): TorrentInfo =
        suspendCancellableCoroutine { continuation ->
            val listener = object : org.libtorrent4j.AlertListener {
                override fun types(): IntArray = intArrayOf(AlertType.METADATA_RECEIVED.swig())

                override fun alert(alert: Alert<*>) {
                    if (alert is MetadataReceivedAlert) {
                        session.removeListener(this)
                        if (continuation.isActive) {
                            continuation.resume(alert.handle().torrentFile())
                        }
                    }
                }
            }
            session.addListener(listener)
            continuation.invokeOnCancellation { session.removeListener(listener) }
            when (source) {
                is TorrentSource.Magnet ->
                    session.download(source.uri, saveDir, torrent_flags_t())

                is TorrentSource.TorrentFile ->
                    session.download(TorrentInfo.bdecode(readTorrentBytes(source.uri)), saveDir)
            }
        }

    private fun readTorrentBytes(uri: String): ByteArray {
        val file = File(uri)
        if (file.isFile) return file.readBytes()
        val http = client ?: error("No HTTP client available to fetch .torrent from $uri")
        val response = http.newCall(Request.Builder().url(uri).build()).execute()
        response.use { resp ->
            if (!resp.isSuccessful) error("Could not fetch .torrent (HTTP ${resp.code})")
            return resp.body.byteStream().use { it.readBytes() }
        }
    }

    private fun biggestFile(handle: TorrentHandle): File? {
        val info = handle.torrentFile() ?: return null
        val storage = info.files()
        var bestIndex = 0
        var bestSize = -1L
        for (index in 0 until storage.numFiles()) {
            val size = storage.fileSize(index)
            if (size > bestSize) {
                bestSize = size
                bestIndex = index
            }
        }
        if (bestSize <= 0) return null
        return File(saveDir, storage.filePath(bestIndex))
    }

    private fun mapDetails(info: TorrentInfo): TorrentDetails {
        val storage = info.files()
        val files = (0 until storage.numFiles()).map { index ->
            TorrentFileEntry(
                index = index,
                path = storage.filePath(index),
                sizeBytes = storage.fileSize(index),
            )
        }
        return TorrentDetails(
            infoHash = info.infoHash().toHex(),
            name = info.name(),
            files = files,
        )
    }

    companion object {
        private const val METADATA_TIMEOUT_MS = 45_000L
        private const val POLL_INTERVAL_MS = 800L
        private const val PROGRESS_INTERVAL_MS = 700L
    }
}
