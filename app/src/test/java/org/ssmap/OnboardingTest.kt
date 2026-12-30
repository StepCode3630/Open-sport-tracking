package org.ssmap

import org.junit.Assert.*
import org.junit.Test
import org.kxml2.io.KXmlParser
import java.io.File

class OnboardingTest {
    @Test fun bundledDemoCanPlayWithoutRecordedTimes() {
        val file = File("src/main/res/raw/onboarding_demo.gpx")
        val track = file.inputStream().use { parseGpx(it, KXmlParser()) }
        val (workout, points) = gpxWorkout(track, Sport.CYCLING, 0L)
        assertTrue(workout.usesConstantSpeedReplay)
        assertTrue(workout.distanceMeters in 8000.0..15000.0)
        val replay = WorkoutReplay(points, imported = true, constantSpeed = true)
        assertTrue(replay.at(replay.durationMillis / 2).distanceMeters > 0)
    }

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
