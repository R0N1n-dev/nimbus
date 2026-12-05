package com.nimbus.downloader.core.data.storage

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object FolderRules {

    private const val MAX_SEGMENTS = 3
    private const val MAX_SEGMENT_LENGTH = 40

    fun build(pattern: String, typeName: String, siteHost: String?, epochMs: Long): String? {
        if (pattern.isBlank()) return null
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date(epochMs))
        val values = mapOf(
            "type" to typeName.lowercase(Locale.US),
            "site" to (siteHost?.removePrefix("www.") ?: ""),
            "date" to date,
        )
        val segments = pattern.split('/')
            .take(MAX_SEGMENTS)
            .map { segment ->
                var text = segment
                values.forEach { (token, value) -> text = text.replace("{$token}", value) }
                sanitize(text)
            }
            .filter { it.isNotEmpty() }
        if (segments.isEmpty()) return null
        return segments.joinToString("/")
    }

    private fun sanitize(segment: String): String {
        val cleaned = segment
            .map { ch -> if (ch == '\\' || ch == '/') '-' else ch }
            .filter { it.isLetterOrDigit() || it == '.' || it == '_' || it == '-' || it == ' ' }
            .joinToString("")
            .replace("..", ".")
            .trim()
            .trim('.', '-')
        return cleaned.take(MAX_SEGMENT_LENGTH)
    }
}
