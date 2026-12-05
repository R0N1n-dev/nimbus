package com.nimbus.downloader.core.data.target

import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WebDavTargetTest {

    private class RecordingServer {
        private val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        private val received = mutableListOf<String>()

        val port: Int get() = server.localPort

        init {
            thread(isDaemon = true) {
                while (!server.isClosed) {
                    val socket = try {
                        server.accept()
                    } catch (_: Exception) {
                        break
                    }
                    try {
                        socket.use {
                            val input = it.getInputStream()
                            val reader = input.bufferedReader()
                            val headers = mutableListOf<String>()
                            var line = reader.readLine()
                            while (!line.isNullOrEmpty()) {
                                headers.add(line)
                                line = reader.readLine()
                            }
                            val contentLength = headers
                                .firstOrNull { it.startsWith("Content-Length", ignoreCase = true) }
                                ?.substringAfter(':')?.trim()?.toIntOrNull() ?: 0
                            val bodyChars = CharArray(contentLength)
                            var offset = 0
                            while (offset < contentLength) {
                                val read = reader.read(bodyChars, offset, contentLength - offset)
                                if (read < 0) break
                                offset += read
                            }
                            synchronized(received) {
                                received.add(headers.joinToString("\r\n") + "\r\n\r\n" + String(bodyChars, 0, offset))
                            }
                            it.getOutputStream().write(
                                "HTTP/1.1 201 Created\r\nContent-Length: 0\r\n\r\n".toByteArray(),
                            )
                            it.getOutputStream().flush()
                        }
                    } catch (_: Exception) {
                        break
                    }
                }
            }
        }

        fun requests(): List<String> {
            Thread.sleep(150)
            return synchronized(received) { received.toList() }
        }

        fun close() = server.close()
    }

    private fun requestBody(request: String): String =
        request.substringAfter("\r\n\r\n")

    private fun requestLines(request: String): List<String> =
        request.substringBefore("\r\n\r\n").lines().filter { it.isNotBlank() }

    @Test
    fun `uploads with mkcol parents then put`() = runBlocking {
        val server = RecordingServer()
        try {
            val payload = "nimbus webdav payload".toByteArray(Charsets.UTF_8)
            val file = File.createTempFile("nimbus-dav", ".bin").apply { writeBytes(payload) }
            file.deleteOnExit()
            val target = WebDavTarget(OkHttpClient()) {
                WebDavConfig(
                    baseUrl = "http://127.0.0.1:${server.port}/dav",
                    username = "user",
                    password = "pass",
                    remoteDir = "Media/Nimbus",
                )
            }

            val result = target.upload(file, "clip 01.mp4", "Video")

            assertTrue(result.isSuccess)
            val requests = server.requests()
            val methods = requests.map { requestLines(it).first().substringBefore(' ') }
            assertEquals(listOf("MKCOL", "MKCOL", "MKCOL", "PUT"), methods)
            assertTrue(requests[0].contains("/dav/Media"))
            assertTrue(requests[1].contains("/dav/Media/Nimbus"))
            assertTrue(requests[2].contains("/dav/Media/Nimbus/Video"))
            assertTrue(
                requestLines(requests[3]).first().matches(
                    Regex("PUT /dav/Media/Nimbus/Video/clip%2001-\\d{8}-\\d{6}\\.mp4 HTTP/1\\.1"),
                ),
            )
            assertEquals(payload.decodeToString(), requestBody(requests[3]))
        } finally {
            server.close()
        }
        Unit
    }

    @Test
    fun `sends basic auth header when credentials configured`() = runBlocking {
        val server = RecordingServer()
        try {
            val file = File.createTempFile("nimbus-dav-auth", ".txt").apply { writeText("hi") }
            file.deleteOnExit()
            val target = WebDavTarget(OkHttpClient()) {
                WebDavConfig(
                    baseUrl = "http://127.0.0.1:${server.port}",
                    username = "user",
                    password = "pass",
                )
            }

            target.upload(file, "notes.txt", "Documents")

            val requests = server.requests()
            assertTrue(requests.first().contains("Authorization: Basic"))
        } finally {
            server.close()
        }
        Unit
    }

    @Test
    fun `no config means upload is a no-op success`() = runBlocking {
        val file = File.createTempFile("nimbus-dav-off", ".txt").apply { writeText("hi") }
        file.deleteOnExit()
        val target = WebDavTarget(OkHttpClient()) { null }

        val result = target.upload(file, "notes.txt")

        assertTrue(result.isSuccess)
        Unit
    }
}
