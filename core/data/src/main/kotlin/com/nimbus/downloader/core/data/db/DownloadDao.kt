package com.nimbus.downloader.core.data.db

import android.content.ContentValues
import android.database.Cursor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

class DownloadDao(private val db: NimbusDb) {

    private fun Cursor.toEntity(): DownloadEntity {
        val c = this
        return DownloadEntity(
            id = c.getLong(c.getColumnIndexOrThrow("id")),
            url = c.getString(c.getColumnIndexOrThrow("url")),
            title = c.getString(c.getColumnIndexOrThrow("title")),
            fileName = c.getStringOrNull("fileName"),
            type = c.getString(c.getColumnIndexOrThrow("type")),
            status = c.getString(c.getColumnIndexOrThrow("status")),
            priority = c.getInt(c.getColumnIndexOrThrow("priority")),
            tags = c.getString(c.getColumnIndexOrThrow("tags")).orEmpty(),
            totalBytes = c.getLong(c.getColumnIndexOrThrow("totalBytes")),
            downloadedBytes = c.getLong(c.getColumnIndexOrThrow("downloadedBytes")),
            speedBps = c.getLong(c.getColumnIndexOrThrow("speedBps")),
            connections = c.getInt(c.getColumnIndexOrThrow("connections")),
            error = c.getStringOrNull("error"),
            createdAt = c.getLong(c.getColumnIndexOrThrow("createdAt")),
            completedAt = c.getLongOrNull("completedAt"),
            destinationPath = c.getStringOrNull("destinationPath"),
            mimeType = c.getStringOrNull("mimeType"),
            videoExtractor = c.getStringOrNull("videoExtractor"),
            videoUploader = c.getStringOrNull("videoUploader"),
            videoDurationSeconds = c.getLongOrNull("videoDurationSeconds"),
            videoThumbnailUrl = c.getStringOrNull("videoThumbnailUrl"),
            videoFormatsJson = c.getStringOrNull("videoFormatsJson"),
            videoSelectedFormatId = c.getStringOrNull("videoSelectedFormatId"),
            videoSubtitlesJson = c.getStringOrNull("videoSubtitlesJson"),
            videoSubtitleLang = c.getStringOrNull("videoSubtitleLang"),
            torrentInfoHash = c.getStringOrNull("torrentInfoHash"),
            torrentName = c.getStringOrNull("torrentName"),
            torrentPeers = c.getInt(c.getColumnIndexOrThrow("torrentPeers")),
            torrentSeeds = c.getInt(c.getColumnIndexOrThrow("torrentSeeds")),
            torrentFilesJson = c.getStringOrNull("torrentFilesJson"),
            torrentTrackerCount = c.getInt(c.getColumnIndexOrThrow("torrentTrackerCount")),
            checksumAlgorithm = c.getStringOrNull("checksumAlgorithm"),
            checksumExpected = c.getStringOrNull("checksumExpected"),
            checksumActual = c.getStringOrNull("checksumActual"),
            constraintName = c.getString(c.getColumnIndexOrThrow("constraintName")),
            sequential = c.getInt(c.getColumnIndexOrThrow("sequential")) == 1,
        )
    }

    private fun Cursor.getStringOrNull(name: String): String? =
        if (isNull(getColumnIndexOrThrow(name))) null else getString(getColumnIndexOrThrow(name))

    private fun Cursor.getLongOrNull(name: String): Long? =
        if (isNull(getColumnIndexOrThrow(name))) null else getLong(getColumnIndexOrThrow(name))

    private fun DownloadEntity.toValues(): ContentValues = ContentValues().apply {
        put("url", url)
        put("title", title)
        put("fileName", fileName)
        put("type", type)
        put("status", status)
        put("priority", priority)
        put("tags", tags)
        put("totalBytes", totalBytes)
        put("downloadedBytes", downloadedBytes)
        put("speedBps", speedBps)
        put("connections", connections)
        put("error", error)
        put("createdAt", createdAt)
        put("completedAt", completedAt)
        put("destinationPath", destinationPath)
        put("mimeType", mimeType)
        put("videoExtractor", videoExtractor)
        put("videoUploader", videoUploader)
        put("videoDurationSeconds", videoDurationSeconds)
        put("videoThumbnailUrl", videoThumbnailUrl)
        put("videoFormatsJson", videoFormatsJson)
        put("videoSelectedFormatId", videoSelectedFormatId)
        put("videoSubtitlesJson", videoSubtitlesJson)
        put("videoSubtitleLang", videoSubtitleLang)
        put("torrentInfoHash", torrentInfoHash)
        put("torrentName", torrentName)
        put("torrentPeers", torrentPeers)
        put("torrentSeeds", torrentSeeds)
        put("torrentFilesJson", torrentFilesJson)
        put("torrentTrackerCount", torrentTrackerCount)
        put("checksumAlgorithm", checksumAlgorithm)
        put("checksumExpected", checksumExpected)
        put("checksumActual", checksumActual)
        put("constraintName", constraintName)
        put("sequential", if (sequential) 1 else 0)
    }

