package org.ssmap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.maplibre.geojson.Point

class LibraryPreviewTest {
    private val defaults = listOf(SummaryMetric.DISTANCE, SummaryMetric.TIME, SummaryMetric.AVERAGE)
    private val run = Workout(1, Sport.RUNNING, 0, status = WorkoutStatus.FINISHED, activeMillis = 60_000, distanceMeters = 250.0)

    @Test
    fun defaultsToExpandableAndRestoresOnlyValidSelections() {
        assertEquals(LibraryMode.EXPANDABLE, LibraryMode.restore(null))
        assertEquals(LibraryMode.EXPANDABLE, LibraryMode.restore("unknown"))
        LibraryMode.entries.forEach { assertEquals(it, LibraryMode.restore(it.name)) }
        assertEquals(defaults, SummaryMetric.restore(null))
        assertEquals(defaults, SummaryMetric.restore(setOf("TIME", "unknown")))
        assertEquals(defaults, SummaryMetric.restore(SummaryMetric.entries.map { it.name }.toSet()))
        assertEquals(listOf(SummaryMetric.TIME, SummaryMetric.LOSS), SummaryMetric.restore(setOf("LOSS", "TIME")))
    }

    @Test
    fun hidesMissingValuesAndFallsBackToDistanceOnlyWhenNecessary() {
        val untimed = run.copy(imported = true, activeMillis = 0)
        val selected = listOf(SummaryMetric.PEAK, SummaryMetric.GAIN)
        val totals = LibraryPreview(gain = 0.0, loss = 3.0, peak = 6.0)
        assertEquals(listOf(SummaryMetric.DISTANCE), untimed.summary(selected, null, false))
        assertEquals(listOf(SummaryMetric.GAIN), untimed.summary(selected, totals, false))
        assertEquals(listOf(SummaryMetric.GAIN, SummaryMetric.DISTANCE, SummaryMetric.LOSS),
            untimed.summary(selected, totals, true))
        assertEquals(defaults, run.summary(defaults, null, false))
        assertEquals(SummaryMetric.entries, run.summary(defaults, totals, true))
        val stopped = run.copy(distanceMeters = 0.0)
        assertEquals(defaults.take(2), stopped.summary(defaults, null, false))
        assertEquals(defaults, stopped.copy(sport = Sport.WALKING).summary(defaults, null, false))
    }

    @Test
    fun sharesDetailFilteringAndNeverUsesFlyoverSpeed() {
        val points = listOf(410.0, 420.0, 500.0, 430.0, 410.0).mapIndexed { i, altitude ->
            TrackPoint(workoutId = 1, segment = 0, recordedAt = i * 1000L, activeMillis = i * 1000L,
                latitude = 46.5, longitude = 6.0 + .001 * i, altitudeMeters = altitude,
                accuracyMeters = 1f, speedMetersPerSecond = if (i == 2) 120.0 else 4.0)
        }
        val preview = WorkoutReplay(points).preview(false)
        assertEquals(20.0, preview.gain!!, .001)
        assertEquals(20.0, preview.loss!!, .001)
        assertEquals(4.0, preview.peak!!, .001)
        assertNull(preview.trace)
        assertNull(WorkoutReplay(points, imported = true, constantSpeed = true).preview(true).peak)
    }

    @Test
    fun distinguishesRouteFormatsAndPreservesSegmentBreaks() {
        val gpx = PreparedGpx.fromTrack("Test", listOf(
            listOf(RoutePoint(46.5, 6.6, 320.0), RoutePoint(46.6, 6.6, 345.0)),
            listOf(RoutePoint(46.7, 6.6, 500.0), RoutePoint(46.8, 6.6, 490.0)),
        )).itinerary
        val preview = gpx.preview()
        assertEquals(2, preview.trace!!.lines.size)
        assertEquals(25.0, preview.gain!!, .001)
        assertEquals(10.0, preview.loss!!, .001)
        assertNull(preview.peak)
        val bike = gpx.copy(profile = ItineraryProfile.BIKE,
            geometry = """{"type":"LineString","coordinates":[[6.6,46.5],[6.7,46.5]]}""").preview()
        assertEquals(1, bike.trace!!.lines.size)
        assertNull(bike.gain)
        assertNull(bike.loss)
    }

    @Test
    fun framesTracksAtTheDateLineAndSkipsEmptyOrStationaryTracks() {
        val start = Point.fromLngLat(179.98, 0.0)
        val end = Point.fromLngLat(-179.98, 0.0)
        assertNull(previewTrace(emptyList()))
        assertNull(previewTrace(listOf(listOf(start, start))))
        val trace = previewTrace(listOf(listOf(start, end)))!!
        assertEquals(-180.0, trace.camera!!.longitude, .0001)
        assertTrue(trace.camera.zoom > 10)
        val line = trace.lines.single()
        assertEquals(20f, line[0], .01f)
        assertEquals(PREVIEW_WIDTH - 20f, line[2], .01f)
        assertEquals(PREVIEW_HEIGHT / 2f, line[3], .01f)
    }
}
