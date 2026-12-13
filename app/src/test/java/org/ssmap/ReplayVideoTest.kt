package org.ssmap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplayVideoTest {
    @Test
    fun estimatesDecimalMegabytesFromTargetBitrateAndDuration() {
        assertEquals(3.75, VideoExport(VideoQuality.FAST, 1_580.0).estimatedMegabytes, 0.001)
        assertEquals(18.75, VideoExport(VideoQuality.BALANCED, 10_000.0).estimatedMegabytes, 0.001)
        assertEquals(150.0, VideoExport(VideoQuality.HIGH, 160_000.0).estimatedMegabytes, 0.001)
    }

    @Test
    fun estimatesRemainingTimeAfterWarmupAndHidesItAtCompletion() {
        val video = VideoExport(VideoQuality.BALANCED, 10_000.0)
        assertNull(video.remainingSeconds(1, 0))
        assertNull(video.remainingSeconds(29, 5_000))
        assertNull(video.remainingSeconds(31, 900))
        assertEquals(87L, video.remainingSeconds(31, 3_000))
        assertEquals(1L, video.remainingSeconds(899, 89_800))
        assertNull(video.remainingSeconds(900, 89_900))
    }

    @Test
    fun frameRequestsKeepCameraSamplesOnTheSameSideOfAPause() {
        fun point(segment: Int, time: Long, lon: Double) = TrackPoint(
            workoutId = 1, segment = segment, recordedAt = time, activeMillis = time,
            latitude = 46.0, longitude = lon, altitudeMeters = null, accuracyMeters = 5f,
            speedMetersPerSecond = null,
        )
        val replay = WorkoutReplay(listOf(
            point(0, 0, 6.0), point(0, 650, 6.1),
            point(1, 750, 6.5), point(1, 4490, 6.6),
        ))
        val video = VideoExport(VideoQuality.BALANCED, 1_000.0)
        val distance = replay.at(650).distanceMeters
        assertEquals("[[6.1,46.0],[6.1,46.0],[6.1,46.0],1,1.0,$distance,720,1280,30,{}]", video.frameRequest(replay, 700L, "{}", video.frames))
        assertTrue(video.frameRequest(replay, 750L, "{}", video.frames).startsWith("[[6.5,46.0],[6.5,46.0],"))
    }

    @Test
    fun scalesDurationWithDistanceIndependentlyOfQuality() {
        for (quality in VideoQuality.entries) {
            fun seconds(km: Double) = VideoExport(quality, km * 1000).seconds
            assertEquals(15, seconds(0.0))
            assertEquals(15, seconds(1.58))
            assertEquals(21, seconds(5.0))
            assertEquals(30, seconds(10.0))
            assertEquals(60, seconds(40.0))
            assertEquals(95, seconds(100.0))
            assertEquals(120, seconds(200.0))
        }
    }

    @Test
    fun samplesBothEndpointsAndKeepsUniformTimestampsForEachFrameRate() {
        for (quality in VideoQuality.entries) {
            val fps = if (quality == VideoQuality.FAST) 24 else 30
            for (km in listOf(1, 10, 160)) {
                val video = VideoExport(quality, km * 1000.0)
                assertEquals(video.seconds * fps, video.frames)
                for (duration in listOf(1L, 93_456L, 10_800_000L)) {
                    val times = (0 until video.frames).map { video.videoTime(it, duration) }
                    assertEquals(0L, times.first())
                    assertEquals(duration, times.last())
                    assertTrue(times.zipWithNext().all { (a, b) -> b >= a })
                }
                val timestamps = (0..video.frames).map(video::timestampUs)
                assertEquals(0L, timestamps.first())
                assertEquals(video.seconds * 1_000_000L, timestamps.last())
                val interval = 1_000_000L / fps
                assertTrue(timestamps.zipWithNext().all { (a, b) -> b - a in interval..interval + 1 })
            }
        }
    }
}
