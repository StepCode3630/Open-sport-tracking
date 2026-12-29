package org.ssmap

import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class AssistantContextTest {
    private val today = LocalDate.of(2026, 12, 29)
    private val profile = ProfileIdentity("Alice", "", "", "private", null, null, null, null)
    private fun ride(id: Long, date: String, km: Double): Workout {
        val start = LocalDate.parse(date).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        return Workout(id, Sport.CYCLING, start, start + 3600000, WorkoutStatus.FINISHED,
            activeMillis = 3600000, distanceMeters = km * 1000, name = "Ride $id")
    }

    @Test fun olderWorkoutsAreFilteredBeforeLimitingDetails() = runBlocking {
        val first = ride(1, "2025-03-01", 20.0)
        val later = List(35) { ride(it + 3L, "2026-12-01", 5.0) }
        val context = AssistantContext(profile, StatisticsHistory(listOf(first, first.copy(id = 2, sport = Sport.WALKING, name = "Walk")) + later) {
            emptyList()
        }, { error("Unrelated data") }, today)
        val query = localQuery("Combien de km à vélo en mars 2025 ?", today)
        val result = context.read(query)
        val summary = result["statistiques"] as Map<*, *>
        assertEquals(20.0, summary["distance_km"])
        assertEquals(20.0, summary["vitesse_moyenne_km_h"])
        assertEquals("0h 3min 0s", summary["allure_par_km"])
        assertNull(summary["dénivelé_positif_connu_m"])
        assertFalse(result.toString().contains("Alice"))
        assertFalse(result.toString().contains("Ride"))
        val details = context.read(AssistantQuery(Lookup.sorties, name = "Ride 1", dates = query.dates))
        assertEquals(1, details["nombre_total_datées"])
        assertEquals(30, (context.read(AssistantQuery(Lookup.sorties))["dernières_sorties"] as List<*>).size)
    }

    @Test fun comparisonUsesCalendarMonthsAndDoesNotDivideByZero() = runBlocking {
        val context = AssistantContext(profile, StatisticsHistory(listOf(ride(1, "2026-11-01", 50.0),
            ride(2, "2026-12-01", 75.0))) { emptyList() }, { emptyList() }, today)
        val rides = context.read(AssistantQuery(Lookup.sorties))
        assertEquals(25.0, rides["écart_km_plus_récente_moins_ancienne"])
        val latest = (rides["dernières_sorties"] as List<*>).last() as Map<*, *>
        assertEquals(75.0, latest["vitesse_moyenne_km_h"])
        val query = localQuery("Compare ce mois au mois dernier à vélo", today)
        val result = context.read(query)
        assertEquals(25.0, result["écart_km"])
        assertEquals(50.0, result["variation_distance_pourcent"])
        assertNull(context.read(query.copy(previous = today..today))["variation_distance_pourcent"])
    }

    @Test fun goalsKeepUnitsAndNeverHaveNegativeRemainingDistance() {
        val goal = MonthlyGoal("g", YearMonth.from(today), GoalTarget(GoalMetric.DISTANCE, 100000.0), false)
        val result = goalSummary(GoalProgress(goal, 75000.0), today)
        assertEquals(25.0, result["reste"])
        assertEquals(75.0, result["pourcentage"])
        assertEquals(0.0, goalSummary(GoalProgress(goal, 110000.0), today)["reste"])
        val timed = goal.copy(target = GoalTarget(GoalMetric.ACTIVE_TIME, 3600000.0))
        assertEquals("0h 30min 0s", goalSummary(GoalProgress(timed, 1800000.0), today)["reste"])
    }

    @Test fun fallbackRecognizesNamedMonthsWithoutRequestingPersonalDetails() {
        assertEquals(Lookup.statistiques, localQuery("Mon kilométrage à vélo", today).lookup)
        assertEquals(Lookup.profil, localQuery("Quel est mon âge ?", today).lookup)
        val query = localQuery("Compare décembre 2025 et novembre 2025", today)
        assertEquals(LocalDate.of(2025, 12, 1), query.dates?.start)
        assertEquals(LocalDate.of(2025, 11, 30), query.previous?.endInclusive)
    }

    @Test fun rejectsTruncatedOrOversizedResponses() {
        for (input in listOf(": keepalive", "x".repeat(1048577))) {
            assertThrows(AssistantFailure::class.java) {
                readAnswer(okio.Buffer().writeUtf8(input)) { fail("Unexpected text") }
            }
        }
    }
}
