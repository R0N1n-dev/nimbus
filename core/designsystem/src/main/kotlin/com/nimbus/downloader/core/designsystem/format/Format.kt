package com.nimbus.downloader.core.designsystem.format

import java.util.Locale

object Format {

    fun bytes(value: Long): String {
        if (value <= 0) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        var v = value.toDouble()
        var unit = 0
        while (v >= 1024.0 && unit < units.size - 1) {
            v /= 1024.0
            unit++
        }
        return if (unit == 0) {
            "${value} ${units[unit]}"
        } else {
            String.format(Locale.US, "%.1f %s", v, units[unit])
        }
    }

    fun speed(bytesPerSecond: Long): String = "${bytes(bytesPerSecond)}/s"

    fun eta(secondsRemaining: Long): String {
        if (secondsRemaining <= 0 || secondsRemaining > 86_400L * 7) return "—"
        val hours = secondsRemaining / 3600
        val minutes = (secondsRemaining % 3600) / 60
        val seconds = secondsRemaining % 60
        return when {
            hours > 0 -> "${hours}h ${minutes}m"
            minutes > 0 -> "${minutes}m ${seconds}s"
            else -> "${seconds}s"
        }
    }

    fun percent(fraction: Float): String = String.format(Locale.US, "%.0f%%", fraction * 100)

    fun duration(seconds: Long?): String {
        if (seconds == null || seconds <= 0) return "—"
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return when {
            h > 0 -> String.format(Locale.US, "%d:%02d:%02d", h, m, s)
            else -> String.format(Locale.US, "%d:%02d", m, s)
        }
    }
}
