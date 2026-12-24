package org.ssmap

import android.content.Context
import android.content.SharedPreferences
import android.graphics.RectF
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.content.edit
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.io.Serializable
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import org.maplibre.android.geometry.LatLng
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
import org.ssmap.design.screens.map.MapMemoryPhoto
import org.ssmap.design.screens.map.MapMemoryDialog
import org.ssmap.design.screens.map.NearbyMemoryCard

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

internal data class MapMemorySettings(
    val pins: Boolean = false,
    val nearby: Boolean = false,
    val meters: Int = 100,
    val photos: Boolean = true,
    val notes: Boolean = true,
    val filter: MapMemoryFilter = MapMemoryFilter(),
) : Serializable {
    fun preview(memory: WorkoutMemory): WorkoutMemory? {
        val photo = photos && memory.hasPhoto
        val text = if (notes) memory.text else ""
        if (!photo && text.isBlank()) return null
        return memory.copy(hasPhoto = photo, text = text)
    }

    fun save(preferences: SharedPreferences) = preferences.edit {
        putBoolean("memoryPins", pins)
        putBoolean("memoryNearby", nearby)
        putInt("memoryMeters", meters)
        putBoolean("memoryPhotos", photos)
        putBoolean("memoryNotes", notes)
        putString("memoryWorkout", filter.workoutId?.toString())
        putString("memorySport", filter.sport?.name)
        putString("memoryFrom", filter.from?.toString())
        putString("memoryUntil", filter.until?.toString())
        putString("memoryCategory", filter.category)
        putString("memoryMedia", filter.hasPhoto?.toString())
    }
}

internal fun SharedPreferences.memorySettings() = MapMemorySettings(
    pins = getBoolean("memoryPins", false),
    nearby = getBoolean("memoryNearby", false),
    meters = getInt("memoryMeters", 100),
    photos = getBoolean("memoryPhotos", true),
    notes = getBoolean("memoryNotes", true),
    filter = MapMemoryFilter(
        getString("memoryWorkout", null)?.toLongOrNull(),
        Sport.entries.find { it.name == getString("memorySport", null) },
        getString("memoryFrom", null)?.let(LocalDate::parse),
        getString("memoryUntil", null)?.let(LocalDate::parse),
        getString("memoryCategory", null),
        getString("memoryMedia", null)?.toBooleanStrictOrNull(),
    ),
)

internal data class NearbyMemory(val memory: WorkoutMemory, val distance: Double)

internal fun List<WorkoutMemory>.mapPhotoIds() = filter { it.hasPhoto }.mapTo(mutableSetOf()) { it.id }

internal data class MemoryPage(val memory: WorkoutMemory, val workout: Workout?, val pin: IntOffset, val canOpenPhoto: Boolean)
internal data class MemoryPreview(val pages: List<MemoryPage>, val gps: IntOffset?, val distance: Double?)

internal fun previewMemories(
    visible: List<WorkoutMemory>, selected: Set<Long>, automatic: NearbyMemory?,
): List<WorkoutMemory> {
    val tapped = if (selected.isEmpty()) emptyList() else visible.filter { it.id in selected }
    return tapped.ifEmpty { listOfNotNull(automatic?.memory) }
}

internal fun nearbyMemory(
    position: Point, candidates: List<WorkoutMemory>, meters: Int, currentId: Long?,
): NearbyMemory? {
    var closest: NearbyMemory? = null
    for (memory in candidates) {
        val distance = routeDistance(position.latitude(), position.longitude(), memory.latitude, memory.longitude)
        // Keep the current visit through GPS jitter, even after manual dismissal.
        if (memory.id == currentId && distance <= meters * 1.5) return NearbyMemory(memory, distance)
        if (distance <= meters && (closest == null || distance < closest.distance)) closest = NearbyMemory(memory, distance)
    }
    return closest
}

