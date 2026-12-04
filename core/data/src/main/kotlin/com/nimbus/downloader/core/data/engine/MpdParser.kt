package com.nimbus.downloader.core.data.engine

import java.io.ByteArrayInputStream
import java.net.URI
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.w3c.dom.Node

object MpdParser {

    data class SegmentInfo(val url: String, val byteOffset: Long? = null, val byteLength: Long? = null)

    data class Representation(
        val id: String,
        val bandwidthBps: Long,
        val width: Int?,
        val height: Int?,
        val mimeType: String?,
        val segments: List<SegmentInfo>,
    )

    data class Manifest(
        val videoRepresentations: List<Representation>,
        val audioRepresentations: List<Representation>,
    )

    fun parse(xmlText: String, baseUrl: String): Manifest {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            setFeature("http://xml.org/sax/features/external-general-entities", false)
            setFeature("http://xml.org/sax/features/external-parameter-entities", false)
            isXIncludeAware = false
            isExpandEntityReferences = false
        }
        val document = factory.newDocumentBuilder().parse(ByteArrayInputStream(xmlText.toByteArray(Charsets.UTF_8)))
        val mpd = document.documentElement
        require(mpd.nodeName.equals("MPD", ignoreCase = true)) { "Not a DASH manifest" }

        val presentationSeconds = attr(mpd, "mediaPresentationDuration")?.let(::parseIsoDuration)
        val mpdBase = childElements(mpd, "BaseURL").firstOrNull()?.textContent?.trim()
        val videos = mutableListOf<Representation>()
        val audios = mutableListOf<Representation>()

