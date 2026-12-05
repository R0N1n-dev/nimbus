package com.nimbus.downloader.core.domain.model

enum class DownloadType {
    VIDEO,
    FILE,
    TORRENT,
}

enum class TaskStatus {
    QUEUED,
    FETCHING_METADATA,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
}

enum class NetworkConstraint {
    ANY,
    WIFI_ONLY,
    CHARGING_ONLY,
    WIFI_OR_CHARGING,
}

data class DownloadTask(
    val id: Long,
    val url: String,
    val title: String,
    val fileName: String?,
    val type: DownloadType,
    val status: TaskStatus,
    val priority: Int = 0,
    val tags: List<String> = emptyList(),
    val totalBytes: Long = 0L,
    val downloadedBytes: Long = 0L,
    val speedBps: Long = 0L,
    val connections: Int = 1,
    val error: String? = null,
    val createdAt: Long = 0L,
    val completedAt: Long? = null,
    val destinationPath: String? = null,
    val mimeType: String? = null,
    val videoDetails: VideoDetails? = null,
    val torrentDetails: TorrentDetails? = null,
    val checksum: ChecksumReport? = null,
    val constraint: NetworkConstraint = NetworkConstraint.ANY,
    val sequential: Boolean = false,
)

data class VideoDetails(
    val extractor: String,
    val uploader: String?,
    val durationSeconds: Long?,
    val thumbnailUrl: String?,
    val formats: List<MediaFormat>,
    val selectedFormatId: String?,
    val subtitles: List<SubtitleTrack> = emptyList(),
    val selectedSubtitleLang: String? = null,
)

data class SubtitleTrack(
    val lang: String,
    val label: String? = null,
    val url: String,
    val ext: String,
)

data class MediaFormat(
    val id: String,
    val label: String,
    val kind: MediaKind,
    val container: String,
    val averageBitrateBps: Long? = null,
    val width: Int? = null,
    val height: Int? = null,
    val fps: Double? = null,
    val filesizeBytes: Long? = null,
    val directUrl: String? = null,
    val audioUrl: String? = null,
    val needsMux: Boolean = false,
)

enum class MediaKind { VIDEO, AUDIO_ONLY, VIDEO_ONLY }

data class TorrentDetails(
    val infoHash: String?,
    val name: String?,
    val peers: Int = 0,
    val seeds: Int = 0,
    val files: List<TorrentFileEntry> = emptyList(),
    val trackerCount: Int = 0,
)

data class PlaylistEntry(
    val id: String,
    val url: String,
    val title: String,
    val durationSeconds: Long? = null,
)

data class TorrentFileEntry(
    val index: Int,
    val path: String,
    val sizeBytes: Long,
    val selected: Boolean = true,
    val downloadedBytes: Long = 0,
)

data class ChecksumReport(
    val algorithm: ChecksumAlgorithm,
    val expected: String?,
    val actual: String,
    val verified: Boolean,
)
