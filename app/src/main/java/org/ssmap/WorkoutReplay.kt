package org.ssmap

import kotlin.math.roundToLong

internal val Workout.usesConstantSpeedReplay: Boolean
    get() = measuredActiveMillis == null

internal enum class ReplayPace(val label: Int) {
    AUTO(R.string.replay_auto),
    FAST(R.string.replay_fast),
    VERY_FAST(R.string.replay_very_fast),
    REAL(R.string.replay_real),
    SLOW(R.string.replay_slow);

    fun next() = entries[(ordinal + 1) % entries.size]

    fun playbackMillis(meters: Double, activeMillis: Long?, sport: Sport): Long {
        val auto = automaticReplaySeconds(meters) * 1000L
        return when (this) {
            AUTO -> auto
            FAST -> auto / 2
            VERY_FAST -> (auto / 4).coerceAtLeast(5000L)
            REAL -> activeMillis ?: run {
                val kmh = when (sport) {
                    Sport.WALKING -> 5
                    Sport.RUNNING -> 10
                    Sport.CYCLING -> 20
                }
                (meters * 3600 / kmh).roundToLong().coerceAtLeast(1L)
            }
            SLOW -> auto * 2
        }
    }
}

internal enum class ReplayMetric(val label: Int) {
    DISTANCE(R.string.distance),
    SPEED(R.string.current_speed),
    GAIN(R.string.replay_elevation_gain),
    ALTITUDE(R.string.replay_height),
    GRADE(R.string.replay_grade),
    REMAINING(R.string.replay_remaining),
    AVERAGE(R.string.average_speed),
    ELAPSED(R.string.active_time),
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
    val grade: Double? = null,
)

internal fun ReplayFrame.profileValue(metric: ReplayMetric): Double? = when (metric) {
    ReplayMetric.SPEED -> speedMetersPerSecond
    ReplayMetric.ALTITUDE -> altitudeMeters
    else -> null
}

internal data class ReplayHighlight(val label: Int, val time: Long, val value: Double)

private fun median(a: Double?, b: Double?, c: Double?): Double? {
    if (a == null || b == null || c == null) return null
    return b.coerceIn(minOf(a, c), maxOf(a, c))
}

