package com.nimbus.downloader.core.data.engine

import com.nimbus.downloader.core.domain.engine.DirectDownloadEngine
import com.nimbus.downloader.core.domain.engine.DirectDownloadRequest
import com.nimbus.downloader.core.domain.engine.EngineEvent
import com.nimbus.downloader.core.domain.model.MediaFormat
import com.nimbus.downloader.core.domain.model.MediaKind
import com.nimbus.downloader.core.domain.model.VideoDetails
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class YtDlpMuxFlowTest {

    private class FakeDirectEngine(private val dir: File, private val payload: ByteArray) : DirectDownloadEngine {
        override fun run(request: DirectDownloadRequest): Flow<EngineEvent> = flow {
            val target = File(dir, request.fileName ?: "part.bin")
            target.writeBytes(payload)
            emit(EngineEvent.MetadataReady(payload.size.toLong(), target.name, "video/mp4"))
            emit(EngineEvent.Completed(target.absolutePath, payload.size.toLong()))
        }
    }

    private fun writeFakeFfmpeg(dir: File): File {
        val script = File(dir, "ffmpeg-fake").apply {
            writeText("#!/bin/bash\ncat \"\$3\" \"\$5\" > \"\${@: -1}\"\n")
        }
        script.setExecutable(true, false)
        return script
    }

    private fun details(video: MediaFormat, audio: MediaFormat) = VideoDetails(
        extractor = "TestTube",
        uploader = null,
        durationSeconds = null,
        thumbnailUrl = null,
        formats = listOf(video, audio),
        selectedFormatId = video.id,
    )

    @Test
    fun `video only format downloads both tracks and emits the muxed file`() = runBlocking {
        val dir = File.createTempFile("muxflow", "").let { it.delete(); it.mkdirs(); it }
        dir.deleteOnExit()
        val fakeFfmpeg = writeFakeFfmpeg(dir)
        val engine = YtDlpVideoEngine(
            binaryPathProvider = { null },
            directEngine = FakeDirectEngine(dir, byteArrayOf(9, 8, 7)),
            muxer = FfmpegMuxer { fakeFfmpeg.absolutePath },
        )
        val video = MediaFormat(id = "720", label = "720p", kind = MediaKind.VIDEO_ONLY, container = "mp4", directUrl = "u-v", needsMux = true)
        val audio = MediaFormat(id = "140", label = "audio", kind = MediaKind.AUDIO_ONLY, container = "m4a", directUrl = "u-a")

        val events = engine.resolveToDirect(details(video, audio), video).toList()
        println("EVENTS: $events")
        println("DIR: ${dir.listFiles()?.map { it.name to it.length() }}")
        val completed = events.filterIsInstance<EngineEvent.Completed>().single()
        val merged = File(completed.filePath)
        assertTrue(merged.name.endsWith(".mp4"))
        assertEquals(6L, merged.length())
        assertTrue(!File(dir, "mux-").exists() || dir.listFiles { f -> f.name.contains("mux-") && !f.name.contains("merged") }.orEmpty().isEmpty())
        dir.deleteRecursively()
        Unit
    }

    @Test
    fun `falls back to the combined format when muxer is unavailable`() = runBlocking {
        val dir = File.createTempFile("muxflow2", "").let { it.delete(); it.mkdirs(); it }
        dir.deleteOnExit()
        val engine = YtDlpVideoEngine(
            binaryPathProvider = { null },
            directEngine = FakeDirectEngine(dir, byteArrayOf(1, 1, 1, 1)),
            muxer = FfmpegMuxer { null },
        )
        val videoOnly = MediaFormat(id = "720", label = "720p", kind = MediaKind.VIDEO_ONLY, container = "webm", directUrl = "u-v", needsMux = true)
        val combined = MediaFormat(id = "22", label = "720p combined", kind = MediaKind.VIDEO, container = "mp4", directUrl = "u-combined")
        val audio = MediaFormat(id = "140", label = "audio", kind = MediaKind.AUDIO_ONLY, container = "m4a", directUrl = "u-a")

        val events = engine.resolveToDirect(details(videoOnly, audio).copy(formats = listOf(videoOnly, combined, audio)), videoOnly).toList()
        println("EVENTS2: $events")
        println("DIR2: ${dir.listFiles()?.map { it.name to it.length() }}")
        val completed = events.filterIsInstance<EngineEvent.Completed>().single()
        assertTrue(File(completed.filePath).name.contains("22"))
        dir.deleteRecursively()
        Unit
    }

    @Test
    fun `combined format passes straight through`() = runBlocking {
        val dir = File.createTempFile("muxflow3", "").let { it.delete(); it.mkdirs(); it }
        dir.deleteOnExit()
        val engine = YtDlpVideoEngine(
            binaryPathProvider = { null },
            directEngine = FakeDirectEngine(dir, byteArrayOf(5, 5)),
        )
        val combined = MediaFormat(id = "18", label = "360p", kind = MediaKind.VIDEO, container = "mp4", directUrl = "u-18")
        val events = engine.resolveToDirect(details(combined, combined), combined).toList()
        val completed = events.filterIsInstance<EngineEvent.Completed>().single()
        assertEquals(2L, completed.sizeBytes)
        dir.deleteRecursively()
        Unit
    }
}
