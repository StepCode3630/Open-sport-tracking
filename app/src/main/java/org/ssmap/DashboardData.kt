package org.ssmap

import java.time.LocalDate
import org.ssmap.DashboardValue.*

internal fun ActivityTotals.measure(value: DashboardValue): Double? = when (value) {
    TIME -> activeMillis?.toDouble()
    DISTANCE -> distanceMeters
    COUNT -> count.toDouble()
    GAIN -> gainMeters
    LOSS -> lossMeters
    else -> error("Unsupported total $value")
}

private fun DashboardValue.band() = when (this) {
    UPHILL -> TrackBand.HIGH
    DOWNHILL -> TrackBand.LOW
    FLAT -> TrackBand.MIDDLE
    else -> error("Unsupported terrain $this")
}

internal fun PeriodStatistics.figure(value: DashboardValue, family: BlockFamily, sport: Sport? = null): Double? =
    when (value) {
        TIME, DISTANCE, COUNT, GAIN, LOSS -> totals.measure(value)
        AVERAGE -> when (family) {
            BlockFamily.DURATION -> averageActiveMillis
            BlockFamily.DISTANCE -> averageDistanceMeters
            else -> performance[sport]?.averageMetersPerSecond
        }
        LONGEST -> if (family == BlockFamily.DURATION) longestActiveMillis?.toDouble() else longestDistanceMeters
        DAYS -> activeDays.toDouble()
        FREQUENCY -> workoutsPerWeek
        PEAK -> performance[sport]?.peakMetersPerSecond
        GAIN_AVERAGE -> averageGainMeters
        GAIN_MAX -> maximumGainMeters
        LOW -> minimumAltitudeMeters
        HIGH -> maximumAltitudeMeters
        UPHILL, DOWNHILL, FLAT -> terrainMeters[value.band()]
        CURRENT -> currentStreak.toDouble()
        BEST -> longestStreak.toDouble()
    }

internal data class DashboardPoint(val day: LocalDate, val value: Double?)

internal fun PeriodStatistics.timeline(block: DashboardBlock, sport: Sport? = null): List<DashboardPoint> {
    val value = requireNotNull(block.series)
    if (value == COUNT) {
        var count = 0
        return byDay.map { (date, totals) ->
            count += totals.count
            DashboardPoint(date, (if (block.cumulative) count else totals.count).toDouble())
        }
    }
    var terrain = 0.0
    return activities.mapNotNull { activity ->
        val workout = activity.workout
        if (sport != null && workout.sport != sport) return@mapNotNull null
        val track = activity.track
        val measured = when (value) {
            TIME -> workout.measuredActiveMillis?.toDouble()
            DISTANCE -> workout.distanceMeters
            GAIN -> track.gainMeters
            LOSS -> track.lossMeters
            AVERAGE -> workout.averageSpeed
            PEAK -> track.peakMetersPerSecond
            LOW -> track.minimumAltitudeMeters
            HIGH -> track.maximumAltitudeMeters
            UPHILL, DOWNHILL, FLAT -> track.terrainMeters[value.band()]
            else -> error("Unsupported series $value")
        }
        val amount = when {
            measured == null -> null
            !block.cumulative -> measured
            block.family == BlockFamily.TERRAIN -> { terrain += measured; terrain }
            else -> activity.cumulative.measure(value)
        }
        val plotted = if (sport == Sport.RUNNING) amount?.takeIf { it > 0 }?.let { 1000 / it } else amount
        DashboardPoint(activity.departure.toLocalDate(), plotted)
    }
}
