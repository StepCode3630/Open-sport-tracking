package org.ssmap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.maplibre.geojson.Point

class WorkoutTrackTest {
    @Test
    fun mapDoesNotDrawAcrossPausesOrLongGpsGaps() {
        val track = listOf(
            point(0, 0, 6.00), point(0, 1_000, 6.01),
            point(1, 1_500, 6.10), point(1, 2_500, 6.11),
            point(1, 32_501, 6.20), point(1, 33_501, 6.21),
        ).toWorkoutTrack()

        assertEquals(listOf(listOf(6.00, 6.01), listOf(6.10, 6.11), listOf(6.20, 6.21)),
            track.segments.map { line -> line.map(Point::longitude) })
        assertEquals(Point.fromLngLat(6.21, 46.0), track.position)
    }

    @Test
    fun stationaryFixesStillShowThePosition() {
        val track = listOf(point(0, 0, 6.0), point(0, 1_000, 6.0)).toWorkoutTrack()
        assertTrue(track.segments.isEmpty())
        assertEquals(Point.fromLngLat(6.0, 46.0), track.position)
    }

    private fun point(segment: Int, time: Long, longitude: Double) = TrackPoint(
        workoutId = 1, segment = segment, recordedAt = time, activeMillis = time, latitude = 46.0,
        longitude = longitude, altitudeMeters = null, accuracyMeters = 5f, speedMetersPerSecond = null,
    )
}
