package com.nimbus.downloader.core.data.rss

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RssParserTest {

    private val parser = RssParser()

    @Test
    fun `parses rss2 feed with enclosures`() {
        val xml = """
            <?xml version="1.0"?>
            <rss version="2.0"><channel>
                <title>Nimbus Weekly</title>
                <item>
                    <title>Episode 12: Segmented downloads</title>
                    <enclosure url="https://example.com/ep12.mp3" length="10485760" type="audio/mpeg"/>
                    <pubDate>Tue, 01 Dec 2026 09:30:00 GMT</pubDate>
                </item>
                <item>
                    <title>Episode 11 shownotes</title>
                    <link>https://example.com/ep11.html</link>
                </item>
            </channel></rss>
        """.trimIndent().toByteArray()

        val feed = parser.parse(xml)
        assertEquals("Nimbus Weekly", feed.title)
        assertEquals(2, feed.items.size)
        val first = feed.items[0]
        assertEquals("Episode 12: Segmented downloads", first.title)
        assertEquals("https://example.com/ep12.mp3", first.url)
        assertEquals(10485760L, first.sizeBytes)
        assertTrue(first.publishedAt != null && first.publishedAt > 0)
        assertEquals("https://example.com/ep11.html", feed.items[1].url)
        assertNull(feed.items[1].sizeBytes)
    }

    @Test
    fun `parses atom feed with enclosure and alternate links`() {
        val xml = """
            <feed xmlns="http://www.w3.org/2005/Atom">
                <title>Pastel Cast</title>
                <entry>
                    <title>Cloud release</title>
                    <link rel="enclosure" href="https://example.com/cloud.zip" length="512"/>
                    <published>2026-11-20T10:00:00Z</published>
                </entry>
                <entry>
                    <title>Notes only</title>
                    <link href="https://example.com/notes"/>
                </entry>
            </feed>
        """.trimIndent().toByteArray()

        val feed = parser.parse(xml)
        assertEquals("Pastel Cast", feed.title)
        assertEquals(2, feed.items.size)
        assertEquals("https://example.com/cloud.zip", feed.items[0].url)
        assertEquals(512L, feed.items[0].sizeBytes)
        assertEquals("https://example.com/notes", feed.items[1].url)
    }

    @Test
    fun `tolerates garbage input`() {
        val feed = parser.parse("this is not xml".toByteArray())
        assertNull(feed.title)
        assertTrue(feed.items.isEmpty())
    }
}
