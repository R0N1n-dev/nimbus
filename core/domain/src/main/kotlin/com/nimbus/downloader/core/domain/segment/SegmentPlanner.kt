package com.nimbus.downloader.core.domain.segment

data class ByteRange(val start: Long, val endInclusive: Long) {
    val length: Long get() = endInclusive - start + 1
}

object SegmentPlanner {

    const val MIN_SPLIT_BYTES: Long = 12_288L

    fun plan(totalBytes: Long, segments: Int): List<ByteRange> {
        require(totalBytes >= 0) { "totalBytes must be non-negative" }
        require(segments >= 1) { "segments must be at least 1" }
        if (totalBytes == 0L) return listOf(ByteRange(0, -1))
        return splitRange(ByteRange(0, totalBytes - 1), segments)
    }

    fun splitRange(range: ByteRange, segments: Int): List<ByteRange> {
        if (segments <= 1 || range.length < segments * MIN_SPLIT_BYTES) return listOf(range)
        val base = range.length / segments
        var cursor = range.start
        return buildList(segments) {
            repeat(segments) { index ->
                val extra = if (index < (range.length % segments)) 1 else 0
                val size = base + extra
                add(ByteRange(cursor, cursor + size - 1))
                cursor += size
            }
        }
    }

    fun rebalance(remaining: List<ByteRange>, targetWorkers: Int): List<ByteRange> {
        if (targetWorkers <= 1) return remaining
        val queue = remaining.filter { it.length > 0 }.toMutableList()
        while (queue.size < targetWorkers) {
            val largestIndex = queue.indices.maxByOrNull { queue[it].length } ?: break
            val largest = queue[largestIndex]
            if (largest.length < 2 * MIN_SPLIT_BYTES) break
            val half = largest.length / 2
            queue.removeAt(largestIndex)
            queue.add(largestIndex, ByteRange(largest.start + half, largest.endInclusive))
            queue.add(largestIndex, ByteRange(largest.start, largest.start + half - 1))
        }
        return queue.sortedByDescending { it.length }
    }

    fun totalBytes(ranges: List<ByteRange>): Long = ranges.sumOf { it.length }
}
