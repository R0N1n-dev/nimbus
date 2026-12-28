package com.nimbus.downloader.core.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class NimbusDb private constructor(context: Context) :
    SQLiteOpenHelper(context, "nimbus.db", null, DB_VERSION) {

    private val _version = MutableStateFlow(0L)
    val invalidation: StateFlow<Long> = _version

    fun notifyChanged() {
        _version.value = _version.value + 1
    }

    override fun onConfigure(db: SQLiteDatabase) {
        // REPLACE (used by upsert) only fires delete triggers when recursive
        // triggers are enabled; without this the FTS index drifts out of sync.
        db.execSQL("PRAGMA recursive_triggers = ON")
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE downloads (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                url TEXT NOT NULL,
                title TEXT NOT NULL,
                fileName TEXT,
                type TEXT NOT NULL,
                status TEXT NOT NULL,
                totalBytes INTEGER NOT NULL DEFAULT 0,
                downloadedBytes INTEGER NOT NULL DEFAULT 0,
                speedBps INTEGER NOT NULL DEFAULT 0,
                connections INTEGER NOT NULL DEFAULT 1,
                error TEXT,
                createdAt INTEGER NOT NULL,
                completedAt INTEGER,
                destinationPath TEXT,
                mimeType TEXT,
                videoExtractor TEXT,
                videoUploader TEXT,
                videoDurationSeconds INTEGER,
                videoThumbnailUrl TEXT,
                videoFormatsJson TEXT,
                videoSelectedFormatId TEXT,
                videoSubtitlesJson TEXT,
                videoSubtitleLang TEXT,
                torrentInfoHash TEXT,
                torrentName TEXT,
                torrentPeers INTEGER NOT NULL DEFAULT 0,
                torrentSeeds INTEGER NOT NULL DEFAULT 0,
                torrentFilesJson TEXT,
                torrentTrackerCount INTEGER NOT NULL DEFAULT 0,
                checksumAlgorithm TEXT,
                checksumExpected TEXT,
                checksumActual TEXT,
                constraintName TEXT NOT NULL DEFAULT 'ANY',
                sequential INTEGER NOT NULL DEFAULT 0,
                priority INTEGER NOT NULL DEFAULT 0,
                tags TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX idx_downloads_status ON downloads(status)")
        db.execSQL("CREATE INDEX idx_downloads_createdAt ON downloads(createdAt)")
        db.execSQL(
            "CREATE VIRTUAL TABLE downloads_fts USING fts4(title, fileName, content=`downloads`)",
        )
        db.execSQL(
            """
            CREATE TRIGGER downloads_ai AFTER INSERT ON downloads BEGIN
                INSERT INTO downloads_fts(docid, title, fileName) VALUES (new.id, new.title, new.fileName);
            END
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TRIGGER downloads_au AFTER UPDATE ON downloads BEGIN
                INSERT INTO downloads_fts(downloads_fts, docid, title, fileName)
                    VALUES ('delete', old.id, old.title, old.fileName);
                INSERT INTO downloads_fts(docid, title, fileName) VALUES (new.id, new.title, new.fileName);
            END
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TRIGGER downloads_ad AFTER DELETE ON downloads BEGIN
                INSERT INTO downloads_fts(downloads_fts, docid, title, fileName)
                    VALUES ('delete', old.id, old.title, old.fileName);
            END
            """.trimIndent(),
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE downloads ADD COLUMN videoSubtitlesJson TEXT")
            db.execSQL("ALTER TABLE downloads ADD COLUMN videoSubtitleLang TEXT")
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE downloads ADD COLUMN priority INTEGER NOT NULL DEFAULT 0")
        }
        if (oldVersion < 4) {
            db.execSQL("ALTER TABLE downloads ADD COLUMN tags TEXT NOT NULL DEFAULT ''")
        }
        if (oldVersion < 5) {
            // Safety net for databases created before the FTS table/triggers
            // existed, and a one-time rebuild to clear any drift accumulated
            // by REPLACE writes before recursive_triggers was enabled.
            db.execSQL(
                "CREATE VIRTUAL TABLE IF NOT EXISTS downloads_fts USING fts4(title, fileName, content=`downloads`)",
            )
            db.execSQL(
                """
                CREATE TRIGGER IF NOT EXISTS downloads_ai AFTER INSERT ON downloads BEGIN
                    INSERT INTO downloads_fts(docid, title, fileName) VALUES (new.id, new.title, new.fileName);
                END
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TRIGGER IF NOT EXISTS downloads_au AFTER UPDATE ON downloads BEGIN
                    INSERT INTO downloads_fts(downloads_fts, docid, title, fileName)
                        VALUES ('delete', old.id, old.title, old.fileName);
                    INSERT INTO downloads_fts(docid, title, fileName) VALUES (new.id, new.title, new.fileName);
                END
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TRIGGER IF NOT EXISTS downloads_ad AFTER DELETE ON downloads BEGIN
                    INSERT INTO downloads_fts(downloads_fts, docid, title, fileName)
                        VALUES ('delete', old.id, old.title, old.fileName);
                END
                """.trimIndent(),
            )
            db.execSQL("INSERT INTO downloads_fts(downloads_fts) VALUES('rebuild')")
        }
    }

    override fun onDowngrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        onUpgrade(db, oldVersion, newVersion)
    }

    companion object {
        const val DB_VERSION = 5

        @Volatile
        private var instance: NimbusDb? = null

        fun get(context: Context): NimbusDb =
            instance ?: synchronized(this) {
                instance ?: NimbusDb(context.applicationContext).also { instance = it }
            }
    }
}
