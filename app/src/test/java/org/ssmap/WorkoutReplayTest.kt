package org.ssmap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WorkoutReplayTest {
    @Test
    fun interpolatesARecordedSectionAndSkipsThePauseWithoutAddingDistanceOrClimb() {
        val replay = WorkoutReplay(listOf(
            point(0, 0, 6.0, 410.0), point(0, 2_000, 6.02, 430.0),
            point(1, 3_000, 6.50, 920.0), point(1, 5_000, 6.51, 915.0),
        ))
        assertEquals(6.01, replay.at(1_000).longitude, 0.00001)
        assertEquals(6.02, replay.at(2_500).longitude, 0.00001)
        assertEquals(replay.at(2_000).distanceMeters, replay.at(3_000).distanceMeters, 0.00001)
        assertEquals(20.0, replay.at(5_000).elevationGainMeters!!, 0.00001)
    }

    @Test
    fun missingAltitudeRemainsUnknown() {
        assertNull(WorkoutReplay(listOf(point(0, 0, 6.0, null), point(0, 1_000, 6.01, 42.0)))
            .at(1_000).elevationGainMeters)
    }

    private fun point(segment: Int, time: Long, longitude: Double, altitude: Double?) = TrackPoint(
        workoutId = 1, segment = segment, recordedAt = time, activeMillis = time, latitude = 46.0,
        longitude = longitude, altitudeMeters = altitude, accuracyMeters = 5f, speedMetersPerSecond = 6.0,
    )
}
