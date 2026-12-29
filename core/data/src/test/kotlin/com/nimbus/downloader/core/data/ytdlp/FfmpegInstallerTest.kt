package com.nimbus.downloader.core.data.ytdlp

import java.io.ByteArrayOutputStream
import java.io.File
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.xz.XZCompressorOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FfmpegInstallerTest {

    @Test
    fun `maps abis to release assets`() {
        assertEquals(
            "ffmpeg-master-latest-linuxarm64-gpl.tar.xz",
            FfmpegRelease.assetFor(listOf("arm64-v8a", "armeabi-v7a")),
        )
        assertEquals(
            "ffmpeg-master-latest-linux64-gpl.tar.xz",
            FfmpegRelease.assetFor(listOf("x86_64")),
        )
        assertEquals(
            "https://github.com/yt-dlp/FFmpeg-Builds/releases/download/latest/ffmpeg-master-latest-linux64-gpl.tar.xz",
            FfmpegRelease.assetUrl("ffmpeg-master-latest-linux64-gpl.tar.xz"),
        )
        assertEquals(
            "ffmpeg-master-latest-linux64-gpl/bin/ffmpeg",
            FfmpegRelease.binaryPathInArchive("ffmpeg-master-latest-linux64-gpl.tar.xz"),
        )
        assertEquals(
            "https://github.com/yt-dlp/FFmpeg-Builds/releases/download/latest/checksums.sha256",
            FfmpegRelease.checksumsUrl(),
        )
    }

    @Test
    fun `finds the published checksum for the requested asset`() {
        val checksums = """
            abcdef1234567890abcdef1234567890abcdef1234567890abcdef1234567890  ffmpeg-master-latest-linuxarm64-gpl.tar.xz
            0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef *ffmpeg-master-latest-linux64-gpl.tar.xz
            fedcba9876543210fedcba9876543210fedcba9876543210fedcba9876543210  ffmpeg-master-latest-win64-gpl.zip
        """.trimIndent()
        assertEquals(
            "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
            FfmpegRelease.expectedChecksum(checksums, "ffmpeg-master-latest-linux64-gpl.tar.xz"),
        )
        assertEquals(
            "abcdef1234567890abcdef1234567890abcdef1234567890abcdef1234567890",
            FfmpegRelease.expectedChecksum(checksums, "ffmpeg-master-latest-linuxarm64-gpl.tar.xz"),
        )
        assertEquals(null, FfmpegRelease.expectedChecksum(checksums, "unknown.tar.xz"))
    }

    @Test
    fun `extracts the ffmpeg binary from a tar xz archive`() {
        val work = File.createTempFile("ffmpeg-extract", "").let { file ->
            file.delete()
            file.mkdirs()
            file
        }
        work.deleteOnExit()
        val payload = "fake-ffmpeg-binary".toByteArray()
        val archive = File(work, "ffmpeg.tar.xz")
        TarArchiveOutputStream(XZCompressorOutputStream(archive.outputStream())).use { tar ->
            val dir = TarArchiveEntry("ffmpeg-master-latest-linux64-gpl/")
            tar.putArchiveEntry(dir)
            tar.closeArchiveEntry()
            val bin = TarArchiveEntry("ffmpeg-master-latest-linux64-gpl/bin/ffmpeg")
            bin.size = payload.size.toLong()
            tar.putArchiveEntry(bin)
            tar.write(payload)
            tar.closeArchiveEntry()
            val other = TarArchiveEntry("ffmpeg-master-latest-linux64-gpl/bin/ffprobe")
            other.size = 4L
            tar.putArchiveEntry(other)
            tar.write(byteArrayOf(1, 2, 3, 4))
            tar.closeArchiveEntry()
        }
        val target = File(work, "out/ffmpeg")
        FfmpegInstaller(File(work, "bin"), okhttp3.OkHttpClient()).extractFfmpeg(archive, target)
        assertEquals(payload.size.toLong(), target.length())
        assertTrue(payload.contentEquals(target.readBytes()))
    }
}
