package org.ssmap

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

internal const val MAX_GPS_GAP_MILLIS = 30_000L
internal const val MAX_RECORDING_ACCURACY_METERS = 50f
internal const val PRECISE_RECORDING_ACCURACY_METERS = 20
internal const val RECORDING_FIX_VALIDITY_MILLIS = 15_000L

internal fun recordingFixValidityMillis(fixAt: Long, now: Long): Long {
    val age = now - fixAt
    return if (age >= 0L) (RECORDING_FIX_VALIDITY_MILLIS - age).coerceAtLeast(0L) else 0L
}

internal data class GpsFix(
    val latitude: Double,
    val longitude: Double,
    val elapsedMillis: Long,
    val recordedAt: Long,
    val altitudeMeters: Double?,
    val accuracyMeters: Float,
    val speedMetersPerSecond: Double?,
)

internal data class SegmentPoint(
    val activeMillis: Long,
    val distanceMeters: Double,
    val speedMetersPerSecond: Double?,
)

internal class AutoPause(private val startedAt: Long) {
    private var lastAt: Long? = null
    private var candidateSince: Long? = null
    var paused = false
        private set

    fun update(fix: GpsFix): Boolean {
        val at = fix.elapsedMillis
        val previous = lastAt
        if (at < startedAt || (previous != null && at <= previous)) return paused
        lastAt = at
        if (previous == null || at - previous > 3_000L) candidateSince = null
        val speed = fix.speedMetersPerSecond
        // Use measured speed only. Position drift can look like movement at a stop.
        if (fix.accuracyMeters !in 0f..PRECISE_RECORDING_ACCURACY_METERS.toFloat() || fix.latitude !in -90.0..90.0 ||
            fix.longitude !in -180.0..180.0 || speed == null || !speed.isFinite() ||
            (if (paused) speed < 0.8 else speed !in 0.0..0.3)) {
            candidateSince = null
            return paused
        }
        val since = candidateSince ?: at
        candidateSince = since
        val delay = if (paused) 3_000L else 10_000L
        if (at - since >= delay) {
            paused = !paused
            candidateSince = null
        }
        return paused
    }
}

internal class RecordingSegment(
    private val startedAtElapsedMillis: Long,
    private val initialActiveMillis: Long,
    initialDistanceMeters: Double,
) {
    private var lastFix: GpsFix? = null
    private var distanceMeters = initialDistanceMeters

    fun activeMillis(now: Long): Long = initialActiveMillis + (now - startedAtElapsedMillis).coerceAtLeast(0)

    fun accept(fix: GpsFix): SegmentPoint? {
        if (fix.elapsedMillis < startedAtElapsedMillis || fix.accuracyMeters !in 0f..MAX_RECORDING_ACCURACY_METERS) return null
        if (fix.latitude !in -90.0..90.0 || fix.longitude !in -180.0..180.0) return null
        val previous = lastFix
        val gap = previous?.let { fix.elapsedMillis - it.elapsedMillis }
        if (gap != null && gap <= 0) return null

        // A long GPS outage leaves the distance unknown between the two good fixes.
        val connected = gap != null && gap <= MAX_GPS_GAP_MILLIS
        val step = if (previous != null && connected) routeDistance(
            previous.latitude, previous.longitude, fix.latitude, fix.longitude,
        ) else 0.0
        val speed = fix.speedMetersPerSecond?.takeIf { it.isFinite() && it >= 0 }
            ?: gap?.takeIf { it in 1L..MAX_GPS_GAP_MILLIS }?.let { step / (it / 1000.0) }
        lastFix = fix
        distanceMeters += step
        return SegmentPoint(activeMillis(fix.elapsedMillis), distanceMeters, speed)
    }
}

internal fun routeDistance(fromLat: Double, fromLon: Double, toLat: Double, toLon: Double): Double {
    val startLat = Math.toRadians(fromLat)
    val endLat = Math.toRadians(toLat)
    val halfLat = sin((endLat - startLat) / 2)
    val halfLon = sin(Math.toRadians(toLon - fromLon) / 2)
    val haversine = halfLat * halfLat + cos(startLat) * cos(endLat) * halfLon * halfLon
    return 2 * 6_371_000 * asin(sqrt(haversine.coerceIn(0.0, 1.0)))
}
