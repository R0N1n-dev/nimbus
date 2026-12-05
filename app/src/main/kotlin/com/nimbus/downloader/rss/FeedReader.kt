package com.nimbus.downloader.rss

import com.nimbus.downloader.core.data.rss.RssFeedStore
import com.nimbus.downloader.core.data.rss.RssParser
import com.nimbus.downloader.core.domain.model.DownloadType
import com.nimbus.downloader.core.domain.repository.DownloadRepository
import com.nimbus.downloader.core.domain.repository.NewDownload
import com.nimbus.downloader.core.domain.repository.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

class FeedReader(
    private val store: RssFeedStore,
    private val parser: RssParser,
    private val client: OkHttpClient,
    private val repository: DownloadRepository,
    private val settings: SettingsRepository,
) {
    data class ScanResult(val feedsScanned: Int, val queued: Int, val failed: List<String>)

    suspend fun scan(autoQueueOnly: Boolean = true): ScanResult = withContext(Dispatchers.IO) {
        val knownUrls = repository.observeAll().first().mapTo(mutableSetOf()) { it.url }
        val snapshot = settings.current()
        var feedsScanned = 0
        var queued = 0
        val failed = mutableListOf<String>()
        store.feeds().forEach { feed ->
            if (autoQueueOnly && !feed.autoQueue) return@forEach
            val body = runCatching {
                client.newCall(Request.Builder().url(feed.url).build()).execute().use { response ->
                    if (!response.isSuccessful) error("HTTP ${response.code}")
                    response.body?.bytes() ?: error("Empty response")
                }
            }.getOrElse {
                failed += feed.title ?: feed.url
                return@forEach
            }
            val parsed = runCatching { parser.parse(body) }.getOrElse {
                failed += feed.title ?: feed.url
                return@forEach
            }
            feedsScanned += 1
            parsed.title?.let { title -> store.rename(feed.url, title) }
            val titleFilter = feed.titleRegex?.takeIf { it.isNotBlank() }
                ?.let { pattern -> runCatching { Regex(pattern, RegexOption.IGNORE_CASE) }.getOrNull() }
            val maxEpisodes = feed.maxEpisodes
            val cutoff = feed.newerThanDays?.takeIf { it > 0 }
                ?.let { days -> System.currentTimeMillis() - days * 86_400_000L }
            var queuedForFeed = 0
            parsed.items.forEach { item ->
                val publishedAt = item.publishedAt
                if (maxEpisodes != null && queuedForFeed >= maxEpisodes) return@forEach
                if (item.url in knownUrls) return@forEach
                if (titleFilter != null && item.title?.contains(titleFilter) != true) return@forEach
                if (cutoff != null && (publishedAt == null || publishedAt < cutoff)) return@forEach
                val id = runCatching {
                    repository.add(
                        NewDownload(
                            url = item.url,
                            title = item.title.ifEmpty { feed.title ?: feed.url },
                            type = DownloadType.FILE,
                            connections = snapshot.perProtocolLimits[DownloadType.FILE]
                                ?: snapshot.defaultConnections,
                        ),
                    )
                }.getOrNull()
                if (id != null) {
                    knownUrls += item.url
                    queued += 1
                    queuedForFeed += 1
                }
            }
        }
        ScanResult(feedsScanned, queued, failed)
    }

    suspend fun fetchTitle(url: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val body = client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                if (!response.isSuccessful) error("HTTP ${response.code}")
                response.body?.bytes() ?: error("Empty response")
            }
            parser.parse(body).title
        }.getOrNull()
    }
}
