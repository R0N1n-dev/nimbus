package com.nimbus.downloader.core.domain.throttle

class TokenBucket(
    private var capacityBytes: Long,
    private var refillBytesPerSecond: Long,
    private val timeSource: () -> Long = System::nanoTime,
) {
    private var tokens = capacityBytes
    private var lastRefill = timeSource()

    fun configure(capBytes: Long, bytesPerSecond: Long) {
        capacityBytes = capBytes
        refillBytesPerSecond = bytesPerSecond
        tokens = minOf(tokens, capBytes)
    }

    fun setRate(bytesPerSecond: Long) {
        refillBytesPerSecond = bytesPerSecond
        capacityBytes = maxOf(capacityBytes, bytesPerSecond)
    }

    fun take(requestedBytes: Long): Long {
        refill()
        val granted = minOf(requestedBytes, tokens)
        tokens -= granted
        return granted
    }

    fun waitForBudget(requestedBytes: Long): Long {
        refill()
        while (tokens <= 0) {
            if (refillBytesPerSecond <= 0) return requestedBytes
            val needed = (1.0 - tokens.toDouble() / refillBytesPerSecond.toDouble())
            val sleepMs = (needed * 1000.0).toLong().coerceIn(1L, 1_000L)
            Thread.sleep(sleepMs)
            refill()
        }
        val granted = minOf(requestedBytes, tokens)
        tokens -= granted
        return granted
    }

    private fun refill() {
        if (refillBytesPerSecond <= 0) {
            tokens = Long.MAX_VALUE / 2
            return
        }
        val now = timeSource()
        val elapsedSeconds = (now - lastRefill) / 1_000_000_000.0
        if (elapsedSeconds <= 0) return
        tokens = minOf(capacityBytes, tokens + (elapsedSeconds * refillBytesPerSecond).toLong())
        lastRefill = now
    }
}
