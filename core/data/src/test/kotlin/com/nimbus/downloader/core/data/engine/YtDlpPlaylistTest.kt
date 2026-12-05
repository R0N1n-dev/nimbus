package com.nimbus.downloader.core.data.engine

import com.nimbus.downloader.core.domain.engine.DirectDownloadEngine
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class YtDlpPlaylistTest {

    private fun writeScript(dir: File, name: String, body: String): File {
        val script = File(dir, name).apply { writeText("#!/bin/bash\n$body\n") }
        script.setExecutable(true, false)
        return script
    }

    @Test
    fun `parses flat playlist entries`() = runBlocking {
        val dir = File.createTempFile("ytdlp-playlist", "").let { it.delete(); it.mkdirs(); it }
        dir.deleteOnExit()
        val fixture = File(dir, "fixture.json").apply {
            writeText(
                """
                {
                  "_type": "playlist",
                  "title": "Mixtape",
                  "entries": [
                    {"id": "aaa", "url": "https://video.example/watch/aaa", "title": "First", "duration": 90},
                    {"id": "bbb", "webpage_url": "https://video.example/watch/bbb", "title": "Second", "duration": null},
                    {"id": "ccc", "title": "No link"}
                  ]
                }
                """.trimIndent(),
            )
        }
        val binary = writeScript(dir, "yt-dlp-fake", "cat \"${fixture.absolutePath}\"")
        val engine = YtDlpVideoEngine(
            binaryPathProvider = { binary.absolutePath },
            directEngine = FakeFailingEngine(),
        )

        val entries = engine.resolvePlaylist("https://video.example/playlist/1", emptyMap()).getOrThrow()

        assertEquals(2, entries.size)
        assertEquals("First", entries[0].title)
        assertEquals("https://video.example/watch/aaa", entries[0].url)
        assertEquals(90L, entries[0].durationSeconds)
        assertEquals("https://video.example/watch/bbb", entries[1].url)
        assertEquals(null, entries[1].durationSeconds)
        Unit
    }

    @Test
    fun `single video json yields empty playlist result`() = runBlocking {
        val dir = File.createTempFile("ytdlp-single", "").let { it.delete(); it.mkdirs(); it }
        dir.deleteOnExit()
        val fixture = File(dir, "fixture.json").apply {
            writeText("""{"_type": "video", "id": "aaa", "title": "One video"}""")
        }
        val binary = writeScript(dir, "yt-dlp-fake", "cat \"${fixture.absolutePath}\"")
        val engine = YtDlpVideoEngine(
            binaryPathProvider = { binary.absolutePath },
            directEngine = FakeFailingEngine(),
        )

        val entries = engine.resolvePlaylist("https://video.example/watch/aaa", emptyMap()).getOrThrow()

        assertTrue(entries.isEmpty())
        Unit
    }

    @Test
    fun `missing binary fails gracefully`() = runBlocking {
        val engine = YtDlpVideoEngine(
            binaryPathProvider = { null },
            directEngine = FakeFailingEngine(),
        )

        val result = engine.resolvePlaylist("https://video.example/playlist/1", emptyMap())

        assertTrue(result.isFailure)
        Unit
    }

    private class FakeFailingEngine : DirectDownloadEngine {
        override fun run(request: com.nimbus.downloader.core.domain.engine.DirectDownloadRequest) =
            throw UnsupportedOperationException("not used in playlist tests")
    }
}
