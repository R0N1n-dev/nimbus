package com.nimbus.downloader.core.data.rss

import java.io.File

class RssFeedStore(
    private val file: File,
) {
    data class RssFeed(
        val url: String,
        val title: String? = null,
        val autoQueue: Boolean = false,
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
                ).joinToString("\t")
            } + if (feeds.isEmpty()) "" else "\n",
        )
    }

    private fun String.clean(): String = replace('\t', ' ').replace('\n', ' ').trim()
}
