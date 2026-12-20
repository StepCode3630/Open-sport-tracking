package org.ssmap

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineOpacity
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.MultiLineString
import kotlin.math.abs
import kotlin.math.roundToInt

internal class WorkoutOverlay(val data: WorkoutInsights, modeState: MutableState<TrackMode>, pins: MutableState<Boolean>) {
    var mode by modeState
    var showPins by pins
}

@Composable
internal fun rememberWorkoutOverlay(id: Long, data: WorkoutInsights?): WorkoutOverlay? {
    val mode = rememberSaveable(id) { mutableStateOf(TrackMode.ROUTE) }
    val pins = rememberSaveable(id) { mutableStateOf(false) }
    return remember(data) { data?.let { WorkoutOverlay(it, mode, pins) } }
}

@Composable
internal fun TrackColors(style: Style?, overlay: WorkoutOverlay) {
    val context = LocalContext.current
    val mode = overlay.mode
    val opacity = remember(style) { Animatable(0f) }
    LaunchedEffect(style, overlay.data, mode) {
        if (style == null) return@LaunchedEffect
        val geometry = withContext(Dispatchers.Default) {
            overlay.data.overlays(mode).mapValues { MultiLineString.fromLngLats(it.value) }
        }
        // Keep the gold route visible while replacing only the colored segments.
        suspend fun fadeTo(alpha: Float, millis: Int) {
            val layers = TrackBand.entries.mapNotNull { style.getLayerAs<LineLayer>("workout-${it.name}") }
            if (layers.isEmpty() || opacity.value == alpha) return
            opacity.animateTo(alpha, tween(millis)) {
                if (style.isFullyLoaded) layers.forEach { it.setProperties(lineOpacity(value)) }
            }
        }
        if (!style.isFullyLoaded) return@LaunchedEffect
        fadeTo(0f, 100)
        if (!style.isFullyLoaded) return@LaunchedEffect
        for (band in TrackBand.entries) {
            if (band == TrackBand.MIDDLE) continue
            val id = "workout-${band.name}"
            val line = geometry[band]
            val source = style.getSourceAs<GeoJsonSource>(id)
            if (line == null) source?.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
            else if (source != null) source.setGeoJson(line)
            else style.addColorLayer(context, id, band, line)
        }
        if (geometry.isNotEmpty()) fadeTo(1f, 180)
    }
}

private fun Style.addColorLayer(context: Context, id: String, band: TrackBand, line: MultiLineString) {
    addSource(GeoJsonSource(id, line))
    addLayerBelow(LineLayer(id, id).withProperties(
        lineColor(context.getColor(band.color)), lineOpacity(0f), lineWidth(4f), lineCap(Property.LINE_CAP_ROUND),
        lineJoin(Property.LINE_JOIN_ROUND),
    ), "current-position")
}

@Composable
private fun Landmark.label(data: WorkoutInsights): String {
    val sample = data.landmarks.getValue(this)
    val running = data.workout.sport == Sport.RUNNING
    val title = stringResource(if (this == Landmark.FASTEST && running) R.string.fastest_pace else label)
    val value = when (this) {
        Landmark.START, Landmark.FINISH -> return title
        Landmark.SUMMIT -> elevation(sample.frame.altitudeMeters)
        Landmark.FASTEST -> performance(sample.medianSpeed, running)
        Landmark.STEEPEST -> stringResource(R.string.analysis_grade, gradeNumber(checkNotNull(sample.frame.grade)))
    }
    return stringResource(R.string.replay_summary, title, value)
}

