package org.ssmap.design.screens.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import org.ssmap.MapZoom
import org.ssmap.R
import org.ssmap.decimal
import org.ssmap.scaleMetres
import org.ssmap.design.preview.ComponentPreview
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.theme.Spacing

@Composable
private fun ZoomButton(increase: Boolean, enabled: Boolean, onZoom: (Double) -> Unit) {
    val direction = if (increase) 1.0 else -1.0
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val timeout = LocalViewConfiguration.current.longPressTimeoutMillis
    val step by rememberUpdatedState(onZoom)
    var repeating by remember { mutableStateOf(false) }
    LaunchedEffect(pressed, enabled) {
        repeating = false
        if (!pressed || !enabled) return@LaunchedEffect
        delay(timeout)
        repeating = true
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            // Two levels per second, with no catch-up jump after a stalled frame.
            step(direction * ((now - last) / 500_000_000.0).coerceAtMost(0.3))
            last = now
        }
    }
    IconButton(onClick = { if (!repeating) onZoom(direction) }, enabled = enabled, interactionSource = source) {
        Icon(painterResource(if (increase) R.drawable.ic_add else R.drawable.ic_remove),
            stringResource(if (increase) R.string.map_zoom_in else R.string.map_zoom_out))
    }
}

@Composable
internal fun ZoomControls(zoom: MapZoom, horizontal: Boolean, modifier: Modifier, onZoom: (Double) -> Unit) {
    val tenth = (zoom.level * 10).roundToInt()
    val value = remember(tenth) { decimal(tenth / 10.0, if (tenth % 10 == 0) 0 else 1) }
    val description = stringResource(R.string.map_zoom_level, value)
    val level: @Composable () -> Unit = {
        Text(value, Modifier.semantics { contentDescription = description }, style = MaterialTheme.typography.labelLarge)
    }
    Surface(modifier, shape = MaterialTheme.shapes.large, shadowElevation = 3.dp,
        color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        if (horizontal) Row(verticalAlignment = Alignment.CenterVertically) {
            ZoomButton(false, zoom.level > zoom.min, onZoom)
            level()
            ZoomButton(true, zoom.level < zoom.max, onZoom)
        } else Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ZoomButton(true, zoom.level < zoom.max, onZoom)
            level()
            ZoomButton(false, zoom.level > zoom.min, onZoom)
        }
    }
}

@Composable
internal fun MapScale(metresPerDp: Double, modifier: Modifier) {
    val metres = scaleMetres(metresPerDp)
    val label = when {
        metres >= 1000 -> stringResource(R.string.distance_value, decimal(metres / 1000.0, 0))
        metres >= 1 -> stringResource(R.string.target_metres, metres.roundToInt().toString())
        else -> stringResource(R.string.map_centimetres, (metres * 100).roundToInt())
    }
    Surface(modifier, shape = MaterialTheme.shapes.small, shadowElevation = 1.dp) {
        Column(Modifier.padding(horizontal = Spacing.gap, vertical = Spacing.small),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelSmall)
            val color = LocalContentColor.current
            Canvas(Modifier.size((metres / metresPerDp).dp, 6.dp)) {
                val stroke = 1.5.dp.toPx()
                val y = size.height - stroke / 2
                drawLine(color, Offset(0f, y), Offset(size.width, y), stroke)
                for (x in listOf(stroke / 2, size.width - stroke / 2)) {
                    drawLine(color, Offset(x, 0f), Offset(x, y), stroke)
                }
            }
        }
    }
}

@ComponentPreview
@Composable
private fun ZoomControlsPreview() = DesignPreview {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.gap)) {
        val zoom = MapZoom(15.5, 0.0, 22.0, 1.1)
        ZoomControls(zoom, false, Modifier) {}
        ZoomControls(zoom, true, Modifier) {}
        MapScale(zoom.metresPerDp, Modifier)
    }
}
