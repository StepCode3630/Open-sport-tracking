package org.ssmap

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileStatisticsTest {
    private val zone = ZoneId.of("Europe/Zurich")
    private val today = LocalDate.of(2026, 3, 29)
    private val all = StatisticsPeriod.AllTime

    private fun workout(id: Long, daysAgo: Long = 0, sport: Sport = Sport.CYCLING, meters: Double = 1000.0,
        millis: Long = 300_000L, hour: Int = 12): Workout {
        val start = today.minusDays(daysAgo).atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
        return Workout(id, sport, start, start + millis, WorkoutStatus.FINISHED,
            distanceMeters = meters, activeMillis = millis)
    }

    private fun history(vararg workouts: Workout) = StatisticsHistory(workouts.toList()) { emptyList() }

    private fun point(x: Int, seconds: Long, altitude: Double?, speed: Double? = null, segment: Int = 0) =
        TrackPoint(workoutId = 1, segment = segment, recordedAt = seconds * 1000, activeMillis = seconds * 1000,
            latitude = 0.0, longitude = Math.toDegrees(x / 6_371_000.0), altitudeMeters = altitude,
            accuracyMeters = 2f, speedMetersPerSecond = speed)

    @Test
    fun comparesEqualLocalDaysBySportWithoutReadingTracks() = runBlocking {
        val data = StatisticsHistory(listOf(
            workout(1, 1), workout(2, 0), workout(3, 29, hour = 23), workout(4, 57),
            workout(5, 2, Sport.RUNNING).copy(imported = true, activeMillis = 0),
            workout(6, 2).copy(imported = true, finishedAt = null),
            workout(7, 3).copy(status = WorkoutStatus.PAUSED), workout(8, 2, Sport.WALKING)
        )) { error("No GPS data required") }
        val (march, february) = data.compareMonths(setOf(Sport.CYCLING, Sport.RUNNING), zone, today)
        assertEquals(today.minusDays(1), march.through)
        assertEquals(LocalDate.of(2026, 2, 28), february.through)
        assertEquals(ActivityTotals(1, 1000.0, 300000), march.sports[Sport.CYCLING])
        assertEquals(ActivityTotals(1, 1000.0, 300000), february.sports[Sport.CYCLING])
        assertEquals(ActivityTotals(1, 1000.0), march.sports[Sport.RUNNING])
        assertEquals(ActivityTotals(), february.sports[Sport.RUNNING])
        assertNull(march.sports[Sport.WALKING])
    }

    @Test
    fun comparisonStopsAtTheSameDayAcrossNewYear() = runBlocking {
        val day = LocalDate.of(2026, 1, 10)
        val previous = day.minusMonths(1)
        val first = workout(1).copy(startedAt = previous.atStartOfDay(zone).toInstant().toEpochMilli())
        val later = first.copy(id = 2, startedAt = previous.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli())
        val months = history(first, later).compareMonths(setOf(Sport.CYCLING), zone, day)
        assertEquals(listOf(day, previous), months.map { it.through })
        assertEquals(1, months.last().sports.getValue(Sport.CYCLING).count)
    }

    @Test
    fun resolvesCalendarAndRollingPeriodsAcrossYearAndLeapDay() {
        val first = LocalDate.of(2026, 1, 1)
        assertEquals(LocalDate.of(2025, 12, 29)..first, StatisticsPeriod.ThisWeek.dates(first))
        assertEquals(first..first, StatisticsPeriod.ThisYear.dates(first))
        assertEquals(first..today, StatisticsPeriod.ThisYear.dates(today))
        assertEquals(today.withDayOfMonth(1)..today, StatisticsPeriod.ThisMonth.dates(today))
        assertEquals(LocalDate.of(2025, 12, 26)..first, StatisticsPeriod.Last7Days.dates(first))
        val march = LocalDate.of(2024, 3, 1)
        assertEquals(LocalDate.of(2024, 2, 1)..march, StatisticsPeriod.Last30Days.dates(march))
        assertEquals(first..today, StatisticsPeriod.Custom(first, today.plusDays(3)).dates(today))
        assertThrows(IllegalArgumentException::class.java) { StatisticsPeriod.Custom(today, first) }
    }

    @Test
    fun usesLocalDepartureAcrossMidnightAndTheShortSpringDayBeforeLoadingTracks() = runBlocking {
        val first = workout(1).copy(startedAt = Instant.parse("2026-03-28T23:00:00Z").toEpochMilli())
        val last = workout(2).copy(startedAt = Instant.parse("2026-03-29T21:59:59Z").toEpochMilli(),
            finishedAt = Instant.parse("2026-03-29T22:04:59Z").toEpochMilli())
        val reads = mutableListOf<Long>()
        val source = StatisticsHistory(listOf(last, first, first.copy(id = 3, startedAt = first.startedAt - 1),
            last.copy(id = 4, startedAt = last.startedAt + 1000), workout(5, sport = Sport.WALKING),
            workout(6).copy(status = WorkoutStatus.PAUSED), workout(7).copy(status = WorkoutStatus.RECORDING))) {
            reads.add(it)
            emptyList()
        }
        val period = StatisticsPeriod.Custom(today, today)
        val stats = source.calculate(period, setOf(Sport.CYCLING), zone, today)
        assertEquals(listOf(1L, 2L), reads)
        assertEquals(1, stats.activeDays)
        assertEquals(2, stats.byDay.getValue(today).count)
        assertEquals(stats.totals, stats.byWeekday[DayOfWeek.SUNDAY])
        assertEquals(7, stats.byWeekday.size)
        assertEquals(24, stats.byHour.size)
        assertEquals(300_000L, stats.byHour.getValue(23).activeMillis)
        assertEquals(1, stats.byHour.getValue(0).count)
        assertEquals(0, stats.byHour.getValue(2).count)
        val utc = source.calculate(period, setOf(Sport.CYCLING), ZoneId.of("UTC"), today)
        assertEquals(listOf(2L, 4L), utc.activities.map { it.workout.id })
        assertEquals(listOf(1L, 2L, 4L), reads)
    }

    @Test
    fun bothOccurrencesOfTheAutumnHourContributeOnceToTheSameDayAndHour() = runBlocking {
        val day = LocalDate.of(2026, 10, 25)
        val early = workout(2).copy(startedAt = Instant.parse("2026-10-25T00:30:00Z").toEpochMilli())
        val late = early.copy(id = 1, startedAt = early.startedAt + 3_600_000)
        val stats = history(late, early).calculate(StatisticsPeriod.ThisWeek, zone = zone, today = day)
        assertEquals(listOf(2L, 1L), stats.activities.map { it.workout.id })
        assertEquals(stats.totals, stats.byHour[2])
        assertEquals(1, stats.activeDays)
        assertEquals(2.0, stats.workoutsPerWeek)
    }

    @Test
    fun filtersSportsAndWeightsSpeedAndPaceUsingOnlyTimedDistances() = runBlocking {
        val fast = workout(2, 13, Sport.RUNNING, 3000.0, 600_000)
        val slow = workout(1, 2, Sport.RUNNING, 2000.0, 800_000)
        val partial = workout(3, 2, Sport.RUNNING, 5000.0, 0).copy(imported = true)
        val ride = workout(4, 1, Sport.CYCLING, 10_000.0, 1_000_000)
        val data = history(ride, slow, workout(5, 21, Sport.WALKING), partial, fast)
        val mixed = data.calculate(all, setOf(Sport.CYCLING, Sport.RUNNING), zone, today)
        assertEquals(ActivityTotals(4, 20_000.0, 2_400_000), mixed.totals)
        assertEquals(3, mixed.activeDays)
        assertEquals(2.0, mixed.workoutsPerWeek)
        assertEquals(5_000.0, mixed.averageDistanceMeters)
        assertEquals(10_000.0, mixed.longestDistanceMeters)
        assertEquals(800_000.0, mixed.averageActiveMillis)
        assertEquals(1_000_000L, mixed.longestActiveMillis)
        assertEquals(10.0, mixed.performance.getValue(Sport.CYCLING).averageMetersPerSecond)
        assertEquals(280.0, mixed.performance.getValue(Sport.RUNNING).averageSecondsPerKm)
        assertEquals(setOf(Sport.RUNNING, Sport.CYCLING), mixed.performance.keys)
        val run = data.calculate(all, setOf(Sport.RUNNING), zone, today)
        assertEquals(mixed.bySport[Sport.RUNNING], run.totals)
        assertEquals(1.5, run.workoutsPerWeek)
        assertEquals(ActivityTotals(2, 7000.0, 800_000), run.byDay[today.minusDays(2)])
        assertEquals(listOf(2L, 1L, 3L), run.activities.map { it.workout.id })
        assertEquals(listOf(3000.0, 5000.0, 10_000.0), run.activities.map { it.cumulative.distanceMeters })
        assertEquals(listOf(600_000L, 1_400_000L, 1_400_000L), run.activities.map { it.cumulative.activeMillis })
    }

    @Test
    fun anUndatedImportOnlyChangesTheAllTimeDistanceForItsSport() = runBlocking {
        val unknown = workout(1, meters = 5000.0, millis = 0).copy(imported = true, finishedAt = null)
        val source = StatisticsHistory(listOf(unknown, workout(2, 2, Sport.WALKING))) { id ->
            assertEquals(2L, id)
            emptyList()
        }
        val stats = source.calculate(all, zone = zone, today = today)
        assertEquals(mapOf(1L to 5000.0), stats.undatedDistances)
        assertEquals(ActivityTotals(1, 6000.0, 300_000), stats.totals)
        assertEquals(1000.0, stats.averageDistanceMeters)
        assertEquals(1000.0, stats.longestDistanceMeters)
        assertEquals(1000.0, stats.activities.single().cumulative.distanceMeters, 0.0)
        assertEquals(setOf(Sport.WALKING), stats.bySport.keys)
        assertEquals(setOf(today.minusDays(2)), stats.byDay.keys)
        assertEquals(7.0 / 3, stats.workoutsPerWeek)
        assertEquals(1000.0, source.calculate(StatisticsPeriod.ThisWeek, zone = zone, today = today).totals.distanceMeters, 0.0)
        assertTrue(source.calculate(all, setOf(Sport.WALKING), zone, today).undatedDistances.isEmpty())
        val onlyUnknown = source.calculate(all, setOf(Sport.CYCLING), zone, today)
        assertEquals(ActivityTotals(0, 5000.0), onlyUnknown.totals)
        assertNull(onlyUnknown.workoutsPerWeek)
        assertNull(onlyUnknown.averageDistanceMeters)
        assertTrue(onlyUnknown.byDay.isEmpty())
    }

    @Test
    fun respectsPeriodEdgesAndCountsEachActiveDateOnlyOnceForStreaks() = runBlocking {
        val source = history(workout(1, 8), workout(2, 7), workout(3, 6), workout(4, 2),
            workout(5, 1), workout(6, 1, Sport.RUNNING))
        val stats = source.calculate(all, zone = zone, today = today)
        assertEquals(5, stats.activeDays)
        assertEquals(3, stats.longestStreak)
        assertEquals(2, stats.currentStreak)
        val week = source.calculate(StatisticsPeriod.Last7Days, zone = zone, today = today)
        assertEquals(2, week.longestStreak)
        assertEquals(4.0, week.workoutsPerWeek)
        val before = source.calculate(StatisticsPeriod.Custom(today.minusDays(7), today.minusDays(5)), zone = zone, today = today)
        assertEquals(2, before.longestStreak)
        assertEquals(0, before.currentStreak)
        val through = source.calculate(StatisticsPeriod.Custom(today.minusDays(7), today.minusDays(6)), zone = zone, today = today)
        assertEquals(2, through.currentStreak)
        assertEquals(0, source.calculate(all, zone = zone, today = today.plusDays(1)).currentStreak)
        val empty = source.calculate(StatisticsPeriod.Custom(today, today), zone = zone, today = today)
        assertEquals(ActivityTotals(), empty.totals)
        assertEquals(0.0, empty.workoutsPerWeek)
        assertEquals(0, empty.currentStreak)
        assertEquals(0, empty.longestStreak)
        assertNull(empty.maximumGainMeters)
        assertNull(empty.averageActiveMillis)
    }

    @Test
    fun matchesDetailAcrossPausesGpsOutagesSpeedSpikesAndUnknownGrades() = runBlocking {
        val points = listOf(point(0, 0, 100.0, 4.0), point(40, 10, 104.0, 100.0),
            point(80, 20, 104.0, 4.0), point(120, 30, 100.0, 3.0),
            point(1000, 30, 450.0, 10.0, 1), point(1040, 40, 446.0, 10.0, 1),
            point(2000, 75, 150.0, 7.0, 1), point(2040, 85, null, 9.0, 1))
        val run = workout(1, sport = Sport.RUNNING, meters = 200.0, millis = 85_000)
        val paused = run.copy(finishedAt = run.startedAt + 130_000)
        val detail = WorkoutInsights(paused, WorkoutReplay(points))
        val stats = StatisticsHistory(listOf(paused)) { points }.calculate(all, zone = zone, today = today)
        val pace = stats.performance.getValue(Sport.RUNNING)
        assertEquals(ActivityTotals(1, 200.0, 85_000, 4.0, 8.0), stats.totals)
        assertEquals(detail.average, pace.averageMetersPerSecond)
        assertEquals(detail.replay.fastest?.medianSpeed, pace.peakMetersPerSecond)
        assertEquals(250.0, pace.bestSecondsPerKm)
        assertEquals(detail.replay.samples.last().frame.elevationGainMeters, stats.totals.gainMeters)
        assertEquals(detail.replay.elevationLossMeters, stats.totals.lossMeters)
        assertEquals(detail.replay.analyze().minimum, stats.minimumAltitudeMeters)
        assertEquals(detail.landmarks.getValue(Landmark.SUMMIT).frame.altitudeMeters, stats.maximumAltitudeMeters)
        assertEquals(detail.terrain, stats.terrainMeters)
        assertEquals(40.0, stats.terrainMeters.getValue(TrackBand.HIGH), .001)
        assertEquals(80.0, stats.terrainMeters.getValue(TrackBand.LOW), .001)
        assertEquals(40.0, stats.terrainMeters.getValue(TrackBand.MIDDLE), .001)
        assertEquals(40.0, stats.terrainMeters.getValue(TrackBand.UNKNOWN), .001)
    }

    @Test
    fun separatesZeroMeasurementsFromMissingTimeAltitudeAndTerrain() = runBlocking {
        val undatedPoint = RoutePoint(46.0, 6.0, 100.0)
        val datedPoint = RoutePoint(46.0, 6.01, 140.0, workout(1, 1).startedAt)
        val partial = gpxWorkout(listOf(listOf(undatedPoint, datedPoint)), Sport.CYCLING, workout(1).startedAt)
        val data = StatisticsHistory(listOf(partial.workout.copy(id = 1), workout(2), workout(3, millis = 0))) { id ->
            when (id) {
                1L -> partial.points
                2L -> listOf(point(0, 0, 0.0), point(40, 5, 0.0))
                else -> emptyList()
            }
        }
        val onlyPartial = data.calculate(StatisticsPeriod.Custom(today.minusDays(1), today.minusDays(1)), zone = zone, today = today)
        assertEquals(40.0, onlyPartial.totals.gainMeters)
        assertNull(onlyPartial.totals.activeMillis)
        assertNull(onlyPartial.longestActiveMillis)
        assertNull(onlyPartial.performance.getValue(Sport.CYCLING).averageMetersPerSecond)
        assertNull(onlyPartial.performance.getValue(Sport.CYCLING).peakMetersPerSecond)
        assertEquals(setOf(TrackBand.UNKNOWN), onlyPartial.terrainMeters.keys)
        val stats = data.calculate(all, zone = zone, today = today)
        assertEquals(150_000.0, stats.averageActiveMillis)
        assertEquals(0.0, stats.minimumAltitudeMeters)
        assertEquals(140.0, stats.maximumAltitudeMeters)
        assertEquals(0.0, stats.totals.lossMeters)
        assertEquals(20.0, stats.averageGainMeters)
        assertEquals(40.0, stats.maximumGainMeters)
        assertEquals(0.0, stats.byDay.getValue(today).gainMeters)
        assertEquals(40.0, stats.byHour.getValue(12).gainMeters)
        assertEquals(40.0, stats.activities.last().cumulative.gainMeters)
        assertEquals(0.0, stats.terrainMeters[TrackBand.HIGH])
        assertNull(stats.activities.last().track.gainMeters)
    }

    @Test
    fun reusesMeasurementsAfterEditsAndDropsRemovedWorkouts() = runBlocking {
        val reads = mutableListOf<Long>()
        val first = workout(1, 1)
        val source = StatisticsHistory(listOf(first, workout(2))) { id ->
            reads.add(id)
            listOf(point(0, 0, 0.0), point(40, 5, id.toDouble()))
        }
        val initial = source.calculate(all, zone = zone, today = today)
        val edited = first.copy(sport = Sport.RUNNING, favorite = true)
        val next = source.updated(listOf(edited, workout(3))).calculate(all, zone = zone, today = today)
        assertEquals(listOf(1L, 2L, 3L), reads)
        assertEquals(listOf(edited, workout(3)), next.activities.map { it.workout })
        assertEquals(1.0, next.bySport.getValue(Sport.RUNNING).gainMeters)
        assertEquals(3.0, next.bySport.getValue(Sport.CYCLING).gainMeters)
        assertEquals(4.0, next.totals.gainMeters)
        assertEquals(3.0, initial.totals.gainMeters)
    }

    @Test
    fun overlappingQueriesReadEachFinishedTrackOnceAndRecoverFromFailedReads() = runBlocking {
        val rows = (1L..1000L).map { workout(it, daysAgo = it - 1) }
        var reads = 0
        val source = StatisticsHistory(rows) {
            reads++
            if (reads == 1) error("Read failed")
            emptyList()
        }
        assertTrue(runCatching { source.calculate(all, zone = zone, today = today) }.isFailure)
        val periods = listOf(all, StatisticsPeriod.Last30Days, StatisticsPeriod.ThisWeek, all)
        val results = periods.map { async { source.calculate(it, zone = zone, today = today) } }.awaitAll()
        assertEquals(listOf(1000, 30, 7, 1000), results.map { it.totals.count })
        assertEquals(1001, reads)
        assertEquals(results.first().activities, results.last().activities)
    }
}
