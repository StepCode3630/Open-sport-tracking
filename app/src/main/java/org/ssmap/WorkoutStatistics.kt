package org.ssmap

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToLong

@Composable
internal fun elevation(meters: Double?) = if (meters == null) stringResource(R.string.no_speed)
    else stringResource(R.string.replay_elevation_value, meters.roundToLong())

@Composable
private fun MetricPair(first: Int, left: String, second: Int, right: String) {
    if (LocalDensity.current.fontScale >= 1.3f) {
        Metric(first, left)
        Metric(second, right)
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.panel)) {
            Metric(first, left, Modifier.weight(1f))
            Metric(second, right, Modifier.weight(1f))
        }
    }
}

internal fun paceTime(seconds: Double): String {
    val rounded = seconds.roundToLong()
    return "${rounded / 60}:${(rounded % 60).toString().padStart(2, '0')}"
}

@Composable
internal fun performance(metersPerSecond: Double?, running: Boolean): String = when {
    !running -> speed(metersPerSecond)
    metersPerSecond == null || metersPerSecond <= 0 -> stringResource(R.string.no_speed)
    else -> stringResource(R.string.pace_value, paceTime(1000 / metersPerSecond))
}

@Composable
internal fun WorkoutStatistics(workout: Workout, overlay: WorkoutOverlay?) {
    val replay = overlay?.data?.replay
    val running = workout.sport == Sport.RUNNING
    val average = workout.averageSpeed
    val gain = replay?.samples?.lastOrNull()?.frame?.elevationGainMeters
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(Spacing.page), verticalArrangement = Arrangement.spacedBy(Spacing.panel)) {
            if (workout.usesConstantSpeedReplay) {
                MetricPair(R.string.distance, distance(workout.distanceMeters), R.string.replay_elevation_gain, elevation(gain))
            } else {
                MetricPair(R.string.distance, distance(workout.distanceMeters), R.string.active_time, workoutDuration(workout))
                HorizontalDivider()
                MetricPair(if (running) R.string.average_pace else R.string.average_speed, performance(average, running),
                    R.string.replay_elevation_gain, elevation(gain))
            }
        }
    }
    if (replay == null) return
    val hasSpeed = replay.fastest != null && (!running || (replay.fastest.medianSpeed ?: 0.0) > 0)
    if (gain != null || hasSpeed) WorkoutGraphs(overlay, gain != null, hasSpeed)
    WorkoutBreakdown(overlay.data)
}

