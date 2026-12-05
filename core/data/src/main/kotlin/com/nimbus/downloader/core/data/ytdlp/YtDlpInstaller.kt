package com.nimbus.downloader.core.data.ytdlp

import android.content.Context
import android.os.Build
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

class YtDlpInstaller(
    private val context: Context,
    private val client: OkHttpClient,
) {

    fun installedBinary(): File? {
        val managed = targetFile()
        if (managed.isFile && managed.canExecute()) return managed
        val nativeDir = context.applicationInfo.nativeLibraryDir ?: return null
        val packaged = File(nativeDir, "libytdlp.so")
        return packaged.takeIf { it.isFile && it.canExecute() }
    }

    suspend fun install(tag: String = YtDlpRelease.TAG): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val abis = Build.SUPPORTED_ABIS?.toList() ?: emptyList()
            val asset = YtDlpRelease.assetFor(abis, tag)
            val expected = downloadText(YtDlpRelease.checksumsUrl(tag))
                .let { YtDlpRelease.expectedChecksum(it, asset) }
                ?: error("No published checksum for $asset — refusing to install")
            val temp = File.createTempFile("yt-dlp-", ".download", context.cacheDir)
            downloadToFile(YtDlpRelease.assetUrl(asset, tag), temp)
            val actual = temp.inputStream().use { input ->
                val digest = MessageDigest.getInstance("SHA-256")
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                }
                digest.digest().joinToString("") { "%02x".format(it) }
            }
            if (!actual.equals(expected, ignoreCase = true)) {
                temp.delete()
                error("Checksum mismatch: expected $expected, got $actual")
            }
            val binary = targetFile()
            binary.parentFile?.mkdirs()
            if (asset.endsWith(".zip")) {
                extractZipTree(temp, binary.parentFile, mainEntryName = asset.removeSuffix(".zip"))
                temp.delete()
                binary.renameFromExtracted(mainEntryName = asset.removeSuffix(".zip"))
            } else {
                temp.renameTo(binary)
            }
            binary.setExecutable(true, false)
            installedTagFile().writeText(tag)
            binary
        }
    }

    fun installedTag(): String? {
        val file = installedTagFile()
        return file.takeIf { it.isFile }?.readText()?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun installedTagFile(): File = File(File(context.filesDir, "bin"), "yt-dlp.version")

    private fun targetFile(): File = File(File(context.filesDir, "bin"), "yt-dlp")

    private fun downloadText(url: String): String {
        val response = client.newCall(Request.Builder().url(url).build()).execute()
        response.use { resp ->
            if (!resp.isSuccessful) error("Download failed ($resp.code%)".replace("%", ": "))
            return resp.body.string()
        }
    }

    private fun downloadToFile(url: String, target: File) {
        val response = client.newCall(Request.Builder().url(url).build()).execute()
        response.use { resp ->
            if (!resp.isSuccessful) error("Download failed (${resp.code})")
            resp.body.byteStream().use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
        }
    }

    private fun extractZipTree(zip: File, targetDir: File, mainEntryName: String) {
        targetDir.mkdirs()
        File(targetDir, "_internal").deleteRecursively()
        val root = targetDir.canonicalPath + File.separator
        ZipInputStream(zip.inputStream().buffered()).use { stream ->
            while (true) {
                val entry = stream.nextEntry ?: break
                val outFile = File(targetDir, entry.name).canonicalFile
                if (!outFile.path.startsWith(root)) continue
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    outFile.outputStream().use { output -> stream.copyTo(output) }
                    if (entry.name == mainEntryName) outFile.setExecutable(true, false)
                }
            }
        }
    }

    private fun File.renameFromExtracted(mainEntryName: String) {
        val extracted = File(parentFile, mainEntryName)
        if (extracted.isFile) {
            extracted.renameTo(this)
        }
    }
}
