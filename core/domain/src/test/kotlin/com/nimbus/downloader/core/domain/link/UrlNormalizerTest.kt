package com.nimbus.downloader.core.domain.link

import org.junit.Assert.assertEquals
import org.junit.Test

class UrlNormalizerTest {

    @Test
    fun `lowercases scheme and host and strips www`() {
        assertEquals(
            "https://youtube.com/watch?v=abc",
            UrlNormalizer.normalize("HTTPS://WWW.YouTube.com/watch?v=abc"),
        )
    }

    @Test
    fun `strips tracking params and keeps others`() {
        assertEquals(
            "https://example.com/page?keep=1&id=7",
            UrlNormalizer.normalize("https://example.com/page?utm_source=x&keep=1&fbclid=y&id=7"),
        )
    }

    @Test
    fun `strips fragment and trailing slash`() {
        assertEquals(
            "https://example.com/video",
            UrlNormalizer.normalize("https://example.com/video/#comment-1"),
        )
        assertEquals(
            "https://example.com/video",
            UrlNormalizer.normalize("https://example.com/video/"),
        )
    }

    @Test
    fun `normalizes magnet links to bare infohash`() {
        assertEquals(
            "magnet:0123456789abcdef",
            UrlNormalizer.normalize("magnet:?xt=urn:btih:0123456789ABCDEF&dn=Some+Name&tr=http://tracker"),
        )
    }

    @Test
    fun `equivalent urls normalize identically`() {
        val a = UrlNormalizer.normalize("https://www.youtube.com/watch?v=abc&feature=related")
        val b = UrlNormalizer.normalize("https://youtube.com/watch?v=abc")
        assertEquals(a, b)
    }
}
