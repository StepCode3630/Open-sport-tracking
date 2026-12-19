package org.ssmap

import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.ssmap.GoalMetric.*
import org.ssmap.RecordEvent.*
import org.ssmap.Sport.*

class ProfileProgressTest {
    private val month = YearMonth.of(2028, 2)
    private val current = MonthlyGoal("a", month, GoalTarget(DISTANCE, 5000.0), recurring = true, started = true)

    @Test
    fun targetsAcceptFrenchDecimalsAndKeepExactMetresAndSeconds() {
        assertEquals(21097.5, parseTarget(DISTANCE, "21,0975"))
        assertEquals(1001.0, parseTarget(DISTANCE, "1.001"))
        assertEquals("21,0975", targetNumber(DISTANCE, 21097.5))
        assertEquals(20.5, parseTarget(ASCENT, "20,5"))
        assertEquals(12.0, parseTarget(WORKOUTS, "12"))
        for (bad in listOf("", "NaN", "1e309", "1f", "-3", "0", "1,2.3")) assertNull(parseTarget(DISTANCE, bad))
        assertNull(parseTarget(WORKOUTS, "1,2"))
        assertEquals(3723000L, targetTime("1", "02", "03"))
        assertEquals(30000L, targetTime("", "", "30"))
        assertNull(targetTime("", "60", ""))
        assertNull(targetTime("", "", "60"))
        assertNull(targetTime("0", "0", "0"))
        assertNull(targetTime("99999999999999", "", ""))
    }

    @Test
    fun activeDaysRespectTheFirstMonthButRecurringGoalsAllowShortMonths() {
        val leap = GoalTarget(ACTIVE_DAYS, 29.0)
        assertTrue(leap.validFor(month, false))
        assertFalse(leap.validFor(month.plusYears(1), false))
        assertFalse(leap.copy(amount = 30.0).validFor(month, false))
        assertTrue(leap.copy(amount = 31.0).validFor(month, true))
        assertFalse(leap.copy(amount = 32.0).validFor(month, true))
        assertTrue(GoalTarget(WORKOUTS, 40.0).validFor(month, false))
    }

    @Test
    fun aSeriesOnlyChangesThroughItsOwnUnstartedOccurrence() {
        val next = current.copy(month = month.plusMonths(1), started = false)
        val past = current.copy(month = month.minusMonths(1), result = 0.0)
        val other = next.copy(seriesId = "b")
        val rows = listOf(other, past, current, next).map { GoalProgress(it, 0.0) }
        assertEquals(next, current.scheduledChange(rows, month))
        assertEquals(next, next.scheduledChange(rows, month))
        assertNull(current.scheduledChange(rows.dropLast(1), month))
        assertNull(past.scheduledChange(rows, month))
        assertNull(current.copy(recurring = false).scheduledChange(rows, month))
        assertNull(next.scheduledChange(rows, next.month))
    }

    @Test
    fun dashboardKeepsAllSportProgressAndFiltersOnlySpecificGoals() {
        val sports = setOf(WALKING, RUNNING)
        val all = GoalProgress(current, 2400.0)
        val bike = all.copy(goal = current.copy(target = current.target.copy(sport = CYCLING)))
        val run = all.copy(goal = current.copy(target = current.target.copy(sport = RUNNING)))
        assertEquals(listOf(all, run), listOf(all, bike, run).filter { it.visibleIn(month, sports) })
        assertFalse(all.visibleIn(month.minusMonths(1), sports))
        assertEquals(2400.0, all.value, 0.0)
    }

    @Test
    fun onlyMatchingPositiveContributionsAppearAndRetainedDaysStillCountOnce() {
        val a = GoalContribution(1, null, month.atDay(1), RUNNING, false, null, 300.0, 1000, null)
        val b = a.copy(id = 2, workoutId = 2, distanceMeters = 0.0)
        val c = b.copy(id = 3, workoutId = 3, sport = WALKING)
        val rows = listOf(a, b, c)
        val target = GoalTarget(DISTANCE, 300.0, RUNNING)
        assertEquals(listOf(a), rows.filter(target::includes))
        val days = target.copy(metric = ACTIVE_DAYS, amount = 1.0)
        assertEquals(listOf(a, b), rows.filter(days::includes))
        assertEquals(1.0, days.progress(rows), 0.0)
        assertFalse(target.copy(metric = ASCENT).includes(a))
    }

    @Test
    fun perSportCustomEventsExcludePresetsAndUnreadableKeys() {
        val keys = setOf("bad", "fastest:NaN", "time", "farthest:0", "fastest:20000.0", "farthest:90000")
        assertEquals(setOf(Farthest(90000)), customRecordEvents(CYCLING, keys))
        assertEquals(setOf(Farthest(90000), Fastest(20000.0)), customRecordEvents(WALKING, keys))
    }

    @Test
    fun recentBestsUseTheLatestImprovementForEachEventIncludingDetachedOnes() {
        val old = PersonalRecord(LongestDistance, WALKING, 300, 1, 1)
        val best = old.copy(value = 600, startedAt = 4, workoutId = null)
        val time = old.copy(event = LongestActiveTime, startedAt = 3)
        val gain = old.copy(event = GreatestAscent, startedAt = 2)
        val effort = old.copy(event = Fastest(100.0))
        val history = listOf(old, time, gain, effort, best).groupBy { it.event }
        assertEquals(listOf(best, time, gain), history.recent())
    }
}
