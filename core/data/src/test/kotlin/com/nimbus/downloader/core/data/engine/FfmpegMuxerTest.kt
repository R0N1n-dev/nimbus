package com.nimbus.downloader.core.data.engine

import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FfmpegMuxerTest {

    private fun writeScript(dir: File, name: String, body: String): File {
        val script = File(dir, name).apply { writeText("#!/bin/bash\n$body\n") }
        script.setExecutable(true, false)
        return script
    }

    @Test
    fun `invokes the mux binary with both tracks and writes output`() = runBlocking {
        val dir = createTempDir("muxer")
        val video = File(dir, "video.mp4").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val audio = File(dir, "audio.m4a").apply { writeBytes(byteArrayOf(4, 5, 6, 7)) }
        val output = File(dir, "merged.mp4")
        val fake = writeScript(dir, "ffmpeg-fake", "cat \"\$3\" \"\$5\" > \"\${@: -1}\"\n")

        val result = FfmpegMuxer { fake.absolutePath }.mux(video, audio, output)
        val merged = result.getOrThrow()
        assertEquals(output, merged)
        assertTrue(byteArrayOf(1, 2, 3, 4, 5, 6, 7).contentEquals(merged.readBytes()))
        dir.deleteRecursively()
        Unit
    }

    @Test
    fun `muxes an optional subtitle track with mov_text`() = runBlocking {
        val dir = createTempDir("muxer-subs")
        val video = File(dir, "video.mp4").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val audio = File(dir, "audio.m4a").apply { writeBytes(byteArrayOf(4, 5)) }
        val subs = File(dir, "subs.vtt").apply { writeBytes(byteArrayOf(8, 9)) }
        val output = File(dir, "merged.mp4")
        val fake = writeScript(
            dir,
            "ffmpeg-fake-subs",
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

        val result = FfmpegMuxer { fake.absolutePath }.mux(video, audio, output, subs)
        val merged = result.getOrThrow()
        assertTrue(byteArrayOf(1, 2, 3, 4, 5, 8, 9).contentEquals(merged.readBytes()))
        dir.deleteRecursively()
        Unit
    }

    @Test
    fun `non zero exit surfaces the failing log line`() = runBlocking {
        val dir = createTempDir("muxer-fail")
        val video = File(dir, "video.mp4").apply { writeBytes(byteArrayOf(1)) }
        val audio = File(dir, "audio.m4a").apply { writeBytes(byteArrayOf(2)) }
        val output = File(dir, "merged.mp4")
        val fake = writeScript(dir, "ffmpeg-fail", "echo Exact mux failure line >&2\nexit 1\n")

        val result = FfmpegMuxer { fake.absolutePath }.mux(video, audio, output)
        assertTrue(result.isFailure)
        assertEquals("Exact mux failure line", result.exceptionOrNull()?.message)
        assertTrue(!output.exists())
        dir.deleteRecursively()
        Unit
    }

    @Test
    fun `missing binary fails fast`() = runBlocking {
        val dir = createTempDir("muxer-none")
        val video = File(dir, "video.mp4").apply { writeBytes(byteArrayOf(1)) }
        val audio = File(dir, "audio.m4a").apply { writeBytes(byteArrayOf(2)) }
        val muxer = FfmpegMuxer { null }
        assertTrue(!muxer.isAvailable())
        assertTrue(muxer.mux(video, audio, File(dir, "out.mp4")).isFailure)
        dir.deleteRecursively()
        Unit
    }
}

private fun createTempDir(prefix: String): File =
    File.createTempFile(prefix, "").let { file ->
        file.delete()
        file.mkdirs()
        file
    }
