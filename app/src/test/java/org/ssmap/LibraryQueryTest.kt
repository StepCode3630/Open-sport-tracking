package org.ssmap

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryQueryTest {
    private val zone = ZoneId.of("Europe/Zurich")
    private val run = Workout(2, Sport.RUNNING, Instant.parse("2026-03-31T22:01:00Z").toEpochMilli(),
        status = WorkoutStatus.FINISHED, activeMillis = 5000, name = "Étang", description = "À l’aube",
        distanceMeters = 1250.0, favorite = true)
    private val ride = run.copy(id = 1, startedAt = run.startedAt - 120_000, sport = Sport.CYCLING,
        imported = true, finishedAt = run.startedAt, name = "Forêt", activeMillis = 10000, favorite = false)
    private val undated = ride.copy(id = 3, startedAt = run.startedAt + 1, finishedAt = null, activeMillis = 0)
    private val route = ItinerarySummary(2, "Col.gpx", "", ItineraryProfile.GPX, 1500.0, "", "Montée", true)
    private val walk = route.copy(id = 1, profile = ItineraryProfile.WALK, distanceMeters = 3000.0, favorite = false)

    private fun workouts(query: LibraryQuery) = query.select(listOf(undated, run, ride), zone) { it.name }
    private fun routes(query: LibraryQuery) = query.select(listOf(route, walk), zone) { it.name.ifBlank { it.departure } }

    @Test
    fun combinesLocalDatesSportAndOriginWithoutCountingUnknownDates() {
        val march = LibraryQuery(until = LocalDate.of(2026, 3, 31), sport = Sport.CYCLING, imported = true)
        assertEquals(listOf(ride), workouts(march))
        assertTrue(workouts(march.copy(imported = false)).isEmpty())
        assertTrue(workouts(march.copy(sport = Sport.RUNNING)).isEmpty())
        assertEquals(listOf(run), workouts(LibraryQuery(from = LocalDate.of(2026, 4, 1))))
    }

    @Test
    fun searchesNamesFallbacksAndDescriptionsIgnoringAccentsAndCase() {
        assertEquals(listOf(run), workouts(LibraryQuery(text = "ETANG ")))
        assertEquals(listOf(route), routes(LibraryQuery(text = "montee", favorites = true)))
        assertEquals(listOf(route), routes(LibraryQuery(profile = ItineraryProfile.GPX, text = "col")))
        assertEquals(listOf(run), workouts(LibraryQuery(favorites = true)))
    }

    @Test
    fun acceptsInclusiveKilometersAndRejectsInvalidBounds() {
        assertEquals(listOf(run), workouts(LibraryQuery(minimum = "1,25", maximum = "1.25", favorites = true)))
        assertEquals(listOf(walk), routes(LibraryQuery(minimum = "1,51")))
        assertEquals(listOf(route), routes(LibraryQuery(maximum = "1.5")))
        assertTrue(LibraryQuery(minimum = "0").validDistances)
        for (invalid in listOf("-1", "abc", "NaN", "1e350", "1,3")) {
            assertFalse(LibraryQuery(minimum = invalid, maximum = "1").validDistances)
        }
    }

    @Test
    fun sortsBothWaysWithMissingTimesLastAndStableTies() {
        val duration = LibraryQuery(sort = LibrarySort.DURATION)
        assertEquals(listOf(ride, run, undated), workouts(duration))
        assertEquals(listOf(run, ride, undated), workouts(duration.copy(ascending = true)))
        assertEquals(listOf(run, undated, ride), workouts(LibraryQuery(sort = LibrarySort.NAME, ascending = true)))
        assertEquals(listOf(route, walk), routes(LibraryQuery()))
        assertEquals(listOf(walk, route), routes(LibraryQuery(ascending = true)))
        assertEquals(listOf(walk, route), routes(LibraryQuery(sort = LibrarySort.DISTANCE)))
        assertEquals(listOf(route, walk), routes(LibraryQuery(sort = LibrarySort.DISTANCE, ascending = true)))
    }

    @Test fun suggestionsPrioritizeNearbyFavoritesAndPreserveDistinctSources() {
        val recent = run.copy(id = 4, favorite = false)
        val items = listOf(recent, run, ride, walk, route, route)
        val distances = mapOf(run.key to 5001.0, walk.key to 100.0, route.key to 5000.0)
        assertEquals(listOf(route, walk, run, recent), suggestions(items, Sport.RUNNING, distances))
        assertEquals(listOf(run, route, recent, walk), suggestions(items, Sport.RUNNING, emptyMap()))
        assertEquals(listOf(route, ride), suggestions(items, Sport.CYCLING, distances))
        assertEquals(10, suggestions((1L..20L).map { run.copy(id = it) }, Sport.RUNNING, emptyMap()).size)
    }

    @Test fun readRouteStartsFromStoredGeometryPrefixes() {
        for (coordinates in listOf("[[6.6,46.5],", "[[[6.6,46.5,540],")) {
            assertEquals(RouteStart(1, 46.5, 6.6), RoutePrefix(1, """{"coordinates":$coordinates""").start())
        }
        assertEquals(null, RoutePrefix(2, "{}").start())
    }
}
