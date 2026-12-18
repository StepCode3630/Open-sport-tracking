package org.ssmap

import org.maplibre.geojson.Point
import kotlin.math.abs

internal enum class TrackMode(val label: Int) {
    ROUTE(R.string.track_plain),
    SPEED(R.string.current_speed),
    GRADE(R.string.replay_grade),
    ALTITUDE(R.string.replay_height),
}

internal enum class TrackBand(val color: Int) {
    LOW(R.color.wisteria_blue), MIDDLE(R.color.sunflower_gold), HIGH(R.color.strawberry_red), UNKNOWN(R.color.platinum)
}

internal enum class Landmark(val label: Int) {
    START(R.string.itinerary_departure), FINISH(R.string.itinerary_arrival), SUMMIT(R.string.replay_summit),
    FASTEST(R.string.maximum_speed), STEEPEST(R.string.maximum_grade),
}

internal fun terrainBand(grade: Double?) = when {
    grade == null -> TrackBand.UNKNOWN
    grade >= 3 -> TrackBand.HIGH
    grade <= -3 -> TrackBand.LOW
    else -> TrackBand.MIDDLE
}

internal val Sport.bucketWidth get() = when (this) {
    Sport.CYCLING -> 10
    Sport.WALKING -> 2
    Sport.RUNNING -> 1
}

// Running pace is undefined while stopped.
internal const val STOPPED = -1

internal fun Sport.speedBucket(speed: Double): Int {
    if (this == Sport.RUNNING) return if (speed == 0.0) STOPPED else (1000 / (60 * speed)).toInt()
    return (speed * 3.6 / bucketWidth).toInt()
}

internal val Workout.averageSpeed: Double?
    get() = measuredActiveMillis?.takeIf { it > 0 }?.let { distanceMeters * 1000 / it }

internal class WorkoutInsights(val workout: Workout, val replay: WorkoutReplay) {
    val average = workout.averageSpeed
    val terrain = TrackBand.entries.associateWith { 0.0 }.toMutableMap()
    val times = sortedMapOf<Int, Long>()
    val missingTime: Long
    val landmarks = linkedMapOf<Landmark, WorkoutReplay.Sample>()
    val modes: List<TrackMode>
    val incomplete = mutableSetOf<TrackMode>()
    val minimumAltitudeMeters: Double?
    val maximumAltitudeMeters: Double?
    val lowerAltitude: Double
    val upperAltitude: Double

    init {
        val samples = replay.samples
        var low = Double.POSITIVE_INFINITY
        var high = Double.NEGATIVE_INFINITY
        var summit: WorkoutReplay.Sample? = null
        var steepest: WorkoutReplay.Sample? = null
        var first: WorkoutReplay.Sample? = null
        var last: WorkoutReplay.Sample? = null
        for (i in samples.indices) {
            val sample = samples[i]
            val frame = sample.frame
            val altitude = frame.altitudeMeters
            if (altitude != null) {
                low = minOf(low, altitude)
                if (altitude > high) {
                    high = altitude
                    summit = sample
                }
            }
            if (!sample.connected) continue
            val previous = samples[i - 1]
            val speed = sample.medianSpeed ?: frame.speedMetersPerSecond
            val elapsed = sample.time - previous.time
            if (!replay.constantSpeed && elapsed > 0 && speed != null) {
                val bucket = workout.sport.speedBucket(speed)
                times[bucket] = (times[bucket] ?: 0L) + elapsed
            }
            val meters = frame.distanceMeters - previous.frame.distanceMeters
            if (meters <= 0) continue
            if (speed == null) incomplete.add(TrackMode.SPEED)
            if (altitude == null || previous.frame.altitudeMeters == null) incomplete.add(TrackMode.ALTITUDE)
            if (frame.grade == null) incomplete.add(TrackMode.GRADE)
            if (first == null) first = previous
            last = sample
            val band = terrainBand(frame.grade)
            terrain[band] = terrain.getValue(band) + meters
            if ((frame.grade ?: 0.0) > (steepest?.frame?.grade ?: 0.0)) steepest = sample
        }
        missingTime = (workout.activeMillis - times.values.sum()).coerceAtLeast(0)
        minimumAltitudeMeters = low.takeIf { it.isFinite() }
        maximumAltitudeMeters = high.takeIf { it.isFinite() }
        lowerAltitude = if (high > low) low + (high - low) / 3 else 0.0
        upperAltitude = if (high > low) high - (high - low) / 3 else 0.0
        first?.let { landmarks[Landmark.START] = it }
        last?.let { landmarks[Landmark.FINISH] = it }
        summit?.let { landmarks[Landmark.SUMMIT] = it }
        replay.fastest?.takeIf { (it.medianSpeed ?: 0.0) > 0 }?.let { landmarks[Landmark.FASTEST] = it }
        steepest?.let { landmarks[Landmark.STEEPEST] = it }
        modes = buildList {
            add(TrackMode.ROUTE)
            if (times.isNotEmpty() && average != null && average > 0) add(TrackMode.SPEED)
            if (terrain.any { (band, meters) -> band != TrackBand.UNKNOWN && meters > 0 }) add(TrackMode.GRADE)
            if (high > low) add(TrackMode.ALTITUDE)
        }
    }

