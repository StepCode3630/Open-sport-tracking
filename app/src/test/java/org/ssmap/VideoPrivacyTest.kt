package org.ssmap

import org.junit.Assert.*
import org.junit.Test

class VideoPrivacyTest {
    private fun track(vararg longitude: Double) = longitude.mapIndexed { i, lon ->
        TrackPoint(i + 1L, 1, 0, i * 1000L, i * 1000L, 0.0, lon, i.toDouble(), 0f, 50.0)
    }

    @Test
    fun removesRepeatedVisitsAndCrossingEdgesAndRecomputesStats() {
        val points = track(0.0, .003, .004, -.004, -.005, 0.0, .006, .007, .020)
        val safe = visibleVideoPoints(points, 200, false)
        assertEquals(listOf(2L, 3L, 4L, 5L, 7L, 8L), safe.map { it.id })
        val replay = WorkoutReplay(safe)
        assertEquals(3, replay.track.segments.size)
        assertEquals(3000L, replay.durationMillis)
        assertEquals(333.58, replay.at(3000).distanceMeters, .1)
        assertEquals(3.0, replay.at(3000).elevationGainMeters!!, 0.0)
        assertNull(safe[2].speedMetersPerSecond)
        assertEquals(111.19, safe[1].speedMetersPerSecond!!, .1)
    }

    @Test
    fun rejectsASparseEdgeWhoseMercatorChordCrossesTheHiddenStart() {
        // Midpoint in Web Mercator of (45, 5) and (47, 7). The linear path misses it by 573 m.
        val latitudes = listOf(46.00903859215794, 45.0, 47.0, 46.00903859215794)
        val points = track(6.0, 5.0, 7.0, 6.0).mapIndexed { i, point -> point.copy(latitude = latitudes[i]) }
        assertTrue(visibleVideoPoints(points, 200, true).isEmpty())
    }

    @Test
    fun keepsShortEdgesNearTheBoundaryAndSplitsRevisitsToTheFinish() {
        val points = track(0.0, .0018, .0019, .010, .013, .014, .010)
        val safe = visibleVideoPoints(points, 200, false)
        assertEquals(listOf(2L, 3L, 5L, 6L), safe.map { it.id })
        assertEquals(2, WorkoutReplay(safe).track.segments.size)
        assertEquals(2000L, safe.last().activeMillis)
    }

    @Test
    fun neverReconnectsAnOriginalGapOrAnAntimeridianCrossing() {
        val points = track(179.0, 179.2, 179.3, 179.4, 179.5, -179.5, -179.4, -179.0)
            .mapIndexed { i, point -> point.copy(segment = if (i < 3) 0 else 1) }
        val safe = visibleVideoPoints(points, 500, true)
        assertEquals(listOf(2L, 3L, 4L, 5L, 6L, 7L), safe.map { it.id })
        assertEquals(3, WorkoutReplay(safe, imported = true).track.segments.size)
        assertEquals(3000L, safe.last().activeMillis)
    }

    @Test
    fun neverFallsBackToTheOriginalWhenEverythingIsHidden() {
        val points = track(0.0, .001, .002)
        assertTrue(visibleVideoPoints(points, 500, true).isEmpty())
        assertSame(points, visibleVideoPoints(points, 0, true))
        for (preset in VideoPreset.entries) {
            assertEquals(1000, VideoSettings(radius = 1000).applyPreset(preset).radius)
        }
    }
}
