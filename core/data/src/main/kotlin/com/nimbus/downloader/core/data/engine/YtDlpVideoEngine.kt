package com.nimbus.downloader.core.data.engine

import com.nimbus.downloader.core.domain.engine.DirectDownloadEngine
import com.nimbus.downloader.core.domain.engine.EngineEvent
import com.nimbus.downloader.core.domain.engine.VideoExtractionEngine
import com.nimbus.downloader.core.domain.model.MediaFormat
import com.nimbus.downloader.core.domain.model.MediaKind
import com.nimbus.downloader.core.domain.model.VideoDetails
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

class YtDlpVideoEngine constructor(
    private val binaryPathProvider: () -> String?,
    private val directEngine: DirectDownloadEngine,
) : VideoExtractionEngine {

    override val engineName: String = "yt-dlp"

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun resolve(url: String, headers: Map<String, String>): Result<VideoDetails> =
        withContext(Dispatchers.IO) {
            val binary = binaryPathProvider()
                ?: return@withContext Result.failure(
                    UnsupportedOperationException(
                        "Video extraction engine is not bundled in this build. " +
                            "Provide a yt-dlp binary path to enable it.",
                    ),
                )
            runCatching {
                val process = ProcessBuilder(
                    binary,
                    "--dump-single-json",
                    "--no-warnings",
                    "--no-playlist",
                    url,
                ).redirectErrorStream(false).start()

                val stdout = process.inputStream.bufferedReader().readText()
                val exit = process.waitFor()
                if (exit != 0) {
                    val err = process.errorStream.bufferedReader().readText().lineSequence().firstOrNull() ?: ""
                    throw IllegalStateException(err.ifBlank { "Extraction failed (exit $exit)" })
                }
                parseVideoJson(stdout, url)
            }
        }

    private fun parseVideoJson(payload: String, url: String): VideoDetails {
        val root = json.parseToJsonElement(payload).jsonObject
        val entries = root["entries"]?.jsonArray
        val video = entries?.firstOrNull()?.jsonObject ?: root
        val formatsJson = video["formats"]?.jsonArray ?: kotlinx.serialization.json.JsonArray(emptyList())
        val formats = formatsJson.mapNotNull { el ->
            val f = el.jsonObject
            val formatId = f["format_id"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val vcodec = f["vcodec"]?.jsonPrimitive?.content ?: "unknown"
            val acodec = f["acodec"]?.jsonPrimitive?.content ?: "unknown"
            val height = f["height"]?.jsonPrimitive?.longOrNull?.toInt()
            val kind = when {
                vcodec == "none" -> MediaKind.AUDIO_ONLY
                acodec == "none" -> MediaKind.VIDEO_ONLY
                else -> MediaKind.VIDEO
            }
            MediaFormat(
                id = formatId,
                label = f["format_note"]?.jsonPrimitive?.content
                    ?: height?.let { "${it}p" }
                    ?: formatId,
                kind = kind,
                container = f["ext"]?.jsonPrimitive?.content ?: "mp4",
                averageBitrateBps = f["tbr"]?.jsonPrimitive?.doubleOrNull?.times(1000)?.toLong(),
                width = f["width"]?.jsonPrimitive?.longOrNull?.toInt(),
                height = height,
                fps = f["fps"]?.jsonPrimitive?.doubleOrNull,
                filesizeBytes = f["filesize"]?.jsonPrimitive?.longOrNull
                    ?: f["filesize_approx"]?.jsonPrimitive?.longOrNull,
                directUrl = f["url"]?.jsonPrimitive?.content,
                needsMux = kind == MediaKind.VIDEO_ONLY,
            )
        }.sortedByDescending { it.height ?: 0 }
        return VideoDetails(
            extractor = video["extractor_key"]?.jsonPrimitive?.content ?: "generic",
            uploader = video["uploader"]?.jsonPrimitive?.content,
            durationSeconds = video["duration"]?.jsonPrimitive?.longOrNull,
            thumbnailUrl = video["thumbnail"]?.jsonPrimitive?.content,
            formats = formats,
            selectedFormatId = formats.firstOrNull { it.kind == MediaKind.VIDEO }?.id,
        )
    }

    override fun resolveToDirect(video: VideoDetails, format: MediaFormat): Flow<EngineEvent> {
        val target = format.directUrl
            ?: return flow { emit(EngineEvent.Failed("Selected format has no direct stream URL", false)) }
        val audio = if (format.needsMux) {
            video.formats.firstOrNull { it.kind == MediaKind.AUDIO_ONLY && it.directUrl != null }?.directUrl
        } else {
            null
        }
        if (format.needsMux && audio == null) {
            return flow { emit(EngineEvent.Failed("No matching audio stream for muxing", false)) }
        }
        return directEngine.run(
            com.nimbus.downloader.core.domain.engine.DirectDownloadRequest(
                url = target,
                fileName = "${video.extractor}-${format.id}.${format.container}",
                connections = if (format.needsMux) 8 else 16,
            ),
        ).flowOn(Dispatchers.IO)
    }
}
