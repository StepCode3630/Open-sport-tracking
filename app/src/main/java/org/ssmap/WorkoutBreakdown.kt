package org.ssmap

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
private fun BreakdownSection(title: Int, content: @Composable () -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val state = stringResource(if (expanded) R.string.video_expanded else R.string.video_collapsed)
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().semantics { stateDescription = state }
                .clickable(role = Role.Button) { expanded = !expanded }.padding(Spacing.page),
                verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                val angle by animateFloatAsState(if (expanded) 90f else 0f, tween(200), label = "Section chevron")
                Icon(painterResource(R.drawable.ic_chevron_right), null, Modifier.rotate(angle))
            }
            AnimatedVisibility(expanded,
                enter = expandVertically(tween(200), expandFrom = Alignment.Top) + fadeIn(tween(160)),
                exit = shrinkVertically(tween(200), shrinkTowards = Alignment.Top) + fadeOut(tween(120))) {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
            }
        }
    }
}

@Composable
private fun Detail(label: Int, value: String) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(label), style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
internal fun WorkoutBreakdown(data: WorkoutInsights) {
    val workout = data.workout
    val replay = data.replay
    val running = workout.sport == Sport.RUNNING
    if (!replay.constantSpeed && workout.distanceMeters > 0) {
        BreakdownSection(R.string.splits) { SplitChart(workout, replay) }
    }
    if (TrackMode.GRADE in data.modes) {
        BreakdownSection(R.string.terrain_summary) { TerrainSummary(data) }
    }
    if (data.times.isNotEmpty()) {
        BreakdownSection(if (running) R.string.pace_summary else R.string.speed_summary) { SpeedSummary(data) }
    }
    if (replay.constantSpeed && replay.samples.none { it.frame.altitudeMeters != null }) return
    BreakdownSection(R.string.workout_details) {
        val finish = workout.finishedAt
        if (!replay.constantSpeed && finish != null && finish >= workout.startedAt) {
            val clock = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault())
            Detail(R.string.start_time, clock.format(Instant.ofEpochMilli(workout.startedAt)))
            Detail(R.string.end_time, clock.format(Instant.ofEpochMilli(finish)))
            val total = finish - workout.startedAt
            Detail(R.string.total_time, duration(total))
            if (!workout.imported && total >= workout.activeMillis) {
                Detail(R.string.pause_time, duration(total - workout.activeMillis))
            }
        }
        val data by produceState<WorkoutAnalysis?>(null, replay) {
            value = withContext(Dispatchers.Default) { replay.analyze() }
        }
        data?.let { stats ->
            stats.minimum?.let { Detail(R.string.minimum_height, elevation(it)) }
            stats.meanAltitude?.let { Detail(R.string.average_height, elevation(it)) }
            stats.steepest?.let { Detail(R.string.maximum_grade, stringResource(R.string.replay_grade_value, it)) }
            stats.meanClimb?.let { Detail(R.string.climb_grade, stringResource(R.string.replay_grade_value, it)) }
            stats.bestKm?.let { Detail(R.string.best_km, performance(it, running)) }
            stats.bestFiveKm?.let { Detail(R.string.best_five_km, performance(it, running)) }
        }
    }
}

@Composable
private fun splitLabel(meters: Int) = if (meters >= 1000 && meters % 1000 == 0) stringResource(R.string.split_km, meters / 1000)
    else elevation(meters.toDouble())

