package com.nimbus.downloader.core.data.engine

import com.nimbus.downloader.core.domain.engine.DirectDownloadEngine
import com.nimbus.downloader.core.domain.engine.DirectDownloadRequest
import com.nimbus.downloader.core.domain.engine.EngineEvent
import com.nimbus.downloader.core.domain.model.MediaFormat
import com.nimbus.downloader.core.domain.model.MediaKind
import com.nimbus.downloader.core.domain.model.SubtitleTrack
import com.nimbus.downloader.core.domain.model.VideoDetails
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class YtDlpSubtitleTest {

    private fun writeScript(dir: File, name: String, body: String): File {
        val script = File(dir, name).apply { writeText("#!/bin/bash\n$body\n") }
        script.setExecutable(true, false)
        return script
    }

    private fun fakeYtDlp(dir: File, fixtureJson: String): File {
        val fixture = File(dir, "fixture.json").apply { writeText(fixtureJson) }
        return writeScript(dir, "yt-dlp-fake", "cat \"${fixture.absolutePath}\"")
    }

    private class FakeDirectEngine(private val dir: File) : DirectDownloadEngine {
        override fun run(request: DirectDownloadRequest): Flow<EngineEvent> = flow {
            val target = File(dir, request.fileName ?: "part.bin")
            target.writeBytes((request.fileName ?: "part.bin").toByteArray())
            emit(EngineEvent.MetadataReady(target.length(), target.name, null))
            emit(EngineEvent.Completed(target.absolutePath, target.length()))
        }
    }

    @Test
    fun `parses manual subtitles preferring vtt and drops live chat`() = runBlocking {
        val dir = File.createTempFile("ytdlp-subs", "").let { it.delete(); it.mkdirs(); it }
        dir.deleteOnExit()
        val binary = fakeYtDlp(
            dir,
            """
            {
              "extractor_key": "TestTube",
              "duration": 61,
              "formats": [{"format_id": "22", "ext": "mp4", "vcodec": "avc1", "acodec": "mp4a", "height": 720, "url": "u-22"}],
              "subtitles": {
                "en": [
                  {"ext": "srt", "url": "u-en-srt", "name": {"label": "English"}},
                  {"ext": "vtt", "url": "u-en-vtt", "name": {"label": "English"}}
                ],
                "live_chat": [{"ext": "json", "url": "u-chat"}]
              },
              "auto_captions": {"de": [{"ext": "vtt", "url": "u-de-auto", "name": {"label": "German"}}]}
            }
            """.trimIndent(),
        )
        val engine = YtDlpVideoEngine(binaryPathProvider = { binary.absolutePath }, directEngine = FakeDirectEngine(dir))

        val details = engine.resolve("https://video.example/watch/1", emptyMap()).getOrThrow()

        assertEquals(listOf("en"), details.subtitles.map { it.lang })
        val english = details.subtitles.single()
        assertEquals("u-en-vtt", english.url)
        assertEquals("vtt", english.ext)
        assertEquals("English", english.label)
        Unit
    }

    @Test
    fun `falls back to auto captions when no manual subtitles exist`() = runBlocking {
        val dir = File.createTempFile("ytdlp-auto", "").let { it.delete(); it.mkdirs(); it }
        dir.deleteOnExit()
        val binary = fakeYtDlp(
            dir,
            """
            {
              "extractor_key": "TestTube",
              "formats": [{"format_id": "22", "ext": "mp4", "vcodec": "avc1", "acodec": "mp4a", "height": 720, "url": "u-22"}],
              "auto_captions": {"de": [{"ext": "vtt", "url": "u-de-auto", "name": {"label": "German"}}]}
            }
            """.trimIndent(),
        )
        val engine = YtDlpVideoEngine(binaryPathProvider = { binary.absolutePath }, directEngine = FakeDirectEngine(dir))

        val details = engine.resolve("https://video.example/watch/2", emptyMap()).getOrThrow()

        assertEquals(listOf("de"), details.subtitles.map { it.lang })
        assertEquals("German (auto)", details.subtitles.single().label)
        Unit
    }

    @Test
    fun `downloads the selected subtitle and muxes it in`() = runBlocking {
        val dir = File.createTempFile("ytdlp-subsflow", "").let { it.delete(); it.mkdirs(); it }
        dir.deleteOnExit()
        val fakeFfmpeg = writeScript(
            dir,
            "ffmpeg-fake",
            """
            out="${'$'}{@: -1}"
            inputs=()
            i=1
            while [ ${'$'}i -lt ${'$'}# ]; do
              if [ "${'$'}{!i}" = "-i" ]; then
                j=$((i+1))
                inputs+=("${'$'}{!j}")
              fi
              i=$((i+1))
            done
            cat "${'$'}{inputs[@]}" > "${'$'}out"
            """.trimIndent(),
        )
        val engine = YtDlpVideoEngine(
            binaryPathProvider = { null },
            directEngine = FakeDirectEngine(dir),
            muxer = FfmpegMuxer { fakeFfmpeg.absolutePath },
        )
        val videoOnly = MediaFormat(id = "720", label = "720p", kind = MediaKind.VIDEO_ONLY, container = "mp4", directUrl = "u-v", needsMux = true)
        val audio = MediaFormat(id = "140", label = "audio", kind = MediaKind.AUDIO_ONLY, container = "m4a", directUrl = "u-a")
        val details = VideoDetails(
            extractor = "TestTube",
            uploader = null,
            durationSeconds = null,
            thumbnailUrl = null,
            formats = listOf(videoOnly, audio),
            selectedFormatId = videoOnly.id,
            subtitles = listOf(SubtitleTrack(lang = "en", label = "English", url = "u-subs", ext = "vtt")),
            selectedSubtitleLang = "en",
        )

        val events = engine.resolveToDirect(details, videoOnly).toList()
        val completed = events.filterIsInstance<EngineEvent.Completed>().single()
        val merged = File(completed.filePath)
        val asString = merged.readBytes().toString(Charsets.UTF_8)
        assertTrue(asString.contains("-video.mp4"))
        assertTrue(asString.contains("-audio.m4a"))
        assertTrue(asString.contains("-subs.vtt"))
        val subsPart = dir.listFiles { f -> f.name.contains("-subs.") }.orEmpty()
        assertTrue("subtitle part should be cleaned up: ${dir.listFiles()?.toList()}", subsPart.isEmpty())
        dir.deleteRecursively()
        Unit
    }
}
