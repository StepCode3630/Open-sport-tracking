package org.ssmap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplayVideoTest {
    @Test
    fun samplesBothEndpointsWithFiveSecondsOfUniformPresentationTimes() {
        val indices = 0 until VIDEO_FRAMES
        assertEquals(150, indices.count())
        for (duration in listOf(1L, 93_456L, 10_800_000L)) {
            val times = indices.map { videoTime(it, duration) }
            assertEquals(0L, times.first())
            assertEquals(duration, times.last())
            assertTrue(times.zipWithNext().all { (a, b) -> b >= a })
        }
        val timestamps = (0..VIDEO_FRAMES).map(::videoTimestampUs)
        assertEquals(0L, timestamps.first())
        assertEquals(5_000_000L, timestamps.last())
        assertTrue(timestamps.zipWithNext().all { (a, b) -> b - a in 33_333L..33_334L })
    }
}
