package com.nimbus.downloader.core.data.lan

import java.io.File
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LanShareServerTest {

    @Test
    fun `serves shared file over loopback with matching bytes`() {
        val payload = "nimbus lan share payload \u2601".toByteArray(Charsets.UTF_8)
        val file = File.createTempFile("nimbus-share", ".bin").apply { writeBytes(payload) }
        file.deleteOnExit()
        val server = LanShareServer(port = 0)
        server.start(listOf(LanShareServer.Share(file, "cloud clip.bin", "application/octet-stream")))
        try {
            assertTrue(server.isRunning)
            assertTrue(server.boundPort > 0)
            val token = server.tokens().single()
            val host = LanShareServer.localLanAddress()?.hostAddress ?: "127.0.0.1"
            val url = server.urlFor(token, host)
            assertTrue(url.startsWith("http://"))

            val connection = URL(url).openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            assertEquals(200, connection.responseCode)
            assertEquals(payload.size.toLong(), connection.contentLengthLong)
            assertArrayEquals(payload, connection.inputStream.use { it.readBytes() })
        } finally {
            server.stop()
        }
    }

    @Test
    fun `unknown token returns 404 and index lists the share`() {
        val file = File.createTempFile("nimbus-index", ".txt").apply { writeText("hello") }
        file.deleteOnExit()
        val server = LanShareServer(port = 0)
        server.start(listOf(LanShareServer.Share(file, "hello.txt", "text/plain")))
        try {
            val missing = URL("http://127.0.0.1:${server.boundPort}/file/deadbeef").openConnection()
                as HttpURLConnection
            missing.requestMethod = "GET"
            assertEquals(404, missing.responseCode)

            val index = URL("http://127.0.0.1:${server.boundPort}/").openConnection() as HttpURLConnection
            index.requestMethod = "GET"
            assertEquals(200, index.responseCode)
            val html = index.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
            assertTrue(html.contains("hello.txt"))
            assertTrue(html.contains("/file/${server.tokens().single()}"))
        } finally {
            server.stop()
        }
    }

    @Test
    fun `range request returns 206 with requested bytes`() {
        val payload = "0123456789abcdef".toByteArray(Charsets.UTF_8)
        val file = File.createTempFile("nimbus-range", ".bin").apply { writeBytes(payload) }
        file.deleteOnExit()
        val server = LanShareServer(port = 0)
        server.start(listOf(LanShareServer.Share(file, "range.bin", "application/octet-stream")))
        try {
            val token = server.tokens().single()
            val connection = URL("http://127.0.0.1:${server.boundPort}/file/$token")
                .openConnection() as HttpURLConnection
            connection.setRequestProperty("Range", "bytes=4-9")
            assertEquals(206, connection.responseCode)
            assertEquals("bytes 4-9/16", connection.getHeaderField("Content-Range"))
            assertEquals(6L, connection.contentLengthLong)
            assertArrayEquals("456789".toByteArray(Charsets.UTF_8), connection.inputStream.use { it.readBytes() })
        } finally {
            server.stop()
        }
    }

    @Test
    fun `stream backed share without file serves content`() {
        val payload = "streamed".toByteArray(Charsets.UTF_8)
        val server = LanShareServer(port = 0)
        server.start(
            listOf(
                LanShareServer.Share(
                    displayName = "stream.bin",
                    mimeType = "application/octet-stream",
                    sizeBytes = payload.size.toLong(),
                ) { payload.inputStream() },
            ),
        )
        try {
            val token = server.tokens().single()
            val connection = URL("http://127.0.0.1:${server.boundPort}/file/$token")
                .openConnection() as HttpURLConnection
            assertEquals(200, connection.responseCode)
            assertArrayEquals(payload, connection.inputStream.use { it.readBytes() })
        } finally {
            server.stop()
        }
    }

    @Test
    fun `suffix range returns last bytes with 206`() {
        val payload = "0123456789abcdef".toByteArray(Charsets.UTF_8)
        val file = File.createTempFile("nimbus-suffix", ".bin").apply { writeBytes(payload) }
        file.deleteOnExit()
        val server = LanShareServer(port = 0)
        server.start(listOf(LanShareServer.Share(file, "suffix.bin", "application/octet-stream")))
        try {
            val token = server.tokens().single()
            val connection = URL("http://127.0.0.1:${server.boundPort}/file/$token")
                .openConnection() as HttpURLConnection
            connection.setRequestProperty("Range", "bytes=-4")
            assertEquals(206, connection.responseCode)
            assertEquals("bytes 12-15/16", connection.getHeaderField("Content-Range"))
            assertArrayEquals("cdef".toByteArray(Charsets.UTF_8), connection.inputStream.use { it.readBytes() })
        } finally {
            server.stop()
        }
    }

    @Test
    fun `open ended range serves from start offset to end of file`() {
        val payload = "0123456789abcdef".toByteArray(Charsets.UTF_8)
        val file = File.createTempFile("nimbus-open", ".bin").apply { writeBytes(payload) }
        file.deleteOnExit()
        val server = LanShareServer(port = 0)
        server.start(listOf(LanShareServer.Share(file, "open.bin", "application/octet-stream")))
        try {
            val token = server.tokens().single()
            val connection = URL("http://127.0.0.1:${server.boundPort}/file/$token")
                .openConnection() as HttpURLConnection
            connection.setRequestProperty("Range", "bytes=10-")
            assertEquals(206, connection.responseCode)
            assertEquals("bytes 10-15/16", connection.getHeaderField("Content-Range"))
            assertArrayEquals("abcdef".toByteArray(Charsets.UTF_8), connection.inputStream.use { it.readBytes() })
        } finally {
            server.stop()
        }
    }

    @Test
    fun `unsatisfiable range returns 416`() {
        val payload = "0123456789abcdef".toByteArray(Charsets.UTF_8)
        val file = File.createTempFile("nimbus-416", ".bin").apply { writeBytes(payload) }
        file.deleteOnExit()
        val server = LanShareServer(port = 0)
        server.start(listOf(LanShareServer.Share(file, "big.bin", "application/octet-stream")))
        try {
            val token = server.tokens().single()
            val connection = URL("http://127.0.0.1:${server.boundPort}/file/$token")
                .openConnection() as HttpURLConnection
            connection.setRequestProperty("Range", "bytes=99-")
            assertEquals(416, connection.responseCode)
        } finally {
            server.stop()
        }
    }

    @Test
    fun `malformed range header returns 416`() {
        val payload = "0123456789abcdef".toByteArray(Charsets.UTF_8)
        val file = File.createTempFile("nimbus-badrange", ".bin").apply { writeBytes(payload) }
        file.deleteOnExit()
        val server = LanShareServer(port = 0)
        server.start(listOf(LanShareServer.Share(file, "bad.bin", "application/octet-stream")))
        try {
            val token = server.tokens().single()
            val connection = URL("http://127.0.0.1:${server.boundPort}/file/$token")
                .openConnection() as HttpURLConnection
            connection.setRequestProperty("Range", "bytes=potato")
            assertEquals(416, connection.responseCode)
        } finally {
            server.stop()
        }
    }

    @Test
    fun `zero byte share serves empty 200 without content length`() {
        val file = File.createTempFile("nimbus-empty", ".bin").apply { writeBytes(ByteArray(0)) }
        file.deleteOnExit()
        val server = LanShareServer(port = 0)
        server.start(listOf(LanShareServer.Share(file, "empty.bin", "application/octet-stream")))
        try {
            val token = server.tokens().single()
            val connection = URL("http://127.0.0.1:${server.boundPort}/file/$token")
                .openConnection() as HttpURLConnection
            assertEquals(200, connection.responseCode)
            assertEquals(-1L, connection.contentLengthLong)
            assertArrayEquals(ByteArray(0), connection.inputStream.use { it.readBytes() })
        } finally {
            server.stop()
        }
    }
}
