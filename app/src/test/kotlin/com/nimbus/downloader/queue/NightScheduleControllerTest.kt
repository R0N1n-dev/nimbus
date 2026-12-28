package com.nimbus.downloader.queue

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NightScheduleControllerTest {

    @Test
    fun `first tick outside the window pauses all active downloads`() {
        val controller = NightScheduleController()
        val decision = controller.onTick(inWindow = false, activeIds = listOf(1L, 2L, 3L))
        assertEquals(NightScheduleController.Decision.PauseAll, decision)
    }

    @Test
    fun `repeated ticks outside the window do not re-pause`() {
        val controller = NightScheduleController()
        controller.onTick(inWindow = false, activeIds = listOf(1L))
        val second = controller.onTick(inWindow = false, activeIds = listOf(1L, 4L))
        assertEquals(NightScheduleController.Decision.None, second)
    }

    @Test
    fun `window entry resumes only the downloads the scheduler paused`() {
        val controller = NightScheduleController()
        controller.onTick(inWindow = false, activeIds = listOf(1L, 2L, 3L))

        // A download the user added while the window was closed is not the
        // scheduler's business: it was never paused by the schedule.
        val decision = controller.onTick(inWindow = true, activeIds = listOf(1L, 5L))
        assertEquals(NightScheduleController.Decision.Resume(setOf(1L, 2L, 3L)), decision)
    }

    @Test
    fun `window entry never resumes anything when nothing was auto-paused`() {
        val controller = NightScheduleController()
        val decision = controller.onTick(inWindow = true, activeIds = listOf(1L, 2L))
        assertEquals(NightScheduleController.Decision.None, decision)
    }

    @Test
    fun `full cycle repeats`() {
        val controller = NightScheduleController()
        controller.onTick(inWindow = false, activeIds = listOf(7L))
        val resumed = controller.onTick(inWindow = true, activeIds = listOf(7L))
        assertEquals(NightScheduleController.Decision.Resume(setOf(7L)), resumed)

        // Next night: pause again, then resume only the new set.
        assertEquals(NightScheduleController.Decision.PauseAll, controller.onTick(inWindow = false, activeIds = listOf(8L, 9L)))
        assertEquals(
            NightScheduleController.Decision.Resume(setOf(8L, 9L)),
            controller.onTick(inWindow = true, activeIds = emptyList()),
        )
    }

    @Test
    fun `disabled schedule never fires`() {
        val controller = NightScheduleController()
        // inWindow is always true when the schedule is disabled (ScheduleWindow).
        assertTrue(
            listOf(
                controller.onTick(inWindow = true, activeIds = listOf(1L)),
                controller.onTick(inWindow = true, activeIds = listOf(1L)),
            ).all { it == NightScheduleController.Decision.None },
        )
    }
}
