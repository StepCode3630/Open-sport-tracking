package org.ssmap

import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateMapOf
import androidx.core.content.edit

internal enum class LibraryMode(val label: Int, val icon: Int) {
    EXPANDABLE(R.string.library_expandable, R.drawable.ic_layers),
    COMPACT(R.string.library_compact, R.drawable.ic_compact),
    MAP(R.string.tab_map, R.drawable.ic_tab_map);

    companion object {
        fun restore(saved: String?) = entries.find { it.name == saved } ?: EXPANDABLE
    }
}

internal enum class SummaryMetric(val label: Int, val short: Int = label) {
    DISTANCE(R.string.distance),
    TIME(R.string.active_time),
    AVERAGE(R.string.average_speed, R.string.library_average),
    GAIN(R.string.replay_elevation_gain, R.string.library_gain),
    LOSS(R.string.elevation_loss, R.string.library_loss),
    PEAK(R.string.maximum_speed, R.string.library_peak);

    fun label(running: Boolean) = when {
        running && this == AVERAGE -> R.string.average_pace
        running && this == PEAK -> R.string.fastest_pace
        else -> label
    }

    companion object {
        fun restore(saved: Set<String>?): List<SummaryMetric> =
            entries.filter { it.name in saved.orEmpty() }.takeIf { it.size in 2..3 } ?: listOf(DISTANCE, TIME, AVERAGE)
    }
}

internal class LibraryDisplay(private val preferences: SharedPreferences) {
    private val modes = mutableStateMapOf<ProfileSection, LibraryMode>()
    val metrics = mutableStateMapOf<Sport, List<SummaryMetric>>()

    init {
        for (section in listOf(ProfileSection.WORKOUTS, ProfileSection.ROUTES)) {
            modes[section] = LibraryMode.restore(preferences.getString("display-${section.name}", null))
        }
        for (sport in Sport.entries) {
            metrics[sport] = SummaryMetric.restore(preferences.getStringSet("summary-${sport.name}", null))
        }
    }

    fun mode(workouts: Boolean) = modes.getValue(if (workouts) ProfileSection.WORKOUTS else ProfileSection.ROUTES)

    fun select(section: ProfileSection, mode: LibraryMode) {
        modes[section] = mode
        preferences.edit { putString("display-${section.name}", mode.name) }
    }

    fun save(selection: Map<Sport, List<SummaryMetric>>) {
        metrics.putAll(selection)
        preferences.edit {
            selection.forEach { (sport, values) -> putStringSet("summary-${sport.name}", values.map { it.name }.toSet()) }
        }
    }
}
