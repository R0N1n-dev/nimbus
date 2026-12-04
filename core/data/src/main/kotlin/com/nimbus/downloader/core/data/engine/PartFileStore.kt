package com.nimbus.downloader.core.data.engine

import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

class PartFileStore private constructor(
    private val partFile: File,
    private val journalFile: File,
) : Closeable {

    private lateinit var channel: RandomAccessFile

    val path: String get() = partFile.absolutePath

    fun open(totalBytes: Long) {
        partFile.parentFile?.mkdirs()
        channel = RandomAccessFile(partFile, "rw")
        if (channel.length() < totalBytes) {
            channel.setLength(totalBytes)
        }
    }

    fun writeAt(offset: Long, buffer: ByteArray, count: Int) {
        synchronized(channel) {
            channel.seek(offset)
            channel.write(buffer, 0, count)
        }
    }

    fun readAt(offset: Long, length: Int): ByteArray {
        synchronized(channel) {
            channel.seek(offset)
            val buffer = ByteArray(length)
            channel.readFully(buffer)
            return buffer
        }
    }

    fun size(): Long = if (this::channel.isInitialized) channel.length() else partFile.length()

    fun finalizeAs(target: File): File {
        close()
        target.parentFile?.mkdirs()
        if (target.exists()) target.delete()
        if (!partFile.renameTo(target)) {
            partFile.copyTo(target, overwrite = true)
            partFile.delete()
        }
        journalFile.delete()
        return target
    }

    fun deleteParts() {
        close()
        partFile.delete()
        journalFile.delete()
    }

    override fun close() {
        if (this::channel.isInitialized) {
            runCatching { channel.close() }
        }
    }

    companion object {
        fun create(workDir: File, downloadId: Long, suggestedName: String): PartFileStore {
            workDir.mkdirs()
            val safe = suggestedName.replace(Regex("[\\\\/:*?\"<>|]"), "_")
            val part = File(workDir, "$downloadId-$safe.part")
            val journal = File(workDir, "$downloadId-$safe.journal")
            return PartFileStore(part, journal)
        }

        @Throws(IOException::class)
        fun writeJournal(journal: File, content: String) {
            journal.parentFile?.mkdirs()
            val tmp = File(journal.parentFile, journal.name + ".tmp")
            tmp.writeText(content)
            if (!tmp.renameTo(journal)) {
                journal.writeText(content)
                tmp.delete()
            }
        }
    }
}
