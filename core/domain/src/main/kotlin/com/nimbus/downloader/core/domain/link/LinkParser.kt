package com.nimbus.downloader.core.domain.link

import java.net.URI
import java.util.Locale

sealed interface ParsedLink {
    val raw: String

    data class VideoLink(
        override val raw: String,
        val url: String,
        val host: String,
    ) : ParsedLink

    data class DirectLink(
        override val raw: String,
        val url: String,
        val guessedFileName: String?,
        val scheme: String,
    ) : ParsedLink

    data class MagnetLink(
        override val raw: String,
        val uri: String,
        val displayName: String?,
        val infoHash: String?,
        val trackers: List<String>,
    ) : ParsedLink

    data class TorrentFileLink(
        override val raw: String,
        val url: String,
    ) : ParsedLink

    data class Unknown(override val raw: String) : ParsedLink
}

object LinkParser {

    private val urlRegex = Regex(
        """(?:https?|ftp|magnet)://?[^\s<>"'​]+|(?:www\.)[^\s<>"']+""",
        RegexOption.IGNORE_CASE,
    )

    private val videoHosts = setOf(
        "youtube.com", "youtu.be", "m.youtube.com", "music.youtube.com",
        "tiktok.com", "vm.tiktok.com", "instagram.com",
        "twitter.com", "x.com", "mobile.twitter.com",
        "vimeo.com", "bilibili.com", "b23.tv",
        "facebook.com", "fb.watch", "dailymotion.com", "dai.ly",
        "reddit.com", "v.redd.it", "twitch.tv", "clips.twitch.tv",
        "soundcloud.com", "rutube.ru", "ok.ru", "vk.com", "vkvideo.ru",
        "nicovideo.jp", "youku.com", "iqiyi.com", "odysee.com",
        "bitchute.com", "rumble.com", "loom.com", "streamable.com",
    )

    private val directFileExtensions = setOf(
        "zip", "rar", "7z", "tar", "gz", "bz2", "xz", "iso", "img", "apk", "aab",
        "exe", "msi", "dmg", "deb", "rpm", "pdf", "epub", "mobi",
        "mp4", "mkv", "avi", "mov", "webm", "flv", "wmv", "ts", "m4v", "3gp",
        "mp3", "m4a", "flac", "wav", "ogg", "opus", "aac", "wma",
        "jpg", "jpeg", "png", "gif", "webp", "bmp", "svg", "heic", "avif",
        "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "md",
        "torrent", "rom", "bin", "dsk",
    )

    fun parse(input: String): ParsedLink {
        val candidate = input.trim()
            .trim('"', '\'', '<', '>', '`')
        if (candidate.isEmpty()) return ParsedLink.Unknown(input)

        if (candidate.startsWith("magnet:", ignoreCase = true)) {
            return parseMagnet(candidate)
        }

        val urlMatch = urlRegex.find(candidate)
        val rawUrl = (urlMatch?.value ?: candidate).let(::normalize)

        val uri = runCatching { URI(rawUrl) }.getOrNull()
        if (uri == null || uri.scheme.isNullOrBlank()) return ParsedLink.Unknown(input)

        val scheme = uri.scheme.lowercase(Locale.ROOT)
        val host = uri.host?.lowercase(Locale.ROOT)?.removePrefix("www.") ?: ""

        val path = uri.rawPath ?: uri.path ?: ""
        val lastSegment = path.substringAfterLast('/')
        if (lastSegment.substringAfterLast('.', "")
                .lowercase(Locale.ROOT) == "torrent"
        ) {
            return ParsedLink.TorrentFileLink(input, rawUrl)
        }

        if (host in videoHosts || "$host" in videoHosts) {
            return ParsedLink.VideoLink(input, rawUrl, host)
        }

        if (scheme in setOf("http", "https", "ftp", "ftps")) {
            val fileName = fileNameFromUri(uri)
            val hasKnownExtension = fileName
                ?.substringAfterLast('.', "")
                ?.lowercase(Locale.ROOT) in directFileExtensions
            val looksLikeContentHost = host in setOf(
                "drive.google.com", "docs.google.com",
                "mediafire.com", "mega.nz", "dropbox.com",
                "onedrive.live.com", "icloud.com",
            )
            return ParsedLink.DirectLink(
                raw = input,
                url = rawUrl,
                guessedFileName = fileName,
                scheme = scheme,
            ).takeIf { hasKnownExtension || looksLikeContentHost || urlMatch != null }
                ?: ParsedLink.Unknown(input)
        }

        return ParsedLink.Unknown(input)
    }

    fun detectType(link: ParsedLink): com.nimbus.downloader.core.domain.model.DownloadType = when (link) {
        is ParsedLink.VideoLink -> com.nimbus.downloader.core.domain.model.DownloadType.VIDEO
        is ParsedLink.MagnetLink, is ParsedLink.TorrentFileLink ->
            com.nimbus.downloader.core.domain.model.DownloadType.TORRENT
        is ParsedLink.DirectLink -> com.nimbus.downloader.core.domain.model.DownloadType.FILE
        is ParsedLink.Unknown -> com.nimbus.downloader.core.domain.model.DownloadType.FILE
    }

    fun extractFirstUrl(text: String): String? = urlRegex.find(text)?.value?.let(::normalize)

    private fun parseMagnet(candidate: String): ParsedLink.MagnetLink {
        val params = candidate.substringAfter("magnet:").trimStart('?').split('&')
        var hash: String? = null
        var name: String? = null
        val trackers = mutableListOf<String>()
        for (param in params) {
            val key = param.substringBefore('=').lowercase(Locale.ROOT)
            val value = runCatching {
                java.net.URLDecoder.decode(param.substringAfter('=', ""), "UTF-8")
            }.getOrDefault("")
            when (key) {
                "xt" -> hash = value.substringAfterLast("urn:btih:").takeIf { it.isNotBlank() }
                "dn" -> name = value.takeIf { it.isNotBlank() }
                "tr" -> if (value.isNotBlank()) trackers += value
            }
        }
        return ParsedLink.MagnetLink(candidate, candidate, name, hash, trackers)
    }

    private fun normalize(url: String): String = when {
        url.startsWith("www.", ignoreCase = true) -> "https://$url"
        else -> url
    }

    private fun fileNameFromUri(uri: URI): String? {
        val path = uri.path ?: return null
        val last = path.substringAfterLast('/').takeIf { it.isNotBlank() } ?: return null
        val decoded = runCatching { java.net.URLDecoder.decode(last, "UTF-8") }.getOrDefault(last)
        return decoded.takeIf { it.contains('.') }
    }
}