@Composable
private fun WorkoutGraphs(overlay: WorkoutOverlay, hasAltitude: Boolean, hasSpeed: Boolean) {
    val workout = overlay.data.workout
    val replay = overlay.data.replay
    val average = overlay.data.average
    val running = workout.sport == Sport.RUNNING
    val canSwitch = !replay.constantSpeed && replay.durationMillis > 0 && workout.distanceMeters > 0
    var byTime by rememberSaveable(workout.id) { mutableStateOf(!replay.constantSpeed && workout.distanceMeters == 0.0) }
    var target by rememberSaveable(workout.id) { mutableStateOf<Double?>(null) }
    var expanded by rememberSaveable(workout.id) { mutableStateOf(false) }
    val view = LocalView.current
    val feedback = remember(overlay, byTime, overlay.showPins) {
        LandmarkFeedback(overlay.data.landmarks.values.map { replay.axis(it, byTime) })
    }
    var destination by remember(replay, byTime, expanded) { mutableStateOf<Double?>(null) }
    LaunchedEffect(destination) {
        val to = destination ?: return@LaunchedEffect
        val from = target ?: to
        animate(0f, 1f, animationSpec = tween(140)) { progress, _ ->
            target = from + (to - from) * progress
        }
        target = to
        destination = null
    }
    val selected = target?.let { replay.selectionAt(it, byTime) }
    val axis = workout.activeMillis.takeIf { byTime }
    val axes: @Composable () -> Unit = {
        if (canSwitch) FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.gap)) {
            for (time in listOf(false, true)) {
                FilterChip(byTime == time, {
                    if (time != byTime) {
                        target = selected?.value { replay.axis(it, time) } ?: if (expanded) 0.0 else null
                        byTime = time
                    }
                }, { Text(stringResource(if (time) R.string.active_time else R.string.distance)) })
            }
        }
    }
    val charts: @Composable (Dp?) -> Unit = { height ->
        for (altitude in listOf(!running, running)) {
            if (altitude && !hasAltitude || !altitude && !hasSpeed) continue
            WorkoutChart(replay, axis, altitude, average.takeUnless { altitude }, running && !altitude,
                target, selected, height, onSeek = { position, end, dragging, start ->
                    if (overlay.showPins && replay.selectionAt(position, byTime) != null &&
                        feedback.entered(position, end)) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    if (dragging) {
                        destination = null
                        target = position
                    } else {
                        if (target == null) target = start
                        destination = position
                    }
                },
                onExpand = {
                    target = it
                    expanded = true
                })
        }
    }
    axes()
    charts(null)
    if (expanded) {
        WorkoutExplorer(overlay, selected, target, axes, onBack = { expanded = false }, charts)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WorkoutChart(
    replay: WorkoutReplay, activeMillis: Long?, altitude: Boolean, average: Double?, running: Boolean,
    cursor: Double?, selection: ChartSelection?, analysisHeight: Dp?, onSeek: (Double, Double, Boolean, Double) -> Unit, onExpand: (Double) -> Unit,
) {
    // Faster paces belong at the top of the chart.
    fun ordinate(speed: Double?) = if (running) speed?.takeIf { it > 0 }?.let { -1000 / it } else speed
    val mean = ordinate(average)
    val samples = replay.samples
    val byTime = activeMillis != null
    fun WorkoutReplay.Sample.axis() = replay.axis(this, byTime)
    fun WorkoutReplay.Sample.value() = if (altitude) frame.altitudeMeters else ordinate(medianSpeed)
    val end = maxOf(samples.last().axis(), activeMillis?.toDouble() ?: 0.0)
    val peak = remember(replay, altitude, running) {
        if (altitude) samples.maxBy { it.frame.altitudeMeters ?: Double.NEGATIVE_INFINITY }
        else checkNotNull(replay.fastest)
    }
    val high = checkNotNull(peak.value())
    val low = remember(replay, altitude, running) {
        if (altitude || running) samples.minOf { it.value() ?: Double.POSITIVE_INFINITY } else 0.0
    }
    val title = stringResource(when {
        altitude -> R.string.elevation_profile
        running -> R.string.pace
        else -> R.string.current_speed
    })
    val colors = MaterialTheme.colorScheme
    val dark = useDarkAppearance()
    val ink = colorResource(if (altitude) R.color.sunflower_gold else R.color.wisteria_blue)
    val readingColor = if (dark) ink else colors.onSurface
    @Composable fun axisLabel(x: Double) = if (byTime) duration(x.roundToLong()) else distance(x)
    @Composable fun valueLabel(value: Double?) = when {
        altitude -> elevation(value)
        running && value != null -> stringResource(R.string.pace_value, paceTime(-value))
        else -> speed(value)
    }

    val target = cursor ?: peak.axis()
    val selected = if (cursor == null) high else selection?.value { it.value() }
    val reading = stringResource(R.string.replay_summary, axisLabel(target), valueLabel(selected))
    val compact = analysisHeight != null
    val height = analysisHeight ?: 128.dp
    val short = height < 72.dp
    Surface(shape = MaterialTheme.shapes.large, color = colors.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(horizontal = if (compact) 10.dp else 16.dp,
            vertical = if (short) 6.dp else if (compact) 10.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp)) {
            if (compact) {
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (altitude) stringResource(R.string.replay_height) else title,
                        style = MaterialTheme.typography.titleSmall)
                    Text(valueLabel(selected), color = readingColor, style = MaterialTheme.typography.titleSmall)
                }
            } else {
                Heading(title, compact = true)
                if (altitude) {
                    MetricPair(R.string.elevation_loss, elevation(replay.elevationLossMeters), R.string.replay_summit, elevation(high))
                } else {
                    MetricPair(if (running) R.string.average_pace else R.string.average_speed, performance(average, running),
                        if (running) R.string.fastest_pace else R.string.maximum_speed, valueLabel(high))
                }
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(reading, Modifier.align(Alignment.CenterVertically), color = readingColor, style = MaterialTheme.typography.labelLarge)
                    if (end > 0 && replay.track.segments.isNotEmpty()) {
                        TextButton({ onExpand(target) }) { Text(stringResource(R.string.analyze_workout)) }
                    }
                }
            }
            if (end <= 0) return@Column
            val top = maxOf(high, mean ?: high)
            val bottom = minOf(low, mean ?: low, top - 1.0)
            val interactions = remember { MutableInteractionSource() }
            val dragging = interactions.collectIsDraggedAsState()
            val reveal = remember(replay, byTime) { Animatable(if (cursor == null) 0f else 1f) }
            var appeared by remember(reveal) { mutableStateOf(false) }
            LaunchedEffect(reveal, appeared, cursor != null) {
                if (cursor != null) reveal.snapTo(1f)
                else if (appeared) reveal.animateTo(1f, tween(480))
            }
            val plot = remember(replay, end, byTime, ink, colors, mean, running, height) {
                Modifier.fillMaxWidth().height(height).drawWithCache {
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
                        clipRect(right = size.width * reveal.value) {
                            drawPath(area, ink.copy(alpha = 0.13f))
                            if (!dark) drawPath(line, colors.onSurface, style = Stroke(4.dp.toPx()))
                            drawPath(line, ink, style = Stroke(2.dp.toPx()))
                        }
                        if (mean != null) drawLine(colors.onSurfaceVariant, Offset(0f, y(mean)),
                            Offset(size.width, y(mean)), 1.dp.toPx(), pathEffect = dash)
                        if (x(peak) <= size.width * reveal.value) {
                            if (!dark) drawCircle(colors.onSurface, 5.dp.toPx(), Offset(x(peak), y(high)))
                            drawCircle(ink, 4.dp.toPx(), Offset(x(peak), y(high)))
                        }
                    }
                }
            }
            val tick = MaterialTheme.typography.labelSmall
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                Column(Modifier.height(height).then(if (compact) Modifier.width(48.dp) else Modifier), verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End) {
                    val ticks = if (short) listOf(top, bottom) else listOf(top, (top + bottom) / 2, bottom)
                    for (value in ticks) {
                        Text(if (running) paceTime(-value) else decimal(if (altitude) value else value * 3.6, if (altitude) 0 else 1), style = tick)
                    }
                }
                Column(Modifier.weight(1f)) {
                    Slider((target / end).toFloat(), { onSeek(it * end, end, dragging.value, target) }, Modifier.fillMaxWidth().semantics {
                        contentDescription = title
                        stateDescription = reading
                    }, interactionSource = interactions, thumb = { Box(Modifier.width(2.dp).height(height).background(readingColor)) },
                        track = {
                            Box(if (appeared) plot else plot.onGloballyPositioned {
                                if (it.boundsInWindow().height > 0f) appeared = true
                            })
                        })
                    if (!short) FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(axisLabel(0.0), style = tick)
                        Text(axisLabel(end), style = tick)
                    }
                }
            }
        }
    }
}

@ComponentPreview
@Composable
private fun WorkoutStatisticsPreview() = DesignPreview {
    Column { WorkoutStatistics(Samples.workout, rememberWorkoutOverlay(1, Samples.insights)) }
}
