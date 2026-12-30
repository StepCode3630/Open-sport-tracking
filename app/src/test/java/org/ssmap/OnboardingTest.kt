package org.ssmap

import org.junit.Assert.*
import org.junit.Test

class OnboardingTest {
    @Test fun priorityAtLaunch() {
        assertTrue(shouldIntroduce(false, false, false, false))
        assertFalse(shouldIntroduce(false, false, false, true))
        // A completed import during onboarding must not skip its last page.
        assertTrue(shouldIntroduce(false, true, false, true))
        for (started in listOf(true, false)) {
            assertFalse(shouldIntroduce(false, started, true, false))
            assertFalse(shouldIntroduce(true, started, false, false))
        }
    }

    @Test fun orderedFavoritesAndRecordingPrecedence() {
        assertEquals(listOf(Sport.CYCLING), draftSports(null))
        assertEquals(emptyList<Sport>(), draftSports(""))
        val sports = draftSports("WALKING,UNKNOWN,RUNNING,WALKING")
        assertEquals(listOf(Sport.WALKING, Sport.RUNNING), sports)
        assertEquals(Sport.WALKING, lastRecordingSport(null, sports.first().name))
        assertEquals(Sport.RUNNING, lastRecordingSport("RUNNING", sports.first().name))
        assertEquals(Sport.CYCLING, lastRecordingSport(null, "UNKNOWN"))
    }
}