@Composable
private fun SplitChart(workout: Workout, replay: WorkoutReplay) {
    val options = listOf(500, 1000, 2000, 5000, 10000)
    var meters by rememberSaveable(workout.sport) { mutableIntStateOf(if (workout.sport == Sport.CYCLING) 5000 else 1000) }
    var page by rememberSaveable(meters) { mutableIntStateOf(0) }
    var custom by rememberSaveable { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (size in options) FilterChip(meters == size, { meters = size }, { Text(splitLabel(size)) })
        FilterChip(meters !in options, { custom = true }, {
            Text(if (meters in options) stringResource(R.string.split_custom) else splitLabel(meters))
        })
    }
    if (custom) {
        var input by rememberSaveable { mutableStateOf("") }
        val size = input.toIntOrNull()?.takeIf { it > 0 }
        AlertDialog(onDismissRequest = { custom = false },
            text = {
                OutlinedTextField(input, { input = it }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    label = { Text(stringResource(R.string.split_distance)) }, isError = input.isNotEmpty() && size == null)
            },
            confirmButton = {
                TextButton(enabled = size != null, onClick = { meters = checkNotNull(size); custom = false }) {
                    Text(stringResource(R.string.split_apply))
                }
            },
            dismissButton = { TextButton({ custom = false }) { Text(stringResource(R.string.cancel)) } })
    }
    val result by produceState<SplitPage?>(null, replay, meters, page) {
        value = withContext(Dispatchers.Default) { replay.splitPage(meters, page, workout.activeMillis) }
    }
    val splits = result ?: return
    for (split in splits.rows) {
        val best = split == splits.fastest
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
            if (best) Text(stringResource(R.string.split_best), style = MaterialTheme.typography.labelMedium)
            DetailRange(split, workout.sport == Sport.RUNNING)
            split.speed?.let { speed ->
                val colors = MaterialTheme.colorScheme
                Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(colors.outlineVariant)) {
                    Box(Modifier.fillMaxWidth((speed / splits.maxSpeed).toFloat()).height(6.dp)
                        .background(if (best) colors.primaryContainer else colors.onSurfaceVariant, CircleShape))
                }
            }
        }
    }
    val pages = (splits.count - 1) / SPLITS_PER_PAGE + 1
    if (pages > 1) FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton({ page-- }, enabled = page > 0) { Text(stringResource(R.string.memory_previous)) }
        Text(stringResource(R.string.split_page, page + 1, pages), Modifier.padding(vertical = 12.dp))
        TextButton({ page++ }, enabled = page + 1 < pages) { Text(stringResource(R.string.memory_next)) }
    }
}

@Composable
private fun DetailRange(split: WorkoutSplit, running: Boolean) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(R.string.split_range, splitLabel(split.start.toInt()), splitLabel(split.end.roundToLong().toInt())),
            style = MaterialTheme.typography.labelLarge)
        Text(performance(split.speed, running), style = MaterialTheme.typography.titleSmall)
    }
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        split.millis?.let { Text(duration((it / 1000).roundToLong() * 1000), style = MaterialTheme.typography.bodySmall) }
        split.gain?.let { Text(stringResource(R.string.replay_share_gain, elevation(it)), style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
private fun share(fraction: Double) = stringResource(R.string.track_share, decimal(fraction * 100, 1))

@Composable
private fun TerrainSummary(data: WorkoutInsights) {
    val total = data.terrain.values.sum()
    val parts = listOf(TrackBand.HIGH to R.string.terrain_up, TrackBand.MIDDLE to R.string.terrain_flat,
        TrackBand.LOW to R.string.terrain_down, TrackBand.UNKNOWN to R.string.track_unknown)
    Row(Modifier.fillMaxWidth().clip(CircleShape)) {
        for ((band, _) in parts) {
            val fraction = data.terrain.getValue(band) / total
            if (fraction > 0) Box(Modifier.weight(fraction.toFloat()).height(14.dp).background(band.chartColor()))
        }
    }
    for ((band, label) in parts) {
        val meters = data.terrain.getValue(band)
        if (band == TrackBand.UNKNOWN && meters == 0.0) continue
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            BandLabel(band, stringResource(label))
            Text(stringResource(R.string.replay_summary, distance(meters), share(meters / total)),
                style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun SpeedSummary(data: WorkoutInsights) {
    val sport = data.workout.sport
    val running = sport == Sport.RUNNING
    val total = data.workout.activeMillis.toDouble()
    @Composable fun Bar(label: String, time: Long, band: TrackBand? = null) {
        val fraction = time / total
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(label, style = MaterialTheme.typography.labelMedium)
                Text(stringResource(R.string.replay_summary, duration(time), share(fraction)),
                    style = MaterialTheme.typography.bodyMedium)
            }
            Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.outlineVariant)) {
                Box(Modifier.fillMaxWidth(fraction.toFloat()).height(8.dp)
                    .background((band ?: TrackBand.MIDDLE).chartColor(), CircleShape))
            }
        }
    }
    for ((bucket, time) in data.times) {
        if (bucket == STOPPED) Bar(stringResource(R.string.track_stopped), time)
        else Bar(stringResource(if (running) R.string.track_pace_bucket else R.string.track_speed_bucket,
            bucket.toLong() * sport.bucketWidth, (bucket + 1L) * sport.bucketWidth), time)
    }
    if (data.missingTime > 0) Bar(stringResource(R.string.track_unknown), data.missingTime, TrackBand.UNKNOWN)
}

@ComponentPreview
@Composable
private fun WorkoutBreakdownPreview() = DesignPreview {
    Column { WorkoutBreakdown(Samples.insights) }
}
