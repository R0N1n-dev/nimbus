package com.nimbus.downloader.core.data.db

import com.nimbus.downloader.core.domain.model.ChecksumAlgorithm
import com.nimbus.downloader.core.domain.model.ChecksumReport
import com.nimbus.downloader.core.domain.model.DownloadTask
import com.nimbus.downloader.core.domain.model.DownloadType
import com.nimbus.downloader.core.domain.model.MediaFormat
import com.nimbus.downloader.core.domain.model.NetworkConstraint
import com.nimbus.downloader.core.domain.model.SubtitleTrack
import com.nimbus.downloader.core.domain.model.TaskStatus
import com.nimbus.downloader.core.domain.model.TorrentDetails
import com.nimbus.downloader.core.domain.model.TorrentFileEntry
import com.nimbus.downloader.core.domain.model.VideoDetails
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

val DataJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

fun DownloadEntity.toDomain(): DownloadTask = DownloadTask(
    id = id,
    url = url,
    title = title,
    fileName = fileName,
    type = runCatching { DownloadType.valueOf(type) }.getOrDefault(DownloadType.FILE),
    status = runCatching { TaskStatus.valueOf(status) }.getOrDefault(TaskStatus.FAILED),
    priority = priority,
    tags = tags.split(',').map { it.trim() }.filter { it.isNotEmpty() },
    totalBytes = totalBytes,
    downloadedBytes = downloadedBytes,
    speedBps = speedBps,
    connections = connections,
    error = error,
    createdAt = createdAt,
    completedAt = completedAt,
    destinationPath = destinationPath,
    mimeType = mimeType,
    videoDetails = videoFormatsJson?.let { formatsJson ->
        VideoDetails(
            extractor = videoExtractor ?: "unknown",
            uploader = videoUploader,
            durationSeconds = videoDurationSeconds,
            thumbnailUrl = videoThumbnailUrl,
            formats = runCatching {
                DataJson.decodeFromString<List<MediaFormat>>(formatsJson)
            }.getOrDefault(emptyList()),
            selectedFormatId = videoSelectedFormatId,
            subtitles = runCatching {
                DataJson.decodeFromString<List<SubtitleTrack>>(videoSubtitlesJson ?: "[]")
            }.getOrDefault(emptyList()),
            selectedSubtitleLang = videoSubtitleLang,
        )
    },
    torrentDetails = torrentInfoHash?.let { hash ->
        TorrentDetails(
            infoHash = hash,
            name = torrentName,
            peers = torrentPeers,
            seeds = torrentSeeds,
            files = runCatching {
                DataJson.decodeFromString<List<TorrentFileEntry>>(torrentFilesJson ?: "[]")
            }.getOrDefault(emptyList()),
            trackerCount = torrentTrackerCount,
        )
    },
    checksum = checksumAlgorithm?.let { algo ->
        ChecksumReport(
            algorithm = runCatching { ChecksumAlgorithm.valueOf(algo) }
                .getOrDefault(ChecksumAlgorithm.SHA256),
            expected = checksumExpected,
            actual = checksumActual ?: "",
            verified = checksumExpected == null || checksumExpected == checksumActual,
        )
    },
    constraint = runCatching { NetworkConstraint.valueOf(constraintName) }
        .getOrDefault(NetworkConstraint.ANY),
    sequential = sequential,
)

fun DownloadTask.toEntity(): DownloadEntity = DownloadEntity(
    id = id,
    url = url,
    title = title,
    fileName = fileName,
    type = type.name,
    status = status.name,
    priority = priority,
    tags = tags.joinToString(","),
    totalBytes = totalBytes,
    downloadedBytes = downloadedBytes,
    speedBps = speedBps,
    connections = connections,
    error = error,
    createdAt = createdAt,
    completedAt = completedAt,
    destinationPath = destinationPath,
    mimeType = mimeType,
    videoExtractor = videoDetails?.extractor,
    videoUploader = videoDetails?.uploader,
    videoDurationSeconds = videoDetails?.durationSeconds,
    videoThumbnailUrl = videoDetails?.thumbnailUrl,
    videoFormatsJson = videoDetails?.let { DataJson.encodeToString(it.formats) },
    videoSelectedFormatId = videoDetails?.selectedFormatId,
    videoSubtitlesJson = videoDetails?.let { DataJson.encodeToString(it.subtitles) },
    videoSubtitleLang = videoDetails?.selectedSubtitleLang,
    torrentInfoHash = torrentDetails?.infoHash,
    torrentName = torrentDetails?.name,
    torrentPeers = torrentDetails?.peers ?: 0,
    torrentSeeds = torrentDetails?.seeds ?: 0,
    torrentFilesJson = torrentDetails?.let { DataJson.encodeToString(it.files) },
    torrentTrackerCount = torrentDetails?.trackerCount ?: 0,
    checksumAlgorithm = checksum?.algorithm?.name,
    checksumExpected = checksum?.expected,
    checksumActual = checksum?.actual,
    constraintName = constraint.name,
    sequential = sequential,
)
