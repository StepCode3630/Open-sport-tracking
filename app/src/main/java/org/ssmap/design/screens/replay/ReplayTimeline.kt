package org.ssmap.design.screens.replay

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.roundToLong
import org.ssmap.*
import org.ssmap.design.preview.ComponentPreview
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.Samples

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun ReplayTimeline(
    replay: WorkoutReplay,
    time: Long,
    frame: ReplayFrame,
    profile: ReplayMetric?,
    dragging: Boolean,
    interactions: MutableInteractionSource,
    seek: (Long) -> Unit,
) {
    val duration = replay.durationMillis.coerceAtLeast(1L)
    val progress = time.toFloat() / duration
    val onChange = { value: Float -> seek((value.toDouble() * duration).roundToLong()) }
    val label = stringResource(R.string.replay_seek)
    val modifier = Modifier.fillMaxWidth().semantics { contentDescription = label }
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        if (profile != null) {
            val value = if (profile == ReplayMetric.SPEED) speed(frame.speedMetersPerSecond) else {
                frame.altitudeMeters?.let { stringResource(R.string.replay_elevation_value, it.roundToLong()) }
                    ?: stringResource(R.string.no_speed)
            }
            Text(stringResource(R.string.replay_summary, stringResource(profile.label), value),
                style = MaterialTheme.typography.labelMedium)
        }
        if (dragging && frame.grade != null) {
            Text(stringResource(R.string.replay_grade_value, frame.grade), style = MaterialTheme.typography.labelMedium)
        }
        if (!replay.constantSpeed) {
            Text(stringResource(R.string.replay_time, duration(time), duration(duration)),
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"))
        }
    }
    if (profile == null) {
        Slider(progress, onChange, modifier, interactionSource = interactions)
        return
    }
    val colors = MaterialTheme.colorScheme
    Slider(
        value = progress,
        onValueChange = onChange,
        modifier = modifier,
        interactionSource = interactions,
        thumb = { Box(Modifier.size(4.dp, 48.dp).background(colors.onSurface, CircleShape)) },
        track = { state ->
            Box(Modifier.fillMaxWidth().height(44.dp).drawWithCache {
                val low = replay.samples.minOf { it.frame.profileValue(profile) ?: Double.POSITIVE_INFINITY }
                val high = replay.samples.maxOf { it.frame.profileValue(profile) ?: Double.NEGATIVE_INFINITY }
                val range = (high - low).coerceAtLeast(1.0)
                val (line, area) = replay.profilePaths(size.height,
                    x = { size.width * it.time / duration },
                    y = { sample ->
                        sample.frame.profileValue(profile)?.let { height ->
                            size.height * (0.5 - (height - (low + high) / 2) / range * 0.84).toFloat()
                        }
                    })
                val stroke = Stroke(1.5.dp.toPx())
                onDrawBehind {
                    drawPath(area, colors.onSurface.copy(alpha = 0.12f))
                    drawPath(line, colors.outline, style = stroke)
                    clipRect(right = size.width * state.value) {
                        drawPath(area, colors.primaryContainer.copy(alpha = 0.65f))
                        drawPath(line, colors.onSurface, style = stroke)
                    }
                }
            })
        },
    )
}

internal fun WorkoutReplay.profilePaths(
    bottom: Float,
    x: (WorkoutReplay.Sample) -> Float,
    y: (WorkoutReplay.Sample) -> Float?,
): Pair<Path, Path> {
    val line = Path()
    val area = Path()
    var start: Float? = null
    var last = 0f
    fun finish() {
        val first = start ?: return
        area.lineTo(last, bottom)
        area.lineTo(first, bottom)
        area.close()
        start = null
    }
    for (sample in samples) {
        val height = y(sample)
        if (!sample.connected || height == null) finish()
        if (height == null) continue
        last = x(sample)
        if (start == null) {
            start = last
            line.moveTo(last, height)
            area.moveTo(last, height)
        } else {
            line.lineTo(last, height)
            area.lineTo(last, height)
        }
    }
    finish()
    return line to area
}

@ComponentPreview
@Composable
private fun ReplayTimelinePreview() = DesignPreview {
    Column { ReplayTimeline(Samples.replay, 300000, Samples.replay.at(300000), ReplayMetric.ALTITUDE,
        false, remember { MutableInteractionSource() }) {} }
}
