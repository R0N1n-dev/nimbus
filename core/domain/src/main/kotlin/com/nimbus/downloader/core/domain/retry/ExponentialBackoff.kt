package com.nimbus.downloader.core.domain.retry

import kotlin.math.min
import kotlin.math.pow
import kotlin.random.Random

class ExponentialBackoff(
    private val baseDelayMs: Long = 2_000L,
    private val maxDelayMs: Long = 5 * 60_000L,
    private val maxAttempts: Int = 6,
    private val jitterRatio: Double = 0.2,
    private val random: Random = Random.Default,
) {
    fun nextDelayMs(attempt: Int): Long {
        if (attempt >= maxAttempts) return -1L
        val raw = baseDelayMs.toDouble() * 2.0.pow(attempt.toDouble())
        val capped = min(raw, maxDelayMs.toDouble())
        val jitter = capped * jitterRatio * (random.nextDouble() * 2.0 - 1.0)
        return (capped + jitter).toLong().coerceAtLeast(0L)
    }
}
