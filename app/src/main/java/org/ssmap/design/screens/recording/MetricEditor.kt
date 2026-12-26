package org.ssmap.design.screens.recording

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.ssmap.*
import org.ssmap.design.components.Metric
import org.ssmap.design.components.PrimaryButton
import org.ssmap.design.components.SportLabel
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.PreviewBackdrop
import org.ssmap.design.preview.ScreenPreview
import org.ssmap.design.theme.Spacing

internal class MetricEditor(val edit: (Int) -> Unit, val swap: (Int, Int) -> Unit) {
    private val bounds = Array(3) { Rect.Zero }
    private var target by mutableStateOf<Int?>(null)

    @Composable
    fun Reading(index: Int, label: Int, value: String, style: TextStyle) {
        val haptic = LocalHapticFeedback.current
        val highlight by animateColorAsState(if (target == index) MaterialTheme.colorScheme.secondaryContainer
            else androidx.compose.ui.graphics.Color.Transparent, label = "drop target")
        val action = stringResource(R.string.metrics_replace, stringResource(label))
        Box(Modifier.heightIn(min = 48.dp).background(highlight, MaterialTheme.shapes.small)
            .onGloballyPositioned { bounds[index] = it.boundsInRoot() }
            .clickable(onClickLabel = action, role = Role.Button) { edit(index) }
            .pointerInput(this@MetricEditor, index) {
                var point = Offset.Zero
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        point = bounds[index].topLeft + it
                        target = index
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onDragCancel = { target = null },
                    onDragEnd = {
                        target?.takeIf { it != index }?.let { swap(index, it) }
                        target = null
                    },
                ) { change, delta ->
                    change.consume()
                    point += delta
                    target = bounds.indexOfFirst { point in it }.takeIf { it >= 0 }
                }
            }) {
            AnimatedContent(label to value, label = "metric selection") { (name, sample) ->
                Metric(name, sample, valueStyle = style, editable = true)
            }
        }
    }
}

@Composable
private fun examples(sport: Sport): Map<RecordingMetric, String> {
    val average = when (sport) {
        Sport.CYCLING -> 6.2
        Sport.RUNNING -> 3.1
        Sport.WALKING -> 1.4
    }
    val running = sport == Sport.RUNNING
    return mapOf(
        RecordingMetric.CURRENT to performance(average * 1.1, running),
        RecordingMetric.DISTANCE to distance(average * 1800),
        RecordingMetric.TIME to duration(1_800_000),
        RecordingMetric.AVERAGE to performance(average, running),
        RecordingMetric.ALTITUDE to elevation(524.0),
        RecordingMetric.GAIN to elevation(186.0),
        RecordingMetric.CLOCK to "14:32",
    )
}

@Composable
internal fun RecordingMetricPicker(
    initialSport: Sport, metrics: Map<Sport, List<RecordingMetric>>, dismiss: () -> Unit,
    map: @Composable (Dp) -> Unit, save: (Map<Sport, List<RecordingMetric>>) -> Unit,
) {
    var sport by rememberSaveable { mutableStateOf(initialSport) }
    var draft by rememberSaveable { mutableStateOf(metrics) }
    var previous by rememberSaveable { mutableStateOf<List<RecordingMetric>?>(null) }
    var size by rememberSaveable { mutableStateOf(RecordingPanelSize.STANDARD) }
    var slot by rememberSaveable { mutableStateOf<Int?>(null) }
    val selected = draft.getValue(sport)
    val values = examples(sport)
    fun update(next: List<RecordingMetric>) {
        if (next == selected) return
        previous = selected
        draft = draft + (sport to next)
    }
    val editor = remember(sport, selected, size) {
        MetricEditor({ slot = it }) { from, to -> update(selected.selectMetric(from, selected[to])) }
    }
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.panel), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.recording_metrics), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    IconButton(enabled = previous != null, onClick = {
                        previous?.let { draft = draft + (sport to it) }
                        previous = null
                    }) { Icon(painterResource(R.drawable.ic_undo), stringResource(R.string.metrics_undo)) }
                    IconButton(onClick = { update(RecordingMetric.restore(sport, null)) }) {
                        Icon(painterResource(R.drawable.ic_replay_restart), stringResource(R.string.metrics_reset))
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.panel),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.small)) {
                    Sport.entries.forEach { choice ->
                        FilterChip(selected = choice == sport, onClick = {
                            if (sport != choice) {
                                sport = choice
                                previous = null
                            }
                        }, label = { SportLabel(choice) { Text(stringResource(choice.label)) } })
                    }
                }
                Box(Modifier.weight(1f)) {
                    CurrentWorkoutContent(PaddingValues(0.dp), sport, R.string.metrics_preview, false, false,
                        "", "", selected.visibleMetrics(RecordingPanelSize.EXPANDED).map { it.label(sport) to values.getValue(it) },
                        size, { size = it }, {}, {}, {}, {}, editor = editor, map = map)
                }
                Row(Modifier.padding(horizontal = Spacing.panel, vertical = Spacing.small),
                    verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = dismiss, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.cancel)) }
                    PrimaryButton({ save(draft) }, Modifier.weight(1f)) { Text(stringResource(R.string.profile_save)) }
                }
            }
        }
        slot?.let { index ->
            MetricChoices(sport, selected[index], values, { slot = null }) {
                update(selected.selectMetric(index, it))
                slot = null
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MetricChoices(sport: Sport, current: RecordingMetric, values: Map<RecordingMetric, String>,
                          dismiss: () -> Unit, choose: (RecordingMetric) -> Unit) {
    ModalBottomSheet(onDismissRequest = dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = Spacing.panel)) {
            Text(stringResource(R.string.metrics_replace, stringResource(current.label(sport))),
                style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.metrics_hint), Modifier.padding(vertical = Spacing.gap),
                style = MaterialTheme.typography.bodyMedium)
            values.forEach { (metric, value) ->
                val icon = when (metric) {
                    RecordingMetric.CURRENT -> R.drawable.ic_speed
                    RecordingMetric.AVERAGE -> R.drawable.ic_statistics
                    RecordingMetric.DISTANCE -> R.drawable.ic_track
                    RecordingMetric.TIME -> R.drawable.ic_timer
                    RecordingMetric.CLOCK -> R.drawable.ic_clock
                    RecordingMetric.ALTITUDE -> R.drawable.ic_terrain
                    RecordingMetric.GAIN -> R.drawable.ic_gain
                }
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp)
                    .selectable(metric == current, role = Role.RadioButton) { choose(metric) },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                    Icon(painterResource(icon), null, Modifier.size(24.dp))
                    Text(stringResource(metric.label(sport)), Modifier.weight(1f))
                    Text(value, style = MaterialTheme.typography.titleSmall)
                    RadioButton(metric == current, onClick = null)
                }
            }
        }
    }
}

@ScreenPreview
@Composable
private fun RecordingMetricPickerPreview() = DesignPreview {
    RecordingMetricPicker(Sport.RUNNING, Sport.entries.associateWith { RecordingMetric.restore(it, null) },
        {}, { PreviewBackdrop() }) {}
}
