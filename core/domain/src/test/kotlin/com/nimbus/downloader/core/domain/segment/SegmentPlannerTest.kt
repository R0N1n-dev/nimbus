package com.nimbus.downloader.core.domain.segment

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SegmentPlannerTest {

    @Test
    fun `plan covers entire file exactly once`() {
        val total = 10_000_000L
        val ranges = SegmentPlanner.plan(total, 16)
        assertEquals(total, SegmentPlanner.totalBytes(ranges))
        assertEquals(16, ranges.size)
    }

    @Test
    fun `plan with fewer bytes than splits degrades to single range`() {
        val ranges = SegmentPlanner.plan(4_096L, 64)
        assertEquals(1, ranges.size)
        assertEquals(4_096L, SegmentPlanner.totalBytes(ranges))
    }

    @Test
    fun `plan is contiguous and ordered`() {
        val ranges = SegmentPlanner.plan(1_000_003L, 7)
        var expected = 0L
        for (range in ranges) {
            assertEquals(expected, range.start)
            expected = range.endInclusive + 1
        }
        assertEquals(1_000_003L, expected)
    }

    @Test
    fun `rebalance splits largest ranges until target reached`() {
        val ranges = listOf(ByteRange(0, 10_000_000L - 1))
        val rebalanced = SegmentPlanner.rebalance(ranges, 8)
        assertTrue(rebalanced.size >= 2)
        assertEquals(10_000_000L, SegmentPlanner.totalBytes(rebalanced))
    }

    @Test
    fun `rebalance respects minimum split size`() {
        val ranges = listOf(ByteRange(0, SegmentPlanner.MIN_SPLIT_BYTES))
        val rebalanced = SegmentPlanner.rebalance(ranges, 64)
        assertEquals(1, rebalanced.size)
    }

    @Test
    fun `zero byte file plans empty range`() {
        val ranges = SegmentPlanner.plan(0L, 4)
        assertEquals(1, ranges.size)
        assertEquals(0L, ranges[0].length)
    }
}
