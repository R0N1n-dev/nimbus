package com.nimbus.downloader.core.data.engine

import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class FfmpegMuxer(private val binaryPathProvider: () -> String?) {

    fun isAvailable(): Boolean = !binaryPathProvider().isNullOrBlank()

    suspend fun mux(video: File, audio: File, output: File, subtitle: File? = null): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val binary = binaryPathProvider()?.takeIf { it.isNotBlank() }
                    ?: error("ffmpeg is not installed")
                require(video.isFile) { "Video track is missing" }
                require(audio.isFile) { "Audio track is missing" }
                if (subtitle != null) require(subtitle.isFile) { "Subtitle track is missing" }
                output.parentFile?.mkdirs()
                if (output.exists()) output.delete()
                val command = buildList {
                    add(binary)
                    add("-y")
                    add("-i"); add(video.absolutePath)
                    add("-i"); add(audio.absolutePath)
                    if (subtitle != null) {
                        add("-i"); add(subtitle.absolutePath)
                        add("-map"); add("0:v:0")
                        add("-map"); add("1:a:0")
                        add("-map"); add("2:s:0")
                        add("-c:s"); add("mov_text")
                    }
                    add("-c"); add("copy")
                    add("-movflags"); add("+faststart")
                    add(output.absolutePath)
                }
                val process = ProcessBuilder(command).redirectErrorStream(true).start()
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
