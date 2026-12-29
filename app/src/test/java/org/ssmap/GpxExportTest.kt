package org.ssmap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.kxml2.io.KXmlParser
import org.kxml2.io.KXmlSerializer
import java.io.ByteArrayOutputStream

class GpxExportTest {
    private fun export(workout: Workout, points: List<TrackPoint>): String {
        val output = ByteArrayOutputStream()
        writeGpx(workout, points, output, KXmlSerializer())
        return output.toString("UTF-8")
    }

    @Test
    fun preservesPausesGpsGapsAndUtcTimes() {
        val start = 1_700_000_000_123L
        val workout = Workout(1, Sport.RUNNING, start, status = WorkoutStatus.FINISHED)
        val points = listOf(0L, 1000L, 2000L, 3000L, 40000L, 41000L).mapIndexed { index, elapsed ->
            TrackPoint(workoutId = 1, segment = if (index < 2) 0 else 1, recordedAt = start + elapsed,
                activeMillis = elapsed, latitude = 46.0, longitude = index * 0.00001,
                altitudeMeters = if (index == 0) null else 401.25, accuracyMeters = 5f, speedMetersPerSecond = null)
        }
        val xml = export(workout, points)
        assertTrue(xml.contains("<type>running</type>"))
        assertFalse(xml.contains("E-"))
        val segments = parseGpx(xml.byteInputStream(), KXmlParser())
        assertEquals(listOf(2, 2, 2), segments.map { it.size })
        assertEquals(points.map { RoutePoint(it.latitude, it.longitude, it.altitudeMeters, it.recordedAt) }, segments.flatten())
    }

    @Test
    fun mapsTheAntimeridianToTheInclusiveGpxBoundary() {
        val track = listOf(RoutePoint(20.0, 179.99), RoutePoint(20.0, 180.0))
        val imported = gpxWorkout(listOf(track), Sport.WALKING, 1000L)
        val xml = export(imported.workout, imported.points)
        assertEquals(-180.0, parseGpx(xml.byteInputStream(), KXmlParser()).single().last().longitude, 0.0)
    }

    @Test
    fun untimedImportsDoNotExportPlaceholderDates() {
        val segments = listOf(listOf(RoutePoint(46.0, 6.0), RoutePoint(46.001, 6.01, 123.4)))
        val imported = gpxWorkout(segments, Sport.CYCLING, 1_700_000_000_000L)
        val workout = imported.workout.copy(id = 42)
        val xml = export(workout, imported.points)
        assertEquals("sortie-42.gpx", workout.gpxFileName())
        assertTrue(xml.contains("<name>sortie-42</name>"))
        assertFalse(xml.contains("<time>"))
        val summaryOnly = workout.copy(activeMillis = 60_000, finishedAt = workout.startedAt + 60_000)
        assertFalse(export(summaryOnly, imported.points).contains("<time>"))
        assertTrue(WorkoutReplay(imported.points, imported = true).constantSpeed)
        assertEquals(segments, parseGpx(xml.byteInputStream(), KXmlParser()))
    }

    @Test
    fun partialTimingProvidesADateForTheNameButNoFabricatedPointTimes() {
        val imported = gpxWorkout(listOf(listOf(RoutePoint(46.0, 6.0),
            RoutePoint(46.001, 6.01, recordedAt = 1_700_000_000_000L))), Sport.CYCLING, 1234L)
        assertTrue(imported.workout.gpxFileName().startsWith("sortie-2023-11-"))
        assertFalse(export(imported.workout, imported.points).contains("<time>"))
    }
}
