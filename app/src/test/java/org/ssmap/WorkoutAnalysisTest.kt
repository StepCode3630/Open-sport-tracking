package org.ssmap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.ssmap.design.screens.workout.gradeNumber

class WorkoutAnalysisTest {
    private fun fix(meters: Int, seconds: Int, height: Double? = null, segment: Int = 0) = TrackPoint(
        workoutId = 1, segment = segment, recordedAt = seconds * 1000L, activeMillis = seconds * 1000L,
        latitude = 0.0, longitude = Math.toDegrees(meters / 6371000.0), altitudeMeters = height,
        accuracyMeters = 1f, speedMetersPerSecond = null,
    )

    @Test
    fun rollingRecordsInterpolateEitherBoundary() {
        val points = listOf(fix(0, 0), fix(400, 80), fix(1200, 120), fix(1600, 160), fix(5200, 880))
        val forward = WorkoutReplay(points, imported = true).analyze()
        val reverse = WorkoutReplay(points.reversed().map { it.copy(activeMillis = 880000 - it.activeMillis) },
            imported = true).analyze()
        for (result in listOf(forward, reverse)) {
            assertEquals(1000.0 / 60, result.bestKm!!, .001)
            assertEquals(5000.0 / 840, result.bestFiveKm!!, .001)
        }
    }

    @Test
    fun rollingEffortsCanBeatBothFixedSplits() {
        val points = listOf(fix(0, 0), fix(100, 20)) +
            (1..5).map { fix(100 + it * 200, 20 + it * 20) } +
            (1..10).map { fix(1100 + it * 100, 120 + it * 20) }
        val replay = WorkoutReplay(points)
        assertEquals(110_000.0, replay.splitPage(1000, 0, 320_000).fastest!!.millis!!, .001)
        assertEquals(100_000.0, replay.fastestMillis(1000.0)!!, .001)
        assertEquals(1000.0, replay.farthestMeters(100_000)!!, .001)
        assertEquals(10.0, replay.analyze().bestKm!!, .001)
    }

    @Test
    fun fixedTimeAndDistanceInterpolateAtEitherEndOfANativeTrack() {
        val points = listOf(fix(0, 0), fix(200, 20), fix(600, 40), fix(1000, 60), fix(1300, 80))
        val reverse = points.reversed().map { it.copy(activeMillis = 80_000 - it.activeMillis) }
        for (replay in listOf(WorkoutReplay(points), WorkoutReplay(reverse))) {
            assertEquals(40_000 + 200_000.0 / 15, replay.fastestMillis(1000.0)!!, .001)
            assertEquals(1025.0, replay.farthestMeters(55_000)!!, .001)
            assertNull(replay.fastestMillis(1300.1))
            assertNull(replay.farthestMeters(80_001))
        }
    }

    @Test
    fun windowsNeedCompleteContinuousCoverageAndHandleTimeSpentStandingStill() {
        val replay = WorkoutReplay(listOf(fix(0, 10), fix(500, 40), fix(500, 60), fix(1000, 90)))
        assertEquals(80_000.0, replay.fastestMillis(1000.0)!!, .001)
        assertEquals(30_000.0, replay.fastestMillis(500.0)!!, .001)
        assertEquals(500.0, replay.farthestMeters(30_000)!!, .001)
        assertEquals(1000.0, replay.farthestMeters(80_000)!!, .001)
        assertNull(replay.farthestMeters(90_000))
        for (afterBreak in listOf(fix(600, 30, segment = 1), fix(600, 61), fix(600, 30))) {
            val broken = WorkoutReplay(listOf(fix(0, 0), fix(500, 30), afterBreak,
                fix(1100, 60, segment = afterBreak.segment).copy(activeMillis = afterBreak.activeMillis + 30_000)))
            assertNull(broken.fastestMillis(1000.0))
            assertNull(broken.farthestMeters(60_000))
            assertEquals(500.0, broken.farthestMeters(30_000)!!, .001)
        }
    }

