package com.nimbus.downloader.core.domain.link

import com.nimbus.downloader.core.domain.model.DownloadType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkParserTest {

    @Test
    fun `magnet link parses hash name and trackers`() {
        val link = LinkParser.parse(
            "magnet:?xt=urn:btih:0123456789abcdef0123456789abcdef01234567" +
                "&dn=Big+Buck+Bunny&tr=udp%3A%2F%2Ftracker.example.org%3A1337%2Fannounce",
        )
        assertTrue(link is ParsedLink.MagnetLink)
        val magnet = link as ParsedLink.MagnetLink
        assertEquals("0123456789abcdef0123456789abcdef01234567", magnet.infoHash)
        assertEquals("Big Buck Bunny", magnet.displayName)
        assertEquals(listOf("udp://tracker.example.org:1337/announce"), magnet.trackers)
        assertEquals(DownloadType.TORRENT, LinkParser.detectType(link))
    }

    @Test
    fun `youtube url classified as video`() {
        val link = LinkParser.parse("Check this out https://www.youtube.com/watch?v=abc123")
        assertTrue(link is ParsedLink.VideoLink)
        assertEquals(DownloadType.VIDEO, LinkParser.detectType(link))
    }

    @Test
    fun `short youtube host is detected`() {
        val link = LinkParser.parse("https://youtu.be/abc123?t=42")
        assertTrue(link is ParsedLink.VideoLink)
    }

    @Test
    fun `torrent file url classified as torrent`() {
        val link = LinkParser.parse("https://example.org/files/linux-distro.iso.torrent")
        assertTrue(link is ParsedLink.TorrentFileLink)
        assertEquals(DownloadType.TORRENT, LinkParser.detectType(link))
    }

    @Test
    fun `direct archive link classified as file with filename`() {
        val link = LinkParser.parse("https://mirror.example.org/pub/ubuntu-24.04.iso")
        assertTrue(link is ParsedLink.DirectLink)
        assertEquals("ubuntu-24.04.iso", (link as ParsedLink.DirectLink).guessedFileName)
        assertEquals(DownloadType.FILE, LinkParser.detectType(link))
    }

    @Test
    fun `share text with caption extracts url`() {
        val link = LinkParser.parse("Look at this!!  https://mirror.example.org/pub/big.zip  amazing")
        assertTrue(link is ParsedLink.DirectLink)
        assertEquals("https://mirror.example.org/pub/big.zip", (link as ParsedLink.DirectLink).url)
    }

    @Test
    fun `unknown text falls back`() {
        val link = LinkParser.parse("just some words")
        assertTrue(link is ParsedLink.Unknown)
    }

    @Test
    fun `cloud host classified as direct even without extension`() {
        val link = LinkParser.parse("https://drive.google.com/file/d/1a2b3c/view")
        assertTrue(link is ParsedLink.DirectLink)
        assertNotNull((link as ParsedLink.DirectLink).url)
    }
}