    private fun band(mode: TrackMode, sample: WorkoutReplay.Sample): TrackBand {
        val frame = sample.frame
        return when (mode) {
            TrackMode.ROUTE -> TrackBand.MIDDLE
            TrackMode.GRADE -> terrainBand(frame.grade)
            TrackMode.ALTITUDE -> when {
                frame.altitudeMeters == null -> TrackBand.UNKNOWN
                frame.altitudeMeters < lowerAltitude -> TrackBand.LOW
                frame.altitudeMeters > upperAltitude -> TrackBand.HIGH
                else -> TrackBand.MIDDLE
            }
            TrackMode.SPEED -> {
                val speed = sample.medianSpeed ?: frame.speedMetersPerSecond
                when {
                    speed == null || average == null -> TrackBand.UNKNOWN
                    speed < average * .8 -> TrackBand.LOW
                    speed > average * 1.2 -> TrackBand.HIGH
                    else -> TrackBand.MIDDLE
                }
            }
        }
    }

    // The original gold line remains underneath. Join adjacent edges of one color only within a section.
    fun overlays(mode: TrackMode): Map<TrackBand, List<List<Point>>> {
        if (mode == TrackMode.ROUTE) return emptyMap()
        val lines = mutableMapOf<TrackBand, MutableList<List<Point>>>()
        var current: TrackBand? = null
        var line = mutableListOf<Point>()
        fun ReplayFrame.point() = Point.fromLngLat(longitude, latitude)
        val samples = replay.samples
        for (i in samples.indices) {
            val sample = samples[i]
            if (!sample.connected) {
                current = null
                continue
            }
            val previous = samples[i - 1].frame
            if (sample.frame.routeProgress == previous.routeProgress) continue
            val next = if (mode == TrackMode.ALTITUDE && previous.altitudeMeters == null) TrackBand.UNKNOWN
                else band(mode, sample)
            if (next != TrackBand.MIDDLE) {
                if (next != current) {
                    line = mutableListOf(previous.point())
                    lines.getOrPut(next) { mutableListOf() }.add(line)
                }
                line.add(sample.frame.point())
            }
            current = next
        }
        return lines
    }
}

// Use a wider exit threshold so finger jitter around a pin does not repeat the tick.
internal class LandmarkFeedback(private val positions: List<Double>) {
    private var last: Double? = null

    fun entered(position: Double, end: Double): Boolean {
        if (last?.let { abs(position - it) <= end * 0.015 } == true) return false
        last = positions.minByOrNull { abs(position - it) }?.takeIf { abs(position - it) <= end * 0.0075 }
        return last != null
    }
}