@Composable
internal fun mapMemories(
    database: WorkoutDatabase,
    preferences: SharedPreferences,
    map: MapLibreMap?,
    planner: ItineraryPlanner,
    showFilters: Boolean,
    onDismiss: () -> Unit,
    onLocation: (Boolean) -> Unit,
    onRequestPermission: () -> Unit,
    onFrame: (LatLngBounds) -> Unit,
    onRecenter: (WorkoutMemory, Int) -> Unit,
): @Composable (IntRect) -> Unit {
    var settings by remember { mutableStateOf(preferences.memorySettings()) }
    if (!showFilters && !settings.pins && !settings.nearby) return {}
    val data by remember(database) {
        combine(database.memories().observeAll(), database.workouts().observeHistory()) { memories, history ->
            val ids = memories.mapTo(mutableSetOf()) { it.workoutId }
            MapMemoryData(memories, history.filter { it.id in ids }.associateBy { it.id })
        }.catch { emit(MapMemoryData(readFailed = true)) }
    }.collectAsStateWithLifecycle(initialValue = null)
    val source = map?.style?.getSourceAs<GeoJsonSource>(MEMORY_PINS)
    val matches = remember(settings.filter, data) {
        data?.let { settings.filter.select(it.memories, it.workouts) }.orEmpty()
    }
    val visible = if (settings.pins) matches else emptyList()
    LaunchedEffect(source, visible) { source?.setGeoJson(memoryPins(visible)) }

    if (showFilters) {
        MapMemoryDialog(data, settings, map != null, onDismiss) { updated, frame ->
            if (updated.nearby) onRequestPermission()
            updated.save(preferences)
            settings = updated
            if (!updated.pins) source?.setGeoJson(memoryPins(emptyList()))
            if (frame.isNotEmpty()) onFrame(LatLngBounds.from(
                frame.maxOf { it.latitude }, frame.maxOf { it.longitude },
                frame.minOf { it.latitude }, frame.minOf { it.longitude },
            ))
            onDismiss()
        }
    }
    val candidates = remember(settings, matches) {
        if (settings.nearby) matches.mapNotNull(settings::preview) else emptyList()
    }
    if (candidates.isNotEmpty()) DisposableEffect(Unit) {
        onLocation(true)
        onDispose { onLocation(false) }
    }
    var currentId by rememberSaveable(settings) { mutableStateOf<Long?>(null) }
    var dismissed by rememberSaveable(settings) { mutableStateOf<Long?>(null) }
    val fix = planner.position
    val nearby = remember(fix, candidates, settings, currentId) {
        fix?.let { nearbyMemory(it, candidates, settings.meters, currentId) }
    }
    LaunchedEffect(nearby?.memory?.id, fix, data) {
        if (fix != null && data != null) {
            currentId = nearby?.memory?.id
            if (currentId != dismissed) dismissed = null
        }
    }
    var selected by remember(settings) { mutableStateOf(emptySet<Long>()) }
    val radius = with(LocalDensity.current) { 12.dp.toPx() }
    if (map != null && visible.isNotEmpty()) DisposableEffect(map, radius) {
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
    val photoIds = remember(matches) { matches.mapPhotoIds() }
    var photoId by remember(settings) { mutableStateOf<Long?>(null) }
    val automatic = nearby?.takeUnless { it.memory.id == dismissed }
    val pages = remember(visible, selected, automatic?.memory) { previewMemories(visible, selected, automatic) }
    fun closePreview() {
        if (pages.any { it.id == nearby?.memory?.id }) dismissed = nearby?.memory?.id
        selected = emptySet()
    }
    BackHandler(selected.isNotEmpty() && photoId == null && !showFilters) { closePreview() }
    photoId?.let { id ->
        if (id !in photoIds) LaunchedEffect(id) { photoId = null }
        else Dialog(onDismissRequest = { photoId = null },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
            val view = LocalView.current
            LaunchedEffect(view) {
                val window = (view.parent as DialogWindowProvider).window
                WindowCompat.getInsetsController(window, view).hide(WindowInsetsCompat.Type.systemBars())
            }
            MapMemoryPhoto(id) { photoId = null }
        }
    }
    return { bounds ->
        val showing = !showFilters && pages.isNotEmpty()
        if (map != null) {
            var update by remember { mutableIntStateOf(0) }
            if (showing) DisposableEffect(map) {
                val move = MapLibreMap.OnCameraMoveListener { update++ }
                val idle = MapLibreMap.OnCameraIdleListener { update++ }
                map.addOnCameraMoveListener(move)
                map.addOnCameraIdleListener(idle)
                onDispose {
                    map.removeOnCameraMoveListener(move)
                    map.removeOnCameraIdleListener(idle)
                }
            }
            fun project(latitude: Double, longitude: Double): IntOffset {
                val point = map.projection.toScreenLocation(LatLng(latitude, longitude))
                return IntOffset(point.x.roundToInt(), point.y.roundToInt())
            }
            val preview = remember(showing, pages, fix, data, map, bounds, update, selected) {
                if (!showing) null else MemoryPreview(
                    pages.map {
                        MemoryPage(it, data?.workouts?.get(it.workoutId), project(it.latitude, it.longitude), it.id in photoIds)
                    },
                    fix?.let { project(it.latitude(), it.longitude()) },
                    automatic?.distance?.takeIf { selected.isEmpty() },
                )
            }
            NearbyMemoryCard(preview, bounds, onOpen = { photoId = it },
                onRecenter = { onRecenter(it, bounds.height) }, onDismiss = ::closePreview)
        }
    }
}
