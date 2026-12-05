package com.nimbus.downloader.core.domain.engine

import com.nimbus.downloader.core.domain.model.ChecksumSpec
import com.nimbus.downloader.core.domain.model.MediaFormat
import com.nimbus.downloader.core.domain.model.PlaylistEntry
import com.nimbus.downloader.core.domain.model.TorrentFileEntry
import com.nimbus.downloader.core.domain.model.VideoDetails
import kotlinx.coroutines.flow.Flow
import java.io.File

sealed interface EngineEvent {
    data class MetadataReady(val totalBytes: Long, val fileName: String?, val mimeType: String?) : EngineEvent
    data class Progress(
        val downloadedBytes: Long,
        val totalBytes: Long,
        val speedBps: Long,
        val activeConnections: Int,
    ) : EngineEvent

    data class SegmentProgress(
        val segmentIndex: Int,
        val rangeStart: Long,
        val rangeEnd: Long,
        val writtenBytes: Long,
    ) : EngineEvent

    data class ChecksumVerified(val algorithm: String, val actual: String, val verified: Boolean) : EngineEvent
    data class Completed(val filePath: String, val sizeBytes: Long) : EngineEvent
    data class Failed(val reason: String, val retryable: Boolean) : EngineEvent
}

data class DirectDownloadRequest(
    val id: Long = 0L,
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val connections: Int = 16,
    val speedCapBps: Long? = null,
    val checksum: ChecksumSpec? = null,
    val fileName: String? = null,
    val proxy: ProxyConfig? = null,
)

data class ProxyConfig(
    val host: String,
    val port: Int,
    val type: ProxyType = ProxyType.HTTP,
    val username: String? = null,
    val password: String? = null,
)

enum class ProxyType { HTTP, SOCKS }

interface DirectDownloadEngine {
    fun run(request: DirectDownloadRequest): Flow<EngineEvent>
    fun supportsResume(): Boolean = true
}

interface VideoExtractionEngine {
    suspend fun resolve(url: String, headers: Map<String, String> = emptyMap()): Result<VideoDetails>
    suspend fun resolvePlaylist(url: String, headers: Map<String, String> = emptyMap()): Result<List<PlaylistEntry>> =
        Result.failure(UnsupportedOperationException("Playlist resolution is not supported by this engine"))

    fun download(video: VideoDetails, format: MediaFormat): Flow<EngineEvent> = resolveToDirect(video, format)
    fun resolveToDirect(video: VideoDetails, format: MediaFormat): Flow<EngineEvent>
    val engineName: String
}

interface TorrentEngine {
    suspend fun fetchMetadata(source: TorrentSource): Result<com.nimbus.downloader.core.domain.model.TorrentDetails>
    fun download(
        source: TorrentSource,
        files: List<TorrentFileEntry> = emptyList(),
        sequential: Boolean = false,
    ): Flow<EngineEvent>

    suspend fun setSequential(downloadId: Long, enabled: Boolean)
    suspend fun setFilePriority(downloadId: Long, fileIndex: Int, selected: Boolean)
    suspend fun addTrackers(downloadId: Long, trackers: List<String>)

    fun previewFile(source: TorrentSource): File? = null

    val engineName: String
}

sealed interface TorrentSource {
    val uri: String
    data class Magnet(override val uri: String) : TorrentSource
    data class TorrentFile(override val uri: String) : TorrentSource
}
