package org.ssmap

internal enum class RecordingMetric(private val speedLabel: Int, private val paceLabel: Int = speedLabel) {
    CURRENT(R.string.current_speed, R.string.pace),
    DISTANCE(R.string.distance),
    TIME(R.string.active_time),
    AVERAGE(R.string.average_speed, R.string.average_pace),
    ALTITUDE(R.string.replay_height),
    GAIN(R.string.replay_elevation_gain),
    CLOCK(R.string.recording_clock);

    fun label(sport: Sport) = if (sport == Sport.RUNNING) paceLabel else speedLabel

    companion object {
        fun restore(sport: Sport, saved: String?): List<RecordingMetric> {
            val defaults = if (sport == Sport.WALKING) listOf(DISTANCE, TIME, CURRENT)
                else listOf(CURRENT, DISTANCE, TIME)
            val known = saved.orEmpty().split(',').mapNotNull { name -> entries.find { it.name == name } }
            return (known + defaults).distinct().take(3)
        }
    }
}

internal enum class RecordingPanelSize {
    COMPACT, STANDARD, EXPANDED;

    fun step(expand: Boolean) = entries[(ordinal + if (expand) 1 else -1).coerceIn(entries.indices)]
}

internal fun List<RecordingMetric>.selectMetric(slot: Int, metric: RecordingMetric): List<RecordingMetric> =
    toMutableList().apply {
        val previousSlot = indexOf(metric)
        if (previousSlot >= 0) set(previousSlot, this[slot])
        set(slot, metric)
    }

internal fun List<RecordingMetric>.visibleMetrics(size: RecordingPanelSize, paused: Boolean = false) =
    when (size) {
        RecordingPanelSize.COMPACT -> emptyList()
        RecordingPanelSize.STANDARD -> this
        RecordingPanelSize.EXPANDED -> this + (RecordingMetric.entries - toSet())
    }.filterNot { paused && it == RecordingMetric.CURRENT }

internal const val PANEL_FLING_DP_PER_SECOND = 550f

internal fun panelDestination(height: Float, standard: Float, expanded: Float?, velocityDp: Float): RecordingPanelSize {
    val high = if (expanded == null) RecordingPanelSize.STANDARD else RecordingPanelSize.EXPANDED
    return when {
        velocityDp <= -PANEL_FLING_DP_PER_SECOND -> high
        velocityDp >= PANEL_FLING_DP_PER_SECOND -> RecordingPanelSize.COMPACT
        height < standard / 2 -> RecordingPanelSize.COMPACT
        expanded != null && height > (standard + expanded) / 2 -> high
        else -> RecordingPanelSize.STANDARD
    }
}
