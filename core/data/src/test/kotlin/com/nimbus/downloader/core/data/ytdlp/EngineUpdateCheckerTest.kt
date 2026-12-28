package com.nimbus.downloader.core.data.ytdlp

import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class EngineUpdateCheckerTest {

    private lateinit var server: MockWebServer
    private lateinit var checker: EngineUpdateChecker
    private var installed: String? = null
    private var ffmpeg: Boolean = false

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        checker = EngineUpdateChecker(
            OkHttpClient(),
            installedTag = { installed },
            ffmpegInstalled = { ffmpeg },
            latestReleaseUrl = server.url("/releases/latest").toString(),
        )
    }

    @After
    fun tearDown() {
        server.close()
    }

    @Test
    fun `update available when latest tag differs from installed`() = runTest {
        installed = "2025.12.14"
        server.enqueue(
            MockResponse.Builder()
                .code(200)
                .body("""{"url":"x","tag_name":"2099.01.26","name":"yt-dlp"}""")
                .build(),
        )
        val status = checker.checkYtDlp()
        assertTrue(status.updateAvailable)
        assertEquals("2025.12.14", status.installedTag)
        assertEquals("2099.01.26", status.latestTag)
        assertTrue(status.note.contains("available"))
        assertTrue(status.note.contains("2099.01.26"))
        val request = server.takeRequest()
        assertEquals("/releases/latest", request.target.substringBefore('?'))
        assertTrue(request.headers["Accept"]!!.startsWith("application/vnd.github"))
    }

    @Test
    fun `up to date when latest tag matches installed`() = runTest {
        installed = "2026.01.12"
        server.enqueue(
            MockResponse.Builder()
                .code(200)
                .body("""{"tag_name":"2026.01.12"}""")
                .build(),
        )
        val status = checker.checkYtDlp()
        assertFalse(status.updateAvailable)
        assertTrue(status.note.contains("up to date"))
    }

    @Test
    fun `falls back to pinned tag when nothing installed`() = runTest {
        installed = null
        server.enqueue(
            MockResponse.Builder()
                .code(200)
                .body("""{"tag_name":"${YtDlpRelease.TAG}"}""")
                .build(),
        )
        val status = checker.checkYtDlp()
        assertEquals(YtDlpRelease.TAG, status.installedTag)
        assertFalse(status.updateAvailable)
        assertTrue(status.note.contains("up to date"))
    }

    @Test
    fun `unreachable github reports check failure without update`() = runTest {
        installed = "2025.12.14"
        server.enqueue(MockResponse.Builder().code(500).build())
        val status = checker.checkYtDlp()
        assertFalse(status.updateAvailable)
        assertEquals(null, status.latestTag)
        assertTrue(status.note.contains("Could not reach GitHub"))
    }

    @Test
    fun `unparseable body reports check failure without update`() = runTest {
        installed = "2025.12.14"
        server.enqueue(
            MockResponse.Builder().code(200).body("""{"no": "tag here"}""").build(),
        )
        val status = checker.checkYtDlp()
        assertFalse(status.updateAvailable)
        assertTrue(status.note.contains("Could not reach GitHub"))
    }

    @Test
    fun `ffmpeg check describes rolling builds when installed`() = runTest {
        ffmpeg = true
        val status = checker.checkFfmpeg()
        assertFalse(status.updateAvailable)
        assertTrue(status.note.contains("rolling builds"))
    }

    @Test
    fun `ffmpeg check reports missing install`() = runTest {
        ffmpeg = false
        val status = checker.checkFfmpeg()
        assertFalse(status.updateAvailable)
        assertTrue(status.note.contains("not installed"))
    }
}
