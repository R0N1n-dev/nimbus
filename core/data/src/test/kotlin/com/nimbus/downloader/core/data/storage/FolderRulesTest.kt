package com.nimbus.downloader.core.data.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class FolderRulesTest {

    @Test
    fun `type only pattern`() {
        val path = FolderRules.build("{type}", "VIDEO", "example.com", 0L)
        assertEquals("video", path)
    }

    @Test
    fun `tokens combine into nested path`() {
        val path = FolderRules.build("{type}/{site}/{date}", "file", "www.example.com", 0L)
        assertEquals("file/example.com/1970-01-01", path)
    }

    @Test
    fun `missing site host drops the segment`() {
        val path = FolderRules.build("TV Shows/{site}", "video", null, 0L)
        assertEquals("TV Shows", path)
    }

    @Test
    fun `traversal and separators are neutralized`() {
        val path = FolderRules.build("../{site}", "video", "..\\evil.com", 0L)
        val segments = path.orEmpty().split("/")
        segments.forEach { segment ->
            assertFalse(segment.contains(".."))
            assertFalse(segment.contains("\\"))
        }
    }

    @Test
    fun `more than three levels are dropped`() {
        val path = FolderRules.build("a/b/c/d/e", "video", null, 0L)
        assertEquals("a/b/c", path)
    }

    @Test
    fun `blank pattern yields null`() {
        assertNull(FolderRules.build("  ", "video", null, 0L))
    }

    @Test
    fun `all-token pattern with no site yields null`() {
        assertNull(FolderRules.build("{site}", "video", null, 0L))
    }

    @Test
    fun `long segments are truncated`() {
        val longName = "x".repeat(100)
        val path = FolderRules.build(longName, "video", null, 0L)
        assertEquals(40, path?.length)
    }
}
