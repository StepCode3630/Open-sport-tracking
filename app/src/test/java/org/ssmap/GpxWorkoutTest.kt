package org.ssmap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.kxml2.io.KXmlParser
import java.time.Instant

class GpxWorkoutTest {
    @Test
    fun importsTimestampsAndAltitudeWithoutCountingTheGapBetweenSegments() {
        val imported = import(
            """<gpx xmlns="http://www.topografix.com/GPX/1/1"><trk>
                <trkseg>
                  <trkpt lat="46" lon="6"><ele>400</ele><time>2025-07-05T10:00:00+02:00</time></trkpt>
                  <trkpt lat="46" lon="6.01"><ele>420</ele><time>2025-07-05T08:01:00Z</time></trkpt>
                </trkseg>
                <trkseg>
                  <trkpt lat="46" lon="6.50"><ele>600</ele><time>2025-07-05T08:41:00Z</time></trkpt>
                  <trkpt lat="46" lon="6.51"><ele>590</ele><time>2025-07-05T08:42:00Z</time></trkpt>
                </trkseg>
            </trk></gpx>""",
        )
        val (workout, points) = imported
        val oneLeg = routeDistance(46.0, 6.0, 46.0, 6.01)
        assertEquals(WorkoutStatus.FINISHED, workout.status)
        assertEquals(Sport.WALKING, workout.sport)
        assertEquals(Instant.parse("2025-07-05T08:00:00Z").toEpochMilli(), workout.startedAt)
        assertEquals(Instant.parse("2025-07-05T08:42:00Z").toEpochMilli(), workout.finishedAt)
        assertEquals(120_000L, workout.activeMillis)
        assertEquals(oneLeg * 2, workout.distanceMeters, 0.001)
        assertEquals(listOf(0, 0, 1, 1), points.map { it.segment })
        assertEquals(420.0, points[1].altitudeMeters)
        assertEquals(oneLeg / 60, points[1].speedMetersPerSecond!!, 0.00001)
        assertNull(points[2].speedMetersPerSecond)

        val replay = WorkoutReplay(points, imported = workout.imported)
        assertEquals(2, replay.track.segments.size)
        assertEquals(6.005, replay.at(30_000).longitude, 0.00001)
        assertEquals(120_000L, replay.durationMillis)
        assertEquals(20.0, replay.at(120_000).elevationGainMeters)
        assertEquals(workout.distanceMeters, replay.at(120_000).distanceMeters, 0.001)
    }

    @Test
    fun keepsAnUntimedRouteWithoutInventingActivityMetrics() {
        val (workout, points) = import("""<gpx><rte>
            <rtept lat="46" lon="6"><time>invalid</time></rtept>
            <rtept lat="46" lon="6.01"/>
            </rte></gpx>""")
        assertEquals(1234L, workout.startedAt)
        assertNull(workout.finishedAt)
        assertEquals(0L, workout.activeMillis)
        assertNull(points.last().speedMetersPerSecond)
        val replay = WorkoutReplay(points, imported = workout.imported, constantSpeed = workout.usesConstantSpeedReplay)
        assertEquals(2, replay.track.segments.single().size)
        assertEquals(workout.distanceMeters, replay.at(replay.durationMillis).distanceMeters, 0.001)
        assertEquals(6.005, replay.at(replay.durationMillis / 2).longitude, 0.00001)
        assertNull(replay.at(replay.durationMillis).elevationGainMeters)
    }

    @Test
    fun suppressesDurationWhenPartOfTheTrackHasNoTimestamp() {
        val (workout, points) = import("""<gpx><trk><trkseg>
            <trkpt lat="46" lon="6"><time>2025-07-05T08:00:00Z</time></trkpt>
            <trkpt lat="46" lon="6.01"><time>2025-07-05T08:01:00Z</time></trkpt>
            <trkpt lat="46" lon="6.02"/>
            </trkseg></trk></gpx>""")
        assertEquals(Instant.parse("2025-07-05T08:00:00Z").toEpochMilli(), workout.startedAt)
        assertEquals(0L, workout.activeMillis)
        assertNull(points[1].speedMetersPerSecond)
        assertEquals(routeDistance(46.0, 6.0, 46.0, 6.02), workout.distanceMeters, 0.001)
    }

    private fun import(xml: String) =
        gpxWorkout(parseGpx(xml.byteInputStream(), KXmlParser()), Sport.WALKING, importedAt = 1234)
}
