package org.ssmap

import android.content.SharedPreferences
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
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

internal class LibraryDisplay(private val preferences: SharedPreferences?) {
    private val modes = mutableStateMapOf<ProfileSection, LibraryMode>()
    val metrics = mutableStateMapOf<Sport, List<SummaryMetric>>()

    init {
        for (section in listOf(ProfileSection.WORKOUTS, ProfileSection.ROUTES)) {
            modes[section] = LibraryMode.restore(preferences?.getString("display-${section.name}", null))
        }
        for (sport in Sport.entries) {
            metrics[sport] = SummaryMetric.restore(preferences?.getStringSet("summary-${sport.name}", null))
        }
    }

    fun mode(workouts: Boolean) = modes.getValue(if (workouts) ProfileSection.WORKOUTS else ProfileSection.ROUTES)

    fun select(section: ProfileSection, mode: LibraryMode) {
        modes[section] = mode
        preferences?.edit { putString("display-${section.name}", mode.name) }
    }

    fun save(selection: Map<Sport, List<SummaryMetric>>) {
        metrics.putAll(selection)
        preferences?.edit {
            selection.forEach { (sport, values) -> putStringSet("summary-${sport.name}", values.map { it.name }.toSet()) }
        }
    }
}

@Composable
internal fun DisplayMenu(section: ProfileSection, display: LibraryDisplay) {
    var open by remember { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val workouts = section == ProfileSection.WORKOUTS
    val selected = display.mode(workouts)
    Box {
        IconButton(onClick = { open = true }) {
            Icon(painterResource(selected.icon), stringResource(R.string.library_display, stringResource(selected.label)))
        }
        DropdownMenu(open, { open = false }) {
            LibraryMode.entries.forEach { mode ->
                DropdownMenuItem(text = { Text(stringResource(mode.label)) },
                    leadingIcon = { Icon(painterResource(mode.icon), null) },
                    trailingIcon = { if (mode == selected) Icon(painterResource(R.drawable.ic_check), null) },
                    onClick = {
                        display.select(section, mode)
                        open = false
                    })
            }
            if (workouts) {
                HorizontalDivider()
                DropdownMenuItem(text = { Text(stringResource(R.string.library_metrics)) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_workouts), null) },
                    onClick = { open = false; editing = true })
            }
        }
    }
    if (editing) SummaryEditor(display) { editing = false }
}

@Composable
private fun SummaryEditor(display: LibraryDisplay, dismiss: () -> Unit) {
    var sport by rememberSaveable { mutableStateOf(Sport.CYCLING) }
    var draft by rememberSaveable { mutableStateOf(Sport.entries.associateWith { display.metrics.getValue(it) }) }
    val selected = draft.getValue(sport)
    AlertDialog(onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.library_metrics)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Sport.entries.forEach {
                        FilterChip(selected = it == sport, onClick = { sport = it }, label = { Text(stringResource(it.label)) })
                    }
                }
                Text(stringResource(R.string.library_metric_count, selected.size), Modifier.padding(vertical = 8.dp),
                    style = MaterialTheme.typography.bodyMedium)
                SummaryMetric.entries.forEach { metric ->
                    val checked = metric in selected
                    val enabled = if (checked) selected.size > 2 else selected.size < 3
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, enabled, Role.Checkbox) {
                        val values = if (it) selected + metric else selected - metric
                        draft = draft + (sport to values.sorted())
                    }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked, onCheckedChange = null, enabled = enabled)
                        Text(stringResource(metric.label(sport == Sport.RUNNING)), Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { display.save(draft); dismiss() }) { Text(stringResource(R.string.profile_save)) } },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) } })
}

@ScreenPreview
@Composable
private fun LibraryMetricsPreview() = DesignPreview {
    SummaryEditor(remember { LibraryDisplay(null) }) {}
}