    @Test
    fun pausesAndGapsBreakRecordsButFixedSplitsUseActiveTime() {
        val replay = WorkoutReplay(listOf(fix(0, 0), fix(600, 20), fix(800, 60),
            fix(1400, 80), fix(1800, 80, segment = 1), fix(2400, 100, segment = 1)))
        assertNull(replay.analyze().bestKm)
        val splits = replay.splitPage(1000, 0, 100000)
        assertEquals(2, splits.count)
        assertEquals(73333.33, splits.rows.first().millis!!, .1)
        assertEquals(splits.rows.first(), splits.fastest)
        assertNull(splits.rows.first().gain)
    }

    @Test
    fun splitsDistributeGainAndTimeAcrossMultipleBoundaries() {
        val replay = WorkoutReplay(listOf(fix(0, 0, 100.0), fix(1630, 163, 263.0)), imported = true)
        val page = replay.splitPage(250, 1, 163000)
        assertEquals(7, page.count)
        assertEquals(2, page.rows.size)
        assertEquals(25.0, page.rows.first().gain!!, .001)
        assertEquals(13000.0, page.rows.last().millis!!, .001)
        assertEquals(13.0, page.rows.last().gain!!, .001)
    }

    @Test
    fun distanceWeightedTerrainUsesOnlyClimbsOfAtLeastThreePercent() {
        val replay = WorkoutReplay(listOf(fix(0, 0, 100.0), fix(40, 0, 100.4),
            fix(80, 0, 102.0), fix(100, 0, 104.0)), imported = true, constantSpeed = true)
        val stats = replay.analyze()
        assertEquals(100.0, stats.minimum!!, .001)
        assertEquals(101.16, stats.meanAltitude!!, .001)
        assertEquals(10.0, stats.steepest!!, .001)
        assertEquals(6.0, stats.meanClimb!!, .001)
        assertNull(stats.bestKm)
        assertNull(replay.splitPage(50, 0, 0).fastest)
    }

    @Test
    fun paceRoundsAcrossMinuteBoundaries() {
        assertEquals("5:00", paceTime(299.8))
        assertEquals("5:09", paceTime(309.2))
    }

    @Test
    fun gradeRoundsWithoutNegativeZeroAndUsesFrenchDecimals() {
        assertEquals("0,0", gradeNumber(-0.02))
        assertEquals("+1,8", gradeNumber(1.82))
        assertEquals("-6,4", gradeNumber(-6.399))
    }

    @Test
    fun cursorMapsDistanceAndActiveTimeToTheSameLocation() {
        val replay = WorkoutReplay(listOf(fix(0, 5, 100.0), fix(25, 15, 102.0), fix(60, 20, 106.0)))
        val time = replay.selectionAt(17500.0, byTime = true)!!
        val distance = replay.selectionAt(42.5, byTime = false)!!
        assertEquals(time.longitude, distance.longitude, 1e-10)
        assertEquals(104.0, time.value { it.frame.altitudeMeters }!!, .001)
        assertEquals(42.5, time.value { it.frame.distanceMeters }!!, .001)
        assertEquals(17500.0, distance.value { replay.axis(it, true) }!!, .001)
        assertEquals((8.0 + 400.0 / 35) / 2, distance.grade!!, .001)
        assertNull(replay.selectionAt(4999.0, true))
        assertNull(replay.selectionAt(20001.0, true))
    }

    @Test
    fun cursorDoesNotBridgePausesOutagesOrMissingMeasurements() {
        val replay = WorkoutReplay(listOf(fix(0, 0), fix(20, 5, 105.0), fix(800, 45, 800.0),
            fix(820, 50, 810.0), fix(900, 51, segment = 1)))
        assertNull(replay.selectionAt(25000.0, true))
        assertNull(replay.selectionAt(50500.0, true))
        assertNull(replay.selectionAt(2000.0, true)!!.value { it.frame.altitudeMeters })
        val boundary = replay.samples[1].frame.distanceMeters
        assertEquals(800.0, replay.selectionAt(boundary, false)!!.value { it.frame.altitudeMeters }!!, .001)
    }

    @Test
    fun untimedCursorUsesDistanceWithoutExposingSyntheticTime() {
        val replay = WorkoutReplay(listOf(fix(0, 0, 100.0), fix(60, 0, 110.0)), imported = true, constantSpeed = true)
        assertEquals(105.0, replay.selectionAt(30.0, false)!!.value { it.frame.altitudeMeters }!!, .001)
        assertNull(replay.selectionAt(0.0, true))
    }
}