@Composable
private fun Badge(index: Int, modifier: Modifier = Modifier) {
    Box(modifier.size(22.dp).background(colorResource(R.color.prussian_blue), CircleShape)
        .border(2.dp, colorResource(R.color.platinum), CircleShape), contentAlignment = Alignment.Center) {
        Text(index.toString(), color = colorResource(R.color.platinum), style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
internal fun TrackMenu(overlay: WorkoutOverlay, modifier: Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Surface(onClick = { open = true }, shape = CircleShape, shadowElevation = 3.dp) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(painterResource(R.drawable.ic_layers), null, Modifier.size(18.dp))
                Text(stringResource(overlay.mode.label), style = MaterialTheme.typography.labelLarge)
            }
        }
        DropdownMenu(open, { open = false }) {
            for (mode in overlay.data.modes) {
                DropdownMenuItem(text = { Text(stringResource(mode.label)) }, trailingIcon = {
                    if (mode == overlay.mode) Icon(painterResource(R.drawable.ic_check), null)
                }, onClick = { overlay.mode = mode; open = false })
            }
            HorizontalDivider()
            DropdownMenuItem(text = { Text(stringResource(R.string.track_points)) },
                trailingIcon = { Checkbox(overlay.showPins, null) },
                onClick = { overlay.showPins = !overlay.showPins })
            if (overlay.showPins) {
                overlay.data.landmarks.keys.forEachIndexed { i, landmark ->
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                        Badge(i + 1)
                        Text(landmark.label(overlay.data), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
internal fun LandmarkPins(map: MapLibreMap, overlay: WorkoutOverlay, cursor: LatLng?, modifier: Modifier) {
    if (!overlay.showPins) return
    var update by remember { mutableIntStateOf(0) }
    DisposableEffect(map) {
        val listener = MapLibreMap.OnCameraMoveListener { update++ }
        map.addOnCameraMoveListener(listener)
        onDispose { map.removeOnCameraMoveListener(listener) }
    }
    val diameter = with(LocalDensity.current) { 22.dp.roundToPx() }
    BoxWithConstraints(modifier.clipToBounds()) {
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val locations = remember(map, overlay.data, update, cursor, diameter, width, height) {
            val occupied = mutableListOf<IntOffset>()
            fun project(position: LatLng): IntOffset {
                val p = map.projection.toScreenLocation(position)
                return IntOffset(p.x.roundToInt(), p.y.roundToInt())
            }
            if (cursor != null) occupied.add(project(cursor))
            val d = diameter
            val shifts = listOf(IntOffset.Zero, IntOffset(0, -d), IntOffset(d, 0), IntOffset(-d, 0),
                IntOffset(0, d), IntOffset(-d, -d), IntOffset(d, -d), IntOffset(d, d), IntOffset(-d, d))
            overlay.data.landmarks.values.map { sample ->
                val pin = project(LatLng(sample.frame.latitude, sample.frame.longitude))
                if (pin.x !in 0..width || pin.y !in 0..height) return@map null
                // Keep overlapping endpoints and the moving cursor visible.
                val center = shifts.map { pin + it }.firstOrNull { pos ->
                    pos.x in d / 2..width - d / 2 && pos.y in d / 2..height - d / 2 &&
                        occupied.none { abs(it.x - pos.x) < d && abs(it.y - pos.y) < d }
                } ?: pin
                occupied.add(center)
                center - IntOffset(d / 2, d / 2)
            }
        }
        overlay.data.landmarks.keys.forEachIndexed { index, landmark ->
            val offset = locations[index] ?: return@forEachIndexed
            val label = landmark.label(overlay.data)
            Badge(index + 1, Modifier.offset { offset }.semantics { contentDescription = label })
        }
    }
}

@Composable
internal fun TrackBand.chartColor() = if (this == TrackBand.UNKNOWN) {
    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
} else colorResource(color)

@Composable
internal fun BandLabel(band: TrackBand, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.small)) {
        Box(Modifier.size(10.dp).background(band.chartColor(), CircleShape)
            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
internal fun TrackLegend(overlay: WorkoutOverlay) {
    val data = overlay.data
    val labels = when (overlay.mode) {
        TrackMode.ROUTE -> return
        TrackMode.SPEED -> listOf(R.string.track_speed_low, R.string.track_speed_mid, R.string.track_speed_high)
            .map { stringResource(it) }
        TrackMode.GRADE -> listOf(R.string.track_grade_low, R.string.track_grade_mid, R.string.track_grade_high)
            .map { stringResource(it) }
        TrackMode.ALTITUDE -> {
            val low = decimal(data.lowerAltitude, 1)
            val high = decimal(data.upperAltitude, 1)
            listOf(stringResource(R.string.track_height_low, low), stringResource(R.string.track_height_mid, low, high),
                stringResource(R.string.track_height_high, high))
        }
    }
    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            labels.forEachIndexed { i, label -> BandLabel(TrackBand.entries[i], label) }
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            if (overlay.mode == TrackMode.SPEED) {
                val average = performance(data.average, data.workout.sport == Sport.RUNNING)
                Text(stringResource(R.string.track_speed_ref, average), style = MaterialTheme.typography.labelMedium)
            }
            if (overlay.mode in data.incomplete) BandLabel(TrackBand.UNKNOWN, stringResource(R.string.track_unknown))
        }
    }
}

@ComponentPreview
@Composable
private fun WorkoutOverlayPreview() = DesignPreview {
    val overlay = remember { WorkoutOverlay(Samples.insights, mutableStateOf(TrackMode.SPEED), mutableStateOf(true)) }
    Column {
        TrackMenu(overlay, Modifier)
        TrackLegend(overlay)
    }
}
