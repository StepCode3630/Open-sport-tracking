package org.ssmap

import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.ssmap.GoalMetric.*
import org.ssmap.Sport.*

class MonthlyGoalTest {
    private val december = YearMonth.of(2026, 12)
    private val january = december.plusMonths(1)
    private val day = december.atEndOfMonth()
    private val start = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    private val monthly = MonthlyGoal("series", december, GoalTarget(DISTANCE, 500_000.0, CYCLING), true)
    private val ride = Workout(1, CYCLING, start, start + 10_000, WorkoutStatus.FINISHED,
        activeMillis = 10_000, distanceMeters = 50.5)
    private val route = listOf(
        RoutePoint(46.0, 6.0, 450.0, start),
        RoutePoint(46.0, 6.001, 460.0, start + 5000),
        RoutePoint(46.0, 6.002, 480.0, start + 10_000),
    )

    private fun GpxWorkout.credit(at: Long = start + 20_000) =
        workout.goalContribution(day, points, at, measureAscent = true)

    private fun Workout.credit(date: LocalDate = day, points: List<TrackPoint> = emptyList()) =
        goalContribution(date, points, start + 20_000, measureAscent = true)

    @Test
    fun targetsRequirePositiveFiniteAmountsAndIntegralCountsAndTime() {
        for (metric in GoalMetric.entries) {
            for (bad in listOf(0.0, -1.0, Double.POSITIVE_INFINITY, Double.NaN)) {
                assertThrows(IllegalArgumentException::class.java) { GoalTarget(metric, bad) }
            }
        }
        for (metric in listOf(WORKOUTS, ACTIVE_DAYS, ACTIVE_TIME)) {
            assertThrows(IllegalArgumentException::class.java) { GoalTarget(metric, 1.5) }
        }
        val goal = monthly.copy(target = GoalTarget(DISTANCE, 50.5))
        assertFalse(GoalProgress(goal, 50.49).reached)
        assertTrue(GoalProgress(goal, 50.5).reached)
        assertTrue(GoalProgress(goal, 55.0).reached)
    }

    @Test
    fun missedMonthsStartOnceAcrossTheYearAndOnlyTheSuccessorCanChange() {
        val march = january.plusMonths(2)
        val series = monthly.startThrough(march)
        assertEquals((0L..4L).map(december::plusMonths), series.map { it.month })
        for (row in series.dropLast(1)) {
            assertTrue(row.started)
            assertFalse(row.editable(march))
            assertFalse(row.removable(march))
            assertEquals(listOf(row), row.startThrough(march.plusMonths(1)))
        }
        val april = series.last()
        assertTrue(april.editable(march))
        assertTrue(april.removable(march))
        assertFalse(april.editable(april.month))
        val reduced = april.copy(target = april.target.copy(amount = 300_000.0))
        assertEquals(500_000.0, series[3].target.amount, 0.0)
        assertTrue(reduced.startThrough(april.month).all { it.target.amount == 300_000.0 })
    }

    @Test
    fun oneOffCanBeRemovedWhileActiveButNeverRewrittenOrRemovedAfterClosing() {
        val planned = monthly.copy(recurring = false)
        assertTrue(planned.editable(december.minusMonths(1)))
        assertFalse(planned.editable(december))
        val active = planned.startThrough(december).single()
        assertTrue(active.removable(december))
        assertFalse(active.editable(december))
        assertFalse(active.removable(january))
        assertFalse(active.copy(pendingDay = day).removable(december))
        assertFalse(active.copy(result = 0.0).removable(december))
    }

    @Test
    fun countsDistinctDaysAcrossSportsAndOnlyMeasuredAscent() {
        val points = gpxWorkout(listOf(route), CYCLING, start).points
        val rows = listOf(
            ride.credit(points = points)!!,
            ride.copy(id = 2, sport = WALKING).credit()!!,
            ride.copy(id = 3).credit(day.minusDays(1))!!,
        )
        fun total(metric: GoalMetric, sport: Sport? = null) = GoalTarget(metric, 1.0, sport).progress(rows)
        assertEquals(3.0, total(WORKOUTS), 0.0)
        assertEquals(2.0, total(ACTIVE_DAYS), 0.0)
        assertEquals(1.0, total(ACTIVE_DAYS, WALKING), 0.0)
        assertEquals(101.0, total(DISTANCE, CYCLING), 0.0)
        assertEquals(30_000.0, total(ACTIVE_TIME), 0.0)
        assertEquals(30.0, total(ASCENT), 0.0)
        assertEquals(0.0, total(ASCENT, WALKING), 0.0)
        assertEquals(0.0, total(WORKOUTS, RUNNING), 0.0)
    }

