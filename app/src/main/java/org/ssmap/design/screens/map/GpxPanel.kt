package org.ssmap.design.screens.map

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.roundToLong
import org.ssmap.*
import org.ssmap.design.preview.ComponentPreview
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.Samples
import org.ssmap.design.screens.replay.profilePaths
import org.ssmap.design.theme.Spacing

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GpxPanel(
    state: ItineraryPanelState, modifier: Modifier, expanded: Boolean, expand: () -> Unit,
    collapse: () -> Unit, remove: () -> Unit, reading: Boolean, reversed: Boolean,
    reverse: () -> Unit, progress: Double?, inspect: (ReplayFrame?) -> Unit,
    downloading: Boolean, download: () -> Unit, preview: () -> Unit, covered: Boolean? = null,
) {
    val route = state.gpx ?: return
    val itinerary = state.preview ?: return
    val replay = route.replay
    val total = itinerary.distanceMeters
    val busy = reading || state.loading || state.saving
    val angle by animateFloatAsState(if (expanded) 90f else -90f, tween(250), label = "GPX chevron")
    val toggle = if (expanded) collapse else expand
    val label = stringResource(if (expanded) R.string.gpx_collapse else R.string.gpx_details)
    val scroll = rememberScrollState()
    Surface(modifier, shape = MaterialTheme.shapes.large, shadowElevation = 4.dp) {
        Column(Modifier.padding(horizontal = Spacing.panel, vertical = Spacing.small)) {
            Row(Modifier.fillMaxWidth().pointerInput(expanded) {
                var drag = 0f
                detectVerticalDragGestures(onDragStart = { drag = 0f }, onDragEnd = {
                    if (drag > 24.dp.toPx() && expanded) collapse()
                    if (drag < -24.dp.toPx() && !expanded) expand()
                }) { change, dy ->
                    change.consume()
                    drag += dy
                }
            }, verticalAlignment = Alignment.CenterVertically) {
                Text(itinerary.name.ifBlank { itinerary.departure }, Modifier.weight(1f)
                    .clickable(onClickLabel = label, onClick = toggle).padding(vertical = Spacing.panel),
                    style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconButton(remove, enabled = !busy) {
                    Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.gpx_remove),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(toggle) {
                    Icon(painterResource(R.drawable.ic_chevron_right), label, Modifier.rotate(angle))
                }
            }
            Column(Modifier.verticalScroll(scroll).padding(bottom = Spacing.gap),
                verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.panel)) {
                    Text(distance(total), style = MaterialTheme.typography.titleSmall)
                    replay.samples.last().frame.elevationGainMeters?.let { gain ->
                        Text(stringResource(R.string.gpx_elevation_totals, elevation(gain),
                            elevation(replay.elevationLossMeters)), style = MaterialTheme.typography.bodyMedium)
                    }
                    if (reversed) Text(stringResource(R.string.gpx_reversed), style = MaterialTheme.typography.labelMedium)
                }
                if (state.following && progress != null && total > 0) {
                    LinearProgressIndicator(progress = { (progress / total).toFloat().coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth())
                    Text(stringResource(R.string.gpx_progress, distance(progress), distance((total - progress).coerceAtLeast(0.0))),
                        style = MaterialTheme.typography.labelMedium)
                } else if (state.following) {
                    Text(stringResource(if (state.straightDistance == null) R.string.itinerary_gps_needed
                        else R.string.gpx_off_route), style = MaterialTheme.typography.labelMedium)
                }
                AnimatedVisibility(expanded, enter = expandVertically(tween(250)) + fadeIn(tween(200)),
                    exit = shrinkVertically(tween(250)) + fadeOut(tween(150))) {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
                        if (itinerary.description.isNotBlank()) Text(itinerary.description,
                            style = MaterialTheme.typography.bodyMedium)
                        if (!state.following && state.straightDistance != null) {
                            Text(stringResource(R.string.gpx_start_distance, distance(state.straightDistance)),
                                style = MaterialTheme.typography.bodySmall)
                        }
                        if (ReplayMetric.ALTITUDE in replay.profiles) GpxElevation(replay, inspect)
                        state.message?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
                        if (covered != null) Text(stringResource(if (covered) R.string.area_covered else R.string.area_incomplete),
                            style = MaterialTheme.typography.labelMedium)
                        ItineraryActions(state, itinerary)
                        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            TextButton(reverse, enabled = !busy) { Text(stringResource(R.string.gpx_reverse)) }
                            TextButton(download, enabled = !downloading) { Text(stringResource(R.string.gpx_download)) }
                            TextButton(preview, enabled = !busy && total > 0) { Text(stringResource(R.string.gpx_preview)) }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GpxElevation(replay: WorkoutReplay, inspect: (ReplayFrame?) -> Unit) {
    var fraction by remember(replay) { mutableStateOf<Float?>(null) }
    DisposableEffect(replay) { onDispose { inspect(null) } }
    val frame = replay.at(((fraction ?: 0f).toDouble() * replay.durationMillis).roundToLong())
    val label = stringResource(R.string.elevation_profile)
    Text(if (fraction == null) label else stringResource(R.string.gpx_inspection, distance(frame.distanceMeters),
        elevation(frame.altitudeMeters)), style = MaterialTheme.typography.labelMedium)
    val ink = MaterialTheme.colorScheme.onSurface
    val gold = MaterialTheme.colorScheme.primaryContainer
    Slider(fraction ?: 0f, onValueChange = {
        fraction = it
        inspect(replay.at((it.toDouble() * replay.durationMillis).roundToLong()))
    }, modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
        thumb = { Box(Modifier.height(48.dp)) },
        track = { slider ->
            Box(Modifier.fillMaxWidth().height(52.dp).drawWithCache {
                val low = replay.samples.minOf { it.frame.altitudeMeters ?: Double.POSITIVE_INFINITY }
                val high = replay.samples.maxOf { it.frame.altitudeMeters ?: Double.NEGATIVE_INFINITY }
                val range = (high - low).coerceAtLeast(1.0)
                val (line, area) = replay.profilePaths(size.height,
                    { size.width * it.time / replay.durationMillis },
                    { sample -> sample.frame.altitudeMeters?.let {
                        size.height * (0.5 - (it - (low + high) / 2) / range * 0.8).toFloat()
                    } })
                val stroke = Stroke(1.5.dp.toPx())
                onDrawBehind {
                    drawPath(area, ink.copy(alpha = 0.12f))
                    drawPath(line, ink, style = stroke)
                    if (fraction != null) {
                        val x = size.width * slider.value
                        clipRect(right = x) { drawPath(area, gold.copy(alpha = 0.7f)) }
                        drawLine(ink, Offset(x, 0f),
                            Offset(x, size.height), 2.dp.toPx())
                    }
                }
            })
        })
}

@ComponentPreview
@Composable
private fun GpxPanelPreview() = DesignPreview {
    val route = remember { PreparedGpx.fromTrack("Tour de Berne.gpx", listOf(Samples.points.map {
        RoutePoint(it.latitude, it.longitude, it.altitudeMeters)
    })) }
    GpxPanel(sampleItinerary(gpx = route), Modifier, true, {}, {}, {}, false, false, {}, null, {}, false, {}, {})
}
