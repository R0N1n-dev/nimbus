package com.nimbus.downloader.core.data.engine

import com.nimbus.downloader.core.domain.engine.DirectDownloadEngine
import com.nimbus.downloader.core.domain.engine.EngineEvent
import com.nimbus.downloader.core.domain.engine.VideoExtractionEngine
import java.io.File
import com.nimbus.downloader.core.domain.model.MediaFormat
import com.nimbus.downloader.core.domain.model.MediaKind
import com.nimbus.downloader.core.domain.model.PlaylistEntry
import com.nimbus.downloader.core.domain.model.SubtitleTrack
import com.nimbus.downloader.core.domain.model.VideoDetails
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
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
    private val muxer: FfmpegMuxer? = null,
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

    override suspend fun resolvePlaylist(url: String, headers: Map<String, String>): Result<List<PlaylistEntry>> =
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
                    "--flat-playlist",
                    "--dump-single-json",
                    "--no-warnings",
                    url,
                ).redirectErrorStream(false).start()

                val stdout = process.inputStream.bufferedReader().readText()
                val exit = process.waitFor()
                if (exit != 0) {
                    val err = process.errorStream.bufferedReader().readText().lineSequence().firstOrNull() ?: ""
                    throw IllegalStateException(err.ifBlank { "Playlist resolution failed (exit $exit)" })
                }
                parsePlaylistJson(stdout)
            }
        }

    private fun parsePlaylistJson(payload: String): List<PlaylistEntry> {
        val root = json.parseToJsonElement(payload).jsonObject
        val entries = root["entries"]?.jsonArray ?: kotlinx.serialization.json.JsonArray(emptyList())
        return entries.mapIndexedNotNull { index, element ->
            val entry = runCatching { element.jsonObject }.getOrNull() ?: return@mapIndexedNotNull null
            val id = entry["id"]?.jsonPrimitive?.content ?: index.toString()
            val link = entry["webpage_url"]?.jsonPrimitive?.content
                ?: entry["url"]?.jsonPrimitive?.content
                ?: return@mapIndexedNotNull null
            PlaylistEntry(
                id = id,
                url = link,
                title = entry["title"]?.jsonPrimitive?.content ?: "Entry ${index + 1}",
                durationSeconds = entry["duration"]?.jsonPrimitive?.longOrNull,
            )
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
        val manualSubtitles = parseSubtitles(video["subtitles"], auto = false)
        val subtitles = if (manualSubtitles.isEmpty()) {
            parseSubtitles(video["auto_captions"], auto = true)
        } else {
            manualSubtitles
        }
        return VideoDetails(
            extractor = video["extractor_key"]?.jsonPrimitive?.content ?: "generic",
            uploader = video["uploader"]?.jsonPrimitive?.content,
            durationSeconds = video["duration"]?.jsonPrimitive?.longOrNull,
            thumbnailUrl = video["thumbnail"]?.jsonPrimitive?.content,
            formats = formats,
            selectedFormatId = formats.firstOrNull { it.kind == MediaKind.VIDEO }?.id,
            subtitles = subtitles,
        )
    }

    private fun parseSubtitles(element: kotlinx.serialization.json.JsonElement?, auto: Boolean): List<SubtitleTrack> {
        val dict = runCatching { element?.jsonObject }.getOrNull() ?: return emptyList()
        val suffix = if (auto) " (auto)" else ""
        return dict.mapNotNull { (lang, tracks) ->
            if (lang == "live_chat") return@mapNotNull null
            val candidates = runCatching { tracks.jsonArray }.getOrNull()
                ?.mapNotNull { runCatching { it.jsonObject }.getOrNull() }
                ?: return@mapNotNull null
            val best = candidates
                .filter { runCatching { it["ext"]?.jsonPrimitive?.content }.getOrNull() in muxableSubtitleExts }
                .minByOrNull {
                    muxableSubtitleExts.indexOf(runCatching { it["ext"]?.jsonPrimitive?.content }.getOrNull())
                }
                ?: return@mapNotNull null
            val ext = runCatching { best["ext"]?.jsonPrimitive?.content }.getOrNull()
                ?: return@mapNotNull null
            val label = runCatching {
                val name = best["name"]
                name?.jsonObject?.get("label")?.jsonPrimitive?.content
                    ?: name?.jsonPrimitive?.content
            }.getOrNull()
            SubtitleTrack(
                lang = lang,
                label = label?.plus(suffix),
                url = runCatching { best["url"]?.jsonPrimitive?.content }.getOrNull()
                    ?: return@mapNotNull null,
                ext = ext,
            )
        }.sortedBy { it.lang }
    }

    override fun resolveToDirect(video: VideoDetails, format: MediaFormat): Flow<EngineEvent> = flow {
        val target = format.directUrl
        if (target == null) {
            emit(EngineEvent.Failed("Selected format has no direct stream URL", false))
            return@flow
        }
        val audioUrl = if (format.needsMux) {
            video.formats.firstOrNull { it.kind == MediaKind.AUDIO_ONLY && it.directUrl != null }?.directUrl
        } else {
            null
        }
        if (format.needsMux && audioUrl == null) {
            emit(EngineEvent.Failed("No matching audio stream for muxing", false))
            return@flow
        }
        if (audioUrl == null) {
            emitAll(
                downloadTrack(
                    url = target,
                    fileName = "${video.extractor}-${format.id}.${format.container}",
                    connections = 16,
                ),
            )
            return@flow
        }
        if (muxer == null || !muxer.isAvailable()) {
            val combined = video.formats.firstOrNull { it.kind == MediaKind.VIDEO && it.directUrl != null }
            val combinedUrl = combined?.directUrl
            if (combinedUrl != null) {
                emitAll(
                    downloadTrack(
                        url = combinedUrl,
                        fileName = "${video.extractor}-${combined.id}.${combined.container}",
                        connections = 16,
                    ),
                )
            } else {
                emit(
                    EngineEvent.Failed(
                        "Install ffmpeg in Settings to grab separate video and audio streams",
                        false,
                    ),
                )
            }
            return@flow
        }
        emit(EngineEvent.MetadataReady(format.filesizeBytes ?: 0L, null, "video/mp4"))
        val stamp = System.currentTimeMillis()
        val videoPath = downloadTrackPath(target, "mux-$stamp-video.${format.container}", 8)
        if (videoPath == null) {
            emit(EngineEvent.Failed("Video track download failed", true))
            return@flow
        }
        val audioPath = downloadTrackPath(audioUrl, "mux-$stamp-audio.m4a", 8)
        if (audioPath == null) {
            File(videoPath).delete()
            emit(EngineEvent.Failed("Audio track download failed", true))
            return@flow
        }
        val subtitleTrack = video.selectedSubtitleLang?.let { lang ->
            video.subtitles.firstOrNull { it.lang == lang }
        }
        val subtitlePath = subtitleTrack?.let {
            downloadTrackPath(it.url, "mux-$stamp-subs.${it.ext}", 2)
        }
        val output = File(File(videoPath).parentFile, "mux-$stamp-merged.mp4")
        muxer.mux(File(videoPath), File(audioPath), output, subtitlePath?.let(::File)).fold(
            onSuccess = { merged ->
                File(videoPath).delete()
                File(audioPath).delete()
                subtitlePath?.let { path -> File(path).delete() }
                emit(EngineEvent.Completed(merged.absolutePath, merged.length()))
            },
            onFailure = { error ->
                File(videoPath).delete()
                File(audioPath).delete()
                subtitlePath?.let { path -> File(path).delete() }
                output.delete()
                emit(EngineEvent.Failed(error.message ?: "Muxing failed", true))
            },
        )
    }.flowOn(Dispatchers.IO)

    private fun downloadTrack(url: String, fileName: String, connections: Int): Flow<EngineEvent> =
        directEngine.run(
            com.nimbus.downloader.core.domain.engine.DirectDownloadRequest(
                url = url,
                fileName = fileName,
                connections = connections,
            ),
        )

    private suspend fun kotlinx.coroutines.flow.FlowCollector<EngineEvent>.downloadTrackPath(
        url: String,
        fileName: String,
        connections: Int,
    ): String? {
        var completedPath: String? = null
        directEngine.run(
            com.nimbus.downloader.core.domain.engine.DirectDownloadRequest(
                url = url,
                fileName = fileName,
                connections = connections,
            ),
        ).collect { event ->
            when (event) {
                is EngineEvent.Completed -> completedPath = event.filePath
                else -> emit(event)
            }
        }
        return completedPath
    }

    private companion object {
        val muxableSubtitleExts = listOf("vtt", "srt", "ass", "ssa")
    }
}
