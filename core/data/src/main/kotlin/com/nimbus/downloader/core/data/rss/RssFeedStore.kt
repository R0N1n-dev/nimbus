package com.nimbus.downloader.core.data.rss

import java.io.File

class RssFeedStore(
    private val file: File,
) {
    data class RssFeed(
        val url: String,
        val title: String? = null,
        val autoQueue: Boolean = false,
        val titleRegex: String? = null,
        val maxEpisodes: Int? = null,
        val newerThanDays: Int? = null,
    )

    @Synchronized
    fun feeds(): List<RssFeed> = readAll()

    @Synchronized
    fun add(url: String, title: String? = null): Boolean {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return false
        val existing = readAll()
        if (existing.any { it.url == trimmed }) return false
        writeAll(existing + RssFeed(trimmed, title?.clean()))
        return true
    }

    @Synchronized
    fun remove(url: String) {
        writeAll(readAll().filterNot { it.url == url })
    }

    @Synchronized
    fun setAutoQueue(url: String, enabled: Boolean) {
        writeAll(
            readAll().map { feed ->
                if (feed.url == url) feed.copy(autoQueue = enabled) else feed
            },
        )
    }

    @Synchronized
    fun rename(url: String, title: String) {
        writeAll(
            readAll().map { feed ->
                if (feed.url == url) feed.copy(title = title.clean()) else feed
            },
        )
    }

    @Synchronized
    fun setRules(url: String, titleRegex: String?, maxEpisodes: Int?, newerThanDays: Int?) {
        writeAll(
            readAll().map { feed ->
                if (feed.url == url) {
                    feed.copy(
                        titleRegex = titleRegex?.clean()?.takeIf { it.isNotEmpty() },
                        maxEpisodes = maxEpisodes?.takeIf { it > 0 },
                        newerThanDays = newerThanDays?.takeIf { it > 0 },
                    )
                } else {
                    feed
                }
            },
        )
    }

    private fun readAll(): List<RssFeed> {
        if (!file.exists()) return emptyList()
        return file.readLines()
            .filter { it.isNotBlank() }
            .mapNotNull { line ->
                val parts = line.split('\t')
                val url = parts.getOrNull(0)?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                RssFeed(
                    url = url,
                    title = parts.getOrNull(1)?.takeIf { it.isNotEmpty() },
                    autoQueue = parts.getOrNull(2) == "1",
                    titleRegex = parts.getOrNull(3)?.takeIf { it.isNotEmpty() },
                    maxEpisodes = parts.getOrNull(4)?.toIntOrNull()?.takeIf { it > 0 },
                    newerThanDays = parts.getOrNull(5)?.toIntOrNull()?.takeIf { it > 0 },
                )
            }
    }

    private fun writeAll(feeds: List<RssFeed>) {
        file.parentFile?.mkdirs()
        file.writeText(
            feeds.joinToString("\n") { feed ->
                listOf(
                    feed.url,
                    feed.title.orEmpty(),
                    if (feed.autoQueue) "1" else "0",
                    feed.titleRegex.orEmpty(),
                    feed.maxEpisodes?.toString().orEmpty(),
                    feed.newerThanDays?.toString().orEmpty(),
                ).joinToString("\t")
            } + if (feeds.isEmpty()) "" else "\n",
        )
    }

    private fun String.clean(): String = replace('\t', ' ').replace('\n', ' ').trim()
}
