package com.eosoclub.ourhome.notifications

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShadeMemoryTest {
    @Test
    fun anAlertWePostedThatIsGoneWithoutBeingPutAwayWasDropped() {
        // A reboot, an app update or a force stop emptied the shade.
        assertTrue(ShadeMemory.dropped("posted", showing = false))
    }

    @Test
    fun anAlertStillShowingWasNotDropped() {
        assertFalse(ShadeMemory.dropped("posted", showing = true))
    }

    @Test
    fun anAlertTheUserSwipedOrTappedStaysAway() {
        assertFalse(ShadeMemory.dropped("put_away", showing = false))
    }

    @Test
    fun anAlertNeverPostedIsNotPutBack() {
        // First run after install, or an app from before this memory: nothing
        // appears that the user was never alerted about.
        assertFalse(ShadeMemory.dropped(null, showing = false))
    }

    @Test
    fun aRequestAlertsOnlyWhenOneIsWaitingThatTheLastAlertDidNotList() {
        assertTrue(RequestReminders.requestsToAlert(setOf("a", "b"), shown = setOf("a")))
        assertTrue(RequestReminders.requestsToAlert(setOf("a"), shown = emptySet()))
        // Still waiting an hour later: no second alert.
        assertFalse(RequestReminders.requestsToAlert(setOf("a", "b"), shown = setOf("a", "b")))
        // One was dealt with: the rest are not news.
        assertFalse(RequestReminders.requestsToAlert(setOf("a"), shown = setOf("a", "b")))
    }
}
