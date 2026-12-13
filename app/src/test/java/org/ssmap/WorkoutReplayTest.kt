package org.ssmap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WorkoutReplayTest {
    @Test
    fun interpolatesARecordedSectionAndSkipsThePauseWithoutAddingDistanceOrClimb() {
        val replay = WorkoutReplay(listOf(
            point(0, 0, 6.0, 410.0), point(0, 2_000, 6.02, 430.0),
            point(1, 3_000, 6.50, 920.0), point(1, 5_000, 6.51, 915.0),
        ))
        assertEquals(420.0, replay.at(1_000).altitudeMeters!!, 0.001)
        assertEquals(430.0, replay.at(2_500).altitudeMeters!!, 0.001)
        assertEquals(6.01, replay.at(1_000).longitude, 0.00001)
        assertEquals(replay.at(0).section, replay.at(2_500).section)
        assertNotEquals(replay.at(2_500).section, replay.at(3_000).section)
        assertEquals(6.02, replay.at(2_500).longitude, 0.00001)
        assertEquals(replay.at(2_000).distanceMeters, replay.at(3_000).distanceMeters, 0.00001)
        assertEquals(20.0, replay.at(5_000).elevationGainMeters!!, 0.00001)
    }

    @Test
    fun tracksProgressThroughDuplicatesGapsAndBacktracking() {
        val replay = WorkoutReplay(listOf(
            point(0, 0, 6.0, null), point(0, 1000, 6.01, null), point(0, 2000, 6.01, null),
            point(1, 3000, 6.5, null),
            point(2, 4000, 6.01, null), point(2, 5000, 6.0, null),
        ))
        assertEquals("11", replay.colorBands(ReplayMetric.SPEED))
        assertEquals(1.0, replay.at(3500).routeProgress, 0.0)
        assertEquals(1.5, replay.at(4500).routeProgress, 0.0)
        assertEquals(2.0, replay.at(5000).routeProgress, 0.0)
        assertEquals(0.5, replay.at(500).routeProgress, 0.0)
    }

    @Test
    fun cyclesPlaybackRatesAndEstimatesUntimedTenKilometresBySport() {
        var pace = ReplayPace.NORMAL
        for (factor in listOf(1, 2, 3, 5, 10, 1)) {
            assertEquals(factor.toDouble(), pace.rate(Sport.CYCLING, false), 0.0)
            for ((sport, seconds) in mapOf(Sport.WALKING to 7200, Sport.RUNNING to 3600, Sport.CYCLING to 1800)) {
                assertEquals(seconds.toDouble() / factor, 10000 / pace.rate(sport, true), 0.001)
            }
            pace = pace.next()
        }
    }

    @Test
    fun gradeResetsAtMissingAltitudeAndPauses() {
        val replay = WorkoutReplay(listOf(
            point(0, 0, 6.0, 400.0), point(0, 1000, 6.0004, 403.0),
            point(0, 2000, 6.0005, null), point(0, 3000, 6.0006, 410.0),
            point(1, 4000, 6.001, 440.0),
        ))
        assertEquals("300", replay.colorBands(ReplayMetric.GRADE))
        assertEquals(9.7, replay.at(1000).grade!!, 0.1)
        assertNull(replay.at(3000).grade)
        assertNull(replay.at(4000).grade)
    }

    @Test
    fun highlightsIgnoreAnIsolatedPeakAndLocateHalfTheDistance() {
        val replay = WorkoutReplay(listOf(
            point(0, 0, 6.0, 400.0), point(0, 1000, 6.001, 403.0),
            point(0, 2000, 6.002, 900.0).copy(speedMetersPerSecond = 100.0),
            point(0, 3000, 6.006, 404.0), point(0, 4000, 6.008, 406.0),
        ))
        assertEquals(406.0, replay.highlights.single { it.label == R.string.replay_summit }.value, 0.0)
        assertEquals(6.0, replay.highlights.single { it.label == R.string.replay_fastest }.value, 0.0)
        assertEquals(2500L, replay.highlights.single { it.label == R.string.replay_halfway }.time)
    }

    @Test
    fun missingAltitudeRemainsUnknown() {
        val replay = WorkoutReplay(listOf(point(0, 0, 6.0, null), point(0, 1_000, 6.01, 42.0)))
        assertEquals(listOf(ReplayMetric.SPEED), replay.profiles)
        assertNull(replay.at(500).altitudeMeters)
        assertNull(replay.at(1_000).elevationGainMeters)
    }

    @Test
    fun fliesAtConstantSpeedAcrossUnevenPointSpacingWithoutMeasuringSegmentGaps() {
        val replay = WorkoutReplay(listOf(
            point(0, 0, 6.0, 410.0), point(0, 0, 6.01, 420.0), point(0, 0, 6.03, 430.0),
            point(1, 0, 6.50, 920.0), point(1, 0, 6.51, 925.0),
        ), imported = true, constantSpeed = true)

        val total = routeDistance(46.0, 6.0, 46.0, 6.01) +
            routeDistance(46.0, 6.01, 46.0, 6.03) + routeDistance(46.0, 6.50, 46.0, 6.51)
        val halfway = replay.at(replay.durationMillis / 2)
        val end = replay.at(replay.durationMillis)

        assertEquals(listOf(ReplayMetric.DISTANCE, ReplayMetric.GAIN), replay.defaultMetrics)
        assertEquals(false, ReplayMetric.AVERAGE in replay.availableMetrics)
        assertEquals(false, replay.highlights.any { it.label == R.string.replay_fastest })
        assertEquals("000", replay.colorBands(ReplayMetric.SPEED))
        assertEquals(listOf(ReplayMetric.ALTITUDE), replay.profiles)
        assertEquals(2, replay.track.segments.size)
        assertEquals(425.0, halfway.altitudeMeters!!, 0.001)
        assertEquals(1.5, halfway.routeProgress, 0.001)
        assertEquals(total / 2, halfway.distanceMeters, 0.001)
        assertEquals(6.02, halfway.longitude, 0.00001)
        assertEquals(total, end.distanceMeters, 0.001)
        assertEquals(6.51, end.longitude, 0.00001)
        assertEquals(25.0, end.elevationGainMeters!!, 0.00001)
        assertNull(halfway.speedMetersPerSecond)
    }

    private fun point(segment: Int, time: Long, longitude: Double, altitude: Double?) = TrackPoint(
        workoutId = 1, segment = segment, recordedAt = time, activeMillis = time, latitude = 46.0,
        longitude = longitude, altitudeMeters = altitude, accuracyMeters = 5f, speedMetersPerSecond = 6.0,
    )
}
