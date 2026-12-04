package com.nimbus.downloader.core.data.ytdlp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YtDlpReleaseTest {

    @Test
    fun `picks asset per abi`() {
        assertEquals("yt-dlp_linux_aarch64", YtDlpRelease.assetFor(listOf("arm64-v8a", "armeabi-v7a")))
        assertEquals("yt-dlp_linux_armv7l.zip", YtDlpRelease.assetFor(listOf("armeabi-v7a")))
        assertEquals("yt-dlp_linux", YtDlpRelease.assetFor(listOf("x86_64", "x86")))
        assertEquals("yt-dlp_linux_aarch64", YtDlpRelease.assetFor(listOf("mips")))
    }

    @Test
    fun `extracts checksum for asset`() {
        val sums = """
            0000000000000000000000000000000000000000000000000000000000000abc  yt-dlp_linux_aarch64
            1111111111111111111111111111111111111111111111111111111111111def *yt-dlp_linux
            garbage line
        """.trimIndent()
        assertEquals(
            "0000000000000000000000000000000000000000000000000000000000000abc",
            YtDlpRelease.expectedChecksum(sums, "yt-dlp_linux_aarch64"),
        )
        assertEquals(
            "1111111111111111111111111111111111111111111111111111111111111def",
            YtDlpRelease.expectedChecksum(sums, "yt-dlp_linux"),
        )
        assertNull(YtDlpRelease.expectedChecksum(sums, "missing"))
    }

    @Test
    fun `abi support check`() {
        assertTrue(YtDlpRelease.isAbiSupported(listOf("arm64-v8a")))
        assertTrue(YtDlpRelease.isAbiSupported(listOf("x86_64")))
        assertFalse(YtDlpRelease.isAbiSupported(listOf("mips")))
    }

    @Test
    fun `urls are pinned to the release tag`() {
        assertTrue(YtDlpRelease.assetUrl("yt-dlp_linux").contains("/download/${YtDlpRelease.TAG}/"))
        assertTrue(YtDlpRelease.checksumsUrl().endsWith(YtDlpRelease.CHECKSUMS_FILE))
    }
}
