package com.nimbus.downloader.core.data.target

import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class WebDavConfig(
    val baseUrl: String,
    val username: String? = null,
    val password: String? = null,
    val remoteDir: String? = null,
)

interface DownloadTarget {
    suspend fun upload(file: File, remoteName: String, categoryFolder: String? = null): Result<Unit>
    suspend fun test(): Result<Unit>
}

class WebDavTarget constructor(
    private val client: OkHttpClient,
    private val configProvider: suspend () -> WebDavConfig?,
) : DownloadTarget {

    override suspend fun upload(file: File, remoteName: String, categoryFolder: String?): Result<Unit> =
        withContext(Dispatchers.IO) {
            val config = configProvider() ?: return@withContext Result.success(Unit)
            runCatching {
                val basePath = ensureDirectories(config, categoryFolder)
                val stampedName = timestampedName(remoteName)
                val name = URLEncoder.encode(stampedName, Charsets.UTF_8.name())
                    .replace("+", "%20")
                val putUrl = joinPath(config.baseUrl, "$basePath/$name")
            val request = buildRequest(config)
                .url(putUrl)
                .put(file.asRequestBody("application/octet-stream".toMediaTypeOrNull()))
                .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IllegalStateException("Upload rejected (HTTP ${response.code})")
                    }
                }
            }
        }

    private fun timestampedName(remoteName: String): String {
        val stamp = java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
            .withZone(java.time.ZoneOffset.UTC)
            .format(java.time.Instant.now())
        val dot = remoteName.lastIndexOf('.')
        return if (dot > 0) {
            "${remoteName.substring(0, dot)}-$stamp${remoteName.substring(dot)}"
        } else {
            "$remoteName-$stamp"
        }
    }

    override suspend fun test(): Result<Unit> = withContext(Dispatchers.IO) {
        val config = configProvider() ?: return@withContext Result.failure(
            IllegalStateException("No server configured"),
        )
        runCatching {
            ensureDirectories(config)
            Unit
        }
    }

    private fun ensureDirectories(config: WebDavConfig, categoryFolder: String? = null): String {
        val dirPath = (config.remoteDir.orEmpty().split('/', '\\') + listOfNotNull(categoryFolder?.trim()?.takeIf { it.isNotEmpty() }))
            .map { it.trim() }
            .filter { it.isNotEmpty() && it != "." && it != ".." }
        val encoded = dirPath.joinToString("/") { segment ->
            URLEncoder.encode(segment, Charsets.UTF_8.name()).replace("+", "%20")
        }
        if (encoded.isNotEmpty()) {
            var accumulated = ""
            dirPath.forEach { segment ->
                accumulated += "/" + URLEncoder.encode(segment, Charsets.UTF_8.name()).replace("+", "%20")
                val request = buildRequest(config)
                    .url(joinPath(config.baseUrl, accumulated))
                    .method("MKCOL", null)
                    .build()
                client.newCall(request).execute().use { response ->
                    if (response.code == 401 || response.code == 403) {
                        throw IllegalStateException("Server rejected credentials (HTTP ${response.code})")
                    }
                }
            }
        }
        return if (encoded.isEmpty()) "" else "/$encoded"
    }

    private fun buildRequest(config: WebDavConfig): Request.Builder {
        val builder = Request.Builder()
        if (!config.username.isNullOrBlank()) {
            val credentials = okhttp3.Credentials.basic(
                config.username,
                config.password.orEmpty(),
                Charsets.UTF_8,
            )
            builder.header("Authorization", credentials)
        }
        return builder
    }

    private fun joinPath(baseUrl: String, path: String): String {
        val base = baseUrl.trimEnd('/')
        val cleanedPath = path.trimEnd('/')
        return if (cleanedPath.isEmpty()) base else "$base$cleanedPath"
    }
}
