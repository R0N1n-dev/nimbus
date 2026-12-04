package com.nimbus.downloader.core.data.engine

import com.nimbus.downloader.core.domain.engine.DirectDownloadRequest
import com.nimbus.downloader.core.domain.engine.EngineEvent
import com.nimbus.downloader.core.domain.model.ChecksumAlgorithm
import com.nimbus.downloader.core.domain.model.ChecksumSpec
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class HttpSegmentedEngineTest {

    private lateinit var server: MockWebServer
    private lateinit var engine: HttpSegmentedEngine
    private lateinit var outputDir: File
    private val payload = ByteArray(512 * 1024).also { Random(7).nextBytes(it) }

    private val client = OkHttpClient.Builder()
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    @Before
    fun setUp() {
        server = MockWebServer()
        server.dispatcher = PayloadDispatcher()
        server.start()
        outputDir = kotlin.io.path.createTempDirectory("nimbus-out").toFile()
        engine = HttpSegmentedEngine(client, outputDir)
    }

    @After
    fun tearDown() {
        server.close()
        outputDir.deleteRecursively()
    }

    private inner class PayloadDispatcher : Dispatcher() {
        override fun dispatch(request: RecordedRequest): MockResponse {
            val path = request.target ?: ""
            if (path.startsWith("/gone")) {
                return MockResponse.Builder().code(404).build()
            }
            if (path.startsWith("/err")) {
                return MockResponse.Builder().code(500).build()
            }
            val range = request.headers["Range"]
            if (range == null) {
                return MockResponse.Builder()
                    .code(200)
                    .addHeader("Content-Type", "application/octet-stream")
                    .addHeader("Accept-Ranges", "bytes")
                    .addHeader("Content-Length", payload.size.toString())
                    .body(Buffer().write(payload))
                    .build()
            }
            val (start, end) = range.removePrefix("bytes=").split("-").map { it.toLong() }
            val safeEnd = end.coerceAtMost(payload.size.toLong() - 1)
            val slice = payload.copyOfRange(start.toInt(), (safeEnd + 1).toInt())
            return MockResponse.Builder()
                .code(206)
                .addHeader("Content-Type", "application/octet-stream")
                .addHeader("Content-Length", slice.size.toString())
                .body(Buffer().write(slice))
                .build()
        }
    }

    @Test
    fun `single connection download completes and reports progress`() = runTest {
        val events = engine.run(
            DirectDownloadRequest(
                url = server.url("/big.bin").toString(),
                connections = 1,
            ),
        ).toList()
        val completed = events.filterIsInstance<EngineEvent.Completed>().single()
        assertEquals(payload.size.toLong(), completed.sizeBytes)
        assertTrue(events.any { it is EngineEvent.Progress && it.downloadedBytes > 0 })
        assertTrue(events.last() is EngineEvent.Completed)
    }

    @Test
    fun `segmented download reassembles identical bytes`() = runTest {
        val events = engine.run(
            DirectDownloadRequest(
                url = server.url("/segments.bin").toString(),
                connections = 4,
            ),
        ).toList()
        val completed = events.filterIsInstance<EngineEvent.Completed>().single()
        assertEquals(payload.size.toLong(), completed.sizeBytes)
        val downloaded = File(completed.filePath).readBytes()
        assertTrue(payload.contentEquals(downloaded))
    }

    @Test
    fun `sha256 checksum verification event is emitted`() = runTest {
        val digest = MessageDigest.getInstance("SHA-256").digest(payload)
        val expected = digest.joinToString("") { "%02x".format(it) }
        val events = engine.run(
            DirectDownloadRequest(
                url = server.url("/hashed.bin").toString(),
                connections = 2,
                checksum = ChecksumSpec(ChecksumAlgorithm.SHA256, expected),
            ),
        ).toList()
        val verified = events.filterIsInstance<EngineEvent.ChecksumVerified>().single()
        assertTrue(verified.verified)
        assertEquals(expected, verified.actual)
        assertTrue(events.last() is EngineEvent.Completed)
    }

    @Test
    fun `failed request surfaces retryable Failed event`() = runTest {
        val events = engine.run(DirectDownloadRequest(url = server.url("/gone").toString())).toList()
        val failed = events.filterIsInstance<EngineEvent.Failed>().single()
        assertTrue(failed.retryable)
    }

    @Test
    fun `http server error maps to HTTP code message`() = runTest {
        val events = engine.run(DirectDownloadRequest(url = server.url("/err").toString())).toList()
        val failed = events.filterIsInstance<EngineEvent.Failed>().single()
        assertTrue(failed.reason.contains("500"))
    }
}
