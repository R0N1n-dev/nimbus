package com.nimbus.downloader.core.domain.usecase

import com.nimbus.downloader.core.domain.link.LinkParser
import com.nimbus.downloader.core.domain.link.ParsedLink
import com.nimbus.downloader.core.domain.link.UrlNormalizer
import com.nimbus.downloader.core.domain.model.DownloadType
import com.nimbus.downloader.core.domain.model.TaskStatus
import com.nimbus.downloader.core.domain.repository.DownloadRepository
import com.nimbus.downloader.core.domain.repository.NewDownload
import com.nimbus.downloader.core.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.first

class ParseLinkUseCase {
    operator fun invoke(input: String): ParsedLink = LinkParser.parse(input)
}

class AddDownloadUseCase(
    private val repository: DownloadRepository,
    private val settings: SettingsRepository,
) {
    suspend operator fun invoke(input: String, checksumHex: String? = null): Result<Long> {
        val parsed = LinkParser.parse(input)
        if (parsed is ParsedLink.Unknown) {
            return Result.failure(IllegalArgumentException("No downloadable link detected"))
        }
        val url = (parsed as? ParsedLink.MagnetLink)?.uri ?: urlOf(parsed)
        val existing = repository.observeAll().first()
            .firstOrNull { it.status != TaskStatus.FAILED && UrlNormalizer.normalize(it.url) == UrlNormalizer.normalize(url) }
        if (existing != null) {
            return Result.failure(DuplicateDownloadException(existing.id))
        }
        val snapshot = settings.current()
        val type = LinkParser.detectType(parsed)
        val connections = when (type) {
            DownloadType.TORRENT -> 1
            else -> snapshot.perProtocolLimits[type] ?: snapshot.defaultConnections
        }
        val constraint = if (type == DownloadType.TORRENT && snapshot.torrentWifiOnly) {
            com.nimbus.downloader.core.domain.model.NetworkConstraint.WIFI_ONLY
        } else {
            com.nimbus.downloader.core.domain.model.NetworkConstraint.ANY
        }
        val title = when (parsed) {
            is ParsedLink.VideoLink -> parsed.host
            is ParsedLink.DirectLink ->
                parsed.guessedFileName
                    ?: parsed.url.substringAfter("//").substringBefore('/')
            is ParsedLink.MagnetLink -> parsed.displayName ?: parsed.infoHash ?: "Torrent"
            is ParsedLink.TorrentFileLink -> "Torrent file"
            is ParsedLink.Unknown -> "Download"
        }
        val id = repository.add(
            NewDownload(
                url = (parsed as? ParsedLink.MagnetLink)?.uri ?: urlOf(parsed),
                title = title,
                type = type,
                fileName = (parsed as? ParsedLink.DirectLink)?.guessedFileName,
                connections = connections,
                constraint = constraint,
                sequential = snapshot.sequentialByDefault && type == DownloadType.TORRENT,
            ),
        )
        return Result.success(id)
    }

    private fun urlOf(link: ParsedLink): String = when (link) {
        is ParsedLink.VideoLink -> link.url
        is ParsedLink.DirectLink -> link.url
        is ParsedLink.TorrentFileLink -> link.url
        is ParsedLink.MagnetLink -> link.uri
        is ParsedLink.Unknown -> link.raw
    }
}
