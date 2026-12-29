package com.nimbus.downloader.core.data.db

import android.content.ContentValues
import android.app.Application
import android.content.Context
import org.robolectric.RuntimeEnvironment
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.junit.Assert.assertTrue

/**
 * Runs the real NimbusDb (Android SQLiteOpenHelper) against Robolectric's
 * native SQLite, exercising the exact write path "add a download" uses:
 * insert -> updateStatus -> updateProgress -> upsert -> delete, plus the
 * v4 -> v6 upgrade path from an old database with the FTS machinery.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NimbusDbTest {

    private fun context(): Context = RuntimeEnvironment.getApplication() as Application

    private fun entity(title: String, status: String): DownloadEntity = DownloadEntity(
        id = 0,
        url = "https://example.com/$title.mp4",
        title = title,
        fileName = null,
        type = "FILE",
        status = status,
        totalBytes = 0,
        downloadedBytes = 0,
        speedBps = 0,
        connections = 4,
        error = null,
        createdAt = 1L,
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
        checksumAlgorithm = null,
        checksumExpected = null,
        checksumActual = null,
        constraintName = "ANY",
        sequential = false,
        priority = 0,
        tags = "",
    )

    @Test
    fun `fresh install - full add-download write path succeeds`() {
        val dao = DownloadDao(NimbusDb.get(context()))
        val id = kotlinx.coroutines.runBlocking { dao.insert(entity("clip one", "QUEUED")) }
        assertTrue(id > 0)
        kotlinx.coroutines.runBlocking {
            dao.updateStatus(id, "DOWNLOADING", null)
            dao.updateProgress(id, 500L, 1000L, 8000L, 4)
            dao.updateStatus(id, "COMPLETED", null)
            dao.upsert(entity("clip one", "COMPLETED").copy(id = id, destinationPath = "content://media/x"))
            dao.delete(id)
        }
    }

    @Test
    fun `upgrade from legacy database with FTS machinery - all writes succeed afterwards`() {
        val context = context()
        val dbName = "nimbus.db"
        context.deleteDatabase(dbName)

        // Build a legacy v4 database by hand (schema as shipped before v6).
        val legacy = context.openOrCreateDatabase(dbName, Context.MODE_PRIVATE, null)
        legacy.execSQL(
            """
            CREATE TABLE downloads (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                url TEXT NOT NULL, title TEXT NOT NULL, fileName TEXT,
                type TEXT NOT NULL, status TEXT NOT NULL,
                totalBytes INTEGER NOT NULL DEFAULT 0,
                downloadedBytes INTEGER NOT NULL DEFAULT 0,
                speedBps INTEGER NOT NULL DEFAULT 0,
                connections INTEGER NOT NULL DEFAULT 1,
                error TEXT, createdAt INTEGER NOT NULL, completedAt INTEGER,
                destinationPath TEXT, mimeType TEXT,
                videoExtractor TEXT, videoUploader TEXT, videoDurationSeconds INTEGER,
                videoThumbnailUrl TEXT, videoFormatsJson TEXT, videoSelectedFormatId TEXT,
                videoSubtitlesJson TEXT, videoSubtitleLang TEXT,
                torrentInfoHash TEXT, torrentName TEXT,
                torrentPeers INTEGER NOT NULL DEFAULT 0,
                torrentSeeds INTEGER NOT NULL DEFAULT 0,
                torrentFilesJson TEXT, torrentTrackerCount INTEGER NOT NULL DEFAULT 0,
                checksumAlgorithm TEXT, checksumExpected TEXT, checksumActual TEXT,
                constraintName TEXT NOT NULL DEFAULT 'ANY',
                sequential INTEGER NOT NULL DEFAULT 0,
                priority INTEGER NOT NULL DEFAULT 0,
                tags TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )
        legacy.execSQL("CREATE VIRTUAL TABLE downloads_fts USING fts4(title, fileName, content=`downloads`)")
        legacy.execSQL(
            "CREATE TRIGGER downloads_ai AFTER INSERT ON downloads BEGIN " +
                "INSERT INTO downloads_fts(docid, title, fileName) VALUES (new.id, new.title, new.fileName); END",
        )
        legacy.execSQL(
            "CREATE TRIGGER downloads_au AFTER UPDATE ON downloads BEGIN " +
                "INSERT INTO downloads_fts(downloads_fts, docid, title, fileName) " +
                "VALUES ('delete', old.id, old.title, old.fileName); " +
                "INSERT INTO downloads_fts(docid, title, fileName) VALUES (new.id, new.title, new.fileName); END",
        )
        val values = ContentValues().apply {
            put("url", "https://example.com/old.mp4")
            put("title", "legacy clip")
            put("type", "FILE")
            put("status", "QUEUED")
            put("createdAt", 1L)
        }
        legacy.insert("downloads", null, values)
        legacy.version = 4
        legacy.close()

        // Opening through NimbusDb runs onUpgrade(4 -> 6): drops the FTS machinery.
        val dao = DownloadDao(NimbusDb.get(context))
        val id = kotlinx.coroutines.runBlocking { dao.insert(entity("new clip", "QUEUED")) }
        kotlinx.coroutines.runBlocking {
            dao.updateStatus(id, "DOWNLOADING", null)
            dao.updateProgress(id, 100L, 200L, 4000L, 2)
            dao.updateStatus(id, "COMPLETED", null)
            dao.upsert(entity("new clip", "COMPLETED").copy(id = id, downloadedBytes = 200L))
            dao.pauseAll()
            dao.resumeAll()
            dao.delete(id)
        }
    }
}