    @Test
    fun noFixRecordingNeedsActiveTimeAndOnlyContributesTimeCountAndDay() {
        val stationary = ride.copy(distanceMeters = 0.0)
        val rows = listOf(stationary.credit()!!)
        assertEquals(10_000.0, GoalTarget(ACTIVE_TIME, 1.0).progress(rows), 0.0)
        for (metric in listOf(WORKOUTS, ACTIVE_DAYS)) assertEquals(1.0, GoalTarget(metric, 1.0).progress(rows), 0.0)
        for (metric in listOf(DISTANCE, ASCENT)) assertEquals(0.0, GoalTarget(metric, 1.0).progress(rows), 0.0)
        assertNull(stationary.copy(activeMillis = 0).credit())
        assertNull(ride.copy(status = WorkoutStatus.RECORDING).credit())
        assertNull(ride.copy(status = WorkoutStatus.PAUSED).credit())
    }

    @Test
    fun importsNeedCompleteChronologicalTimingPositiveTimeAndDistanceAndNoFuturePoints() {
        fun imported(points: List<RoutePoint>) = gpxWorkout(listOf(points), RUNNING, start + 20_000)
        val gpx = imported(route)
        assertNull(gpx.credit(start + 9999))
        assertEquals(30.0, gpx.credit(start + 10_000)!!.ascentMeters)
        assertNull(imported(route.map { it.copy(recordedAt = null) }).credit())
        assertNull(imported(route.dropLast(1) + route.last().copy(recordedAt = null)).credit())
        assertNull(imported(route.reversed()).credit())
        assertNull(imported(route.map { it.copy(recordedAt = start) }).credit())
        assertNull(imported(route.map { it.copy(longitude = 6.0) }).credit())
        val outOfOrder = gpxWorkout(listOf(route.takeLast(2), route.take(2)), CYCLING, start)
        assertTrue(outOfOrder.workout.activeMillis > 0)
        assertNull(outOfOrder.credit())
        val noHeight = imported(route.map { it.copy(altitudeMeters = null) }).credit()
        assertNotNull(noHeight)
        assertNull(noHeight!!.ascentMeters)
    }

    @Test
    fun keepsFirstImportUnlessNativeTrackExistsEvenWithAnotherSportOrName() {
        val gpx = gpxWorkout(listOf(route), RUNNING, start)
        val first = gpx.credit()!!.copy(id = 1)
        val second = first.copy(id = 2, workoutId = 2, sport = WALKING)
        val native = ride.copy(id = 3, name = "ride").credit(points = gpx.points)!!.copy(id = 3)
        assertEquals(listOf(first), listOf(second, first).uniqueTraces())
        val selected = listOf(first, second, native).uniqueTraces()
        assertEquals(listOf(native), selected)
        assertEquals(0.0, GoalTarget(WORKOUTS, 1.0, RUNNING).progress(selected), 0.0)
        val later = gpxWorkout(listOf(route.map { it.copy(recordedAt = it.recordedAt!! + 1) }), RUNNING, start)
        val moved = gpxWorkout(listOf(route.map { it.copy(latitude = 45.0) }), RUNNING, start)
        assertEquals(5, listOf(first, later.credit()!!, moved.credit()!!, ride.credit()!!, ride.credit()!!).uniqueTraces().size)
    }

    @Test
    fun detachedContributionKeepsItsPriorityAndSharesTheDayWithSurvivingWorkouts() {
        val gpx = gpxWorkout(listOf(route), RUNNING, start)
        val first = gpx.credit()!!.copy(id = 1, workoutId = null)
        val duplicate = first.copy(id = 2, workoutId = 2, sport = CYCLING)
        val walk = ride.copy(id = 3, sport = WALKING).credit()!!.copy(id = 3)
        val active = GoalTarget(ACTIVE_DAYS, 2.0)
        val rows = listOf(duplicate, walk, first).uniqueTraces()
        assertEquals(2.0, GoalTarget(WORKOUTS, 2.0).progress(rows), 0.0)
        assertEquals(1.0, active.progress(rows), 0.0)
        assertEquals(1.0, active.copy(sport = RUNNING).progress(rows), 0.0)
        assertEquals(0.0, active.copy(sport = CYCLING).progress(rows), 0.0)
        assertEquals(1.0, active.progress(listOf(first, duplicate).uniqueTraces()), 0.0)
    }
}
