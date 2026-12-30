package org.ssmap

import java.math.BigDecimal

internal val GoalMetric.label get() = when (this) {
    GoalMetric.DISTANCE -> R.string.distance
    GoalMetric.ACTIVE_TIME -> R.string.active_time
    GoalMetric.ASCENT -> R.string.replay_elevation_gain
    GoalMetric.WORKOUTS -> R.string.history
    GoalMetric.ACTIVE_DAYS -> R.string.dashboard_days
}

internal fun parseTarget(metric: GoalMetric, input: String): Double? {
    val value = input.trim().replace(',', '.')
    val whole = metric == GoalMetric.WORKOUTS || metric == GoalMetric.ACTIVE_DAYS
    if (whole) return value.toIntOrNull()?.takeIf { it > 0 }?.toDouble()
    if (value.any { it !in '0'..'9' && it != '.' }) return null
    val number = value.toBigDecimalOrNull() ?: return null
    val amount = if (metric == GoalMetric.DISTANCE) number.movePointRight(3) else number
    return amount.toDouble().takeIf { it.isFinite() && it > 0 && BigDecimal.valueOf(it).compareTo(amount) == 0 }
}

internal fun targetTime(hours: String, minutes: String, seconds: String): Long? {
    fun number(text: String) = text.ifEmpty { "0" }.toIntOrNull()?.takeIf { it >= 0 }
    val h = number(hours) ?: return null
    val m = number(minutes)?.takeIf { it < 60 } ?: return null
    val s = number(seconds)?.takeIf { it < 60 } ?: return null
    return ((h * 3600L + m * 60 + s) * 1000).takeIf { it > 0 }
}

internal fun targetNumber(metric: GoalMetric, amount: Double): String {
    val value = BigDecimal.valueOf(amount)
    return (if (metric == GoalMetric.DISTANCE) value.movePointLeft(3) else value)
        .stripTrailingZeros().toPlainString().replace('.', decimalSeparator)
}
