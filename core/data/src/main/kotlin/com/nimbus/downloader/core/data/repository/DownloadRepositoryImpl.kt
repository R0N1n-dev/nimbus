package com.nimbus.downloader.core.data.repository

import com.nimbus.downloader.core.data.db.DownloadDao
import com.nimbus.downloader.core.data.db.toDomain
import com.nimbus.downloader.core.data.db.toEntity
import com.nimbus.downloader.core.domain.model.DownloadTask
import com.nimbus.downloader.core.domain.model.TaskStatus
import com.nimbus.downloader.core.domain.repository.DownloadRepository
import com.nimbus.downloader.core.domain.repository.NewDownload
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class DownloadRepositoryImpl constructor(
    private val dao: DownloadDao,
) : DownloadRepository {

    override fun observeActive(): Flow<List<DownloadTask>> =
        dao.observeActive().map { list -> list.map { it.toDomain() } }

    override fun observeByStatus(statuses: Set<TaskStatus>): Flow<List<DownloadTask>> =
        dao.observeAll().map { list ->
            list.map { it.toDomain() }.filter { it.status in statuses }
        }

    override fun observeById(id: Long): Flow<DownloadTask?> =
        dao.observeById(id).map { it?.toDomain() }

    override fun observeAll(): Flow<List<DownloadTask>> =
        dao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun search(query: String): Flow<List<DownloadTask>> =
        dao.search("$query*").map { list -> list.map { it.toDomain() } }

    override suspend fun get(id: Long): DownloadTask? = dao.getById(id)?.toDomain()

    override suspend fun add(download: NewDownload): Long = dao.insert(
        com.nimbus.downloader.core.data.db.DownloadEntity(
            id = 0,
            url = download.url,
            title = download.title,
            fileName = download.fileName,
            type = download.type.name,
            status = TaskStatus.QUEUED.name,
            priority = 0,
            tags = "",
            totalBytes = 0,
            downloadedBytes = 0,
            speedBps = 0,
            connections = download.connections,
            error = null,
            createdAt = System.currentTimeMillis(),
            completedAt = null,
            destinationPath = null,
            mimeType = null,
            videoExtractor = null,
            videoUploader = null,
            videoDurationSeconds = null,
            videoThumbnailUrl = null,
            videoFormatsJson = null,
            videoSelectedFormatId = null,
            videoSubtitlesJson = null,
            videoSubtitleLang = null,
            torrentInfoHash = null,
            torrentName = null,
            torrentPeers = 0,
            torrentSeeds = 0,
            torrentFilesJson = null,
            torrentTrackerCount = 0,
            checksumAlgorithm = download.checksum?.algorithm?.name,
            checksumExpected = download.checksum?.expectedHex,
            checksumActual = null,
            constraintName = download.constraint.name,
            sequential = download.sequential,
        ),
    )

    override suspend fun update(task: DownloadTask) = dao.upsert(task.toEntity())

    override suspend fun updateProgress(
        id: Long,
        downloadedBytes: Long,
        totalBytes: Long,
        speedBps: Long,
        connections: Int,
    ) = dao.updateProgress(id, downloadedBytes, totalBytes, speedBps, connections)

    override suspend fun updateStatus(id: Long, status: TaskStatus, error: String?) {
        dao.updateStatus(id, status.name, error)
        if (status == TaskStatus.COMPLETED) {
            dao.getById(id)?.let { entity ->
                dao.upsert(entity.copy(completedAt = System.currentTimeMillis()))
            }
        }
    }

    override suspend fun pause(id: Long) = dao.pause(id)

    override suspend fun resume(id: Long) = dao.resume(id)

    override suspend fun remove(id: Long) = dao.delete(id)

    override suspend fun setTags(id: Long, tags: List<String>) {
        dao.updateTags(id, tags.joinToString(","))
    }

    override suspend fun pauseAll() = dao.pauseAll()

    override suspend fun resumeAll() = dao.resumeAll()

    override suspend fun clearCompleted() = dao.clearCompleted()

    override suspend fun reorder(ids: List<Long>) {
        val all = dao.observeAll().first()
        val queuedIds = ids.filter { id -> all.any { it.id == id && it.status == TaskStatus.QUEUED.name } }
        val count = queuedIds.size
        queuedIds.forEachIndexed { index, id ->
            dao.updatePriority(id, count - 1 - index)
        }
    }
}
