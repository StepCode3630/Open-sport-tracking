package org.ssmap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplayVideoTest {
    @Test
    fun frameRequestsKeepCameraSamplesOnTheSameSideOfAPause() {
        fun point(segment: Int, time: Long, lon: Double) = TrackPoint(
            workoutId = 1, segment = segment, recordedAt = time, activeMillis = time,
            latitude = 46.0, longitude = lon, altitudeMeters = null, accuracyMeters = 5f,
            speedMetersPerSecond = null,
        )
        val replay = WorkoutReplay(listOf(
            point(0, 0, 6.0), point(0, 650, 6.1),
            point(1, 750, 6.5), point(1, 1490, 6.6),
        ))
        val distance = replay.at(650).distanceMeters
        assertEquals("[[6.1,46.0],[6.1,46.0],[6.1,46.0],1,1.0,$distance]", videoFrameRequest(replay, 70))
        assertTrue(videoFrameRequest(replay, 75).startsWith("[[6.5,46.0],[6.5,46.0],"))
    }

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
