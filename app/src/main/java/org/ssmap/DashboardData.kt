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
        DISTANCE -> if (family == BlockFamily.DISTANCE) totals.distanceMeters else dated.distanceMeters
        TIME, COUNT, GAIN, LOSS -> totals.measure(value)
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

internal data class DashboardPoint(val day: LocalDate, val value: Double?, val key: Long)

internal fun PeriodStatistics.timeline(block: DashboardBlock, sport: Sport? = null): List<DashboardPoint> {
    val value = block.series
    if (value == COUNT) {
        var count = 0
        return byDay.map { (date, totals) ->
            count += totals.count
            DashboardPoint(date, (if (block.cumulative) count else totals.count).toDouble(), date.toEpochDay())
        }
    }
    var terrain = 0.0
    return activities.mapNotNull { activity ->
        val workout = activity.workout
        if (sport != null && workout.sport != sport) return@mapNotNull null
        val measured = activity.measure(value)
        val amount = when {
            measured == null -> null
            !block.cumulative -> measured
            block.family == BlockFamily.TERRAIN -> { terrain += measured; terrain }
            else -> activity.cumulative.measure(value)
        }
        val plotted = if (sport == Sport.RUNNING) amount?.takeIf { it > 0 }?.let { 1000 / it } else amount
        DashboardPoint(activity.departure.toLocalDate(), plotted, workout.id)
    }
}

internal fun ActivityStatistics.measure(value: DashboardValue): Double? = when (value) {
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

// A chart position can move after a sport edit or deletion. Save its identity instead of its index.
internal data class DashboardFocus(
    val blockId: Int,
    val figure: DashboardValue,
    val sport: Sport? = null,
    val key: Long? = null,
) : java.io.Serializable

internal fun DashboardBlock.analysis(figure: DashboardValue): DashboardBlock {
    val measure = when (figure) {
        CURRENT, BEST -> series
        DAYS, FREQUENCY -> COUNT
        GAIN_MAX, GAIN_AVERAGE -> GAIN
        AVERAGE, LONGEST -> family.series.first()
        else -> figure
    }
    val mode = when {
        chart != DashboardChart.NONE -> chart
        family == BlockFamily.STREAKS -> DashboardChart.HEATMAP
        family == BlockFamily.DISTANCE || family == BlockFamily.PERFORMANCE || family == BlockFamily.ALTITUDE -> DashboardChart.LINE
        else -> DashboardChart.BARS
    }
    return copy(chart = mode, series = measure, cumulative = cumulative && chart != DashboardChart.NONE && series == measure)
}

internal fun PeriodStatistics.groups(group: DistributionGroup): Map<Int, ActivityTotals> = when (group) {
    DistributionGroup.SPORT -> Sport.entries.filter { it in bySport }.associate { it.ordinal to bySport.getValue(it) }
    DistributionGroup.WEEKDAY -> byWeekday.mapKeys { it.key.ordinal }
    DistributionGroup.HOUR -> byHour
}

private fun ActivityStatistics.group(group: DistributionGroup) = when (group) {
    DistributionGroup.SPORT -> workout.sport.ordinal
    DistributionGroup.WEEKDAY -> departure.dayOfWeek.ordinal
    DistributionGroup.HOUR -> departure.hour
}

private fun PeriodStatistics.streakDays(current: Boolean): Set<LocalDate> {
    if (current) return byDay.keys.toList().takeLast(currentStreak).toSet()
    // Consecutive dates have the same difference between day number and active-day index.
    return byDay.keys.withIndex().groupBy({ it.value.toEpochDay() - it.index }, { it.value })
        .values.filter { it.size == longestStreak }.flatten().toSet()
}

// Reopen the period if the selected point disappeared while viewing or editing its workout.
internal fun PeriodStatistics.resolve(analysis: DashboardBlock, focus: DashboardFocus): DashboardFocus {
    val key = focus.key ?: return focus
    val present = when {
        analysis.distribution -> key.toInt() in groups(analysis.group)
        analysis.chart == DashboardChart.HEATMAP -> from != null && key in from.toEpochDay()..through.toEpochDay()
        analysis.series == COUNT -> LocalDate.ofEpochDay(key) in byDay
        else -> activities.any { it.workout.id == key && (focus.sport == null || it.workout.sport == focus.sport) }
    }
    return if (present) focus else focus.copy(key = null)
}

internal fun PeriodStatistics.contributors(analysis: DashboardBlock, focus: DashboardFocus): List<Workout> {
    val key = focus.key
    val measure = analysis.series
    val selected = focus.figure
    val days = when {
        key != null -> null
        selected == CURRENT || selected == BEST -> streakDays(selected == CURRENT)
        else -> null
    }
    val extreme = selected in listOf(LONGEST, LOW, HIGH, PEAK, GAIN_MAX)
    val target = if (extreme) figure(selected, analysis.family, focus.sport) else null
    val daily = measure == COUNT || analysis.chart == DashboardChart.HEATMAP
    val end = if (key != null && !daily && !analysis.distribution) {
        activities.indexOfFirst { it.workout.id == key }.takeIf { it >= 0 } ?: return emptyList()
    } else activities.lastIndex
    val result = mutableListOf<Workout>()
    val start = if (key != null && !daily && !analysis.distribution && !analysis.cumulative) end else 0
    for (i in end downTo start) {
        val activity = activities[i]
        val workout = activity.workout
        if (focus.sport != null && workout.sport != focus.sport) continue
        val day = activity.departure.toLocalDate()
        if (key != null) {
            val matches = when {
                analysis.distribution -> activity.group(analysis.group).toLong() == key
                daily -> day.toEpochDay() == key || analysis.cumulative && day.toEpochDay() < key
                else -> true
            }
            if (!matches) continue
        }
        if (days != null) {
            if (day in days) result.add(workout)
            continue
        }
        val value = if (measure == COUNT) 1.0 else activity.measure(measure) ?: continue
        if (key == null && extreme && value != target) continue
        result.add(workout)
    }
    if (key == null && analysis.family == BlockFamily.DISTANCE && selected == DISTANCE) result.addAll(undated)
    return result
}

internal fun plotIndex(x: Float, size: Int, bars: Boolean): Int {
    val position = if (bars) x * size else x * (size - 1) + .5f
    return position.toInt().coerceIn(0, size - 1)
}

internal fun pieIndex(x: Float, y: Float, amounts: List<Double?>): Int? {
    val dx = x - .5f
    val dy = y - .5f
    if (dx * dx + dy * dy > .25f) return null
    val turn = kotlin.math.atan2(dx.toDouble(), -dy.toDouble()) / (2 * Math.PI)
    val target = (if (turn < 0) turn + 1 else turn) * amounts.filterNotNull().sum()
    var total = 0.0
    return amounts.indices.firstOrNull { i ->
        total += amounts[i] ?: 0.0
        total > target
    }
}
