package com.nimbus.downloader.core.data.engine

import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class FfmpegMuxer(private val binaryPathProvider: () -> String?) {

    fun isAvailable(): Boolean = !binaryPathProvider().isNullOrBlank()

    suspend fun mux(video: File, audio: File, output: File): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val binary = binaryPathProvider()?.takeIf { it.isNotBlank() }
                ?: error("ffmpeg is not installed")
            require(video.isFile) { "Video track is missing" }
            require(audio.isFile) { "Audio track is missing" }
            output.parentFile?.mkdirs()
            if (output.exists()) output.delete()
            val process = ProcessBuilder(
                binary,
                "-y",
                "-i", video.absolutePath,
                "-i", audio.absolutePath,
                "-c", "copy",
                "-movflags", "+faststart",
                output.absolutePath,
            ).redirectErrorStream(true).start()
            val log = process.inputStream.bufferedReader().readText()
            val exit = process.waitFor()
            if (exit != 0) {
                val reason = log.lineSequence().lastOrNull { it.isNotBlank() } ?: "ffmpeg exited with $exit"
                output.delete()
                error(reason)
            }
            if (!output.isFile || output.length() == 0L) {
                error("ffmpeg produced no output")
            }
            output
        }
    }
}
