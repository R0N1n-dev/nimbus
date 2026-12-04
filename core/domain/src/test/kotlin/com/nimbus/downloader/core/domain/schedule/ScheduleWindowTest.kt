package com.nimbus.downloader.core.domain.schedule

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleWindowTest {

    @Test
    fun `disabled window is always within`() {
        assertTrue(ScheduleWindow.isWithin(nowHour = 12, startHour = 22, endHour = 7, enabled = false))
    }

    @Test
    fun `equal start and end means always on`() {
        assertTrue(ScheduleWindow.isWithin(nowHour = 3, startHour = 5, endHour = 5, enabled = true))
    }

    @Test
    fun `forward window is start inclusive end exclusive`() {
        assertTrue(ScheduleWindow.isWithin(nowHour = 22, startHour = 22, endHour = 23, enabled = true))
        assertFalse(ScheduleWindow.isWithin(nowHour = 23, startHour = 22, endHour = 23, enabled = true))
    }

    @Test
    fun `overnight window wraps midnight`() {
        assertTrue(ScheduleWindow.isWithin(nowHour = 23, startHour = 22, endHour = 7, enabled = true))
        assertTrue(ScheduleWindow.isWithin(nowHour = 6, startHour = 22, endHour = 7, enabled = true))
        assertFalse(ScheduleWindow.isWithin(nowHour = 12, startHour = 22, endHour = 7, enabled = true))
    }
}
