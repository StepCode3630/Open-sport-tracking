package org.ssmap

import android.content.Context
import android.graphics.RectF
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.io.Serializable
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point
import org.ssmap.design.screens.map.MapMemoryDetails
import org.ssmap.design.screens.map.MapMemoryDialog

private const val MEMORY_PINS = "workout-memories"

internal fun Style.addMemoryPins(context: Context) {
    addSource(GeoJsonSource(MEMORY_PINS))
    addLayerBelow(CircleLayer(MEMORY_PINS, MEMORY_PINS).withProperties(
        circleColor(context.getColor(R.color.prussian_blue)), circleRadius(9f),
        circleStrokeColor(context.getColor(R.color.sunflower_gold)), circleStrokeWidth(3f),
    ), "current-position")
}

internal fun memoryPins(memories: List<WorkoutMemory>): FeatureCollection =
    FeatureCollection.fromFeatures(memories.map { memory ->
        Feature.fromGeometry(Point.fromLngLat(memory.longitude, memory.latitude)).apply {
            addStringProperty("id", memory.id.toString())
        }
    })

internal data class MapMemoryFilter(
    val workoutId: Long? = null,
    val sport: Sport? = null,
    val from: LocalDate? = null,
    val until: LocalDate? = null,
    val category: String? = null,
    val hasPhoto: Boolean? = null,
) : Serializable {
    fun select(memories: List<WorkoutMemory>, workouts: Map<Long, Workout>, zone: ZoneId = ZoneId.systemDefault()): List<WorkoutMemory> {
        val start = from?.atStartOfDay(zone)?.toInstant()?.toEpochMilli()
        val end = until?.plusDays(1)?.atStartOfDay(zone)?.toInstant()?.toEpochMilli()
        return memories.filter { memory ->
            val workout = workouts[memory.workoutId] ?: return@filter false
            (workoutId == null || workout.id == workoutId) &&
                (sport == null || workout.sport == sport) &&
                workout.matchesPeriod(start, end) &&
                (category == null || memory.category == category) &&
                (hasPhoto == null || memory.hasPhoto == hasPhoto)
        }
    }
}

internal data class MapMemoryData(
    val memories: List<WorkoutMemory> = emptyList(),
    val workouts: Map<Long, Workout> = emptyMap(),
    val readFailed: Boolean = false,
)

@Composable
internal fun MapMemories(
    database: WorkoutDatabase,
    map: MapLibreMap?,
    planner: ItineraryPlanner,
    showFilters: Boolean,
    onDismiss: () -> Unit,
    onFrame: (LatLngBounds) -> Unit,
) {
    var active by rememberSaveable { mutableStateOf<MapMemoryFilter?>(null) }
    if (!showFilters && active == null) return
    val data by remember(database) {
        combine(database.memories().observeAll(), database.workouts().observeHistory()) { memories, history ->
            val ids = memories.mapTo(mutableSetOf()) { it.workoutId }
            MapMemoryData(memories, history.filter { it.id in ids }.associateBy { it.id })
        }.catch { emit(MapMemoryData(readFailed = true)) }
    }.collectAsStateWithLifecycle(initialValue = null)
    val source = map?.style?.getSourceAs<GeoJsonSource>(MEMORY_PINS)
    val visible = remember(active, data) {
        data?.let { active?.select(it.memories, it.workouts) }.orEmpty()
    }
    LaunchedEffect(source, visible) { source?.setGeoJson(memoryPins(visible)) }

    if (showFilters) {
        MapMemoryDialog(data, active, map != null, onDismiss, onHide = {
            active = null
            source?.setGeoJson(memoryPins(emptyList()))
            onDismiss()
        }) { filter, matches ->
            active = filter
            onFrame(LatLngBounds.from(
                matches.maxOf { it.latitude }, matches.maxOf { it.longitude },
                matches.minOf { it.latitude }, matches.minOf { it.longitude },
            ))
            onDismiss()
        }
    }
    if (map == null || visible.isEmpty()) return
    var selected by remember { mutableStateOf(emptySet<Long>()) }
    val radius = with(LocalDensity.current) { 12.dp.toPx() }
    DisposableEffect(map, radius) {
        val listener = MapLibreMap.OnMapClickListener { location ->
            if (planner.picker?.second == EndpointPicker.MAP) return@OnMapClickListener false
            val point = map.projection.toScreenLocation(location)
            val area = RectF(point.x - radius, point.y - radius, point.x + radius, point.y + radius)
            selected = map.queryRenderedFeatures(area, MEMORY_PINS)
                .mapNotNullTo(mutableSetOf()) { it.getStringProperty("id")?.toLongOrNull() }
            selected.isNotEmpty()
        }
        map.addOnMapClickListener(listener)
        onDispose { map.removeOnMapClickListener(listener) }
    }
    if (selected.isNotEmpty()) {
        MapMemoryDetails(visible.filter { it.id in selected }, data?.workouts.orEmpty()) { selected = emptySet() }
    }
}