internal class WorkoutReplay(
    points: List<TrackPoint>,
    imported: Boolean = false,
    constantSpeed: Boolean = false,
) {
    // Strava may provide a duration without timestamps on the track.
    val constantSpeed = constantSpeed || (imported && points.lastOrNull()?.activeMillis == 0L)
    data class Sample(val time: Long, val connected: Boolean, val frame: ReplayFrame, val medianSpeed: Double?)

    val firstFixMillis = points.firstOrNull()?.activeMillis ?: 0L
    val track = points.toWorkoutTrack(imported)
    val samples: List<Sample>
    val elevationLossMeters: Double?
    val fastest: Sample?

    init {
        var section = 0
        var routeProgress = 0.0
        var distance = 0.0
        var gain: Double? = null
        var loss: Double? = null
        var extreme: Double? = null
        var direction = 0
        val result = ArrayList<Sample>(points.size)
        var slopeStart = 0
        points.forEachIndexed { index, point ->
            val last = points.getOrNull(index - 1)
            val onTrack = last != null && last.connectsTo(point, imported)
            // Count edges in the rendered track, which omits duplicates and isolated points.
            if (onTrack && (last.latitude != point.latitude || last.longitude != point.longitude)) {
                routeProgress++
            }
            val connected = last != null && onTrack &&
                (imported || point.activeMillis > last.activeMillis)
            if (last != null && connected) {
                distance += routeDistance(last.latitude, last.longitude, point.latitude, point.longitude)
            }
            if (!connected) section++
            val next = points.getOrNull(index + 1)?.takeIf {
                connected && point.connectsTo(it, imported) && (imported || it.activeMillis > point.activeMillis)
            }
            val altitude = median(last?.altitudeMeters, point.altitudeMeters, next?.altitudeMeters)
                ?: point.altitudeMeters
            val medianSpeed = if (this.constantSpeed) null else median(
                last?.speedMetersPerSecond, point.speedMetersPerSecond, next?.speedMetersPerSecond)

            // Keep the last extreme until a 3 m reversal, including gradual changes across many fixes.
            val anchor = extreme
            if (!connected || anchor == null || altitude == null) {
                extreme = altitude
                direction = 0
            } else {
                val delta = altitude - anchor
                gain = gain ?: 0.0
                loss = loss ?: 0.0
                if (delta > 0 && (direction >= 0 || delta >= 3.0)) {
                    gain = gain!! + delta
                    direction = 1
                    extreme = altitude
                } else if (delta < 0 && (direction <= 0 || delta <= -3.0)) {
                    loss = loss!! - delta
                    direction = -1
                    extreme = altitude
                }
            }
            // A millisecond per millimeter lets the same player interpolate by distance.
            val time = if (this.constantSpeed) (distance * 1000).roundToLong() else point.activeMillis - firstFixMillis
            val speed = point.speedMetersPerSecond.takeUnless { this.constantSpeed }
            // Average over the last 50 m and restart at gaps to limit GPS noise.
            if (!connected || altitude == null) slopeStart = result.size
            while (slopeStart < result.size && (result[slopeStart].frame.altitudeMeters == null ||
                    result[slopeStart].frame.distanceMeters < distance - 50)) slopeStart++
            val base = result.getOrNull(slopeStart)?.frame
            val grade = if (base?.altitudeMeters != null && altitude != null &&
                distance - base.distanceMeters >= 20) {
                100 * (altitude - base.altitudeMeters) / (distance - base.distanceMeters)
            } else null
            val frame = ReplayFrame(point.latitude, point.longitude, distance, speed, gain, section,
                routeProgress, altitude, grade)
            result.add(Sample(time, connected, frame, medianSpeed))
        }
        samples = result
        elevationLossMeters = loss
        fastest = samples.maxByOrNull { it.medianSpeed ?: -1.0 }?.takeIf { it.medianSpeed != null }
    }

    val availableMetrics = ReplayMetric.entries.filter { metric ->
        when (metric) {
            ReplayMetric.SPEED -> !this.constantSpeed && samples.any { it.frame.speedMetersPerSecond != null }
            ReplayMetric.ELAPSED, ReplayMetric.AVERAGE -> !this.constantSpeed
            ReplayMetric.GAIN -> samples.lastOrNull()?.frame?.elevationGainMeters != null
            ReplayMetric.ALTITUDE -> samples.any { it.frame.altitudeMeters != null }
            ReplayMetric.GRADE -> samples.any { it.frame.grade != null }
            else -> true
        }
    }
    val profiles = listOf(ReplayMetric.ALTITUDE, ReplayMetric.SPEED).filter { metric ->
        samples.indices.any { i ->
            val sample = samples[i]
            sample.connected && sample.time > samples[i - 1].time &&
                sample.frame.profileValue(metric) != null && samples[i - 1].frame.profileValue(metric) != null
        }
    }
    val defaultMetrics = availableMetrics.takeWhile { it <= ReplayMetric.GAIN }

    val durationMillis = samples.lastOrNull()?.time ?: 0L

    // Keep stops and isolated fixes for the player clock. Only increases in progress draw an edge.
    fun interactiveRoute(): ByteArray = buildString {
        append("""{"samples":[""")
        samples.forEachIndexed { index, sample ->
            if (index > 0) append(',')
            with(sample.frame) {
                append("[[").append(longitude).append(',').append(latitude).append("],")
                append(sample.time).append(',').append(section).append(',').append(routeProgress.toInt()).append(']')
            }
        }
        append("""],"SPEED":"${colorBands(ReplayMetric.SPEED)}","GRADE":"${colorBands(ReplayMetric.GRADE)}"}""")
    }.encodeToByteArray()

    // One band per drawn edge. Zero keeps the default gold for missing measurements.
    fun colorBands(metric: ReplayMetric): String = buildString {
        val average = (samples.lastOrNull()?.frame?.distanceMeters ?: 0.0) * 1000 / durationMillis.coerceAtLeast(1)
        for (sample in samples) {
            val frame = sample.frame
            if (frame.routeProgress <= length) continue
            val value = when (metric) {
                ReplayMetric.GRADE -> frame.grade?.div(3.0)
                ReplayMetric.SPEED -> frame.speedMetersPerSecond?.let { (it / average - 1) / 0.2 }
                else -> null
            }
            append(when {
                value == null || !sample.connected -> '0'
                value < -1 -> '1'
                value > 1 -> '3'
                else -> '2'
            })
        }
    }

    val highlights = buildList {
        val half = (samples.lastOrNull()?.frame?.distanceMeters ?: 0.0) / 2
        if (half <= 0 || durationMillis <= 0) return@buildList
        val index = samples.indexOfFirst { it.frame.distanceMeters >= half }
        val before = samples[index - 1]
        val after = samples[index]
        val fraction = (half - before.frame.distanceMeters) / (after.frame.distanceMeters - before.frame.distanceMeters)
        val halfway = before.time + ((after.time - before.time) * fraction).roundToLong()
        add(ReplayHighlight(R.string.replay_halfway, halfway, half))

        // Require support from an adjacent measurement in the same section.
        fun peak(label: Int, tolerance: Double, value: (ReplayFrame) -> Double?) {
            var best: ReplayHighlight? = null
            var previous: Double? = null
            var previousTime = 0L
            for (sample in samples) {
                val current = value(sample.frame)
                if (sample.connected && current != null && previous != null &&
                    kotlin.math.abs(current - previous) <= tolerance) {
                    val candidate = maxOf(previous, current)
                    if (best == null || candidate > best.value) {
                        val time = if (previous > current) previousTime else sample.time
                        best = ReplayHighlight(label, time, candidate)
                    }
                }
                previous = current
                previousTime = sample.time
            }
            best?.let { add(it) }
        }
        peak(R.string.replay_summit, 12.0) { it.altitudeMeters }
        fastest?.let { sample ->
            sample.medianSpeed?.takeIf { it > 0 }?.let { add(ReplayHighlight(R.string.replay_fastest, sample.time, it)) }
        }
        peak(R.string.replay_steepest, 5.0) { it.grade?.takeIf { grade -> grade > 0 } }
        sortBy { it.time }
    }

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
            grade = if (a.grade != null && b.grade != null) blend(a.grade, b.grade) else a.grade,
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
