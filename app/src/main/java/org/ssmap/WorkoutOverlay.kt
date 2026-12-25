package org.ssmap

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt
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
import org.ssmap.design.screens.workout.Badge
import org.ssmap.design.screens.workout.landmarkLabel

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
        lineColor(context.getColor(band.color)), lineOpacity(0f), lineWidth(if (AppearanceSettings.map.outdoor) 8f else 5f), lineCap(Property.LINE_CAP_ROUND),
        lineJoin(Property.LINE_JOIN_ROUND),
    ), "current-position-outline")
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
            val label = landmark.landmarkLabel(overlay.data)
            Badge(index + 1, Modifier.offset { offset }.semantics { contentDescription = label })
        }
    }
}
