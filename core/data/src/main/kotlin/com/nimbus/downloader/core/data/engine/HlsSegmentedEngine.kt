package com.nimbus.downloader.core.data.engine

import com.nimbus.downloader.core.domain.engine.DirectDownloadEngine
import com.nimbus.downloader.core.domain.engine.DirectDownloadRequest
import com.nimbus.downloader.core.domain.engine.EngineEvent
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request

class HlsSegmentedEngine constructor(
    private val fallback: DirectDownloadEngine,
    private val client: OkHttpClient,
    private val workDir: File,
    private val maxParallelSegments: Int = 4,
) : DirectDownloadEngine {

    override fun run(request: DirectDownloadRequest): Flow<EngineEvent> = channelFlow {
        if (!looksLikePlaylist(request.url)) {
            fallback.run(request).collect { send(it) }
            return@channelFlow
        }
        val session = File(workDir, "hls-${System.nanoTime()}").apply { mkdirs() }
        try {
            val playlist = loadPlaylist(request.url)
            val initSegment = playlist.initSegmentUrl
            val segmentUrls = buildList {
                initSegment?.let { add(it) }
                playlist.segments.forEach { add(it.url) }
            }
            if (segmentUrls.isEmpty()) error("Playlist contains no segments")

            val byteRanges: List<Pair<Long, Long>?> = buildList {
                initSegment?.let { add(null) }
                playlist.segments.forEach { segment ->
                    val offset = segment.byteOffset
                    val length = segment.byteLength
                    add(if (offset != null && length != null) offset to length else null)
                }
            }

            val totalBytes = byteRanges.sumOf { it?.second ?: 0L }
            send(EngineEvent.MetadataReady(totalBytes, null, if (initSegment != null) "video/mp4" else "video/mp2t"))

            val downloaded = AtomicLong(0L)
            val queue = ConcurrentLinkedQueue<Int>(segmentUrls.indices.toList())
            val speed = AtomicLong(0L)

            coroutineScope {
                val progressJob = launch {
                    var lastBytes = 0L
                    var lastTime = System.currentTimeMillis()
                    var lastSpeed = 0L
                    while (currentCoroutineContext().isActive) {
                        delay(PROGRESS_INTERVAL_MS)
                        val now = System.currentTimeMillis()
                        val bytes = downloaded.get()
                        val dt = (now - lastTime).coerceAtLeast(1)
                        val instant = ((bytes - lastBytes) * 1000.0 / dt).toLong()
                        lastBytes = bytes
                        lastTime = now
                        lastSpeed = if (instant > 0) instant else lastSpeed / 2
                        speed.set(lastSpeed)
                        send(
                            EngineEvent.Progress(
                                downloadedBytes = bytes,
                                totalBytes = totalBytes,
                                speedBps = lastSpeed,
                                activeConnections = maxParallelSegments,
                            ),
                        )
                    }
                }

                val failures = ConcurrentLinkedQueue<Exception>()
                val workers = (0 until maxParallelSegments.coerceAtMost(segmentUrls.size)).map {
                    launch(Dispatchers.IO) {
                        while (true) {
                            val index = queue.poll() ?: return@launch
                            try {
                                downloadSegment(
                                    request = request,
                                    url = segmentUrls[index],
                                    byteRange = byteRanges[index],
                                    target = File(session, "seg-%06d".format(index)),
                                    downloaded = downloaded,
                                )
                                send(
                                    EngineEvent.Progress(
                                        downloadedBytes = downloaded.get(),
                                        totalBytes = totalBytes,
                                        speedBps = speed.get(),
                                        activeConnections = maxParallelSegments,
                                    ),
                                )
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                failures.add(e)
                                queue.clear()
                                return@launch
                            }
                        }
                    }
                }
                workers.forEach { it.join() }
                progressJob.cancel()

                if (failures.isNotEmpty()) {
                    throw failures.first()
                }

                val extension = if (initSegment != null) "mp4" else "ts"
                val baseName = request.fileName?.takeIf { !it.endsWith(".m3u8") }
                    ?: request.url.substringBefore('?').substringAfterLast('/')
                        .removeSuffix(".m3u8").ifEmpty { "stream" }
                val finalFile = uniqueTarget(workDir, "$baseName.$extension")
                finalFile.outputStream().use { output ->
                    segmentUrls.indices.forEach { index ->
                        File(session, "seg-%06d".format(index)).inputStream().use { input ->
                            input.copyTo(output)
                        }
                    }
                }
                send(EngineEvent.Completed(finalFile.absolutePath, downloaded.get()))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            send(EngineEvent.Failed(e.message ?: "Stream download failed", e is IOException))
        } finally {
            session.deleteRecursively()
        }
        close()
    }

    private fun uniqueTarget(dir: File, name: String): File {
        val candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val dot = name.lastIndexOf('.')
        var index = 1
        while (true) {
            val variant = if (dot > 0) {
                File(dir, "${name.substring(0, dot)}-$index.${name.substring(dot + 1)}")
            } else {
                File(dir, "$name-$index")
            }
            if (!variant.exists()) return variant
            index++
        }
    }

    private fun looksLikePlaylist(url: String): Boolean =
        url.substringBefore('?').substringAfterLast('/').let { it.endsWith(".m3u8") || it.endsWith(".mpd") }

    private fun loadPlaylist(url: String): HlsPlaylistParser.Playlist {
        val body = fetch(url, null)
        val text = body.toString(Charsets.UTF_8)
        val playlist = HlsPlaylistParser.parse(text, url)
        if (!playlist.isMaster) return playlist
        val variant = playlist.variants.maxByOrNull { it.bandwidthBps } ?: error("No variants in master playlist")
        val variantBody = fetch(variant.url, null)
        return HlsPlaylistParser.parse(variantBody.toString(Charsets.UTF_8), variant.url)
    }

    private fun fetch(url: String, byteRange: Pair<Long, Long>?): ByteArray {
        val builder = Request.Builder().url(url)
        byteRange?.let { (offset, length) -> builder.header("Range", "bytes=$offset-${offset + length - 1}") }
        client.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code} for stream segment")
            return response.body?.bytes() ?: throw IOException("Empty stream response")
        }
    }

    private fun downloadSegment(
        request: DirectDownloadRequest,
        url: String,
        byteRange: Pair<Long, Long>?,
        target: File,
        downloaded: AtomicLong,
    ) {
        val builder = Request.Builder().url(url)
        byteRange?.let { (offset, length) -> builder.header("Range", "bytes=$offset-${offset + length - 1}") }
        request.headers.forEach { (k, v) -> builder.header(k, v) }
        client.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code} for stream segment")
            val body = response.body ?: throw IOException("Empty stream segment body")
            var written = 0L
            body.byteStream().use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(CHUNK)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        written += read
                        downloaded.addAndGet(read.toLong())
                    }
                }
            }
            byteRange?.let { (_, length) ->
                if (written != length) throw IOException("Segment size mismatch: expected $length, got $written")
            }
        }
    }

    companion object {
        private const val CHUNK = 64 * 1024
        private const val PROGRESS_INTERVAL_MS = 700L
    }
}
