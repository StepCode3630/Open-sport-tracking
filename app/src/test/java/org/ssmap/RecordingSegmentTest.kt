package org.ssmap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecordingSegmentTest {
    @Test
    fun signalLossRequiresAPreviousFixAndRunningTimer() {
        val searching = LiveRecording(1, 0, 0)
        val recording = searching.copy(lastFixAt = 1000)
        assertEquals(false, searching.gpsLost(false))
        assertEquals(true, recording.gpsLost(false))
        assertEquals(false, recording.gpsLost(true))
        assertEquals(false, recording.copy(autoPaused = true).gpsLost(false))
    }

    @Test
    fun gpsReadinessExpiresFromTheFixTimestamp() {
        assertEquals(15_000L, recordingFixValidityMillis(20_000L, 20_000L))
        assertEquals(1L, recordingFixValidityMillis(20_000L, 34_999L))
        assertEquals(0L, recordingFixValidityMillis(20_000L, 35_000L))
        assertEquals(0L, recordingFixValidityMillis(20_000L, 19_999L))
    }

    @Test
    fun resumeDoesNotBridgeThePauseOrCountItsTime() {
        val outbound = RecordingSegment(10_000, 0, 0.0)
        outbound.accept(fix(10_000, 0.0))
        val beforePause = checkNotNull(outbound.accept(fix(15_000, 0.001)))
        assertEquals(111.2, beforePause.distanceMeters, 0.1)

        val afterPause = RecordingSegment(70_000, outbound.activeMillis(20_000), beforePause.distanceMeters)
        val firstResumedPoint = checkNotNull(afterPause.accept(fix(71_000, 0.01)))
        assertEquals(beforePause.distanceMeters, firstResumedPoint.distanceMeters, 0.0001)
        assertEquals(11_000L, firstResumedPoint.activeMillis)
        val next = checkNotNull(afterPause.accept(fix(76_000, 0.011)))
        assertEquals(222.4, next.distanceMeters, 0.1)
        assertEquals(16_000L, next.activeMillis)
    }

    @Test
    fun rejectsStaleOutOfOrderAndInaccurateGpsFixes() {
        val segment = RecordingSegment(10_000, 0, 0.0)
        assertNull(segment.accept(fix(9_999, 0.0)))
        assertNull(segment.accept(fix(10_000, 0.0).copy(accuracyMeters = 80f)))
        assertNull(segment.accept(fix(10_000, 0.0).copy(latitude = Double.NaN)))
        segment.accept(fix(12_000, 0.0))
        assertNull(segment.accept(fix(11_000, 0.01)))
        assertEquals(0.0, checkNotNull(segment.accept(fix(13_000, 0.0))).distanceMeters, 0.0)
    }

    @Test
    fun leavesUnmeasuredDistanceAcrossLongGpsGaps() {
        val segment = RecordingSegment(0, 0, 15.0)
        segment.accept(fix(1_000, 0.0))
        val next = checkNotNull(segment.accept(fix(45_000, 0.02)))
        assertEquals(45_000L, next.activeMillis)
        assertEquals(15.0, next.distanceMeters, 0.0)
        assertNull(next.speedMetersPerSecond)
    }

    @Test
    fun autoPauseNeedsSustainedStopsAndMotion() {
        val detector = AutoPause(1_000)
        fun sample(second: Int, speed: Double) = detector.update(
            fix(second * 1000L, 0.0).copy(speedMetersPerSecond = speed))
        for (second in 0..10) assertEquals(false, sample(second, 0.3))
        assertEquals(true, sample(11, 0.3))
        assertEquals(true, sample(12, 1.5))
        assertEquals(true, sample(13, 0.5))
        for (second in 14..16) assertEquals(true, sample(second, 0.8))
        assertEquals(false, sample(17, 0.8))
    }

    @Test
    fun poorFixesAndGapsResetTheStopTimer() {
        for (bad in listOf(fix(10_000, 0.0), fix(10_000, 0.0).copy(speedMetersPerSecond = 0.0, accuracyMeters = 30f))) {
            val detector = AutoPause(0)
            fun stopped(second: Int) = detector.update(fix(second * 1000L, 0.0).copy(speedMetersPerSecond = 0.0))
            for (second in 0..9) assertEquals(false, stopped(second))
            assertEquals(false, detector.update(bad))
            for (second in 11..19) assertEquals(false, stopped(second))
            for (second in 25..34) assertEquals(false, stopped(second))
            assertEquals(true, stopped(35))
        }
    }

    private fun fix(elapsedMillis: Long, longitude: Double) = GpsFix(
        latitude = 0.0,
        longitude = longitude,
        elapsedMillis = elapsedMillis,
        recordedAt = 1_800_000_000_000L + elapsedMillis,
        altitudeMeters = null,
        accuracyMeters = 5f,
        speedMetersPerSecond = null,
    )
}
