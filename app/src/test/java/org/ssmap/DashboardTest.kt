package org.ssmap

import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.ssmap.DashboardValue.*

class DashboardTest {
    @Test
    fun hidingPreservesSettingsAndOrderForFiguresAndSummaries() {
        val blocks = defaultDashboard.insert(BlockFamily.RECORDS).insert(BlockFamily.GOALS)
        val hidden = blocks.map { it.copy(hidden = true) }
        val restored = restoreDashboard(hidden.joinToString("\n") { it.encode() })
        assertEquals(hidden, restored)
        assertEquals(blocks, restored.map { it.copy(hidden = false) })
    }

    @Test
    fun personalizedLayoutsKeepUnicodeTitlesSectionsAndWidthAcrossReloads() {
        val first = defaultDashboard[2].copy(title = "Sorties | été : 🚲", heading = "Semaine\n1", collapsed = true, half = true)
        val summary = DashboardBlock(8, BlockFamily.RECORDS, title = "Mes records", hidden = true)
        val blocks = listOf(first, summary)
        assertEquals(blocks, restoreDashboard(blocks.joinToString("\n") { it.encode() }))
        assertTrue(first.supportsHalf)
        assertFalse(first.display(DashboardChart.LINE).supportsHalf)
        assertFalse(summary.supportsHalf)
        assertEquals(first.copy(id = 9, heading = "", collapsed = false), blocks.insert(first.family, 0)[1])
        assertNull(DashboardBlock.decode("v2:!:!:true:true:0|GOALS"))
        assertEquals("8|RECORDS", DashboardBlock(8, BlockFamily.RECORDS).encode())
    }

    @Test
    fun templatesRoundTripWithoutDroppingAnyBlocks() {
        for (template in DashboardTemplate.entries) {
            val blocks = template.blocks()
            assertTrue(blocks.isNotEmpty())
            assertEquals(blocks, restoreDashboard(blocks.joinToString("\n") { it.encode() }))
        }
        assertEquals(listOf(TIME, DISTANCE, COUNT), DashboardTemplate.MULTISPORT.blocks().map { it.series })
    }

    private val today = LocalDate.of(2026, 3, 4)
    private val month = StatisticsPeriod.ThisMonth
    private val fixed = StatisticsPeriod.Custom(today.minusDays(7), today)

    @Test
    fun firstVisitAndAnIntentionallyEmptyDashboardAreDistinct() {
        val defaults = restoreDashboard(null)
        assertEquals(listOf(BlockFamily.DURATION, BlockFamily.DISTANCE, BlockFamily.ACTIVITIES,
            BlockFamily.ELEVATION, BlockFamily.DISTRIBUTION), defaults.map { it.family })
        assertEquals(listOf(DashboardChart.BARS, DashboardChart.LINE, DashboardChart.NONE,
            DashboardChart.NONE, DashboardChart.PIE), defaults.map { it.chart })
        assertEquals(TIME, defaults.last().series)
        assertTrue(defaults.all { it.period == null })
        assertTrue(restoreDashboard("").isEmpty())
        assertEquals(defaults, restoreDashboard("unknown"))
    }

    @Test
    fun duplicatesKeepIndependentPeriodsAndCanBeReorderedAndRestored() {
        val blocks = defaultDashboard.insert(BlockFamily.DISTANCE, 1).move(2, 0)
        val copy = blocks[0].copy(period = fixed, figures = emptySet(), cumulative = true)
        blocks[0] = copy
        val restored = restoreDashboard(blocks.joinToString("\n") { it.encode() })
        assertEquals(blocks, restored)
        assertNotEquals(restored[0].id, restored[2].id)
        assertEquals(fixed, restored[0].period)
        assertNull(restored[2].period)
        assertEquals(setOf(DISTANCE), restored[2].figures)
        assertEquals(setOf(fixed, month), restored.map { it.period ?: month }.toSet())
        assertFalse(restored[0].display(DashboardChart.NONE).figures.isEmpty())
        assertEquals(5, (restored - restored.first()).size)
    }

    @Test
    fun copiesAndResetsAreScopedToOneLayout() {
        val multi = setOf(Sport.CYCLING, Sport.WALKING)
        val general = dashboardKey(Sport.entries.singleOrNull())
        assertEquals(general, dashboardKey(multi.singleOrNull()))
        val keys = Sport.entries.map { dashboardKey(it) } + general
        assertEquals(4, keys.distinct().size)
        val saved = keys.associateWith { defaultDashboard }.toMutableMap()
        val run = dashboardKey(Sport.RUNNING)
        val walk = dashboardKey(Sport.WALKING)
        saved[run] = defaultDashboard.insert(BlockFamily.STREAKS)
        saved[walk] = restoreDashboard(saved.getValue(run).joinToString("\n") { it.encode() })
        saved[run] = defaultDashboard
        assertEquals(BlockFamily.STREAKS, saved.getValue(walk).last().family)
        assertEquals(5, saved.getValue(general).size)
        assertEquals(5, saved.getValue(run).size)
    }

    @Test
    fun validLayoutsAndDatesRoundTripAndInvalidFieldsDoNotHideOtherBlocks() {
        for (period in relativePeriods.keys + fixed) assertEquals(period, decodePeriod(period.encodePeriod()))
        assertNull(decodePeriod("2026-02-29/2026-03-01"))
        assertNull(decodePeriod("2026-03-01/2026-02-28"))
        for (family in BlockFamily.entries) {
            val block = DashboardBlock(7, family, period = month.takeIf { family.section == null })
            for (chart in block.charts) {
                val configured = block.display(chart)
                assertEquals(configured, DashboardBlock.decode(configured.encode()))
            }
        }
        val distribution = DashboardBlock(8, BlockFamily.DISTRIBUTION, chart = DashboardChart.PIE,
            group = DistributionGroup.HOUR, series = GAIN, period = fixed)
        val invalid = defaultDashboard.first().copy(chart = DashboardChart.PIE).encode()
        assertEquals(listOf(distribution), restoreDashboard("$invalid\n${distribution.encode()}\n${distribution.encode()}"))
    }

