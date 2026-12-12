package org.ssmap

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
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Switch
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlin.math.roundToLong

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
    video: VideoExport,
    onQuality: (VideoQuality) -> Unit,
    onExport: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 12.dp)) {
            Text(stringResource(R.string.video_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.video_duration, video.seconds, distance(replay.samples.last().frame.distanceMeters)),
                style = MaterialTheme.typography.bodyMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VideoQuality.entries.forEach { quality ->
                    FilterChip(selected = quality == video.quality, onClick = { onQuality(quality) },
                        label = { Text(stringResource(quality.label)) })
                }
            }
            Text(stringResource(R.string.video_size, video.estimatedMegabytes),
                style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.video_details, video.quality.width, video.quality.height, video.quality.fps),
                style = MaterialTheme.typography.bodySmall)
            Button(onClick = { onExport?.invoke() }, enabled = onExport != null,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp)) {
                Text(stringResource(R.string.video_export))
            }
            Text(stringResource(R.string.replay_camera), style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReplayCamera.entries.forEach { mode ->
                    FilterChip(selected = mode == camera, onClick = { onCamera(mode) },
                        label = { Text(stringResource(mode.label)) })
                }
            }
            if (replay.profiles.size > 1) {
                Text(stringResource(R.string.replay_chart), style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    replay.profiles.forEach { metric ->
                        FilterChip(selected = profile == metric, onClick = { onProfile(metric) },
                            label = { Text(stringResource(metric.label)) })
                    }
                }
            }
            val colors = listOf(ReplayMetric.SPEED, ReplayMetric.GRADE).filter { it in replay.availableMetrics }
            if (colors.isNotEmpty()) {
                Text(stringResource(R.string.replay_line), style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
            if (replay.highlights.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().toggleable(showHighlights, role = Role.Switch, onValueChange = onShowHighlights),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(R.string.replay_highlights), style = MaterialTheme.typography.titleMedium)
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
            Text(stringResource(R.string.replay_metrics, metrics.size), style = MaterialTheme.typography.titleMedium)
            replay.availableMetrics.forEach { metric ->
                val selected = metric in metrics
                val enabled = if (selected) metrics.size > 1 else metrics.size < 3
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(selected, enabled, Role.Checkbox) {
                        onMetrics(if (it) (metrics + metric).sorted() else metrics - metric)
                    },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Checkbox(selected, onCheckedChange = null, enabled = enabled)
                    Text(stringResource(metric.label))
                }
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
        Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            displayed.forEach { Readout(it, Modifier.weight(1f)) }
        }
    } else {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
