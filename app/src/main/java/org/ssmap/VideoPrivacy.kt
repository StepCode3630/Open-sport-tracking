package org.ssmap

import kotlin.math.abs
import kotlin.math.cos

private fun projectionMargin(a: Double, b: Double): Double {
    val latitude = maxOf(abs(a), abs(b)) + 0.00000005
    if (latitude > 85.05112878) return Double.POSITIVE_INFINITY
    // Bound the full and partial Mercator chords against linear interpolation.
    // In radians |(inverse Mercator)''| <= 1/2, so the error is at most dy²/16.
    // Allow for GeoJSON rounding both coordinates to seven decimal places.
    val dy = Math.toRadians(abs(a - b) + 0.0000001) / cos(Math.toRadians(latitude))
    return 0.02 + 6_371_000 * dy * dy / 16
}

// Keep only complete edges outside both circles. Two visible endpoints alone
// are insufficient for a sparse GPX edge that crosses a hidden area.
internal fun visibleVideoPoints(points: List<TrackPoint>, radius: Int, imported: Boolean): List<TrackPoint> {
    require(radius in privacyRadii)
    if (radius == 0 || points.isEmpty()) return points
    val first = points.first()
    val last = points.last()
    fun clearance(lat: Double, lon: Double) = minOf(
        routeDistance(first.latitude, first.longitude, lat, lon),
        routeDistance(last.latitude, last.longitude, lat, lon),
    ) - radius
    fun outside(a: Double, b: Double, c: Double, d: Double, start: Double, end: Double, margin: Double): Boolean {
        if (start <= margin || end <= margin || abs(d - b) > 180) return false
        // Upper bound for length of lat/lon interpolation. Drop uncertain sub-metre edges.
        val length = (abs(c - a) + abs(d - b)) * 111_200
        if (start + end > length + 2 * margin) return true
        if (length < 1) return false
        val x = (a + c) / 2
        val y = (b + d) / 2
        val mid = clearance(x, y)
        return outside(a, b, x, y, start, mid, margin) && outside(x, y, c, d, mid, end, margin)
    }
    var segment = 0
    var active = 0L
    var connected = false
    val result = mutableListOf<TrackPoint>()
    var start = clearance(first.latitude, first.longitude)
    for (i in 1 until points.size) {
        val a = points[i - 1]
        val b = points[i]
        val end = clearance(b.latitude, b.longitude)
        val keep = a.connectsTo(b, imported) &&
            outside(a.latitude, a.longitude, b.latitude, b.longitude, start, end, projectionMargin(a.latitude, b.latitude))
        start = end
        if (!keep) {
            connected = false
            continue
        }
        if (!connected) {
            segment++
            result.add(a.copy(segment = segment, activeMillis = active, speedMetersPerSecond = null))
        }
        val elapsed = b.activeMillis - a.activeMillis
        active += elapsed
        val speed = if (elapsed > 0) routeDistance(a.latitude, a.longitude, b.latitude, b.longitude) * 1000 / elapsed else null
        result.add(b.copy(segment = segment, activeMillis = active, speedMetersPerSecond = speed))
        connected = true
    }
    return result
}
