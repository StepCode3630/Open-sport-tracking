package org.ssmap

import java.io.ByteArrayOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class LibraryArchiveTest {
    private val point = TrackPoint(workoutId = 0, segment = 0, recordedAt = 100, activeMillis = 0,
        latitude = 46.0, longitude = 7.0, altitudeMeters = null, accuracyMeters = 3f, speedMetersPerSecond = null)
    private val workout = Workout(sport = Sport.RUNNING, startedAt = 100, finishedAt = 500,
        status = WorkoutStatus.FINISHED, segment = 1, activeMillis = 300, distanceMeters = 13.5,
        name = "Forêt", description = "🌲", favorite = true)
    private val entry = GpxWorkout(workout, listOf(point, point.copy(segment = 1, recordedAt = 500,
        activeMillis = 300, altitudeMeters = 101.0, speedMetersPerSecond = 2.5)))
    private val route = SavedItinerary(departure = "A", arrival = "B", profile = ItineraryProfile.WALK,
        distanceMeters = 100.0, geometry = """{"type":"LineString","coordinates":[[7,46],[7,46.001]]}""",
        name = "Lac", description = "À pied", favorite = true)

    private fun encode(activity: GpxWorkout = entry, itinerary: SavedItinerary = route) = runBlocking {
        val bytes = ByteArrayOutputStream()
        writeArchive(bytes, listOf(42L), listOf(7L), { activity }, { itinerary })
        bytes.toByteArray()
    }

    @Test
    fun preservesSegmentsOptionalMeasurementsAndLibraryDetails() {
        val bytes = encode()
        val workouts = mutableListOf<GpxWorkout>()
        val routes = mutableListOf<SavedItinerary>()
        runBlocking { readArchive(bytes.inputStream(), { workouts.add(it) }, { routes.add(it) }) }
        assertEquals(listOf(entry), workouts)
        assertEquals(listOf(route), routes)
    }

    @Test
    fun preservesUndatedImportsAndMultiSegmentRoutes() {
        val imported = entry.copy(workout = workout.copy(imported = true, finishedAt = null))
        val gpx = route.copy(profile = ItineraryProfile.GPX,
            geometry = """{"type":"MultiLineString","coordinates":[[[7,46],[7,47]],[[8,47],[9,47]]]}""")
        val bytes = encode(imported, gpx)
        runBlocking { readArchive(bytes.inputStream(), { assertEquals(imported, it); true }, { assertEquals(gpx, it); true }) }
    }

    @Test
    fun previewCountsExistingAndRepeatedEntriesWithoutAddingThem() = runBlocking {
        val bytes = ByteArrayOutputStream()
        writeArchive(bytes, listOf(1L, 2L, 3L), listOf(1L, 2L, 3L),
            { if (it == 1L) entry else entry.copy(workout = workout.copy(name = "New")) },
            { if (it == 1L) route else route.copy(name = "New") })
        val plan = readArchive(bytes.toByteArray().inputStream(), { it != entry }, { it != route })
        assertEquals(listOf(false, true, false), plan.workouts)
        assertEquals(listOf(false, true, false), plan.routes)
        assertEquals(2, plan.total)
    }

    @Test
    fun rejectsWrongVersionDamageTruncationTrailingBytesAndInvalidDataEvenWithValidChecksum() {
        val bytes = encode()
        for (bad in listOf(bytes.clone().also { it[2] = 0 }, bytes.clone().also { it[it.lastIndex]++ },
            bytes.copyOf(bytes.size - 1), bytes + 1.toByte(),
            encode(entry.copy(workout = workout.copy(finishedAt = 50))),
            encode(entry.copy(points = listOf(point.copy(latitude = 91.0)))),
            encode(entry.copy(points = entry.points.reversed())),
            encode(itinerary = route.copy(geometry = route.geometry.replace("46.001", "99.0"))))) {
            assertThrows(Exception::class.java) { runBlocking { readArchive(bad.inputStream()) } }
        }
    }
}
