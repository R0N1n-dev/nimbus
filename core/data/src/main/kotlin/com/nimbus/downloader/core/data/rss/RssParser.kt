package com.nimbus.downloader.core.data.rss

import java.io.ByteArrayInputStream
import javax.xml.parsers.DocumentBuilderFactory

class RssParser {

    data class FeedItem(
        val title: String,
        val url: String,
        val publishedAt: Long? = null,
        val sizeBytes: Long? = null,
    )

    data class Feed(val title: String?, val items: List<FeedItem>)

    fun parse(bytes: ByteArray): Feed {
        val document = runCatching {
            DocumentBuilderFactory.newInstance().run {
                isNamespaceAware = false
                newDocumentBuilder().parse(ByteArrayInputStream(bytes))
            }
        }.getOrNull() ?: return Feed(null, emptyList())
        val root = document.documentElement ?: return Feed(null, emptyList())
        return when (root.tagName.lowercase()) {
            "rss", "rdf:rdf" -> parseRss(root)
            "feed" -> parseAtom(root)
            else -> Feed(null, emptyList())
        }
    }

    private fun parseRss(root: org.w3c.dom.Element): Feed {
        val channel = children(root, "channel").firstOrNull() ?: root
        val title = children(channel, "title").firstOrNull()?.textContent?.trim()
        val items = children(channel, "item").mapNotNull { node ->
            val itemTitle = children(node, "title").firstOrNull()?.textContent?.trim().orEmpty()
            val enclosure = children(node, "enclosure").firstOrNull()
            val link = children(node, "link").firstOrNull()?.textContent?.trim()
            val guid = children(node, "guid").firstOrNull()?.textContent?.trim()
            val url = enclosure?.getAttribute("url")?.takeIf { it.isNotBlank() }
                ?: link?.takeIf { it.isNotBlank() }
                ?: guid?.takeIf { it.startsWith("http") }
                ?: return@mapNotNull null
            FeedItem(
                title = itemTitle.ifEmpty { url.substringAfterLast('/') },
                url = url,
                publishedAt = children(node, "pubDate").firstOrNull()?.textContent?.trim()?.let(::parseDate),
                sizeBytes = enclosure?.getAttribute("length")?.toLongOrNull(),
            )
        }
        return Feed(title, items)
    }

    private fun parseAtom(root: org.w3c.dom.Element): Feed {
        val title = children(root, "title").firstOrNull()?.textContent?.trim()
        val items = children(root, "entry").mapNotNull { node ->
            val itemTitle = children(node, "title").firstOrNull()?.textContent?.trim().orEmpty()
            val links = children(node, "link")
            val url = links.firstOrNull { it.getAttribute("rel") == "enclosure" }?.getAttribute("href")
                ?: links.firstOrNull { it.getAttribute("rel").isEmpty() || it.getAttribute("rel") == "alternate" }
                    ?.getAttribute("href")
                ?: links.firstOrNull()?.getAttribute("href")
                ?: return@mapNotNull null
            if (url.isBlank()) return@mapNotNull null
            FeedItem(
                title = itemTitle.ifEmpty { url.substringAfterLast('/') },
                url = url,
                publishedAt = (children(node, "published").firstOrNull() ?: children(node, "updated").firstOrNull())
                    ?.textContent?.trim()?.let(::parseDate),
                sizeBytes = links.firstOrNull { it.getAttribute("rel") == "enclosure" }
                    ?.getAttribute("length")?.toLongOrNull(),
            )
        }
        return Feed(title, items)
    }

    private fun children(node: org.w3c.dom.Node, tag: String): List<org.w3c.dom.Element> {
        val result = mutableListOf<org.w3c.dom.Element>()
        for (index in 0 until node.childNodes.length) {
            val child = node.childNodes.item(index)
            if (child is org.w3c.dom.Element &&
                (child.tagName.equals(tag, ignoreCase = true) ||
                    child.tagName.substringAfter(':').equals(tag, ignoreCase = true))
            ) {
                result += child
            }
        }
        return result
    }

    private fun parseDate(raw: String): Long? = runCatching {
        val formats = listOf(
            "EEE, dd MMM yyyy HH:mm:ss Z",
            "yyyy-MM-dd'T'HH:mm:ssZ",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
        )
        formats.firstNotNullOfOrNull { pattern ->
            runCatching {
                val format = java.text.SimpleDateFormat(pattern, java.util.Locale.US)
                format.isLenient = true
                format.timeZone = java.util.TimeZone.getTimeZone("UTC")
                if (pattern.endsWith("'Z'")) {
                    format.parse(raw.replaceFirst("(\\d\\d)$".toRegex(), ":$1"))?.time
                        ?: format.parse("${raw.dropLast(1)}+0000")?.time
                } else {
                    format.parse(raw)?.time
                }
            }.getOrNull()
        }
    }.getOrNull()
}
