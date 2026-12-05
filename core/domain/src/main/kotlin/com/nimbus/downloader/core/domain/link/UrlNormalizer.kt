package com.nimbus.downloader.core.domain.link

import java.net.URI

object UrlNormalizer {

    private val trackingParams = setOf(
        "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content",
        "gclid", "fbclid", "ref", "ref_src", "si", "feature", "app",
    )

    fun normalize(url: String): String {
        val trimmed = url.trim().trim('\"', '\'', '<', '>', '`')
        if (trimmed.startsWith("magnet:", ignoreCase = true)) {
            val hash = Regex("(?:xt=urn:btih:|magnet:\\?xt=urn:btih:)([0-9a-zA-Z]+)")
                .find(trimmed)?.groupValues?.get(1)?.lowercase()
            return hash?.let { "magnet:$it" } ?: trimmed.lowercase()
        }
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return trimmed.lowercase()
        val scheme = uri.scheme?.lowercase() ?: return trimmed
        val host = (uri.host ?: uri.rawAuthority ?: "").lowercase().removePrefix("www.")
        val path = uri.rawPath.orEmpty().let { if (it.endsWith("/")) it.trimEnd('/') else it }
        val query = uri.rawQuery
            ?.split('&')
            ?.mapNotNull { pair ->
                val idx = pair.indexOf('=')
                if (idx == 0) return@mapNotNull null
                val key = if (idx > 0) pair.substring(0, idx) else pair
                if (key.lowercase() in trackingParams) null else pair
            }
            ?.joinToString("&")
            ?.takeIf { it.isNotEmpty() }
        return buildString {
            append(scheme).append("://").append(host).append(path)
            if (query != null) append('?').append(query)
        }
    }
}
