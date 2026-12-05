package com.nimbus.downloader.core.domain.policy

object BatteryPolicy {

    const val LOW_BATTERY_THRESHOLD = 15

    fun connections(
        base: Int,
        saverEnabled: Boolean,
        levelPercent: Int,
        charging: Boolean,
    ): Int {
        if (!saverEnabled || charging) return base
        return if (levelPercent in 0 until LOW_BATTERY_THRESHOLD) 1 else base
    }
}