    private fun query(sql: String, args: Array<String>? = null): List<DownloadEntity> =
        db.readableDatabase.rawQuery(sql, args).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(cursor.toEntity())
            }
        }

    fun observeActive(): Flow<List<DownloadEntity>> = observed {
        query(
            "SELECT * FROM downloads WHERE status IN ('QUEUED','FETCHING_METADATA','DOWNLOADING') ORDER BY priority DESC, createdAt DESC",
        )
    }

    fun observeQueued(): Flow<List<DownloadEntity>> = observed {
        query(
            "SELECT * FROM downloads WHERE status = 'QUEUED' ORDER BY priority DESC, createdAt DESC",
        )
    }

    fun observeByStatus(status: String): Flow<List<DownloadEntity>> = observed {
        query("SELECT * FROM downloads WHERE status = ? ORDER BY createdAt DESC", arrayOf(status))
    }

    fun observeAll(): Flow<List<DownloadEntity>> = observed {
        query("SELECT * FROM downloads ORDER BY createdAt DESC")
    }

    fun observeById(id: Long): Flow<DownloadEntity?> = observed {
        query("SELECT * FROM downloads WHERE id = ?", arrayOf(id.toString())).firstOrNull()
    }

    private fun <T> observed(query: () -> T): Flow<T> = flow {
        db.invalidation.collect {
            emit(query())
        }
    }
        .distinctUntilChanged()
        .conflate()
        .flowOn(Dispatchers.IO)

    suspend fun getById(id: Long): DownloadEntity? = withContext(Dispatchers.IO) {
        query("SELECT * FROM downloads WHERE id = ?", arrayOf(id.toString())).firstOrNull()
    }

    suspend fun insert(entity: DownloadEntity): Long = withContext(Dispatchers.IO) {
        val id = db.writableDatabase.insert("downloads", null, entity.toValues())
        db.notifyChanged()
        id
    }

    suspend fun upsert(entity: DownloadEntity) = withContext(Dispatchers.IO) {
        // UPDATE first, INSERT when the row does not exist yet. INSERT OR
        // REPLACE deletes and re-inserts the row, which corrupts any triggers
        // that depend on the old row surviving (and had drifted the old FTS
        // index before it was removed).
        val updated = db.writableDatabase.update(
            "downloads",
            entity.toValues(),
            "id = ?",
            arrayOf(entity.id.toString()),
        )
        if (updated == 0) {
            db.writableDatabase.insert("downloads", null, entity.toValues())
        }
        db.notifyChanged()
    }

    suspend fun updateProgress(
        id: Long,
        downloaded: Long,
        total: Long,
        speed: Long,
        connections: Int,
    ) = withContext(Dispatchers.IO) {
        db.writableDatabase.execSQL(
            "UPDATE downloads SET downloadedBytes = ?, totalBytes = ?, speedBps = ?, connections = ? WHERE id = ?",
            arrayOf<Any>(downloaded, total, speed, connections, id),
        )
        db.notifyChanged()
    }

    suspend fun updateStatus(id: Long, status: String, error: String?) =
        withContext(Dispatchers.IO) {
            db.writableDatabase.execSQL(
                "UPDATE downloads SET status = ?, error = ? WHERE id = ?",
                arrayOf<Any>(status, error ?: "", id),
            )
            db.notifyChanged()
        }

    suspend fun pause(id: Long) = withContext(Dispatchers.IO) {
        db.writableDatabase.execSQL(
            "UPDATE downloads SET status = 'PAUSED', speedBps = 0 WHERE id = ? AND status IN ('QUEUED','DOWNLOADING','FETCHING_METADATA')",
            arrayOf<Any>(id),
        )
        db.notifyChanged()
    }

    suspend fun resume(id: Long) = withContext(Dispatchers.IO) {
        db.writableDatabase.execSQL(
            "UPDATE downloads SET status = 'QUEUED', error = NULL WHERE id = ? AND status IN ('PAUSED','FAILED')",
            arrayOf<Any>(id),
        )
        db.notifyChanged()
    }

    suspend fun delete(id: Long) = withContext(Dispatchers.IO) {
        db.writableDatabase.delete("downloads", "id = ?", arrayOf(id.toString()))
        db.notifyChanged()
    }

    suspend fun updatePriority(id: Long, priority: Int) = withContext(Dispatchers.IO) {
        db.writableDatabase.execSQL(
            "UPDATE downloads SET priority = ? WHERE id = ?",
            arrayOf<Any>(priority, id),
        )
        db.notifyChanged()
    }

    suspend fun updateTags(id: Long, tags: String) = withContext(Dispatchers.IO) {
        db.writableDatabase.execSQL(
            "UPDATE downloads SET tags = ? WHERE id = ?",
            arrayOf<Any>(tags, id),
        )
        db.notifyChanged()
    }

    suspend fun pauseAll() = withContext(Dispatchers.IO) {
        db.writableDatabase.execSQL(
            "UPDATE downloads SET status = 'PAUSED', speedBps = 0 WHERE status IN ('QUEUED','DOWNLOADING','FETCHING_METADATA')",
        )
        db.notifyChanged()
    }

    suspend fun resumeAll() = withContext(Dispatchers.IO) {
        db.writableDatabase.execSQL(
            "UPDATE downloads SET status = 'QUEUED', error = NULL WHERE status IN ('PAUSED','FAILED')",
        )
        db.notifyChanged()
    }

    suspend fun clearCompleted() = withContext(Dispatchers.IO) {
        db.writableDatabase.delete("downloads", "status = 'COMPLETED'", null)
        db.notifyChanged()
    }

    fun observeAggregateSpeed(): Flow<Long> = observed {
        db.readableDatabase.rawQuery(
            "SELECT COALESCE(SUM(speedBps), 0) FROM downloads WHERE status = 'DOWNLOADING'",
            null,
        ).use { c -> if (c.moveToFirst()) c.getLong(0) else 0L }
    }

    fun observeActiveCount(): Flow<Int> = observed {
        db.readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM downloads WHERE status = 'DOWNLOADING'",
            null,
        ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
    }
}
