package com.nimbus.downloader.core.data.ytdlp

object FfmpegRelease {
    const val RELEASE = "latest"
    const val FOLDER = "ffmpeg-master-latest-linux64-gpl"

    fun assetFor(abis: List<String>): String = when {
        abis.any { it.startsWith("arm64") } -> "ffmpeg-master-latest-linuxarm64-gpl.tar.xz"
        else -> "ffmpeg-master-latest-linux64-gpl.tar.xz"
    }

    fun assetUrl(asset: String): String =
        "https://github.com/yt-dlp/FFmpeg-Builds/releases/download/$RELEASE/$asset"

    fun binaryPathInArchive(asset: String): String =
        asset.removeSuffix(".tar.xz") + "/bin/ffmpeg"
}
