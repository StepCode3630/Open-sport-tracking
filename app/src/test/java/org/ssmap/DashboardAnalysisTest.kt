package org.ssmap

import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.ssmap.DashboardValue.*

class DashboardAnalysisTest {
    private val today = LocalDate.of(2026, 3, 2)
    private val calendar = DashboardBlock(7, BlockFamily.STREAKS, chart = DashboardChart.HEATMAP)
    private val distance = defaultDashboard[1]
    private val time = defaultDashboard[0]
    private val activities = defaultDashboard[2]
    private val pie = defaultDashboard.last()

    private fun workout(id: Long, daysAgo: Long, hour: Int, meters: Double, sport: Sport = Sport.RUNNING): Workout {
        val start = today.minusDays(daysAgo).atTime(hour, 30).toInstant(ZoneOffset.UTC).toEpochMilli()
        return Workout(id, sport, start, start + 3_600_000, WorkoutStatus.FINISHED, activeMillis = 3_600_000,
            distanceMeters = meters)
    }

    private val stats = runBlocking {
        StatisticsHistory(listOf(
            workout(1, 5, 9, 2000.0),
            workout(2, 4, 9, 3000.0),
            workout(3, 1, 23, 3000.0),
            workout(4, 0, 0, 500.0, Sport.WALKING),
            workout(5, 0, 0, 600.0).copy(imported = true, activeMillis = 0),
            workout(6, 0, 0, 9000.0).copy(imported = true, finishedAt = null),
        )) { emptyList() }.calculate(StatisticsPeriod.AllTime, zone = ZoneOffset.UTC, today = today)
    }

    private fun ids(block: DashboardBlock, value: DashboardValue, key: Long? = null, sport: Sport? = null) =
        stats.contributors(block.analysis(value), DashboardFocus(block.id, value, sport, key)).map { it.id }

    @Test
    fun tiedDeparturesStayDistinctAndCumulativeValuesStopAtTheExactWorkout() {
        val points = stats.timeline(distance)
        assertEquals(listOf(4L, 5L), points.takeLast(2).map { it.key })
        assertEquals(listOf(4L), ids(distance, DISTANCE, points[3].key))
        assertEquals(listOf(4L, 3L, 2L, 1L), ids(distance.copy(cumulative = true), DISTANCE, 4))
        assertTrue(ids(distance.copy(cumulative = true), DISTANCE, 999).isEmpty())
        assertEquals(listOf(5L, 4L, 3L, 2L, 1L, 6L), ids(distance, DISTANCE))
        assertEquals(listOf(5L, 4L, 3L, 2L, 1L), ids(distance, AVERAGE))
        assertEquals(listOf(3L, 2L), ids(distance, LONGEST))
        assertEquals(listOf(4L, 3L, 2L, 1L), ids(time, LONGEST))
        assertEquals(listOf(3L, 2L, 1L), ids(DashboardBlock(9, BlockFamily.PERFORMANCE), AVERAGE, sport = Sport.RUNNING))
    }

    @Test
    fun daySelectionUsesDepartureAndDoesNotInventTiming() {
        val day = today.toEpochDay()
        assertEquals(listOf(4L), ids(calendar, TIME, day))
        assertEquals(listOf(5L, 4L), ids(calendar, DISTANCE, day))
        assertEquals(listOf(5L, 4L), ids(activities, COUNT, stats.timeline(activities).last().key))
        assertEquals(listOf(3L), ids(calendar, COUNT, day - 1))
        assertEquals(listOf(3L, 2L, 1L), ids(activities.copy(chart = DashboardChart.BARS, cumulative = true), COUNT, day - 1))
        assertTrue(ids(calendar, TIME, day - 3).isEmpty())
        assertEquals(9100.0, stats.figure(DISTANCE, BlockFamily.STREAKS))
        assertEquals(18100.0, stats.figure(DISTANCE, BlockFamily.DISTANCE))
    }

    @Test
    fun tiedStreaksIncludeAllWorkoutsEvenWithoutTime() {
        assertEquals(listOf(5L, 4L, 3L), ids(calendar, CURRENT))
        assertEquals(listOf(5L, 4L, 3L, 2L, 1L), ids(calendar, BEST))
        assertEquals(listOf(4L), ids(calendar, BEST, today.toEpochDay()))
    }

