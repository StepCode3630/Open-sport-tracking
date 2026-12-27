package org.ssmap.design.screens.statistics

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.ssmap.*
import org.ssmap.design.components.Metric
import org.ssmap.design.components.SportLabel
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.Samples
import org.ssmap.design.preview.ScreenPreview
import org.ssmap.design.screens.profile.ProfileBackTitle
import org.ssmap.design.theme.Spacing

@Composable
internal fun Modifier.chartInput(detail: Boolean, horizontal: Boolean, first: () -> Unit,
    select: (Offset, IntSize) -> Unit): Modifier {
    val pick by rememberUpdatedState(select)
    val open = stringResource(R.string.dashboard_open)
    val taps = semantics { onClick(open) { first(); true } }
        .pointerInput(Unit) { detectTapGestures { pick(it, size) } }
    if (!detail) return taps
    return taps.pointerInput(horizontal) {
        if (horizontal) detectHorizontalDragGestures { change, _ -> pick(change.position, size) }
        else detectDragGestures { change, _ -> pick(change.position, size) }
    }
}

@Composable
internal fun StepButton(previous: Boolean, enabled: Boolean, month: Boolean = false, action: () -> Unit) {
    val label = when {
        month -> if (previous) R.string.dashboard_previous_month else R.string.dashboard_next_month
        previous -> R.string.dashboard_previous_point
        else -> R.string.dashboard_next_point
    }
    IconButton(onClick = action, enabled = enabled) {
        Icon(painterResource(R.drawable.ic_chevron_right), stringResource(label), Modifier.rotate(if (previous) 180f else 0f))
    }
}

@Composable
internal fun PointControls(index: Int, values: List<Double?>, select: (Int) -> Unit,
    label: @Composable (Int) -> String) {
    val previous = (index - 1 downTo 0).firstOrNull { values[it] != null }
    val next = (index + 1..values.lastIndex).firstOrNull { values[it] != null }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween) {
        StepButton(true, previous != null) { previous?.let(select) }
        Text(if (index < 0) stringResource(R.string.dashboard_clear) else label(index),
            Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center)
        StepButton(false, next != null) { next?.let(select) }
    }
}

@Composable
internal fun DashboardAnalysis(block: DashboardBlock, stats: PeriodStatistics, selection: DashboardFocus,
    period: String, sports: String, change: (DashboardFocus?) -> Unit, openWorkout: (Long) -> Unit) {
    val analysis = block.analysis(selection.figure)
    val focus = remember(stats, analysis, selection) { stats.resolve(analysis, selection) }
    val rows = remember(stats, analysis, focus) { stats.contributors(analysis, focus) }
    val sport = focus.sport
    val value = focus.figure
    val summary = stats.figure(value, block.family, sport)
    Dialog(onDismissRequest = { change(null) }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding()) {
                ProfileBackTitle(block.title.ifBlank { stringResource(block.family.label) }) { change(null) }
                LazyColumn(Modifier.fillMaxSize()) {
                    item {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                            SportLabel(sport) {
                                Caption(stringResource(R.string.dashboard_series, period,
                                    if (sport == null) sports else stringResource(sport.label)))
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Metric(value.caption(sport), value.format(summary, block.family, sport), Modifier.weight(1f))
                                if (focus.key != null) IconButton(onClick = { change(focus.copy(key = null)) }) {
                                    Icon(painterResource(R.drawable.ic_replay_restart), stringResource(R.string.dashboard_clear))
                                }
                            }
                            if (analysis.family == BlockFamily.DISTANCE && value == DashboardValue.DISTANCE &&
                                stats.undated.isNotEmpty()) Caption(stringResource(R.string.dashboard_undated,
                                    distance(stats.undatedDistances.values.sum())))
                            if (analysis.distribution) Distribution(analysis, stats, focus, change)
                            else Timeline(analysis, stats, sport, focus, change)
                            Text(stringResource(R.string.dashboard_related, rows.size),
                                Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.titleMedium)
                            if (rows.isEmpty()) Caption(stringResource(R.string.dashboard_empty))
                        }
                    }
                    items(rows, key = { it.id }) { workout ->
                        HorizontalDivider()
                        Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { openWorkout(workout.id) }
                            .padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                SportLabel(workout.sport) {
                                    Text(workout.name.ifBlank { stringResource(workout.sport.label) },
                                        style = MaterialTheme.typography.titleMedium)
                                }
                                Caption(workoutDateLabel(workout))
                                Caption(listOfNotNull(if (workout.name.isBlank()) null else stringResource(workout.sport.label),
                                    distance(workout.distanceMeters), workout.measuredActiveMillis?.let(::duration)).joinToString(" · "))
                            }
                            Icon(painterResource(R.drawable.ic_chevron_right), null)
                        }
                    }
                }
            }
        }
    }
}

@ScreenPreview
@Composable
private fun DashboardAnalysisPanelPreview() = DesignPreview {
    DashboardAnalysis(Samples.block, Samples.stats, DashboardFocus(1, Samples.block.series),
        "Cette semaine", "Tous les sports", {}, {})
}
