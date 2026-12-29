package com.nimbus.downloader.core.data.ytdlp

import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream

class FfmpegInstaller(
    private val targetDir: File,
    private val client: OkHttpClient,
) {

    fun installedBinary(): File? {
        val binary = File(targetDir, "ffmpeg")
        return binary.takeIf { it.isFile && it.canExecute() }
    }

    suspend fun install(): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val abis = android.os.Build.SUPPORTED_ABIS?.toList() ?: emptyList()
            val asset = FfmpegRelease.assetFor(abis)
            val expected = downloadText(FfmpegRelease.checksumsUrl())
                .let { FfmpegRelease.expectedChecksum(it, asset) }
                ?: error("No published checksum for $asset — refusing to install")
            val temp = File.createTempFile("ffmpeg-", ".tar.xz", targetDir.apply { mkdirs() })
            try {
                downloadToFile(FfmpegRelease.assetUrl(asset), temp)
                val actual = temp.inputStream().use { input ->
                    val digest = java.security.MessageDigest.getInstance("SHA-256")
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        digest.update(buffer, 0, read)
                    }
                    digest.digest().joinToString("") { "%02x".format(it) }
                }
                if (!actual.equals(expected, ignoreCase = true)) {
                    error("Checksum mismatch: expected $expected, got $actual")
                }
                val binary = File(targetDir, "ffmpeg")
                extractFfmpeg(temp, binary)
                binary.setExecutable(true, false)
                if (!binary.isFile || binary.length() == 0L) error("ffmpeg extraction produced nothing")
                binary
            } finally {
                temp.delete()
            }
        }
    }

    internal fun extractFfmpeg(archive: File, target: File) {
        val expected = FfmpegRelease.binaryPathInArchive(FfmpegRelease.assetFor(emptyList()))
        val expectedArm = FfmpegRelease.binaryPathInArchive(FfmpegRelease.assetFor(listOf("arm64-v8a")))
        target.parentFile?.mkdirs()
        TarArchiveInputStream(XZCompressorInputStream(archive.inputStream().buffered())).use { tar ->
            while (true) {
                val entry = tar.nextTarEntry ?: error("ffmpeg binary not found in archive")
                if (entry.isDirectory) continue
                val name = entry.name.removePrefix("./")
                if (name == expected || name == expectedArm || name.endsWith("/bin/ffmpeg")) {
                    target.outputStream().use { output -> tar.copyTo(output) }
                    return
                }
            }
        }
    }

    private fun downloadText(url: String): String {
        client.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) error("Checksum list download failed (${response.code})")
            return response.body.string()
        }
    }

    private fun downloadToFile(url: String, target: File) {
        client.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) error("Download failed (${response.code})")
            response.body.byteStream().use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
        }
    }
}