    @Test
    fun everyDistributionUsesTheSameKeysAndMeasurementsAsItsChart() {
        for (group in DistributionGroup.entries) {
            val block = pie.copy(group = group)
            for ((key, totals) in stats.groups(group)) {
                val workouts = ids(block, DISTANCE, key.toLong())
                assertEquals(totals.count, workouts.size)
                assertEquals(totals.distanceMeters, stats.activities.filter { it.workout.id in workouts }
                    .sumOf { it.workout.distanceMeters }, 0.0)
                assertEquals(totals.activeMillis ?: 0L, ids(block, TIME, key.toLong()).size * 3_600_000L)
                assertTrue(ids(block, GAIN, key.toLong()).isEmpty())
            }
        }
        assertEquals(listOf(3L), ids(pie.copy(group = DistributionGroup.HOUR), COUNT, 23))
        assertEquals(listOf(5L, 4L), ids(pie.copy(group = DistributionGroup.WEEKDAY), COUNT, 0))
        assertEquals(listOf(4L), ids(pie, TIME, Sport.WALKING.ordinal.toLong()))
    }

    @Test
    fun calendarRestoresOldLayoutsAndOnlyAllowsItsThreeMeasures() {
        val old = "7|STREAKS|CURRENT,BEST|NONE||false|SPORT|"
        assertEquals(calendar.display(DashboardChart.NONE), DashboardBlock.decode(old))
        assertEquals(listOf(TIME, DISTANCE, COUNT), calendar.family.series)
        for (metric in calendar.family.series) {
            val copy = calendar.copy(series = metric, figures = emptySet())
            assertEquals(copy, DashboardBlock.decode(copy.encode()))
        }
        assertNull(DashboardBlock.decode(calendar.copy(series = GAIN).encode()))
        assertNull(DashboardBlock.decode(distance.copy(chart = DashboardChart.HEATMAP).encode()))
        assertEquals(COUNT, activities.analysis(FREQUENCY).series)
        assertEquals(GAIN, defaultDashboard[3].analysis(GAIN_MAX).series)
    }

    @Test
    fun removedOrReclassifiedPointReturnsToTheSummaryWithoutPickingItsNeighbor() {
        val focus = DashboardFocus(distance.id, DISTANCE, key = 4)
        assertEquals(focus, stats.resolve(distance, focus))
        assertNull(stats.resolve(distance, focus.copy(key = 9)).key)
        val performance = DashboardBlock(9, BlockFamily.PERFORMANCE)
        assertNull(stats.resolve(performance, DashboardFocus(9, AVERAGE, Sport.RUNNING, 4)).key)
        val rest = DashboardFocus(calendar.id, TIME, key = today.minusDays(2).toEpochDay())
        assertEquals(rest, stats.resolve(calendar, rest))
    }

    @Test
    fun elevationsTerrainAndSportPeaksUseOnlyMeasuredContributors() {
        val activities = stats.activities.map { activity ->
            val id = activity.workout.id
            if (id > 3) activity else activity.copy(track = activity.track.copy(
                gainMeters = if (id == 3L) 0.0 else 30.0,
                peakMetersPerSecond = if (id == 1L) 3.0 else 5.0,
                minimumAltitudeMeters = id.toDouble(),
                maximumAltitudeMeters = 100.0,
                terrainMeters = mapOf(TrackBand.HIGH to 50.0),
            ))
        }
        val data = PeriodStatistics(activities, emptyList(), stats.from, today, today)
        fun selected(family: BlockFamily, value: DashboardValue, sport: Sport? = null) =
            data.contributors(DashboardBlock(1, family).analysis(value), DashboardFocus(1, value, sport)).map { it.id }
        assertEquals(listOf(2L, 1L), selected(BlockFamily.ELEVATION, GAIN_MAX))
        assertEquals(listOf(3L, 2L, 1L), selected(BlockFamily.ELEVATION, GAIN_AVERAGE))
        assertEquals(listOf(1L), selected(BlockFamily.ALTITUDE, LOW))
        assertEquals(listOf(3L, 2L, 1L), selected(BlockFamily.ALTITUDE, HIGH))
        assertEquals(listOf(3L, 2L), selected(BlockFamily.PERFORMANCE, PEAK, Sport.RUNNING))
        assertTrue(selected(BlockFamily.PERFORMANCE, PEAK, Sport.WALKING).isEmpty())
        assertEquals(listOf(3L, 2L, 1L), selected(BlockFamily.TERRAIN, UPHILL))
        assertTrue(selected(BlockFamily.TERRAIN, FLAT).isEmpty())
    }

    @Test
    fun plotHitTestsUseBarEdgesLineMidpointsAndClockwisePieAngles() {
        assertEquals(0, plotIndex(.3f, 3, true))
        assertEquals(1, plotIndex(.3f, 3, false))
        assertEquals(2, plotIndex(1f, 3, true))
        assertEquals(0, plotIndex(-1f, 1, false))
        val values = listOf(null, 1.0, 0.0, 3.0)
        assertEquals(1, pieIndex(.5f, .1f, values))
        assertEquals(1, pieIndex(.7f, .3f, values))
        assertEquals(3, pieIndex(.1f, .5f, values))
        assertNull(pieIndex(0f, 0f, values))
        assertNull(pieIndex(.6f, .4f, listOf(null, 0.0)))
    }
}
