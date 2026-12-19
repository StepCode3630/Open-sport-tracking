package org.ssmap

import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.ssmap.RecordEvent.*
import org.ssmap.Sport.*

class PersonalRecordsTest {
    private val km = Fastest(1000.0)
    private val minute = Farthest(60_000)
    private val totals = setOf(LongestDistance, LongestActiveTime)

    private fun workout(id: Long, meters: Double, millis: Long, sport: Sport = RUNNING, start: Long = id * 100_000) =
        Workout(id, sport, start, start + millis, WorkoutStatus.FINISHED, activeMillis = millis, distanceMeters = meters)

    private fun fix(meters: Double, millis: Long, segment: Int = 0, altitude: Double? = null) =
        TrackPoint(workoutId = 1, segment = segment, recordedAt = millis, activeMillis = millis,
            latitude = 0.0, longitude = Math.toDegrees(meters / 6_371_000), altitudeMeters = altitude,
            accuracyMeters = 1f, speedMetersPerSecond = null)

    @Test
    fun defaultAndCustomEventsKeepDistinctPositiveTargets() {
        val common = totals + setOf(GreatestAscent, km, Fastest(5000.0), Fastest(10_000.0), Fastest(21_097.5),
            Fastest(42_195.0), Farthest(900_000), Farthest(1_800_000), Farthest(3_600_000))
        assertEquals(common, defaultRecordEvents(RUNNING))
        assertEquals(common, defaultRecordEvents(WALKING))
        assertEquals(common + setOf(Fastest(20_000.0), Fastest(50_000.0), Fastest(100_000.0)), defaultRecordEvents(CYCLING))
        for (invalid in listOf(0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            assertThrows(IllegalArgumentException::class.java) { Fastest(invalid) }
        }
        assertThrows(IllegalArgumentException::class.java) { Farthest(0) }
        assertThrows(IllegalArgumentException::class.java) { Farthest(-1) }
    }

    @Test
    fun onlyFinishedNativeWorkoutsOfTheRequestedSportCanSetRecords() = runBlocking {
        val native = workout(1, 1000.0, 60_000)
        val other = workout(2, 2000.0, 120_000, WALKING)
        val gpx = workout(3, 10_000.0, 360_000).copy(imported = true)
        val history = StatisticsHistory(listOf(other, gpx, gpx.copy(id = 4, activeMillis = 0),
            gpx.copy(id = 5, activeMillis = 0, finishedAt = null), native,
            native.copy(id = 6, status = WorkoutStatus.PAUSED), native.copy(id = 7, status = WorkoutStatus.RECORDING))) {
            assertEquals(native.id, it)
            listOf(fix(0.0, 0), fix(500.0, 30_000), fix(1000.0, 60_000))
        }
        val records = history.records(RUNNING)
        assertEquals(setOf(LongestDistance, LongestActiveTime, km), records.keys)
        assertEquals(PersonalRecord(km, RUNNING, 60, native.startedAt, 1), records.getValue(km).single())
        assertTrue(history.records(CYCLING).isEmpty())
        assertEquals(2L, history.records(WALKING, totals).getValue(LongestDistance).single().workoutId)
    }

    @Test
    fun wholeWorkoutRecordsRoundBeforeComparingAndIgnoreStationaryTime() = runBlocking {
        val first = workout(2, 1000.1, 61_500, start = 100)
        val tie = workout(3, 1000.4, 62_499, start = 100)
        val next = workout(1, 1000.5, 62_500, start = 200)
        val source = StatisticsHistory(listOf(next, tie, first, workout(4, 0.0, 90_000),
            workout(5, Double.NaN, 120_000), workout(6, 0.0, 0))) { error("No track needed for totals") }
        val records = source.records(RUNNING, totals)
        for (progress in records.values) assertEquals(listOf(2L, 1L), progress.map { it.workoutId })
        assertEquals(listOf(1000L, 1001L), records.getValue(LongestDistance).map { it.value })
        assertEquals(listOf(62L, 63L), records.getValue(LongestActiveTime).map { it.value })
        assertTrue(StatisticsHistory(listOf(workout(7, 0.0, 900_000))) { emptyList() }.records(RUNNING).isEmpty())
    }

    @Test
    fun fastestAndFarthestKeepTheFirstTieAndOnlyImproveInTheRightDirection() = runBlocking {
        val rows = listOf(60_300L, 60_100L, 67_000L, 59_400L).mapIndexed { i, time ->
            workout(i + 1L, 1000.0, time)
        }
        val history = StatisticsHistory(rows.reversed()) { id ->
            val time = rows.single { it.id == id }.activeMillis
            (0..4).map { fix(250.0 * it, time * it / 4) }
        }
        val records = history.records(RUNNING, setOf(km, Farthest(1000)))
        assertEquals(listOf(1L, 4L), records.getValue(km).map { it.workoutId })
        assertEquals(listOf(60L, 59L), records.getValue(km).map { it.value })
        assertEquals(listOf(17L), records.getValue(Farthest(1000)).map { it.value })
    }

    @Test
    fun ascentUsesDetailFilteringAndSkipsMissingOrZeroGain() = runBlocking {
        val tracks = listOf(emptyList(), listOf(fix(0.0, 0, altitude = 10.0), fix(20.0, 1000, altitude = 10.0)),
            listOf(fix(0.0, 0, altitude = 100.0), fix(10.0, 1000, altitude = 250.0), fix(20.0, 2000, altitude = 110.0),
                fix(40.0, 3000, 1, 300.0), fix(50.0, 4000, 1, 304.5)))
        val source = StatisticsHistory(tracks.indices.map { workout(it.toLong(), 30.0, 4000) }) { tracks[it.toInt()] }
        val stats = source.calculate(StatisticsPeriod.AllTime, zone = ZoneOffset.UTC, today = LocalDate.of(2026, 1, 1))
        assertEquals(14.5, stats.maximumGainMeters)
        val record = source.records(RUNNING, setOf(GreatestAscent)).getValue(GreatestAscent).single()
        assertEquals(15L, record.value)
        assertEquals(2L, record.workoutId)
    }

    @Test
    fun cyclingCoversEveryPresetIncludingExactAndFractionalDistances() = runBlocking {
        val source = StatisticsHistory(listOf(workout(1, 100_000.0, 6_000_000, CYCLING))) {
            (0..200).map { fix(it * 500.0, it * 30_000L) }
        }
        val records = source.records(CYCLING)
        assertEquals(defaultRecordEvents(CYCLING) - GreatestAscent, records.keys)
        assertEquals(1266L, records.getValue(Fastest(21_097.5)).single().value)
        assertEquals(2532L, records.getValue(Fastest(42_195.0)).single().value)
        assertEquals(6000L, records.getValue(Fastest(100_000.0)).single().value)
        assertEquals(15_000L, records.getValue(Farthest(900_000)).single().value)
        assertEquals(60_000L, records.getValue(Farthest(3_600_000)).single().value)
    }

    @Test
    fun removingAndReclassifyingWinnersRebuildsBothHistoriesFromAllCandidates() = runBlocking {
        val rows = listOf(1000.0, 1700.0, 1400.0, 1600.0, 1600.3).mapIndexed { i, meters ->
            workout(i + 1L, meters, 60_000)
        } + workout(6, 1300.0, 60_000, WALKING)
        var reads = 0
        val source = StatisticsHistory(rows) { id ->
            reads++
            val distance = rows.single { it.id == id }.distanceMeters
            listOf(fix(0.0, 0), fix(distance / 2, 30_000), fix(distance, 60_000))
        }
        suspend fun ids(history: StatisticsHistory, sport: Sport) =
            history.records(sport, setOf(minute)).getValue(minute).map { it.workoutId }
        assertEquals(listOf(1L, 2L), ids(source, RUNNING))
        assertEquals(listOf(6L), ids(source, WALKING))
        val edited = source.updated(rows.map { if (it.id == 2L) it.copy(sport = WALKING) else it })
        assertEquals(listOf(1L, 3L, 4L), ids(edited, RUNNING))
        assertEquals(listOf(2L), ids(edited, WALKING))
        val deleted = edited.updated(rows.filterNot { it.id == 2L || it.id == 4L })
        assertEquals(listOf(6L), ids(deleted, WALKING))
        assertEquals(listOf(1L, 3L, 5L), ids(deleted, RUNNING))
        assertEquals(6, reads)
    }

    @Test
    fun concurrentQueriesShareMeasurementsAndFailuresRemainRetryable() = runBlocking {
        var reads = 0
        val source = StatisticsHistory(listOf(workout(1, 1000.0, 60_000))) {
            if (++reads == 1) error("Failed read")
            listOf(fix(0.0, 0), fix(500.0, 30_000), fix(1000.0, 60_000))
        }
        assertTrue(runCatching { source.records(RUNNING) }.isFailure)
        val first = async { source.records(RUNNING) }
        val second = async { source.records(RUNNING) }
        assertEquals(first.await(), second.await())
        source.calculate(StatisticsPeriod.AllTime)
        assertEquals(2, reads)
        val custom = setOf(km, Fastest(750.0), Farthest(15_000))
        val added = source.records(RUNNING, custom)
        assertEquals(45L, added.getValue(Fastest(750.0)).single().value)
        assertEquals(250L, added.getValue(Farthest(15_000)).single().value)
        assertEquals(added, source.records(RUNNING, custom))
        assertEquals(3, reads)
        assertNull(added[LongestDistance])
    }

    @Test
    fun storedEventsRoundTripExactTargetsAndKeepTimeDistinctFromDistance() {
        val codec = RecordEvents()
        val events = defaultRecordEvents(CYCLING) + setOf(Fastest(3456.125), Farthest(3456))
        assertEquals(events, events.map { codec.decode(codec.encode(it)) }.toSet())
        assertThrows(IllegalStateException::class.java) { codec.decode("invalid") }
    }

    @Test
    fun deletionOffersOnlyRecordsSetByThatWorkoutIncludingSupersededCustomEfforts() = runBlocking {
        val rows = listOf(1000.0, 1300.0, 1300.1, 1500.0).mapIndexed { index, distance ->
            workout(index + 1L, distance, 60_000)
        }
        val source = StatisticsHistory(rows) { id ->
            val distance = rows.single { it.id == id }.distanceMeters
            listOf(fix(0.0, 0), fix(distance / 2, 30_000), fix(distance, 60_000))
        }
        val events = totals + setOf(minute, Fastest(750.0))
        val progression = source.records(RUNNING, events)
        for (row in rows) {
            val expected = progression.values.flatten().filter { it.workoutId == row.id }
                .map { RetainedRecord(it.event, it.sport, it.value, it.startedAt) }
            assertEquals(expected.toSet(), source.recordsSetBy(row, events).toSet())
        }
        assertEquals(setOf(LongestDistance, minute, Fastest(750.0)), source.recordsSetBy(rows[1], events).map { it.event }.toSet())
        assertTrue(source.recordsSetBy(rows[2], events).isEmpty())
        assertTrue(source.recordsSetBy(rows[3].copy(imported = true), events).isEmpty())
        assertTrue(source.recordsSetBy(rows[3].copy(status = WorkoutStatus.PAUSED), events).isEmpty())
    }

    @Test
    fun retainedValuesCompeteWithSurvivingWorkoutsWithoutRestoringLinksOrDashboardTotals() = runBlocking {
        val first = workout(1, 1000.0, 60_000)
        val tied = workout(3, 2000.0, 60_000)
        val last = workout(4, 3000.0, 60_000)
        val saved = listOf(
            RetainedRecord(LongestDistance, RUNNING, 2000, 200_000),
            RetainedRecord(LongestDistance, WALKING, 5000, 200_000),
            RetainedRecord(km, RUNNING, 30, 200_000),
        )
        val source = StatisticsHistory(listOf(last, tied, first), saved) { emptyList() }
        val records = source.records(RUNNING)
        assertEquals(listOf(1L, null, 4L), records.getValue(LongestDistance).map { it.workoutId })
        assertEquals(PersonalRecord(km, RUNNING, 30, 200_000, null), records.getValue(km).single())
        assertTrue(source.recordsSetBy(tied, totals).isEmpty())
        assertEquals(6000.0, source.calculate(StatisticsPeriod.AllTime).totals.distanceMeters, 0.0)
        val updated = source.updated(listOf(first, tied))
        assertNull(updated.records(RUNNING, totals).getValue(LongestDistance).last().workoutId)
        assertEquals(5000L, updated.records(WALKING).getValue(LongestDistance).single().value)
        assertTrue(updated.records(CYCLING).isEmpty())
        assertEquals(2000L, source.updated(emptyList()).records(RUNNING).getValue(LongestDistance).single().value)
    }
}
