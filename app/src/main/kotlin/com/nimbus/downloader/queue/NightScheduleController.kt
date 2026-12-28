package com.nimbus.downloader.queue

/**
 * Tracks the night-schedule window across reconcile ticks and decides what the
 * coordinator should do. The scheduler must only ever resume downloads *it*
 * paused: blindly resuming everything would also un-pause downloads the user
 * paused by hand, and would re-queue permanently failed downloads.
 */
class NightScheduleController {

    sealed interface Decision {
        /** Pause every active download (start of the off-window period). */
        data object PauseAll : Decision

        /** Resume exactly the downloads this controller paused earlier. */
        data class Resume(val ids: Set<Long>) : Decision

        data object None : Decision
    }

    private var autoPausedBySchedule = false
    private val pausedIds = LinkedHashSet<Long>()

    fun onTick(inWindow: Boolean, activeIds: Collection<Long>): Decision {
        return when {
            !inWindow && !autoPausedBySchedule -> {
                autoPausedBySchedule = true
                pausedIds.clear()
                pausedIds.addAll(activeIds)
                Decision.PauseAll
            }

            inWindow && autoPausedBySchedule -> {
                autoPausedBySchedule = false
                val ids = pausedIds.toSet()
                pausedIds.clear()
                Decision.Resume(ids)
            }

            else -> Decision.None
        }
    }
}
