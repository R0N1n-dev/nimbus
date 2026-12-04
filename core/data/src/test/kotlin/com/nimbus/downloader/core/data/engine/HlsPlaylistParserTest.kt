package com.nimbus.downloader.core.data.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HlsPlaylistParserTest {

    @Test
    fun `parses master playlist and picks variants`() {
        val playlist = HlsPlaylistParser.parse(
            """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=1280000,RESOLUTION=640x360
            360p/index.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=4128000,RESOLUTION=1920x1080
            https://cdn.example.com/1080p/index.m3u8
            """.trimIndent(),
            "https://cdn.example.com/video/master.m3u8",
        )
        assertTrue(playlist.isMaster)
        assertEquals(2, playlist.variants.size)
        assertEquals("https://cdn.example.com/video/360p/index.m3u8", playlist.variants[0].url)
        assertEquals(4128000L, playlist.variants[1].bandwidthBps)
        assertTrue(playlist.segments.isEmpty())
    }

    @Test
    fun `parses media playlist with extinf segments`() {
        val playlist = HlsPlaylistParser.parse(
            """
            #EXTM3U
            #EXT-X-TARGETDURATION:6
            #EXTINF:5.5,
            seg-0.ts
            #EXTINF:4.2,
            /absolute/seg-1.ts
            #EXTINF:3.0,
            https://other.example.com/seg-2.ts
            """.trimIndent(),
            "https://cdn.example.com/video/index.m3u8",
        )
        assertEquals(3, playlist.segments.size)
        assertEquals("https://cdn.example.com/video/seg-0.ts", playlist.segments[0].url)
        assertEquals("https://cdn.example.com/absolute/seg-1.ts", playlist.segments[1].url)
        assertEquals("https://other.example.com/seg-2.ts", playlist.segments[2].url)
        assertEquals(5.5, playlist.segments[0].durationSeconds, 0.001)
        assertEquals(6.0, playlist.targetDurationSeconds!!, 0.001)
        assertNull(playlist.initSegmentUrl)
    }

    @Test
    fun `parses fmp4 playlist with init map and byteranges`() {
        val playlist = HlsPlaylistParser.parse(
            """
            #EXTM3U
            #EXT-X-MAP:URI="init.mp4"
            #EXTINF:4.0,
            #EXT-X-BYTERANGE:1000@0
            seg.mp4
            #EXTINF:4.0,
            #EXT-X-BYTERANGE:1500
            seg.mp4
            """.trimIndent(),
            "https://cdn.example.com/dash/index.m3u8",
        )
        assertEquals("https://cdn.example.com/dash/init.mp4", playlist.initSegmentUrl)
        assertEquals(2, playlist.segments.size)
        assertEquals(0L, playlist.segments[0].byteOffset)
        assertEquals(1000L, playlist.segments[0].byteLength)
        assertEquals(1000L, playlist.segments[1].byteOffset)
        assertEquals(1500L, playlist.segments[1].byteLength)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects non playlist content`() {
        HlsPlaylistParser.parse("<html>not a stream</html>", "https://example.com/video")
    }
}