        childElements(mpd, "Period").forEach { period ->
            val periodSeconds = attr(period, "duration")?.let(::parseIsoDuration) ?: presentationSeconds
            var periodBase = mpdBase?.let { resolve(baseUrl, it) } ?: baseUrl
            childElements(period, "BaseURL").firstOrNull()?.let {
                periodBase = resolve(periodBase, it.textContent.trim())
            }

            childElements(period, "AdaptationSet").forEach { set ->
                val contentType = (attr(set, "contentType") ?: attr(set, "mimeType") ?: "").substringBefore('/')
                val setBase = childElements(set, "BaseURL").firstOrNull()
                    ?.let { resolve(periodBase, it.textContent.trim()) }
                    ?: periodBase
                val setTemplate = childElements(set, "SegmentTemplate").firstOrNull()

                childElements(set, "Representation").forEach { rep ->
                    val mimeType = attr(rep, "mimeType") ?: attr(set, "mimeType")
                    val kind = when {
                        (attr(rep, "contentType") ?: contentType).startsWith("audio") -> "audio"
                        (attr(rep, "contentType") ?: contentType).startsWith("video") -> "video"
                        mimeType?.startsWith("audio/") == true -> "audio"
                        mimeType?.startsWith("video/") == true -> "video"
                        else -> "video"
                    }
                    val template = childElements(rep, "SegmentTemplate").firstOrNull() ?: setTemplate
                    val segments = segmentsFor(rep, template, setBase, periodSeconds)
                    val representation = Representation(
                        id = attr(rep, "id") ?: "",
                        bandwidthBps = attr(rep, "bandwidth")?.toLongOrNull() ?: 0L,
                        width = attr(rep, "width")?.toIntOrNull(),
                        height = attr(rep, "height")?.toIntOrNull(),
                        mimeType = mimeType,
                        segments = segments,
                    )
                    if (kind == "audio") audios += representation else videos += representation
                }
            }
        }
        return Manifest(videos, audios)
    }

    private fun segmentsFor(
        rep: Element,
        template: Element?,
        base: String,
        periodSeconds: Double?,
    ): List<SegmentInfo> {
        childElements(rep, "BaseURL").firstOrNull()?.let { repBase ->
            val url = resolve(base, repBase.textContent.trim())
            val range = attr(rep, "mediaRange")?.let(::parseByteRange)
            return listOf(SegmentInfo(url, range?.first, range?.second))
        }
        childElements(rep, "SegmentList").firstOrNull()?.let { list ->
            val listBase = childElements(list, "BaseURL").firstOrNull()
                ?.let { resolve(base, it.textContent.trim()) } ?: base
            val init = childElements(list, "Initialization").firstOrNull()
            val urls = mutableListOf<SegmentInfo>()
            init?.let { node ->
                val source = attr(node, "sourceURL") ?: attr(node, "sourceurl")
                if (source != null) urls += SegmentInfo(resolve(listBase, source))
            }
            val startNumber = attr(list, "startNumber")?.toLongOrNull() ?: 1L
            childElements(list, "SegmentURL").forEachIndexed { index, seg ->
                val media = attr(seg, "media") ?: attr(seg, "sourceURL") ?: return@forEachIndexed
                val expanded = substitute(
                    media,
                    representationId = rep.getAttribute("id"),
                    number = startNumber + index,
                    time = null,
                    bandwidth = rep.getAttribute("bandwidth"),
                )
                val range = attr(seg, "mediaRange")?.let(::parseByteRange)
                urls += SegmentInfo(resolve(listBase, expanded), range?.first, range?.second)
            }
            return urls
        }
        if (template != null) return templateSegments(rep, template, base, periodSeconds)
        return emptyList()
    }

    private fun templateSegments(
        rep: Element,
        template: Element,
        base: String,
        periodSeconds: Double?,
    ): List<SegmentInfo> {
        val timescale = attr(template, "timescale")?.toLongOrNull() ?: 1L
        val startNumber = attr(template, "startNumber")?.toLongOrNull() ?: 1L
        val media = attr(template, "media") ?: return emptyList()
        val init = attr(template, "initialization")
        val segmentSeconds = attr(template, "duration")?.toDoubleOrNull()?.div(timescale)

        val urls = mutableListOf<SegmentInfo>()
        init?.let {
            urls += SegmentInfo(
                resolve(base, substitute(it, rep.getAttribute("id"), null, null, rep.getAttribute("bandwidth"))),
            )
        }

        val timeline = childElements(template, "SegmentTimeline").firstOrNull()
        if (timeline != null) {
            var time = 0L
            childElements(timeline, "S").forEach { s ->
                attr(s, "t")?.toLongOrNull()?.let { time = it }
                val durationUnits = attr(s, "d")?.toLongOrNull() ?: return@forEach
                val repeats = (attr(s, "r")?.toIntOrNull() ?: 0).coerceAtLeast(0)
                var count = 0
                while (count <= repeats) {
                    urls += SegmentInfo(
                        resolve(
                            base,
                            substitute(
                                media,
                                rep.getAttribute("id"),
                                null,
                                time,
                                rep.getAttribute("bandwidth"),
                            ),
                        ),
                    )
                    time += durationUnits
                    count++
                }
            }
        } else {
            val segSeconds = segmentSeconds ?: return emptyList()
            val presentation = periodSeconds ?: return emptyList()
            if (presentation <= 0.0 || segSeconds <= 0.0) return emptyList()
            val count = kotlin.math.ceil(presentation / segSeconds).toInt().coerceAtLeast(1)
            (0 until count).forEach { index ->
                urls += SegmentInfo(
                    resolve(
                        base,
                        substitute(
                            media,
                            rep.getAttribute("id"),
                            startNumber + index,
                            null,
                            rep.getAttribute("bandwidth"),
                        ),
                    ),
                )
            }
        }
        return urls
    }

    private fun substitute(
        template: String,
        representationId: String,
        number: Long?,
        time: Long?,
        bandwidth: String,
    ): String {
        val sb = StringBuilder()
        var index = 0
        while (index < template.length) {
            val ch = template[index]
            if (ch != '$') {
                sb.append(ch)
                index++
                continue
            }
            if (index + 1 < template.length && template[index + 1] == '$') {
                sb.append('\u0000')
                index += 2
                continue
            }
            val end = template.indexOf('$', index + 1)
            if (end <= index) {
                sb.append(ch)
                index++
                continue
            }
            val tag = template.substring(index + 1, end)
            val value: String? = when {
                tag == "RepresentationID" -> representationId
                tag == "Number" -> number?.toString()
                tag == "Time" -> time?.toString()
                tag == "Bandwidth" -> bandwidth
                tag.startsWith("Number%0") && tag.endsWith("d") ->
                    number?.toString()?.padStart(paddedWidth(tag), '0')
                tag.startsWith("Time%0") && tag.endsWith("d") ->
                    time?.toString()?.padStart(paddedWidth(tag), '0')
                else -> null
            }
            if (value != null) {
                sb.append(value)
                index = end + 1
            } else {
                sb.append(ch)
                index++
            }
        }
        return sb.toString().replace("\u0000", "$")
    }

    private fun paddedWidth(tag: String): Int =
        tag.substringAfter("%0").removeSuffix("d").toIntOrNull() ?: 1

    private fun parseByteRange(value: String): Pair<Long, Long>? {
        val parts = value.split("-", limit = 2)
        val start = parts.getOrNull(0)?.toLongOrNull() ?: return null
        val end = parts.getOrNull(1)?.toLongOrNull() ?: return null
        if (end < start) return null
        return start to (end - start + 1)
    }

    private fun parseIsoDuration(value: String): Double? {
        val match = Regex(
            "^P(?:(\\d+(?:\\.\\d+)?)Y)?(?:(\\d+(?:\\.\\d+)?)M)?(?:(\\d+(?:\\.\\d+)?)W)?(?:(\\d+(?:\\.\\d+)?)D)?(?:T(?:(\\d+(?:\\.\\d+)?)H)?(?:(\\d+(?:\\.\\d+)?)M)?(?:(\\d+(?:\\.\\d+)?)S)?)?$",
        ).find(value.trim()) ?: return null
        val (y, mo, w, d, h, mi, s) = match.destructured
        return (y.toDoubleOrNull()?.times(31_536_000) ?: 0.0) +
            (mo.toDoubleOrNull()?.times(2_592_000) ?: 0.0) +
            (w.toDoubleOrNull()?.times(604_800) ?: 0.0) +
            (d.toDoubleOrNull()?.times(86_400) ?: 0.0) +
            (h.toDoubleOrNull()?.times(3_600) ?: 0.0) +
            (mi.toDoubleOrNull()?.times(60) ?: 0.0) +
            (s.toDoubleOrNull() ?: 0.0)
    }

    private fun resolve(base: String, reference: String): String = runCatching {
        if (reference.startsWith("http")) {
            reference
        } else {
            URI(base).resolve(reference).toString()
        }
    }.getOrDefault(reference)

    private fun childElements(node: Node, name: String): List<Element> =
        (0 until node.childNodes.length)
            .map { node.childNodes.item(it) }
            .filterIsInstance<Element>()
            .filter { it.nodeName.equals(name, ignoreCase = true) }

    private fun attr(node: Element, name: String): String? {
        val direct = node.getAttribute(name)
        if (direct.isNotEmpty()) return direct
        val alt = node.attributes
        for (index in 0 until alt.length) {
            val item = alt.item(index)
            if (item.nodeName.equals(name, ignoreCase = true)) return item.nodeValue
        }
        return null
    }
}
