package com.nimbus.downloader.core.data.storage

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MediaStoreWriter constructor(
    private val context: Context,
) {

    sealed interface Result {
        data class Stored(val uri: Uri, val displayPath: String) : Result
        data class Private(val file: File) : Result
        data class Failure(val message: String) : Result
    }

    suspend fun publish(
        stagedFile: File,
        displayName: String,
        mimeType: String?,
        category: Category = Category.fromName(displayName),
        subPath: String? = null,
    ): Result = withContext(Dispatchers.IO) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                val relativePath = subPath?.takeIf { it.isNotBlank() }
                    ?.let { "Download/$it/" }
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType ?: category.defaultMime)
                    relativePath?.let { put(MediaStore.MediaColumns.RELATIVE_PATH, it) }
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = resolver.insert(collection, values)
                    ?: return@runCatching Result.Failure("MediaStore rejected the insert")
                resolver.openFileDescriptor(uri, "w")?.use { pfd ->
                    stagedFile.inputStream().use { input ->
                        java.io.FileOutputStream(pfd.fileDescriptor).use { out ->
                            input.copyTo(out)
                        }
                    }
                } ?: return@runCatching Result.Failure("Could not open MediaStore descriptor")
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                // destinationPath must stay resolvable: the content URI is what
                // Library open, integrity sweep and LAN share key off.
                Result.Stored(uri, uri.toString())
            } else {
                val downloads = Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOWNLOADS,
                )
                val dir = subPath?.takeIf { it.isNotBlank() }
                    ?.let { File(downloads, it).apply { mkdirs() } }
                    ?: downloads
                val target = uniqueFile(dir, displayName)
                stagedFile.copyTo(target, overwrite = true)
                stagedFile.delete()
                Result.Private(target)
            }
        }.getOrElse { Result.Failure(it.message ?: "Publish failed") }
    }

    private fun uniqueFile(dir: File, name: String): File {
        var candidate = File(dir, name)
        var index = 1
        while (candidate.exists()) {
            val dot = name.lastIndexOf('.')
            candidate = if (dot > 0) {
                File(dir, "${name.substring(0, dot)} ($index).${name.substring(dot + 1)}")
            } else {
                File(dir, "$name ($index)")
            }
            index++
        }
        return candidate
    }

    enum class Category(val folder: String, val defaultMime: String) {
        VIDEO("Video", "video/mp4"),
        AUDIO("Music", "audio/mpeg"),
        DOCUMENT("Documents", "application/octet-stream"),
        ARCHIVE("Archives", "application/zip"),
        IMAGE("Pictures", "image/jpeg"),
        TORRENT("Torrents", "application/octet-stream"),
        OTHER("Download", "application/octet-stream"),
        ;

        companion object {
            fun fromName(name: String): Category {
                val ext = name.substringAfterLast('.', "").lowercase()
                return when (ext) {
                    "mp4", "mkv", "avi", "mov", "webm", "ts", "m4v", "3gp", "flv" -> VIDEO
                    "mp3", "m4a", "flac", "wav", "ogg", "opus", "aac" -> AUDIO
                    "jpg", "jpeg", "png", "gif", "webp", "bmp", "svg", "heic", "avif" -> IMAGE
                    "zip", "rar", "7z", "tar", "gz", "bz2", "xz", "iso", "img" -> ARCHIVE
                    "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "epub", "mobi" -> DOCUMENT
                    "torrent" -> TORRENT
                    else -> OTHER
                }
            }
        }
    }
}