    @Test
    fun recordsAndGoalsKeepTheirOwnScopeAcrossDuplicatesAndReordering() {
        val blocks = defaultDashboard.insert(BlockFamily.RECORDS).insert(BlockFamily.GOALS)
            .move(6, 0).insert(BlockFamily.RECORDS, 6)
        assertEquals(ProfileSection.GOALS, blocks.first().family.section)
        assertEquals(ProfileSection.RECORDS, blocks.last().family.section)
        assertEquals(blocks, restoreDashboard(blocks.joinToString("\n") { it.encode() }))
        assertNull(DashboardBlock.decode("2|GOALS|invalid"))
        assertNull(DashboardBlock.decode("1|DISTANCE"))
    }

    private fun row(id: Long, daysAgo: Long, distance: Double, sport: Sport = Sport.RUNNING): Workout {
        val date = today.minusDays(daysAgo).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        return Workout(id, sport, date, date + 200_000, WorkoutStatus.FINISHED,
            activeMillis = 200_000, distanceMeters = distance)
    }

    @Test
    fun duplicateDistanceBlocksUseTheirOwnPeriodsAndNeverPlotUndatedDistances() = runBlocking {
        val history = StatisticsHistory(listOf(row(1, 6, 1200.0), row(2, 1, 400.0),
            row(3, 0, 500.0).copy(imported = true, finishedAt = null))) { emptyList() }
        val global = StatisticsPeriod.AllTime
        val first = defaultDashboard[1]
        val second = first.copy(period = month)
        suspend fun stats(block: DashboardBlock) = history.calculate(block.period ?: global,
            zone = ZoneOffset.UTC, today = today)
        assertEquals(2100.0, stats(first).figure(DISTANCE, first.family))
        assertEquals(400.0, stats(second).figure(DISTANCE, second.family))
        assertEquals(listOf(1200.0, 400.0), stats(first).timeline(first).map { it.value })
        assertEquals(listOf(1200.0, 1600.0), stats(first).timeline(first.copy(cumulative = true)).map { it.value })
        assertEquals(400.0, stats(second).timeline(second).single().value)
    }

    @Test
    fun timeGapsPaceAndActiveDaysUseMeasuredDataOnly() = runBlocking {
        val history = StatisticsHistory(listOf(row(1, 2, 1000.0),
            row(2, 1, 5000.0).copy(imported = true, activeMillis = 0),
            row(3, 1, 2000.0, Sport.CYCLING), row(4, 0, 500.0))) { emptyList() }
        val stats = history.calculate(month, zone = ZoneOffset.UTC, today = today)
        val time = defaultDashboard.first().copy(cumulative = true)
        val speeds = DashboardBlock(5, BlockFamily.PERFORMANCE)
        assertEquals(listOf(200000.0, null, 400000.0, 600000.0), stats.timeline(time).map { it.value })
        assertEquals(listOf(200.0, null, 400.0), stats.timeline(speeds, Sport.RUNNING).map { it.value })
        assertEquals(10.0, stats.timeline(speeds, Sport.CYCLING).single().value)
        assertEquals(listOf(1.0, 2.0, 1.0), stats.timeline(defaultDashboard[2]).map { it.value })
        assertEquals(listOf(1.0, 3.0, 4.0), stats.timeline(defaultDashboard[2].copy(cumulative = true)).map { it.value })
        assertEquals(3.0, stats.figure(CURRENT, BlockFamily.STREAKS))
        assertNull(stats.figure(LOW, BlockFamily.ALTITUDE))
    }

    @Test
    fun allOfferedFiguresAndSeriesUseCompatibleMeasurements() = runBlocking {
        val history = StatisticsHistory(listOf(row(1, 2, 40.0), row(2, 0, 40.0))) { id ->
            listOf(10.0, 15.0).mapIndexed { index, height ->
                TrackPoint(workoutId = id, segment = 0, recordedAt = index * 5000L, activeMillis = index * 5000L,
                    latitude = 0.0, longitude = Math.toDegrees(index * 40.0 / 6_371_000.0),
                    altitudeMeters = height, accuracyMeters = 2f, speedMetersPerSecond = 8.0)
            }
        }
        val stats = history.calculate(month, zone = ZoneOffset.UTC, today = today)
        for (family in BlockFamily.entries) {
            if (family == BlockFamily.DISTRIBUTION) {
                for (value in family.figures) assertEquals(stats.totals.measure(value),
                    stats.bySport.getValue(Sport.RUNNING).measure(value))
                continue
            }
            val sport = Sport.RUNNING.takeIf { family == BlockFamily.PERFORMANCE }
            for (value in family.figures) {
                val amount = stats.figure(value, family, sport)
                if (value == PEAK) assertNull(amount) else assertTrue(amount != null)
            }
            if (family == BlockFamily.STREAKS) continue
            for (value in family.series) {
                val block = DashboardBlock(1, family, chart = DashboardChart.LINE, series = value)
                assertEquals(2, stats.timeline(block, sport).size)
                if (block.canAccumulate) assertEquals(stats.figure(value, family),
                    stats.timeline(block.copy(cumulative = true)).last().value)
            }
        }
        assertEquals(10.0, stats.figure(GAIN, BlockFamily.ELEVATION))
        assertEquals(80.0, requireNotNull(stats.figure(UPHILL, BlockFamily.TERRAIN)), .001)
    }
}
