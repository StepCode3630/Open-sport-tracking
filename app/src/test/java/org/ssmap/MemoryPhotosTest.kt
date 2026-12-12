package org.ssmap

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MemoryPhotosTest {
    private val workout = Workout(sport = Sport.CYCLING, startedAt = 0, status = WorkoutStatus.FINISHED)
    private fun point(time: Long, segment: Int = 0, active: Long = time) = TrackPoint(
        workoutId = 1, segment = segment, recordedAt = time, activeMillis = active,
        latitude = 46.0, longitude = 6.0, altitudeMeters = null, accuracyMeters = 5f,
        speedMetersPerSecond = null,
    )

    @Test
    fun usesTheCaptureOffsetEvenWhenLocalTimeRepeats() {
        val time = "2026:10:25 02:25:00"
        assertEquals(Instant.parse("2026-10-25T00:25:00Z").toEpochMilli(), photoInstant(time, "+02:00"))
        assertEquals(Instant.parse("2026-10-25T01:25:00Z").toEpochMilli(), photoInstant(time, "+01:00"))
        assertNull(photoInstant(time, null))
        assertNull(photoInstant(time, "+29:00"))
        assertNull(photoInstant("2026:02:30 01:20:00", "+01:00"))
    }

    @Test
    fun distinguishesRepeatedLocationsByWallClockAndRejectsPausesAndGaps() {
        val points = listOf(point(1000), point(2000), point(62000, 1, 2000), point(64000, 1, 4000),
            point(110000, 1, 50000))
        assertEquals(0, memoryPoint(workout, points, 1000))
        assertEquals(1, memoryPoint(workout, points, 1800))
        assertEquals(2, memoryPoint(workout, points, 62000))
        assertEquals(3, memoryPoint(workout, points, 63500))
        for (time in listOf(null, 500L, 32000L, 90000L, 111000L)) assertNull(memoryPoint(workout, points, time))
    }

    @Test
    fun leavesUntimedAndOverlappingGpxSegmentsForManualPlacement() {
        val points = listOf(point(1000), point(2000))
        val imported = workout.copy(imported = true)
        assertNull(memoryPoint(imported, points, 1000))
        assertEquals(0, memoryPoint(imported.copy(activeMillis = 1000), points, 1200))
        assertNull(memoryPoint(workout, points + point(1500, 1), 1500))
        assertNull(memoryPoint(workout, points + point(2000, 1), 2000))
        assertNull(memoryPoint(workout, emptyList(), 2000))
    }
}
