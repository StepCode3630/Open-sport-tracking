package org.ssmap.design.screens.replay

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlin.math.roundToLong
import org.ssmap.*
import org.ssmap.design.preview.ComponentPreview
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.Samples
import org.ssmap.design.preview.ScreenPreview
import org.ssmap.design.screens.video.MemorySelection
import org.ssmap.design.theme.Spacing

internal enum class ReplayCamera(val label: Int) {
    CINEMATIC(R.string.replay_cinematic),
    OVERHEAD(R.string.replay_overhead),
    FREE(R.string.replay_free),
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun ReplayOptions(
    replay: WorkoutReplay,
    metrics: List<ReplayMetric>,
    camera: ReplayCamera,
    profile: ReplayMetric?,
    onProfile: (ReplayMetric) -> Unit,
    coloring: ReplayMetric?,
    onColor: (ReplayMetric?) -> Unit,
    showHighlights: Boolean,
    onShowHighlights: (Boolean) -> Unit,
    onHighlight: (ReplayHighlight) -> Unit,
    onCamera: (ReplayCamera) -> Unit,
    onMetrics: (List<ReplayMetric>) -> Unit,
    memories: List<WorkoutMemory>,
    selectedMemories: Set<Long>,
    onMemories: (Set<Long>) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.replay_options), style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(R.string.replay_camera), style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                ReplayCamera.entries.forEach { mode ->
                    FilterChip(selected = mode == camera, onClick = { onCamera(mode) },
                        label = { Text(stringResource(mode.label)) })
                }
            }
            if (replay.profiles.size > 1) {
                Text(stringResource(R.string.replay_chart), style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                    replay.profiles.forEach { metric ->
                        FilterChip(selected = profile == metric, onClick = { onProfile(metric) },
                            label = { Text(stringResource(metric.label)) })
                    }
                }
            }
            val colors = listOf(ReplayMetric.SPEED, ReplayMetric.GRADE).filter { it in replay.availableMetrics }
            if (colors.isNotEmpty()) {
                Text(stringResource(R.string.replay_line), style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                    FilterChip(selected = coloring == null, onClick = { onColor(null) },
                        label = { Text(stringResource(R.string.replay_gold)) })
                    colors.forEach { metric ->
                        FilterChip(selected = coloring == metric, onClick = { onColor(metric) },
                            label = { Text(stringResource(metric.label)) })
                    }
                }
                if (coloring != null) {
                    val legend = if (coloring == ReplayMetric.SPEED) R.string.replay_speed_key else R.string.replay_grade_key
                    Text(stringResource(legend), style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(bottom = 12.dp))
                }
            }
            Text(stringResource(R.string.replay_metrics, metrics.size), style = MaterialTheme.typography.titleMedium)
            replay.availableMetrics.forEach { metric ->
                val selected = metric in metrics
                val enabled = if (selected) metrics.size > 1 else metrics.size < 3
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(selected, enabled, Role.Checkbox) {
                        onMetrics(if (it) (metrics + metric).sorted() else metrics - metric)
                    },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.panel),
                ) {
                    Checkbox(selected, onCheckedChange = null, enabled = enabled)
                    Text(stringResource(metric.label))
                }
            }
            if (replay.highlights.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().toggleable(showHighlights, role = Role.Switch, onValueChange = onShowHighlights),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(R.string.replay_highlights), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Switch(checked = showHighlights, onCheckedChange = null)
                }
                if (showHighlights) replay.highlights.forEach { highlight ->
                    TextButton(onClick = { onHighlight(highlight) }, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(stringResource(highlight.label))
                            Text(highlightValue(highlight))
                        }
                    }
                }
            }
            if (memories.isNotEmpty()) {
                Text(stringResource(R.string.video_player_memories), style = MaterialTheme.typography.titleMedium)
                MemorySelection(memories, selectedMemories, memories.size, onMemories)
            }
        }
    }
}

@Composable
internal fun ReplayMetrics(
    replay: WorkoutReplay,
    frame: ReplayFrame,
    time: Long,
    metrics: List<ReplayMetric>,
    finished: Boolean,
    edit: () -> Unit,
) {
    val displayed = if (finished) listOf(ReplayMetric.DISTANCE, ReplayMetric.AVERAGE, ReplayMetric.GAIN)
        .filter { it in replay.availableMetrics } else metrics
    val unknown = stringResource(R.string.no_speed)
    @Composable
    fun Readout(metric: ReplayMetric, modifier: Modifier = Modifier) {
        val value = when (metric) {
            ReplayMetric.DISTANCE -> distance(frame.distanceMeters)
            ReplayMetric.REMAINING -> distance(replay.samples.last().frame.distanceMeters - frame.distanceMeters)
            ReplayMetric.SPEED -> speed(frame.speedMetersPerSecond)
            ReplayMetric.AVERAGE -> speed(if (time > 0) frame.distanceMeters * 1000 / time else null)
            ReplayMetric.ELAPSED -> duration(time)
            ReplayMetric.GRADE -> frame.grade?.let { stringResource(R.string.replay_grade_value, it) } ?: unknown
            ReplayMetric.GAIN, ReplayMetric.ALTITUDE -> {
                val height = if (metric == ReplayMetric.GAIN) frame.elevationGainMeters else frame.altitudeMeters
                height?.let { stringResource(R.string.replay_elevation_value, it.roundToLong()) } ?: unknown
            }
        }
        Column(modifier) {
            Text(stringResource(metric.label), style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"))
        }
    }
    val modifier = if (finished) Modifier else Modifier.combinedClickable(
        onClickLabel = stringResource(R.string.replay_options), onClick = edit, onLongClick = edit,
    )
    if (LocalDensity.current.fontScale < 1.4f) {
        Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.gap)) {
            displayed.forEach { Readout(it, Modifier.weight(1f)) }
        }
    } else {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.gap)) {
            displayed.forEach { Readout(it) }
        }
    }
}

@Composable
internal fun highlightValue(highlight: ReplayHighlight): String = when (highlight.label) {
    R.string.replay_halfway -> distance(highlight.value)
    R.string.replay_fastest -> speed(highlight.value)
    R.string.replay_steepest -> stringResource(R.string.replay_grade_value, highlight.value)
    else -> stringResource(R.string.replay_elevation_value, highlight.value.roundToLong())
}

@ComponentPreview
@Composable
private fun ReplayOptionsPreview() = DesignPreview {
    ReplayMetrics(Samples.replay, Samples.replay.at(300000), 300000, Samples.metrics, false) {}
}

@ScreenPreview
@Composable
private fun ReplayOptionsPanelPreview() = DesignPreview {
    ReplayOptions(Samples.replay, Samples.metrics, ReplayCamera.CINEMATIC, ReplayMetric.ALTITUDE,
        {}, null, {}, true, {}, {}, {}, {}, listOf(Samples.memory), emptySet(), {}, {})
}
