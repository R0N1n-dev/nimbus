package com.nimbus.downloader.core.data.engine

import com.nimbus.downloader.core.domain.engine.DirectDownloadRequest
import com.nimbus.downloader.core.domain.engine.EngineEvent
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class HlsSegmentedEngineTest {

    private lateinit var server: ServerSocket
    private var port: Int = 0
    private lateinit var tempDir: File
    private val running = AtomicBoolean(true)

    private val segmentData: List<ByteArray> =
        (0 until 4).map { index -> ByteArray(4096) { byte -> ((byte + index) % 251).toByte() } }

    @Before
    fun setUp() {
        tempDir = File.createTempFile("hls-engine", "").let { file ->
            file.delete()
            file.mkdirs()
            file
        }
        server = ServerSocket(0, 64, InetAddress.getLoopbackAddress())
        port = server.localPort
        thread(name = "test-http", isDaemon = true) {
            while (running.get()) {
                val socket = runCatching { server.accept() }.getOrNull() ?: break
                thread(isDaemon = true) { handle(socket) }
            }
        }
    }

    private fun handle(socket: Socket) {
        socket.use { client ->
            runCatching {
                val reader = client.getInputStream().bufferedReader()
                val requestLine = reader.readLine() ?: return
                while (reader.readLine()?.isNotEmpty() == true) { /* drain headers */ }
                val path = requestLine.split(" ").getOrNull(1) ?: return
                val body: ByteArray = when {
                    path.startsWith("/stream/index.m3u8") -> playlistBody().toByteArray()
                    path.startsWith("/stream/seg-") -> {
                        val index = path.substringAfterLast("seg-").substringBefore('.').toInt()
                        segmentData[index]
                    }

                    path.startsWith("/files/plain.bin") -> ByteArray(1024) { it.toByte() }
                    else -> ByteArray(0)
                }
                if (body.isEmpty() && !path.startsWith("/files/plain.bin")) {
                    client.getOutputStream().write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\n\r\n".toByteArray())
                    client.getOutputStream().flush()
                    return
                }
                val header = "HTTP/1.1 200 OK\r\nContent-Type: application/octet-stream\r\n" +
                    "Content-Length: ${body.size}\r\nConnection: close\r\n\r\n"
                client.getOutputStream().apply {
                    write(header.toByteArray())
                    write(body)
                    flush()
                }
            }
        }
    }

    private fun playlistBody(): String = """
        #EXTM3U
        #EXT-X-TARGETDURATION:4
        #EXTINF:4.0,
        seg-0.ts
        #EXTINF:4.0,
        seg-1.ts
        #EXTINF:4.0,
        seg-2.ts
        #EXTINF:4.0,
        seg-3.ts
    """.trimIndent()

    @After
    fun tearDown() {
        running.set(false)
        runCatching { server.close() }
        tempDir.deleteRecursively()
    }

    @Test
    fun `downloads segments in parallel and concatenates in order`() = runBlocking {
        val engine = HlsSegmentedEngine(
            fallback = HttpSegmentedEngine(OkHttpClient(), tempDir),
            client = OkHttpClient(),
            workDir = tempDir,
            maxParallelSegments = 3,
        )
        val events = engine.run(
            DirectDownloadRequest(id = 1L, url = "http://127.0.0.1:$port/stream/index.m3u8"),
        ).toList()

        val completed = events.filterIsInstance<EngineEvent.Completed>().single()
        val merged = File(completed.filePath)
        assertTrue(merged.exists())
        assertEquals(segmentData.sumOf { it.size.toLong() }, merged.length())
        merged.inputStream().use { input ->
            segmentData.forEach { data ->
                val chunk = ByteArray(data.size)
                input.readFully(chunk)
                assertTrue(data.contentEquals(chunk))
            }
        }
        assertTrue(events.any { it is EngineEvent.Progress && it.downloadedBytes > 0 })
        val sessionDirs = tempDir.listFiles { file -> file.isDirectory && file.name.startsWith("hls-") }.orEmpty()
        assertTrue("leftover: ${sessionDirs.toList()} roots: ${tempDir.listFiles()?.toList()}", sessionDirs.isEmpty())
    }

    @Test
    fun `non playlist url falls through to the segmented engine`() = runBlocking {
        val engine = HlsSegmentedEngine(
            fallback = HttpSegmentedEngine(OkHttpClient(), tempDir),
            client = OkHttpClient(),
            workDir = tempDir,
        )
        val events = engine.run(
            DirectDownloadRequest(id = 2L, url = "http://127.0.0.1:$port/files/plain.bin"),
        ).toList()
        assertTrue(events.filterIsInstance<EngineEvent.Completed>().single().sizeBytes == 1024L)
    }

    @Test
    fun `unreachable segments surface a retryable failure`() = runBlocking {
        val engine = HlsSegmentedEngine(
            fallback = HttpSegmentedEngine(OkHttpClient(), tempDir),
            client = OkHttpClient(),
            workDir = tempDir,
        )
        val events = engine.run(
            DirectDownloadRequest(id = 3L, url = "http://127.0.0.1:1/stream/index.m3u8"),
        ).toList()
        val failed = events.filterIsInstance<EngineEvent.Failed>().single()
        assertTrue(failed.retryable)
    }
}

private fun java.io.InputStream.readFully(buffer: ByteArray) {
    var read = 0
    while (read < buffer.size) {
        val n = read(buffer, read, buffer.size - read)
        check(n > 0) { "Unexpected end of stream" }
        read += n
    }
}
