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

class DashSegmentedEngineTest {

    private lateinit var server: ServerSocket
    private var port: Int = 0
    private lateinit var tempDir: File
    private val running = AtomicBoolean(true)

    private val videoData: List<ByteArray> =
        (0 until 2).map { index -> ByteArray(3072) { byte -> ((byte + index * 7) % 251).toByte() } }
    private val audioData: List<ByteArray> =
        (0 until 2).map { index -> ByteArray(1024) { byte -> ((byte + index * 13) % 249).toByte() } }

    @Before
    fun setUp() {
        tempDir = File.createTempFile("dash-engine", "").let { file ->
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
                    path.startsWith("/dash/manifest.mpd") -> manifestBody().toByteArray()
                    path.startsWith("/dash/v-seg-") ->
                        videoData[path.substringAfterLast("v-seg-").substringBefore('.').toInt() - 1]
                    path.startsWith("/dash/a-seg-") ->
                        audioData[path.substringAfterLast("a-seg-").substringBefore('.').toInt() - 1]
                    path.startsWith("/dash/init-v.mp4") -> "INIT-V".toByteArray()
                    path.startsWith("/dash/init-a.mp4") -> "INIT-A".toByteArray()
                    else -> ByteArray(0)
                }
                if (body.isEmpty()) {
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

    private fun manifestBody(): String = """
        <MPD mediaPresentationDuration="PT10S">
          <Period>
            <AdaptationSet contentType="video">
              <Representation id="v1" bandwidth="1500000" width="1280" height="720" mimeType="video/mp4">
                <SegmentList duration="5" startNumber="1">
                  <Initialization sourceURL="init-v.mp4"/>
                  <SegmentURL media="v-seg-1.m4s"/>
                  <SegmentURL media="v-seg-2.m4s"/>
                </SegmentList>
              </Representation>
            </AdaptationSet>
            <AdaptationSet contentType="audio">
              <Representation id="a1" bandwidth="128000" mimeType="audio/mp4">
                <SegmentList duration="5" startNumber="1">
                  <Initialization sourceURL="init-a.mp4"/>
                  <SegmentURL media="a-seg-1.m4s"/>
                  <SegmentURL media="a-seg-2.m4s"/>
                </SegmentList>
              </Representation>
            </AdaptationSet>
          </Period>
        </MPD>
    """.trimIndent()

    private fun writeFakeFfmpeg(): File {
        val script = File(tempDir, "ffmpeg-fake").apply {
            writeText(
                """
                #!/bin/bash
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
                """.trimIndent() + "\n",
            )
        }
        script.setExecutable(true, false)
        return script
    }

    @After
    fun tearDown() {
        running.set(false)
        runCatching { server.close() }
        tempDir.deleteRecursively()
    }

    private fun engine(muxer: FfmpegMuxer?) = HlsSegmentedEngine(
        fallback = com.nimbus.downloader.core.data.engine.HttpSegmentedEngine(OkHttpClient(), tempDir),
        client = OkHttpClient(),
        workDir = tempDir,
        maxParallelSegments = 2,
        muxer = muxer,
    )

    @Test
    fun `downloads both dash tracks and muxes them`() = runBlocking {
        val engine = engine(FfmpegMuxer { writeFakeFfmpeg().absolutePath })
        val events = engine.run(
            DirectDownloadRequest(id = 11L, url = "http://127.0.0.1:$port/dash/manifest.mpd"),
        ).toList()
        println("DASH EVENTS: $events")

        val completed = events.filterIsInstance<EngineEvent.Completed>().single()
        val merged = File(completed.filePath)
        assertTrue(merged.exists())
        val expected = byteArrayOf(
            *"INIT-V".toByteArray(), *videoData[0], *videoData[1],
            *"INIT-A".toByteArray(), *audioData[0], *audioData[1],
        )
        assertEquals(expected.size.toLong(), merged.length())
        merged.inputStream().use { input ->
            val chunk = ByteArray(expected.size)
            input.readFully(chunk)
            assertTrue(expected.contentEquals(chunk))
        }
        assertTrue(events.any { it is EngineEvent.Progress && it.downloadedBytes > 0 })
        val leftovers = tempDir.listFiles { file -> file.isDirectory }.orEmpty()
        assertTrue("leftover: ${leftovers.toList()}", leftovers.isEmpty())
        val strayParts = tempDir.listFiles { file ->
            file.isFile && file.name.startsWith("dash-") && !file.name.endsWith("-merged.mp4")
        }.orEmpty()
        assertTrue("stray parts: ${strayParts.toList()}", strayParts.isEmpty())
    }

    @Test
    fun `falls back to video only when no muxer is available`() = runBlocking {
        val engine = engine(null)
        val events = engine.run(
            DirectDownloadRequest(id = 12L, url = "http://127.0.0.1:$port/dash/manifest.mpd"),
        ).toList()

        val completed = events.filterIsInstance<EngineEvent.Completed>().single()
        val merged = File(completed.filePath)
        val expected = byteArrayOf(*"INIT-V".toByteArray(), *videoData[0], *videoData[1])
        assertEquals(expected.size.toLong(), merged.length())
    }

    @Test
    fun `unreachable manifest surfaces a retryable failure`() = runBlocking {
        val engine = engine(null)
        val events = engine.run(
            DirectDownloadRequest(id = 13L, url = "http://127.0.0.1:1/dash/manifest.mpd"),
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
