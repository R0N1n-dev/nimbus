package com.nimbus.downloader.core.data.ytdlp

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

class EngineUpdateChecker constructor(
    private val client: OkHttpClient,
    private val ytDlpInstaller: YtDlpInstaller,
    private val ffmpegInstaller: FfmpegInstaller,
) {

    data class Status(
        val installedTag: String?,
        val latestTag: String?,
        val updateAvailable: Boolean,
        val note: String,
    )

    suspend fun checkYtDlp(): Status = withContext(Dispatchers.IO) {
        val installed = ytDlpInstaller.installedTag() ?: YtDlpRelease.TAG
        val latest = runCatching {
            fetchLatestTag("https://api.github.com/repos/yt-dlp/yt-dlp/releases/latest")
        }.getOrNull()
        Status(
            installedTag = installed,
            latestTag = latest,
            updateAvailable = latest != null && latest != installed,
            note = when {
                latest == null -> "Could not reach GitHub to check versions"
                latest == installed -> "yt-dlp is up to date ($installed)"
                else -> "yt-dlp $latest available (installed: $installed)"
            },
        )
    }

    suspend fun checkFfmpeg(): Status {
        val installed = ffmpegInstaller.installedBinary() != null
        return Status(
            installedTag = null,
            latestTag = null,
            updateAvailable = false,
            note = if (installed) {
                "ffmpeg uses rolling builds \u2014 reinstall any time to grab the newest one"
            } else {
                "ffmpeg is not installed"
            },
        )
    }

    private fun fetchLatestTag(url: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("GitHub API HTTP ${response.code}")
            val body = response.body?.string() ?: error("Empty response")
            return Regex("\"tag_name\"\\s*:\\s*\"([^\"]+)\"").find(body)?.groupValues?.get(1)
        }
    }
}
