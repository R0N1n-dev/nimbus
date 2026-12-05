package com.nimbus.downloader.core.data.ytdlp

object YtDlpRelease {
    const val TAG = "2026.11.23"
    const val CHECKSUMS_FILE = "SHA2-256SUMS"

    fun assetFor(abis: List<String>, tag: String = TAG): String = when {
        abis.any { it.startsWith("arm64") } -> "yt-dlp_linux_aarch64"
        abis.any { it.startsWith("armeabi") || it.startsWith("armv7") } -> "yt-dlp_linux_armv7l.zip"
        abis.any { it.startsWith("x86_64") } -> "yt-dlp_linux"
        else -> "yt-dlp_linux_aarch64"
    }

    fun assetUrl(asset: String, tag: String = TAG): String =
        "https://github.com/yt-dlp/yt-dlp/releases/download/$tag/$asset"

    fun checksumsUrl(tag: String = TAG): String =
        "https://github.com/yt-dlp/yt-dlp/releases/download/$tag/$CHECKSUMS_FILE"

    fun expectedChecksum(checksums: String, asset: String): String? =
        checksums.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { line ->
                val parts = line.split(Regex("\\s+"), limit = 2)
                parts.first().lowercase() to (parts.getOrNull(1)?.trim()?.removePrefix("*") ?: "")
            }
            .firstOrNull { it.second == asset }
            ?.first

    fun isAbiSupported(abis: List<String>): Boolean =
        abis.any { it.startsWith("arm64") || it.startsWith("armeabi") || it.startsWith("x86_64") }
}
