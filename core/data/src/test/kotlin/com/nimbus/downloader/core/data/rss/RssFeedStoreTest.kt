package com.nimbus.downloader.core.data.rss

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RssFeedStoreTest {

    private fun newStore(): RssFeedStore {
        val file = File.createTempFile("nimbus-feeds", ".txt")
        file.deleteOnExit()
        return RssFeedStore(file)
    }

    @Test
    fun `add list and remove feeds`() {
        val store = newStore()
        assertTrue(store.add("https://example.com/feed.xml", "Example\tWeekly"))
        assertEquals(1, store.feeds().size)
        assertEquals("Example Weekly", store.feeds()[0].title)
        assertFalse(store.feeds()[0].autoQueue)
        assertFalse(store.add("https://example.com/feed.xml"))
        store.remove("https://example.com/feed.xml")
        assertTrue(store.feeds().isEmpty())
    }

    @Test
    fun `persists auto queue flag across reloads`() {
        val file = File.createTempFile("nimbus-feeds", ".txt")
        file.deleteOnExit()
        val store = RssFeedStore(file)
        store.add("https://example.com/a.xml", "A")
        store.setAutoQueue("https://example.com/a.xml", true)
        val reloaded = RssFeedStore(file).feeds().single()
        assertEquals(RssFeedStore.RssFeed("https://example.com/a.xml", "A", true), reloaded)
    }
}
