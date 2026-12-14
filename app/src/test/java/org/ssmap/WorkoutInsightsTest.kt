package org.ssmap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutInsightsTest {
    @Test
    fun landmarkTicksIgnoreJitterAndHandleDirectJumpsBetweenPins() {
        val feedback = LandmarkFeedback(listOf(0.0, 500.0, 500.0, 1000.0))
        assertFalse(feedback.entered(480.0, 1000.0))
        assertTrue(feedback.entered(495.0, 1000.0))
        assertFalse(feedback.entered(511.0, 1000.0))
        assertFalse(feedback.entered(500.0, 1000.0))
        assertTrue(feedback.entered(1000.0, 1000.0))
        assertFalse(feedback.entered(970.0, 1000.0))
        assertTrue(feedback.entered(999.0, 1000.0))
    }

    private fun point(x: Int, t: Long, altitude: Double?, speed: Double? = null, segment: Int = 0) =
        TrackPoint(workoutId = 1, segment = segment, recordedAt = t, activeMillis = t, latitude = 0.0,
            longitude = Math.toDegrees(x / 6371000.0), altitudeMeters = altitude, accuracyMeters = 0f,
            speedMetersPerSecond = speed)

    private fun insights(points: List<TrackPoint>, active: Long, distance: Double, untimed: Boolean = false) =
        WorkoutInsights(Workout(sport = Sport.CYCLING, startedAt = 0, activeMillis = active,
            distanceMeters = distance, imported = untimed), WorkoutReplay(points, untimed, untimed))

    @Test
    fun terrainUsesInclusiveBoundariesAndDoesNotClassifyMissingGradesAsFlat() {
        assertEquals(TrackBand.LOW, terrainBand(-3.0))
        assertEquals(TrackBand.MIDDLE, terrainBand(2.999))
        assertEquals(TrackBand.HIGH, terrainBand(3.0))
        assertEquals(TrackBand.UNKNOWN, terrainBand(null))
        val data = insights(listOf(point(0, 0, 100.0), point(40, 0, 104.0), point(80, 0, 104.0),
            point(120, 0, 102.0), point(160, 0, null)), 0, 160.0, untimed = true)
        for (band in TrackBand.entries) assertEquals(40.0, data.terrain.getValue(band), .001)
        assertTrue(data.times.isEmpty())
        assertFalse(TrackMode.SPEED in data.modes)
        assertFalse(Landmark.FASTEST in data.landmarks)
        assertEquals(10.0, data.landmarks.getValue(Landmark.STEEPEST).frame.grade!!, .001)
        assertEquals(104.0, data.landmarks.getValue(Landmark.SUMMIT).frame.altitudeMeters!!, .001)
    }

    @Test
    fun histogramWeightsActiveTimeAndLeavesGpsOutagesUnknown() {
        val data = insights(listOf(point(0, 0, null), point(8, 4000, null, 2.0),
            point(16, 6000, null, 4.0), point(220, 46000, null, 10.0),
            point(252, 50000, null, 8.0)), 52000, 48.0)
        assertEquals(mapOf(0 to 4000L, 1 to 2000L, 2 to 4000L), data.times)
        assertEquals(42000L, data.missingTime)
        assertEquals(listOf(TrackMode.ROUTE, TrackMode.SPEED), data.modes)
        assertEquals(48.0, data.terrain.getValue(TrackBand.UNKNOWN), .001)
        assertEquals(2, data.landmarks.size)
    }

    @Test
    fun bucketBoundariesUseSportUnits() {
        assertEquals(1, Sport.CYCLING.speedBucket(10 / 3.6))
        assertEquals(1, Sport.WALKING.speedBucket(2 / 3.6))
        assertEquals(5, Sport.RUNNING.speedBucket(1000.0 / 300))
        assertEquals(STOPPED, Sport.RUNNING.speedBucket(0.0))
    }

    @Test
    fun coloredLinesRespectPausesAndDuplicatesEvenInsideOneBand() {
        val data = insights(listOf(point(0, 0, null, 2.0), point(10, 1000, null, 2.0),
            point(10, 2000, null, 2.0), point(20, 3000, null, 2.0),
            point(400, 3000, null, 2.0, 1), point(420, 4000, null, 2.0, 1)), 4000, 40.0)
        assertEquals(listOf(3, 2), data.overlays(TrackMode.SPEED).getValue(TrackBand.LOW).map { it.size })
        assertTrue(data.overlays(TrackMode.ROUTE).isEmpty())
        assertEquals(2.0, data.landmarks.getValue(Landmark.FASTEST).medianSpeed!!, 0.0)
    }

    @Test
    fun middleSpeedIncludesTheTwoThresholdsAndAltitudeUsesThirds() {
        val data = insights(listOf(point(0, 0, 0.0), point(10, 1000, 1.0, 8.0),
            point(20, 2000, 5.0, 12.0), point(30, 3000, 9.0, 15.0)), 3000, 30.0)
        val speeds = data.overlays(TrackMode.SPEED)
        assertEquals(setOf(TrackBand.HIGH), speeds.keys)
        assertEquals(2, speeds.getValue(TrackBand.HIGH).single().size)
        assertEquals(3.0, data.lowerAltitude, 0.0)
        assertEquals(6.0, data.upperAltitude, 0.0)
        assertEquals(setOf(TrackBand.LOW, TrackBand.HIGH), data.overlays(TrackMode.ALTITUDE).keys)
    }

    @Test
    fun missingAltitudeIsNotBridgedAndStopsAreSeparateFromMissingTime() {
        val points = listOf(point(0, 0, 100.0), point(25, 5000, null, 0.0),
            point(50, 10000, 150.0), point(75, 15000, 200.0, 3.0))
        val data = WorkoutInsights(Workout(sport = Sport.RUNNING, startedAt = 0,
            distanceMeters = 75.0, activeMillis = 15000), WorkoutReplay(points))
        assertEquals(5000L, data.times[STOPPED])
        assertEquals(5000L, data.times[5])
        assertEquals(5000L, data.missingTime)
        assertTrue(TrackMode.ALTITUDE in data.incomplete)
        assertEquals(3, data.overlays(TrackMode.ALTITUDE).getValue(TrackBand.UNKNOWN).single().size)
    }
}
