package org.ssmap

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import org.maplibre.geojson.Point

internal data class RouteProgress(val meters: Double?, val remaining: Double?)

internal fun WorkoutReplay.routeProgress(position: Point, previous: Double?): RouteProgress {
    val meters = progressAt(position, previous)
    return RouteProgress(meters, meters?.let { (samples.last().frame.distanceMeters - it).coerceAtLeast(0.0) })
}

// Project onto actual GPX edges only. At crossings prefer the pass near the previous fix.
internal fun WorkoutReplay.progressAt(position: Point, previous: Double?): Double? {
    val latitude = position.latitude()
    val longitude = position.longitude()
    val scale = cos(Math.toRadians(latitude))
    fun east(lon: Double) = Math.IEEEremainder(lon - longitude, 360.0) * scale * 111_195
    var bestScore = Double.POSITIVE_INFINITY
    var result: Double? = null
    for (i in 1 until samples.size) {
        if (!samples[i].connected) continue
        val a = samples[i - 1].frame
        val b = samples[i].frame
        val x = east(a.longitude)
        val y = (a.latitude - latitude) * 111_195
        val dx = east(b.longitude) - x
        val dy = (b.latitude - a.latitude) * 111_195
        val lengthSquared = dx * dx + dy * dy
        if (lengthSquared == 0.0 || abs(dx) > 180 * scale * 111_195) continue
        val t = (-(x * dx + y * dy) / lengthSquared).coerceIn(0.0, 1.0)
        val offset = hypot(x + dx * t, y + dy * t)
        if (offset > 50) continue
        val distance = a.distanceMeters + t * (b.distanceMeters - a.distanceMeters)
        val delta = distance - (previous ?: 0.0)
        // Prefer forward travel when the return edge overlaps the outbound edge.
        val score = offset + (abs(delta) * if (delta < 0) 0.2 else 0.05).coerceAtMost(15.0)
        // Near-identical projections on an out-and-back can differ by rounding.
        if (score + 0.001 < bestScore) {
            bestScore = score
            result = distance
        }
    }
    return result
}
