package org.ssmap.design.screens.memories

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import org.ssmap.*
import org.ssmap.design.preview.ComponentPreview
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.Samples
import org.ssmap.design.theme.Spacing

private val memoryDate = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss O", Locale.FRANCE)

internal fun memoryTime(timestamp: Long): String =
    Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).format(memoryDate)

private fun project(points: List<TrackPoint>, size: IntSize): List<Offset> {
    val origin = points.first().longitude
    fun x(point: TrackPoint) = Math.IEEEremainder(point.longitude - origin, 360.0)
    val west = points.minOf(::x)
    val east = points.maxOf(::x)
    val north = points.maxOf { it.latitude }
    val south = points.minOf { it.latitude }
    val lat = (north + south) / 2
    val lon = (west + east) / 2
    val stretch = cos(Math.toRadians(lat))
    val scale = minOf(size.width / ((east - west) * stretch).coerceAtLeast(1e-9),
        size.height / (north - south).coerceAtLeast(1e-9))
    return points.map {
        Offset(size.width / 2f + ((x(it) - lon) * stretch * scale).toFloat(),
            size.height / 2f + ((lat - it.latitude) * scale).toFloat())
    }
}

@Composable
internal fun MemoryTrack(workout: Workout, points: List<TrackPoint>, selected: Int?, choose: (Int) -> Unit) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    val coordinates = remember(points, size) { project(points, size) }
    val line = remember(coordinates, points) {
        Path().apply {
            coordinates.forEachIndexed { index, point ->
                if (index == 0 || !points[index - 1].connectsTo(points[index], workout.imported)) {
                    moveTo(point.x, point.y)
                } else lineTo(point.x, point.y)
            }
        }
    }
    val colors = MaterialTheme.colorScheme
    Canvas(Modifier.fillMaxWidth().height(150.dp).background(colors.surfaceContainerLow, MaterialTheme.shapes.medium)
        .padding(Spacing.panel).onSizeChanged { size = it }.pointerInput(coordinates) {
            detectTapGestures { tap ->
                choose(coordinates.indices.minBy { (coordinates[it] - tap).getDistanceSquared() })
            }
        }) {
        drawPath(line, colors.onSurfaceVariant, style = Stroke(width = 2.dp.toPx()))
        drawCircle(colors.onSurfaceVariant, 3.dp.toPx(), coordinates.first())
        drawCircle(colors.onSurfaceVariant, 3.dp.toPx(), coordinates.last())
        if (selected != null) {
            drawCircle(colors.onSurface, 9.dp.toPx(), coordinates[selected])
            drawCircle(colors.primaryContainer, 6.dp.toPx(), coordinates[selected])
        }
    }
    val label = stringResource(R.string.memory_track)
    if (points.size > 1) {
        Slider(value = (selected ?: 0).toFloat(), onValueChange = { choose(it.roundToInt()) },
            valueRange = 0f..points.lastIndex.toFloat(),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label })
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        val current = selected ?: 0
        TextButton(onClick = { choose(0) }) { Text(stringResource(R.string.memory_first)) }
        if (points.size > 1) {
            TextButton(onClick = { choose(current - 1) }, enabled = current > 0) {
                Text(stringResource(R.string.memory_previous))
            }
            TextButton(onClick = { choose(current + 1) }, enabled = current < points.lastIndex) {
                Text(stringResource(R.string.memory_next))
            }
        }
    }
    if (selected != null) {
        val point = points[selected]
        Text(stringResource(R.string.memory_location, selected + 1, points.size, point.latitude, point.longitude),
            style = MaterialTheme.typography.bodySmall)
        if (!workout.usesConstantSpeedReplay) Text(memoryTime(point.recordedAt), style = MaterialTheme.typography.bodySmall)
    }
}

@ComponentPreview
@Composable
private fun MemoryTrackPreview() = DesignPreview {
    Column { MemoryTrack(Samples.workout, Samples.points, 60) {} }
}
