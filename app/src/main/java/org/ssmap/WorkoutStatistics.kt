package org.ssmap

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlin.math.roundToLong

@Composable
private fun elevation(meters: Double?) = if (meters == null) stringResource(R.string.no_speed)
    else stringResource(R.string.replay_elevation_value, meters.roundToLong())

@Composable
private fun MetricPair(first: Int, left: String, second: Int, right: String) {
    if (LocalDensity.current.fontScale >= 1.3f) {
        Metric(first, left)
        Metric(second, right)
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Metric(first, left, Modifier.weight(1f))
            Metric(second, right, Modifier.weight(1f))
        }
    }
}

@Composable
internal fun WorkoutStatistics(workout: Workout, replay: WorkoutReplay?) {
    val average = workout.activeMillis.takeIf { it > 0 }?.let { workout.distanceMeters * 1000 / it }
    val gain = replay?.samples?.lastOrNull()?.frame?.elevationGainMeters
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (workout.usesConstantSpeedReplay) {
                MetricPair(R.string.distance, distance(workout.distanceMeters), R.string.replay_elevation_gain, elevation(gain))
            } else {
                MetricPair(R.string.distance, distance(workout.distanceMeters), R.string.active_time, workoutDuration(workout))
                HorizontalDivider()
                MetricPair(R.string.average_speed, speed(average), R.string.replay_elevation_gain, elevation(gain))
            }
        }
    }
    if (replay == null || (gain == null && replay.fastest == null)) return
    var byTime by rememberSaveable(workout.id) { mutableStateOf(false) }
    if (!replay.constantSpeed && replay.durationMillis > 0 && workout.distanceMeters > 0) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!byTime, { byTime = false }, { Text(stringResource(R.string.distance)) })
            FilterChip(byTime, { byTime = true }, { Text(stringResource(R.string.active_time)) })
        }
    }
    val timeAxis = byTime || (!replay.constantSpeed && workout.distanceMeters == 0.0)
    if (gain != null) {
        WorkoutChart(replay, if (timeAxis) workout.activeMillis else null, altitude = true, average = null)
    }
    if (replay.fastest != null) {
        WorkoutChart(replay, if (timeAxis) workout.activeMillis else null, altitude = false, average = average)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WorkoutChart(replay: WorkoutReplay, activeMillis: Long?, altitude: Boolean, average: Double?) {
    val samples = replay.samples
    val byTime = activeMillis != null
    fun WorkoutReplay.Sample.axis() = if (byTime) (time + replay.firstFixMillis).toDouble() else frame.distanceMeters
    fun WorkoutReplay.Sample.value() = if (altitude) frame.altitudeMeters else medianSpeed
    val end = maxOf(samples.last().axis(), activeMillis?.toDouble() ?: 0.0)
    val peak = remember(replay, altitude) {
        if (altitude) samples.maxBy { it.frame.altitudeMeters ?: Double.NEGATIVE_INFINITY }
        else checkNotNull(replay.fastest)
    }
    val high = checkNotNull(peak.value())
    val low = remember(replay, altitude) {
        if (altitude) samples.minOf { it.frame.altitudeMeters ?: Double.POSITIVE_INFINITY } else 0.0
    }
    val title = stringResource(if (altitude) R.string.elevation_profile else R.string.current_speed)
    val colors = MaterialTheme.colorScheme
    val dark = isSystemInDarkTheme()
    val ink = if (altitude) {
        if (dark) colors.primary else Color(0xFF916600)
    } else if (dark) Color(0xFF80CAFF) else Color(0xFF0065A3)
    @Composable fun axisLabel(x: Double) = if (byTime) duration(x.roundToLong()) else distance(x)
    @Composable fun valueLabel(value: Double?) = if (altitude) elevation(value) else speed(value)

    Surface(shape = MaterialTheme.shapes.large, color = colors.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Heading(title, compact = true)
            if (altitude) {
                MetricPair(R.string.elevation_loss, elevation(replay.elevationLossMeters), R.string.replay_summit, elevation(high))
            } else {
                MetricPair(R.string.average_speed, speed(average), R.string.maximum_speed, speed(high))
            }
            if (end <= 0) return@Column
            var target by remember(replay, byTime) { mutableDoubleStateOf(peak.axis()) }
            val index = samples.binarySearch { it.axis().compareTo(target) }
            val selected = if (index >= 0) samples[index].value() else {
                val right = -index - 1
                val a = samples.getOrNull(right - 1)
                val b = samples.getOrNull(right)
                val from = a?.value()
                val to = b?.value()
                if (from == null || to == null || !b.connected) null
                else from + (to - from) * (target - a.axis()) / (b.axis() - a.axis())
            }
            val reading = stringResource(R.string.replay_summary, axisLabel(target), valueLabel(selected))
            Text(reading, color = ink, style = MaterialTheme.typography.labelLarge)
            val top = maxOf(high, average ?: high)
            val bottom = minOf(low, top - 1.0)
            val plot = remember(replay, end, byTime, ink, colors, average) {
                Modifier.fillMaxWidth().height(128.dp).drawWithCache {
                    val range = top - bottom
                    fun x(sample: WorkoutReplay.Sample) = size.width * (sample.axis() / end).toFloat()
                    fun y(value: Double) = size.height * (0.92 - (value - bottom) / range * 0.84).toFloat()
                    val (line, area) = replay.profilePaths(size.height, ::x) { it.value()?.let(::y) }
                    val dash = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))
                    onDrawBehind {
                        for (i in 0..4) {
                            val h = size.height * (0.08f + i * 0.21f)
                            drawLine(colors.outlineVariant, Offset(0f, h), Offset(size.width, h))
                        }
                        drawPath(area, ink.copy(alpha = 0.13f))
                        drawPath(line, ink, style = Stroke(2.dp.toPx()))
                        if (average != null) drawLine(colors.onSurfaceVariant, Offset(0f, y(average)),
                            Offset(size.width, y(average)), 1.dp.toPx(), pathEffect = dash)
                        drawCircle(ink, 4.dp.toPx(), Offset(x(peak), y(high)))
                    }
                }
            }
            val tick = MaterialTheme.typography.labelSmall
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.height(128.dp), verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End) {
                    for (value in listOf(top, (top + bottom) / 2, bottom)) {
                        Text(decimal(if (altitude) value else value * 3.6, if (altitude) 0 else 1), style = tick)
                    }
                }
                Column(Modifier.weight(1f)) {
                    Slider((target / end).toFloat(), { target = it * end }, Modifier.fillMaxWidth().semantics {
                        contentDescription = title
                        stateDescription = reading
                    }, thumb = { Box(Modifier.width(2.dp).height(128.dp).background(ink)) },
                        track = { Box(plot) })
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(axisLabel(0.0), style = tick)
                        Text(axisLabel(end), style = tick)
                    }
                }
            }
        }
    }
}
