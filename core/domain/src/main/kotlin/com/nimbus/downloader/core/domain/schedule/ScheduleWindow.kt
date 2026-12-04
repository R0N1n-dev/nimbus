package com.nimbus.downloader.core.domain.schedule

object ScheduleWindow {
    fun isWithin(nowHour: Int, startHour: Int, endHour: Int, enabled: Boolean): Boolean {
        if (!enabled) return true
        if (startHour == endHour) return true
        return if (startHour < endHour) {
            nowHour in startHour until endHour
        } else {
            nowHour >= startHour || nowHour < endHour
        }
    }
}
