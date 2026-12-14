package org.ssmap

import kotlin.math.min

internal data class WorkoutAnalysis(
    val minimum: Double?,
    val meanAltitude: Double?,
    val steepest: Double?,
    val meanClimb: Double?,
    val bestKm: Double?,
    val bestFiveKm: Double?,
)

internal fun WorkoutReplay.analyze(): WorkoutAnalysis {
    var minimum: Double? = null
    var heightSum = 0.0
    var heightDistance = 0.0
    var steepest: Double? = null
    var gradeSum = 0.0
    var climbDistance = 0.0
    for ((i, sample) in samples.withIndex()) {
        val frame = sample.frame
        val height = frame.altitudeMeters ?: continue
        minimum = min(minimum ?: height, height)
        if (!sample.connected) continue
        val previous = samples[i - 1].frame
        val start = previous.altitudeMeters ?: continue
        val meters = frame.distanceMeters - previous.distanceMeters
        if (meters <= 0) continue
        heightSum += (start + height) / 2 * meters
        heightDistance += meters
        val grade = frame.grade ?: continue
        if (grade > 0) steepest = maxOf(steepest ?: grade, grade)
        if (terrainBand(grade) == TrackBand.HIGH) {
            gradeSum += grade * meters
            climbDistance += meters
        }
    }
    return WorkoutAnalysis(minimum, heightDistance.takeIf { it > 0 }?.let { heightSum / it },
        steepest, climbDistance.takeIf { it > 0 }?.let { gradeSum / it },
        bestSpeed(1000), bestSpeed(5000))
}

// With linear interpolation the fastest window has at least one endpoint on a fix.
// Scan both directions so either the start or the finish can fall between fixes.
private fun WorkoutReplay.bestSpeed(meters: Int): Double? {
    if (constantSpeed || samples.isEmpty()) return null
    var best = Double.POSITIVE_INFINITY
    for (step in listOf(1, -1)) {
        val first = if (step == 1) 0 else samples.lastIndex
        var left = first
        for (right in if (step == 1) samples.indices else samples.indices.reversed()) {
            val end = samples[right]
            if (right == first || !samples[maxOf(right, right - step)].connected ||
                end.time == samples[right - step].time) {
                left = right
                continue
            }
            fun span(index: Int) = (end.frame.distanceMeters - samples[index].frame.distanceMeters) * step
            while (left != right && span(left + step) >= meters) left += step
            if (span(left) < meters) continue
            val a = samples[left]
            val b = samples[left + step]
            val fraction = (span(left) - meters) / (span(left) - span(left + step))
            val elapsed = ((end.time - a.time) - fraction * (b.time - a.time)) * step
            if (elapsed > 0) best = min(best, elapsed)
        }
    }
    return if (best.isFinite()) meters * 1000.0 / best else null
}

internal data class WorkoutSplit(val start: Double, val end: Double, val millis: Double?, val gain: Double?) {
    val speed = millis?.takeIf { it > 0 }?.let { (end - start) * 1000 / it }
}

internal const val SPLITS_PER_PAGE = 5
internal data class SplitPage(val rows: List<WorkoutSplit>, val count: Int, val fastest: WorkoutSplit?, val maxSpeed: Double)

internal fun WorkoutReplay.splitPage(meters: Int, page: Int, activeMillis: Long): SplitPage {
    require(meters > 0 && page >= 0)
    val rows = mutableListOf<WorkoutSplit>()
    var fastest: WorkoutSplit? = null
    var maxSpeed = 0.0
    var count = 0
    var start = 0.0
    var startTime = 0.0
    var startGain = 0.0
    var altitudeKnown = true
    var timed = !constantSpeed
    val total = samples.lastOrNull()?.frame?.distanceMeters ?: 0.0
    for (i in 1 until samples.size) {
        val b = samples[i]
        if (!b.connected) continue
        val a = samples[i - 1]
        val length = b.frame.distanceMeters - a.frame.distanceMeters
        if (length <= 0) continue
        val heights = a.frame.altitudeMeters != null && b.frame.altitudeMeters != null
        val validTime = !constantSpeed && b.time > a.time
        val gain = a.frame.elevationGainMeters ?: 0.0
        var position = a.frame.distanceMeters
        while (position < b.frame.distanceMeters) {
            altitudeKnown = altitudeKnown && heights
            timed = timed && validTime
            val end = min(start + meters, total)
            if (end > b.frame.distanceMeters) break
            val fraction = (end - a.frame.distanceMeters) / length
            val time = if (end == total) activeMillis.toDouble()
                else firstFixMillis + a.time + fraction * (b.time - a.time)
            val endGain = gain + fraction * ((b.frame.elevationGainMeters ?: gain) - gain)
            val split = WorkoutSplit(start, end, (time - startTime).takeIf { timed && it > 0 },
                (endGain - startGain).takeIf { altitudeKnown })
            maxSpeed = maxOf(maxSpeed, split.speed ?: 0.0)
            if (count / SPLITS_PER_PAGE == page) rows.add(split)
            if (end - start == meters.toDouble() && (split.speed ?: 0.0) > (fastest?.speed ?: 0.0)) fastest = split
            count++
            start = end
            startTime = time
            startGain = endGain
            position = end
            altitudeKnown = true
            timed = !constantSpeed
        }
    }
    return SplitPage(rows, count, fastest, maxSpeed)
}

internal fun WorkoutReplay.axis(sample: WorkoutReplay.Sample, byTime: Boolean): Double =
    if (byTime) (sample.time + firstFixMillis).toDouble() else sample.frame.distanceMeters

internal class ChartSelection(
    private val start: WorkoutReplay.Sample,
    private val end: WorkoutReplay.Sample,
    private val fraction: Double,
) {
    private fun blend(a: Double, b: Double) = a + (b - a) * fraction

    fun value(read: (WorkoutReplay.Sample) -> Double?): Double? {
        val a = read(start) ?: return null
        val b = read(end) ?: return null
        return blend(a, b)
    }

    val distanceMeters = blend(start.frame.distanceMeters, end.frame.distanceMeters)
    val elapsedMillis = blend(start.time.toDouble(), end.time.toDouble())
    val latitude = blend(start.frame.latitude, end.frame.latitude)
    val longitude = blend(start.frame.longitude, end.frame.longitude)
    val grade = value { it.frame.grade }
}

internal fun WorkoutReplay.selectionAt(target: Double, byTime: Boolean): ChartSelection? {
    if (byTime && constantSpeed) return null
    // Use the last fix at a repeated distance or timestamp, including the start of a new section.
    var left = 0
    var right = samples.size
    while (left < right) {
        val mid = (left + right) ushr 1
        if (axis(samples[mid], byTime) <= target) left = mid + 1 else right = mid
    }
    val a = samples.getOrNull(left - 1) ?: return null
    val from = axis(a, byTime)
    if (from == target) return ChartSelection(a, a, 0.0)
    val b = samples.getOrNull(left)?.takeIf { it.connected } ?: return null
    return ChartSelection(a, b, (target - from) / (axis(b, byTime) - from))
}
