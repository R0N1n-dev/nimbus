package com.nimbus.downloader.core.data.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MpdParserTest {

    @Test
    fun `parses segment list with video and audio adaptations`() {
        val xml = """
            <MPD mediaPresentationDuration="PT10S">
              <Period>
                <AdaptationSet contentType="video">
                  <Representation id="v1" bandwidth="1500000" width="1920" height="1080" mimeType="video/mp4">
                    <SegmentList duration="5" startNumber="1">
                      <Initialization sourceURL="init-v.mp4"/>
                      <SegmentURL media="v-seg-1.m4s"/>
                      <SegmentURL media="v-seg-2.m4s" mediaRange="100-599"/>
                    </SegmentList>
                  </Representation>
                </AdaptationSet>
                <AdaptationSet contentType="audio">
                  <Representation id="a1" bandwidth="128000" mimeType="audio/mp4">
                    <SegmentList duration="5">
                      <Initialization sourceURL="init-a.mp4"/>
                      <SegmentURL media="a-seg-1.m4s"/>
                      <SegmentURL media="a-seg-2.m4s"/>
                    </SegmentList>
                  </Representation>
                </AdaptationSet>
              </Period>
            </MPD>
        """.trimIndent()

        val manifest = MpdParser.parse(xml, "https://cdn.example.com/media/manifest.mpd")

        assertEquals(1, manifest.videoRepresentations.size)
        assertEquals(1, manifest.audioRepresentations.size)
        val video = manifest.videoRepresentations.single()
        assertEquals("v1", video.id)
        assertEquals(1080, video.height)
        assertEquals(3, video.segments.size)
        assertEquals("https://cdn.example.com/media/init-v.mp4", video.segments[0].url)
        assertEquals("https://cdn.example.com/media/v-seg-1.m4s", video.segments[1].url)
        assertEquals(100L, video.segments[2].byteOffset)
        assertEquals(500L, video.segments[2].byteLength)
        assertNull(video.segments[1].byteOffset)
        val audio = manifest.audioRepresentations.single()
        assertEquals("https://cdn.example.com/media/a-seg-2.m4s", audio.segments[2].url)
    }

    @Test
    fun `expands segment template numbers with start number and representation id`() {
        val xml = """
            <MPD mediaPresentationDuration="PT12S">
              <Period>
                <AdaptationSet mimeType="video/mp4">
                  <SegmentTemplate timescale="1" duration="4" startNumber="1"
                     initialization="&#36;RepresentationID&#36;/init.mp4"
                     media="&#36;RepresentationID&#36;/seg-&#36;Number%05d&#36;.m4s"/>
                  <Representation id="720p" bandwidth="2000000" height="720"/>
                  <Representation id="1080p" bandwidth="4000000" height="1080"/>
                </AdaptationSet>
              </Period>
            </MPD>
        """.trimIndent()

        val manifest = MpdParser.parse(xml, "https://cdn.example.com/dash/root.mpd")
        val best = manifest.videoRepresentations.maxByOrNull { rep -> rep.height ?: 0 }!!

        assertEquals(4, best.segments.size)
        assertEquals("https://cdn.example.com/dash/1080p/init.mp4", best.segments[0].url)
        assertEquals("https://cdn.example.com/dash/1080p/seg-00001.m4s", best.segments[1].url)
        assertEquals("https://cdn.example.com/dash/1080p/seg-00003.m4s", best.segments[3].url)
        assertEquals(1080, best.height)
    }

    @Test
    fun `expands segment timeline with time substitution`() {
        val xml = """
            <MPD>
              <Period duration="PT9S">
                <AdaptationSet mimeType="video/mp4">
                  <Representation id="v" bandwidth="1000000">
                    <SegmentTemplate timescale="1000" media="chunk-&#36;Time&#36;.m4s">
                      <SegmentTimeline>
                        <S t="0" d="4000" r="1"/>
                        <S t="8000" d="1000"/>
                      </SegmentTimeline>
                    </SegmentTemplate>
                  </Representation>
                </AdaptationSet>
              </Period>
            </MPD>
        """.trimIndent()

        val manifest = MpdParser.parse(xml, "https://cdn.example.com/live.mpd")
        val segments = manifest.videoRepresentations.single().segments

        assertEquals(
            listOf(
                "https://cdn.example.com/chunk-0.m4s",
                "https://cdn.example.com/chunk-4000.m4s",
                "https://cdn.example.com/chunk-8000.m4s",
            ),
            segments.map { it.url },
        )
    }

    @Test
    fun `resolves manifest level base url and escapes dollar`() {
        val xml = """
            <MPD>
              <BaseURL>videos/</BaseURL>
              <Period>
                <AdaptationSet mimeType="video/mp4">
                  <Representation id="v&#36;&#36;1" bandwidth="1">
                    <BaseURL>single.m4v</BaseURL>
                  </Representation>
                </AdaptationSet>
              </Period>
            </MPD>
        """.trimIndent()

        val manifest = MpdParser.parse(xml, "https://cdn.example.com/a/b/manifest.mpd")
        val rep = manifest.videoRepresentations.single()
        assertEquals("https://cdn.example.com/a/b/videos/single.m4v", rep.segments.single().url)
    }

    @Test
    fun `keeps absolute segment urls untouched`() {
        val xml = """
            <MPD>
              <Period>
                <AdaptationSet mimeType="video/mp4">
                  <Representation id="v" bandwidth="1">
                    <SegmentList>
                      <SegmentURL media="https://other-host.example.org/abs.m4s"/>
                    </SegmentList>
                  </Representation>
                </AdaptationSet>
              </Period>
            </MPD>
        """.trimIndent()

        val manifest = MpdParser.parse(xml, "https://cdn.example.com/m.mpd")
        assertTrue(manifest.videoRepresentations.single().segments.single().url.startsWith("https://other-host"))
        Unit
    }
}
