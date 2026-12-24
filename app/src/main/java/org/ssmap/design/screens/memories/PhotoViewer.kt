package org.ssmap.design.screens.memories

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import org.ssmap.MemoryPhoto
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.Samples
import org.ssmap.design.preview.ScreenPreview

internal fun boundedPan(size: IntSize, ratio: Float, zoom: Float, pan: Offset): Offset {
    val width = minOf(size.width.toFloat(), size.height * ratio)
    val x = ((width * zoom - size.width) / 2).coerceAtLeast(0f)
    val y = ((width / ratio * zoom - size.height) / 2).coerceAtLeast(0f)
    return Offset(if (x == 0f) 0f else pan.x.coerceIn(-x, x), if (y == 0f) 0f else pan.y.coerceIn(-y, y))
}

@Composable
internal fun PhotoViewer(id: Long, onDismiss: () -> Unit) {
    var ratio by remember { mutableFloatStateOf(1f) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var release by remember { mutableStateOf<Boolean?>(null) }
    var opacity by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(release) {
        val closing = release ?: return@LaunchedEffect
        val start = offset
        animate(0f, 1f, animationSpec = tween(160)) { progress, _ ->
            offset = start * (if (closing) 1f + progress else 1f - progress)
            if (closing) opacity = 1f - progress
        }
        if (closing) onDismiss() else release = null
    }
    MemoryPhoto(id, Modifier.fillMaxSize().background(Color.Black)
        .semantics { dismiss { onDismiss(); true } }
        .pointerInput(id) {
            detectTapGestures(onDoubleTap = { position ->
                if (release == null) {
                    zoom = if (zoom == 1f) 2.5f else 1f
                    val center = Offset(size.width / 2f, size.height / 2f)
                    offset = boundedPan(size, ratio, zoom, (center - position) * (zoom - 1f))
                }
            })
        }
        .pointerInput(id) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                if (release != null) return@awaitEachGesture
                var transform = zoom > 1f
                var dragging = false
                do {
                    val event = awaitPointerEvent()
                    if (event.changes.none { it.pressed }) break
                    if (event.changes.size > 1) transform = true
                    val delta = event.changes.first().position - down.position
                    if (transform) {
                        val next = (zoom * event.calculateZoom()).coerceIn(1f, 5f)
                        val focus = event.calculateCentroid(useCurrent = false)
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val pan = offset + event.calculatePan() + (focus - center - offset) * (1f - next / zoom)
                        offset = boundedPan(size, ratio, next, pan)
                        zoom = next
                    } else if (delta.getDistance() > viewConfiguration.touchSlop || dragging) {
                        dragging = true
                        offset = delta
                    }
                    if (dragging || event.changes.size > 1 || delta.getDistance() > viewConfiguration.touchSlop) {
                        event.changes.forEach { it.consume() }
                    }
                } while (true)
                if (dragging && !transform) release = offset.getDistance() >= 40.dp.toPx()
            }
        }
        .graphicsLayer {
            scaleX = zoom
            scaleY = zoom
            translationX = offset.x
            translationY = offset.y
            alpha = opacity
        }, maxEdge = 1280, onRatio = { ratio = it })
}

@ScreenPreview
@Composable
private fun PhotoViewerPreview() = DesignPreview {
    PhotoViewer(Samples.memory.id) {}
}
