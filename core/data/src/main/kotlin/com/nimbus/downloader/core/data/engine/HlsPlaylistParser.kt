package com.nimbus.downloader.core.data.engine

import java.net.URI

object HlsPlaylistParser {

    data class Segment(
        val url: String,
        val durationSeconds: Double,
        val byteOffset: Long? = null,
        val byteLength: Long? = null,
    )

    data class Variant(val url: String, val bandwidthBps: Long)

    data class Playlist(
        val variants: List<Variant>,
        val segments: List<Segment>,
        val initSegmentUrl: String?,
        val targetDurationSeconds: Double?,
    ) {
        val isMaster: Boolean get() = variants.isNotEmpty()
    }

    fun parse(text: String, baseUrl: String): Playlist {
        val lines = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        require(lines.firstOrNull()?.startsWith("#EXTM3U") == true) { "Not an M3U8 playlist" }

        val variants = mutableListOf<Variant>()
        val segments = mutableListOf<Segment>()
        var initSegmentUrl: String? = null
        var targetDuration: Double? = null
        var pendingDuration: Double? = null
        var pendingByteRange: Pair<Long, Long>? = null
        var skipNextUri = false

        lines.forEach { line ->
            when {
                line.startsWith("#EXT-X-STREAM-INF:") -> {
                    val bandwidth = attribute(line, "BANDWIDTH")?.toLongOrNull() ?: 0L
                    val uri = nextUri(lines, line) ?: return@forEach
                    variants += Variant(resolve(baseUrl, uri), bandwidth)
                    skipNextUri = true
                }

                line.startsWith("#EXT-X-TARGETDURATION:") ->
                    targetDuration = line.substringAfter(':').toDoubleOrNull() ?: targetDuration

                line.startsWith("#EXT-X-MAP:") -> {
                    val uri = attribute(line, "URI") ?: return@forEach
                    initSegmentUrl = resolve(baseUrl, uri)
                }

                line.startsWith("#EXT-X-BYTERANGE:") -> {
                    val body = line.substringAfter(':').substringBefore('@')
                    val offset = line.substringAfter(':').substringAfter('@', "").toLongOrNull()
                    val length = body.toLongOrNull() ?: return@forEach
                    pendingByteRange = offset?.let { it to length } ?: (Long.MIN_VALUE to length)
                }

                line.startsWith("#EXTINF:") -> {
                    pendingDuration = line.substringAfter(':')
                        .substringBefore(',')
                        .toDoubleOrNull()
                }

                !line.startsWith("#") -> {
                    if (skipNextUri) {
                        skipNextUri = false
                        return@forEach
                    }
                    val duration = pendingDuration ?: 0.0
                    val range = pendingByteRange
                    if (range != null && range.first == Long.MIN_VALUE) {
                        val offset = segments.lastOrNull()?.let { seg ->
                            seg.byteOffset?.plus(seg.byteLength ?: 0L) ?: 0L
                        } ?: 0L
                        segments += Segment(resolve(baseUrl, line), duration, offset, range.second)
                    } else {
                        segments += Segment(resolve(baseUrl, line), duration, range?.first, range?.second)
                    }
                    pendingDuration = null
                    pendingByteRange = null
                }
            }
        }
        return Playlist(variants, segments, initSegmentUrl, targetDuration)
    }

    private fun nextUri(lines: List<String>, marker: String): String? {
        val index = lines.indexOf(marker)
        if (index < 0 || index == lines.lastIndex) return null
        val candidate = lines[index + 1]
        return candidate.takeIf { !it.startsWith("#") }
    }

    private fun attribute(line: String, key: String): String? {
        val match = Regex("$key=([^,]+)").find(line.substringAfter(':')) ?: return null
        return match.groupValues[1].trim('"')
    }

    private fun resolve(base: String, reference: String): String = runCatching {
        if (reference.startsWith("http")) {
            reference
        } else {
            URI(base).resolve(reference).toString()
        }
    }.getOrDefault(reference)
}
