package org.ssmap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.ssmap.design.preview.Samples

class DesignPreviewTest {
    @Test
    fun samplesProvideAContinuousRideAndPopulatedCharts() {
        val replay = Samples.replay
        assertEquals(Samples.workout.activeMillis, replay.durationMillis)
        assertEquals(1, replay.track.segments.size)
        assertTrue(ReplayMetric.ALTITUDE in replay.profiles)
        assertTrue(replay.availableMetrics.containsAll(Samples.metrics))
        assertEquals(4, Samples.stats.totals.count)
        assertEquals(Samples.workout.distanceMeters, replay.at(replay.durationMillis).distanceMeters, 10.0)
    }
}
