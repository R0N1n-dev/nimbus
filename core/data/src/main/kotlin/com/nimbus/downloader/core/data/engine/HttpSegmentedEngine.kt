package com.nimbus.downloader.core.data.engine

import com.nimbus.downloader.core.domain.checksum.ChecksumEngine
import com.nimbus.downloader.core.domain.engine.DirectDownloadEngine
import com.nimbus.downloader.core.domain.engine.DirectDownloadRequest
import com.nimbus.downloader.core.domain.engine.EngineEvent
import com.nimbus.downloader.core.domain.engine.ProxyType
import com.nimbus.downloader.core.domain.segment.ByteRange
import com.nimbus.downloader.core.domain.segment.SegmentPlanner
import com.nimbus.downloader.core.domain.throttle.TokenBucket
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.ConcurrentLinkedDeque
import java.util.concurrent.ConcurrentHashMap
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
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

class HttpSegmentedEngine constructor(
    private val baseClient: OkHttpClient,
    private val downloadsDir: File? = null,
) : DirectDownloadEngine {

    override fun run(request: DirectDownloadRequest): Flow<EngineEvent> = channelFlow {
        val client = buildClient(request)
        var openStore: PartFileStore? = null
        try {
            val head = probe(client, request)
            send(EngineEvent.MetadataReady(head.totalBytes, head.fileName, head.mimeType))

            val totalBytes = head.totalBytes
            val connections = if (totalBytes <= 0 || !head.acceptsRanges) 1 else request.connections
            val workDir = workDirFor(request)
            val store = PartFileStore.create(workDir, request.id, head.fileName ?: "download.bin")
            openStore = store
            store.open(totalBytes.coerceAtLeast(0))

            val segments = SegmentPlanner.plan(totalBytes, connections)
            val journal = restoreJournal(store)
            var resumedBytes = 0L
            val remaining = ConcurrentLinkedDeque<ByteRange>()
            segments.forEachIndexed { index, range ->
                val doneEnd = journal[index]
                if (doneEnd != null && doneEnd >= range.endInclusive) {
                    resumedBytes += range.length
                } else {
                    val start = doneEnd?.plus(1)?.coerceIn(range.start, range.endInclusive + 1) ?: range.start
                    if (start <= range.endInclusive) {
                        remaining.add(ByteRange(start, range.endInclusive))
                    }
                    resumedBytes += (start - range.start).coerceAtLeast(0)
                }
            }
            val downloaded = AtomicLong(resumedBytes)
            val limiter = TokenBucket(4 shl 20, request.speedCapBps ?: 0L)
            val savedRanges = ConcurrentHashMap<Int, Long>(journal)

            coroutineScope {
            val progressJob = launch {
                var lastBytes = downloaded.get()
                var lastTime = System.currentTimeMillis()
                var lastSpeed = 0L
                while (currentCoroutineContext().isActive) {
                    delay(PROGRESS_INTERVAL_MS)
                    val now = System.currentTimeMillis()
                    val bytes = downloaded.get()
                    val dt = (now - lastTime).coerceAtLeast(1)
                    val instantSpeed = ((bytes - lastBytes) * 1000.0 / dt).toLong()
                    lastBytes = bytes
                    lastTime = now
                    lastSpeed = if (instantSpeed > 0) instantSpeed else lastSpeed / 2
                    send(
                        EngineEvent.Progress(
                            downloadedBytes = bytes,
                            totalBytes = totalBytes,
                            speedBps = lastSpeed,
                            activeConnections = connections,
                        ),
                    )
                }
            }

            val failures = ConcurrentLinkedDeque<Exception>()
            val workers = (0 until connections).map {
                launch(Dispatchers.IO) {
                    try {
                        val buffer = ByteArray(CHUNK)
                        while (true) {
                            val range = remaining.poll() ?: return@launch
                            downloadRange(
                                client = client,
                                request = request,
                                store = store,
                                initialRange = range,
                                segmentIndex = indexOfRange(segments, range),
                                buffer = buffer,
                                downloaded = downloaded,
                                limiter = limiter,
                                sharedQueue = remaining,
                                onSegmentDone = { index ->
                                    savedRanges[index] = segments[index].endInclusive
                                    persistJournal(store, totalBytes, savedRanges)
                                },
                            )
                        }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            failures.addLast(e)
                        }
                    }
                }
                workers.forEach { it.join() }
                progressJob.cancel()

                if (failures.isNotEmpty()) {
                    throw failures.first()
                }
                if (totalBytes > 0 && downloaded.get() != totalBytes) {
                    throw IOException("Incomplete transfer: ${downloaded.get()}/${totalBytes}")
                }

                request.checksum?.let { spec ->
                    val input = File(store.path).inputStream()
                    val (actual, verified) = ChecksumEngine.verify(input, spec.algorithm, spec.expectedHex)
                    send(EngineEvent.ChecksumVerified(spec.algorithm.name, actual, verified))
                    if (!verified) {
                        throw IOException("Checksum mismatch: expected ${spec.expectedHex}, got $actual")
                    }
                }

                val target = resolveTarget(head.fileName)
                val finalFile = store.finalizeAs(target)
                send(EngineEvent.Completed(finalFile.absolutePath, downloaded.get()))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            send(EngineEvent.Failed(e.message ?: "Download failed", e is IOException))
        } finally {
            openStore?.let { s -> runCatching { s.close() } }
        }
        close()
    }

    private fun indexOfRange(segments: List<ByteRange>, range: ByteRange): Int =
        segments.indexOfFirst { it.start == range.start }.coerceAtLeast(0)

    private fun buildClient(request: DirectDownloadRequest): OkHttpClient {
        val proxy = request.proxy ?: return baseClient
        val type = when (proxy.type) {
            ProxyType.HTTP -> Proxy.Type.HTTP
            ProxyType.SOCKS -> Proxy.Type.SOCKS
        }
        val builder = baseClient.newBuilder()
            .proxy(Proxy(type, InetSocketAddress(proxy.host, proxy.port)))
        if (proxy.username != null && proxy.password != null) {
            builder.proxyAuthenticator { _, response ->
                val credential = okhttp3.Credentials.basic(proxy.username!!, proxy.password!!)
                response.request.newBuilder()
                    .header("Proxy-Authorization", credential)
                    .build()
            }
        }
        return builder.build()
    }

    private fun probe(client: OkHttpClient, request: DirectDownloadRequest): HeadResult {
        val base = Request.Builder()
            .url(request.url)
            .apply { request.headers.forEach { (k, v) -> header(k, v) } }
            .build()
        client.newCall(base).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val body = response.body
            val total = body?.contentLength() ?: -1L
            val mime = response.header("Content-Type")
            val fileName = request.fileName
                ?: response.header("Content-Disposition")
                    ?.substringAfter("filename=", "")
                    ?.trim('"', ' ')
                    ?.takeIf { it.isNotBlank() }
                ?: request.url.substringBefore('?').substringAfterLast('/').takeIf { it.isNotBlank() }
                ?: "download-${request.id}.bin"
            return HeadResult(total, mime, fileName, response.header("Accept-Ranges") == "bytes")
        }
    }

    private fun downloadRange(
        client: OkHttpClient,
        request: DirectDownloadRequest,
        store: PartFileStore,
        initialRange: ByteRange,
        segmentIndex: Int,
        buffer: ByteArray,
        downloaded: AtomicLong,
        limiter: TokenBucket,
        sharedQueue: ConcurrentLinkedDeque<ByteRange>,
        onSegmentDone: (Int) -> Unit,
    ) {
        var cursor = initialRange.start
        val endInclusive = initialRange.endInclusive
        val rangeHeader = "bytes=$cursor-$endInclusive"
        val rangeRequest = Request.Builder()
            .url(request.url)
            .header("Range", rangeHeader)
            .apply { request.headers.forEach { (k, v) -> header(k, v) } }
            .build()
        val response = client.newCall(rangeRequest).execute()
        response.use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code} for range $rangeHeader")
            val wholeBody = resp.code == 200
            if (!wholeBody && resp.code != 206) throw IOException("HTTP ${resp.code} for range $rangeHeader")
            if (wholeBody && initialRange.start != 0L) {
                sharedQueue.addLast(initialRange)
                return
            }
            val body = resp.body ?: throw IOException("Empty body")
            val input = body.byteStream()
            val effectiveEnd = if (wholeBody) Long.MAX_VALUE / 2 else endInclusive
            while (true) {
                val want = (effectiveEnd - cursor + 1)
                    .coerceAtMost(buffer.size.toLong())
                    .toInt()
                if (want <= 0) break
                val granted = limiter.take(want.toLong()).toInt().coerceIn(1, want)
                val read = input.read(buffer, 0, granted)
                if (read <= 0) break
                store.writeAt(cursor, buffer, read)
                cursor += read
                downloaded.addAndGet(read.toLong())
                if (cursor > effectiveEnd) break
            }
            if (!wholeBody && cursor <= endInclusive) {
                sharedQueue.addLast(ByteRange(cursor, endInclusive))
                return
            }
            onSegmentDone(segmentIndex)
        }
    }

    private fun resolveTarget(fileName: String?): File {
        val downloadsRoot = downloadsDir
            ?: File(System.getProperty("user.home", "/tmp"), "Downloads")
        downloadsRoot.mkdirs()
        return File(downloadsRoot, fileName ?: "download-${System.currentTimeMillis()}.bin")
    }

    private fun workDirFor(request: DirectDownloadRequest): File =
        File(System.getProperty("java.io.tmpdir", "/tmp"), "nimbus-parts")

    private fun journalFileFor(store: PartFileStore): File =
        File(store.path.removeSuffix(".part") + ".journal")

    private fun persistJournal(
        store: PartFileStore,
        totalBytes: Long,
        ranges: Map<Int, Long>,
    ) {
        val payload = ranges.mapValues { it.value + 1 }
        val text = Json.encodeToString(
            MapSerializer(Int.serializer(), Long.serializer()),
            payload,
        )
        runCatching { PartFileStore.writeJournal(journalFileFor(store), text) }
    }

    private fun restoreJournal(store: PartFileStore): Map<Int, Long> {
        val file = journalFileFor(store)
        if (!file.exists()) return emptyMap()
        return runCatching {
            Json.decodeFromString(
                MapSerializer(Int.serializer(), Long.serializer()),
                file.readText(),
            )
        }.getOrElse { emptyMap() }
    }

    private data class HeadResult(
        val totalBytes: Long,
        val mimeType: String?,
        val fileName: String?,
        val acceptsRanges: Boolean,
    )

    companion object {
        private const val CHUNK = 64 * 1024
        private const val PROGRESS_INTERVAL_MS = 500L

        fun supportedConnections(abiBits: Int): Int =
            if (abiBits >= 64) 128 else 32
    }
}
