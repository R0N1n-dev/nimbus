package com.nimbus.downloader.core.domain.retry

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExponentialBackoffTest {

    @Test
    fun `delay doubles per attempt`() {
        val backoff = ExponentialBackoff(baseDelayMs = 1_000, maxDelayMs = 1_000_000, jitterRatio = 0.0)
        assertEquals(1_000L, backoff.nextDelayMs(0))
        assertEquals(2_000L, backoff.nextDelayMs(1))
        assertEquals(4_000L, backoff.nextDelayMs(2))
        assertEquals(8_000L, backoff.nextDelayMs(3))
    }

    @Test
    fun `delay caps at maximum`() {
        val backoff = ExponentialBackoff(baseDelayMs = 60_000, maxDelayMs = 300_000, jitterRatio = 0.0)
        assertEquals(240_000L, backoff.nextDelayMs(2))
        assertEquals(300_000L, backoff.nextDelayMs(3))
        assertEquals(300_000L, backoff.nextDelayMs(5))
    }

    @Test
    fun `returns negative after max attempts`() {
        val backoff = ExponentialBackoff(maxAttempts = 3)
        assertEquals(-1L, backoff.nextDelayMs(3))
        assertEquals(-1L, backoff.nextDelayMs(99))
    }

    @Test
    fun `jitter stays within ratio`() {
        val backoff = ExponentialBackoff(
            baseDelayMs = 10_000,
            maxDelayMs = 10_000_000,
            jitterRatio = 0.5,
            random = Random(42),
        )
        repeat(50) {
            val delay = backoff.nextDelayMs(0)
            assertTrue("delay $delay out of range", delay in 5_000L..15_000L)
        }
    }
}
