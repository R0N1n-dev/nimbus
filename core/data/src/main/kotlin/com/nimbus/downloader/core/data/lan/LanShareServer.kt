package com.nimbus.downloader.core.data.lan

import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class LanShareServer(
    private val port: Int = 0,
) {
    data class Share(val file: File, val displayName: String, val mimeType: String?)

    data class SharedEntry(val token: String, val share: Share)

    private val shares = LinkedHashMap<String, Share>()
    private val pool = Executors.newCachedThreadPool { runnable ->
        Thread(runnable, "nimbus-lan-share").apply { isDaemon = true }
    }
    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private val random = SecureRandom()

    val isRunning: Boolean get() = running.get()
    val boundPort: Int get() = serverSocket?.localPort ?: -1

    @Synchronized
    fun start(entries: List<Share>) {
        check(!running.get()) { "LAN share already running" }
        shares.clear()
        entries.filter { it.file.exists() && it.file.isFile }.forEach { shares[allocateToken()] = it }
        if (shares.isEmpty()) error("Nothing shareable")
        val socket = ServerSocket(port, 50, InetAddress.getByName("0.0.0.0"))
        serverSocket = socket
        running.set(true)
        acceptThread = Thread({
            while (running.get()) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                pool.execute { handle(client) }
            }
        }, "nimbus-lan-accept").apply { isDaemon = true; start() }
    }

    @Synchronized
    fun stop() {
        running.set(false)
        runCatching { serverSocket?.close() }
        serverSocket = null
        acceptThread = null
        pool.shutdownNow()
    }

    fun urlFor(token: String, host: String): String = "http://$host:${boundPort}/file/$token"

    fun tokens(): List<String> = shares.keys.toList()

    private fun allocateToken(): String {
        val bytes = ByteArray(TOKEN_BYTES)
        while (true) {
            random.nextBytes(bytes)
            val token = bytes.joinToString("") { "%02x".format(it) }
            if (token !in shares) return token
        }
    }

    private fun handle(socket: Socket) {
        socket.use { client ->
            runCatching {
                client.soTimeout = SOCKET_TIMEOUT_MS
                val reader = BufferedReader(InputStreamReader(client.getInputStream(), Charsets.ISO_8859_1))
                val requestLine = reader.readLine() ?: return
                while (reader.readLine()?.isNotEmpty() == true) { /* drain headers */ }
                val parts = requestLine.split(" ")
                if (parts.size < 2) return
                val method = parts[0].uppercase(Locale.US)
                val path = URLDecoder.decode(parts[1], Charsets.UTF_8.name())
                when {
                    method == "GET" && path == "/" -> respondIndex(client)
                    method == "GET" && path.startsWith("/file/") -> {
                        val token = path.removePrefix("/file/").trim()
                        val share = shares[token]
                        if (share == null) {
                            respond(client, 404, "text/plain", "Not found")
                        } else {
                            respondFile(client, share)
                        }
                    }

                    method == "GET" -> respond(client, 404, "text/plain", "Not found")
                    else -> respond(client, 405, "text/plain", "Method not allowed")
                }
            }
        }
    }

    private fun respondIndex(client: Socket) {
        val links = shares.entries.joinToString("\n") { (token, share) ->
            """<li><a href="/file/$token">${escape(share.displayName)}</a></li>"""
        }
        val body = """
            <!doctype html><html><body style="font-family:sans-serif;background:#F4EFE7">
            <h1>Nimbus share</h1><ul>$links</ul></body></html>
        """.trimIndent()
        respond(client, 200, "text/html; charset=utf-8", body)
    }

    private fun respondFile(client: Socket, share: Share) {
        val file = share.file
        val type = share.mimeType ?: guessMime(share.displayName)
        client.getOutputStream().apply {
            val header = "HTTP/1.1 200 OK\r\n" +
                "Content-Type: $type\r\n" +
                "Content-Length: ${file.length()}\r\n" +
                "Content-Disposition: attachment; filename=\"${sanitize(share.displayName)}\"\r\n" +
                "Connection: close\r\n\r\n"
            write(header.toByteArray(Charsets.ISO_8859_1))
            file.inputStream().use { input -> input.copyTo(this, 64 * 1024) }
            flush()
        }
    }

    private fun respond(client: Socket, status: Int, type: String, body: String) {
        client.getOutputStream().apply {
            val payload = body.toByteArray(Charsets.UTF_8)
            val header = "HTTP/1.1 $status ${statusText(status)}\r\n" +
                "Content-Type: $type\r\n" +
                "Content-Length: ${payload.size}\r\n" +
                "Connection: close\r\n\r\n"
            write(header.toByteArray(Charsets.ISO_8859_1))
            write(payload)
            flush()
        }
    }

    private fun guessMime(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
        return when (ext) {
            "mp4", "m4v", "mov" -> "video/mp4"
            "mkv", "webm" -> "video/webm"
            "mp3" -> "audio/mpeg"
            "m4a", "aac" -> "audio/mp4"
            "flac" -> "audio/flac"
            "ogg", "opus" -> "audio/ogg"
            "wav" -> "audio/wav"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "pdf" -> "application/pdf"
            "zip" -> "application/zip"
            "txt" -> "text/plain"
            else -> "application/octet-stream"
        }
    }

    private fun statusText(status: Int) = when (status) {
        200 -> "OK"
        404 -> "Not Found"
        405 -> "Method Not Allowed"
        else -> "Error"
    }

    private fun escape(value: String) = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    private fun sanitize(value: String) = value.replace("\"", "").replace("\r", "").replace("\n", "")

    companion object {
        private const val TOKEN_BYTES = 12
        private const val SOCKET_TIMEOUT_MS = 30_000

        fun localLanAddress(): InetAddress? = runCatching {
            NetworkInterface.getNetworkInterfaces().asSequence()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { it.inetAddresses.asSequence() }
                .filter { it.isSiteLocalAddress && it.hostAddress?.contains(':') == false }
                .firstOrNull()
        }.getOrNull()
    }
}
