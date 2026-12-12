package org.ssmap

import kotlin.math.roundToLong

internal val Workout.usesConstantSpeedReplay: Boolean
    get() = imported && activeMillis == 0L

internal enum class ReplayPace(val seconds: Int?) {
    SHORT(15), STANDARD(45), LONG(90), EXTENDED(180), REAL_TIME(null);

    fun rate(durationMillis: Long): Double = seconds?.let { durationMillis / (it * 1000.0) } ?: 1.0
}

internal data class ReplayFrame(
    val latitude: Double,
    val longitude: Double,
    val distanceMeters: Double,
    val speedMetersPerSecond: Double?,
    val elevationGainMeters: Double?,
    val section: Int,
    val routeProgress: Double,
    val altitudeMeters: Double?,
)

internal class WorkoutReplay(
    points: List<TrackPoint>,
    imported: Boolean = false,
    val constantSpeed: Boolean = false,
) {
    data class Sample(val time: Long, val connected: Boolean, val frame: ReplayFrame)

    val track = points.toWorkoutTrack(imported)
    val samples: List<Sample>

    init {
        var section = 0
        var routeProgress = 0.0
        var distance = 0.0
        var gain: Double? = null
        var previous: TrackPoint? = null
        val start = points.firstOrNull()?.activeMillis ?: 0L
        samples = points.map { point ->
            val last = previous
            val onTrack = last != null && last.connectsTo(point, imported)
            // Count edges in the rendered track, which omits duplicates and isolated points.
            if (onTrack && last != null && (last.latitude != point.latitude || last.longitude != point.longitude)) {
                routeProgress++
            }
            val connected = last != null && onTrack &&
                (imported || point.activeMillis > last.activeMillis)
            if (last != null && connected) {
                distance += routeDistance(last.latitude, last.longitude, point.latitude, point.longitude)
                if (last.altitudeMeters != null && point.altitudeMeters != null) {
                    gain = (gain ?: 0.0) + (point.altitudeMeters - last.altitudeMeters).coerceAtLeast(0.0)
                }
            }
            if (!connected) section++
            previous = point
            // A millisecond per millimeter lets the same player interpolate by distance.
            val time = if (constantSpeed) (distance * 1000).roundToLong() else point.activeMillis - start
            val speed = point.speedMetersPerSecond.takeUnless { constantSpeed }
            Sample(time, connected, ReplayFrame(point.latitude, point.longitude, distance, speed, gain, section, routeProgress, point.altitudeMeters))
        }
    }

    val availablePaces = ReplayPace.entries.filter { !constantSpeed || it != ReplayPace.REAL_TIME }
    val durationMillis = samples.lastOrNull()?.time ?: 0L

    fun at(time: Long): ReplayFrame {
        val index = samples.binarySearch { it.time.compareTo(time) }
        if (index >= 0) {
            var lastAtTime = index
            while (samples.getOrNull(lastAtTime + 1)?.time == time) lastAtTime++
            return samples[lastAtTime].frame
        }
        val nextIndex = -index - 1
        if (nextIndex == 0) return samples.first().frame
        val before = samples[nextIndex - 1]
        val after = samples.getOrNull(nextIndex) ?: return before.frame
        if (!after.connected) return before.frame
        val fraction = (time - before.time).toDouble() / (after.time - before.time)
        fun blend(start: Double, end: Double) = start + (end - start) * fraction
        val a = before.frame
        val b = after.frame
        return ReplayFrame(
            altitudeMeters = if (a.altitudeMeters != null && b.altitudeMeters != null) {
                blend(a.altitudeMeters, b.altitudeMeters)
            } else null,
            section = a.section,
            routeProgress = blend(a.routeProgress, b.routeProgress),
            latitude = blend(a.latitude, b.latitude),
            longitude = blend(a.longitude, b.longitude),
            distanceMeters = blend(a.distanceMeters, b.distanceMeters),
            speedMetersPerSecond = if (a.speedMetersPerSecond != null && b.speedMetersPerSecond != null) {
                blend(a.speedMetersPerSecond, b.speedMetersPerSecond)
            } else a.speedMetersPerSecond,
            elevationGainMeters = if (a.elevationGainMeters != null && b.elevationGainMeters != null) {
                blend(a.elevationGainMeters, b.elevationGainMeters)
            } else a.elevationGainMeters,
        )
    }
}
