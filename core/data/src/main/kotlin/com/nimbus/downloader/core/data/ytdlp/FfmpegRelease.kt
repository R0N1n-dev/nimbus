package com.nimbus.downloader.core.data.ytdlp

object FfmpegRelease {
    const val RELEASE = "latest"
    const val FOLDER = "ffmpeg-master-latest-linux64-gpl"
    const val CHECKSUMS_FILE = "checksums.sha256"

    fun assetFor(abis: List<String>): String = when {
        abis.any { it.startsWith("arm64") } -> "ffmpeg-master-latest-linuxarm64-gpl.tar.xz"
        else -> "ffmpeg-master-latest-linux64-gpl.tar.xz"
    }

    fun assetUrl(asset: String): String =
        "https://github.com/yt-dlp/FFmpeg-Builds/releases/download/$RELEASE/$asset"

    fun checksumsUrl(): String =
        "https://github.com/yt-dlp/FFmpeg-Builds/releases/download/$RELEASE/$CHECKSUMS_FILE"

    fun expectedChecksum(checksums: String, asset: String): String? =
        YtDlpRelease.expectedChecksum(checksums, asset)

    fun binaryPathInArchive(asset: String): String =
        asset.removeSuffix(".tar.xz") + "/bin/ffmpeg"
}
