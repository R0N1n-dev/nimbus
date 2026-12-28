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
    class Share(
        val displayName: String,
        val mimeType: String?,
        val sizeBytes: Long,
        val open: () -> java.io.InputStream?,
    ) {
        constructor(file: File, displayName: String, mimeType: String?) : this(
            displayName = displayName,
            mimeType = mimeType,
            sizeBytes = if (file.isFile) file.length() else -1L,
            open = { runCatching { file.inputStream() }.getOrNull() },
        )
    }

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
        entries.filter { it.sizeBytes >= 0 }.forEach { shares[allocateToken()] = it }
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
                val parts = requestLine.split(" ")
                if (parts.size < 2) return
                val method = parts[0].uppercase(Locale.US)
                val path = URLDecoder.decode(parts[1], Charsets.UTF_8.name())
                val headers = HashMap<String, String>()
                var headerLine = reader.readLine()
                while (headerLine != null && headerLine.isNotEmpty()) {
                    val colon = headerLine.indexOf(':')
                    if (colon > 0) {
                        headers[headerLine.substring(0, colon).trim().lowercase(Locale.US)] =
                            headerLine.substring(colon + 1).trim()
                    }
                    headerLine = reader.readLine()
                }
                when {
                    method == "GET" && path == "/" -> respondIndex(client)
                    method == "GET" && path.startsWith("/file/") -> {
                        val token = path.removePrefix("/file/").trim()
                        val share = shares[token]
                        if (share == null) {
                            respond(client, 404, "text/plain", "Not found")
                        } else {
                            respondFile(client, share, headers["range"])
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

    private fun respondFile(client: Socket, share: Share, rangeHeader: String?) {
        val type = share.mimeType ?: guessMime(share.displayName)
        val size = share.sizeBytes
        val (start, end, partial) = resolveRange(rangeHeader, size)
        if (start < 0) {
            respond(
                client,
                416,
                "text/plain",
                "Requested range not satisfiable",
            )
            return
        }
        val stream = runCatching { share.open() }.getOrNull()
        if (stream == null) {
            respond(client, 500, "text/plain", "File unavailable")
            return
        }
        client.getOutputStream().apply {
            val status = if (partial) "206 Partial Content" else "200 OK"
            val builder = StringBuilder("HTTP/1.1 $status\r\n")
                .append("Content-Type: ").append(type).append("\r\n")
                .append("Accept-Ranges: bytes\r\n")
                .append("Content-Disposition: attachment; filename=\"").append(sanitize(share.displayName)).append("\"\r\n")
                .append("Connection: close\r\n")
            if (partial) {
                builder.append("Content-Range: bytes ").append(start).append('-').append(end)
                    .append('/').append(size).append("\r\n")
            }
            if (size >= 0 && end >= start) {
                builder.append("Content-Length: ").append(end - start + 1).append("\r\n")
            }
            builder.append("\r\n")
            write(builder.toString().toByteArray(Charsets.ISO_8859_1))
            stream.use { input ->
                if (start > 0) {
                    var skipped = 0L
                    while (skipped < start) {
                        val n = input.skip(start - skipped)
                        if (n <= 0) break
                        skipped += n
                    }
                }
                var remaining = end - start + 1
                val buffer = ByteArray(64 * 1024)
                while (remaining > 0) {
                    val read = input.read(buffer, 0, remaining.toInt().coerceAtMost(buffer.size))
                    if (read <= 0) break
                    write(buffer, 0, read)
                    remaining -= read
                }
            }
            flush()
        }
    }

    private fun resolveRange(header: String?, size: Long): Triple<Long, Long, Boolean> {
        if (header.isNullOrBlank() || size <= 0) return Triple(0L, size - 1, false)
        val match = Regex("bytes=(\\d*)-(\\d*)").find(header.trim()) ?: return invalidRange(size)
        val (rawStart, rawEnd) = match.destructured
        val start: Long
        val end: Long
        when {
            rawStart.isEmpty() && rawEnd.isEmpty() -> return Triple(0L, size - 1, false)
            rawStart.isEmpty() -> {
                // suffix range: last N bytes
                val suffix = rawEnd.toLongOrNull() ?: return invalidRange(size)
                start = (size - suffix).coerceAtLeast(0L)
                end = size - 1
            }
            else -> {
                start = rawStart.toLongOrNull() ?: return invalidRange(size)
                end = rawEnd.toLongOrNull()?.coerceAtMost(size - 1) ?: (size - 1)
            }
        }
        if (start > end || start >= size) return invalidRange(size)
        return Triple(start, end, true)
    }

    private fun invalidRange(size: Long) = Triple(-1L, -1L, true)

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
