package org.ssmap

import android.animation.ValueAnimator
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.geojson.Point
import org.ssmap.design.components.CompassButton
import org.ssmap.design.preview.PreviewBackdrop
import org.ssmap.design.screens.workout.WorkoutMapContent

@Composable
internal fun WorkoutMap(
    workoutId: Long?,
    track: WorkoutTrack,
    trackReadFailed: Boolean,
    freshFix: Boolean = false,
    onOpenReplay: (() -> Unit)? = null,
    header: (@Composable (Boolean) -> Unit)? = null,
    constantSpeedReplay: Boolean = false,
    mapInsets: PaddingValues = PaddingValues(0.dp),
    bottomOverlay: Dp = 0.dp,
    analysis: Boolean = false,
    overlay: WorkoutOverlay? = null,
    plannedSegments: List<List<Point>> = emptyList(),
    mapAppearance: RecordingMapAppearance? = null,
    onMapSettings: (() -> Unit)? = null,
) {
    if (androidx.compose.ui.platform.LocalInspectionMode.current) {
        WorkoutMapContent(track, trackReadFailed, onOpenReplay, header, constantSpeedReplay, mapInsets,
            bottomOverlay, analysis, overlay, { CompassButton(0f, false, it) {} }, true, false, {},
            onMapSettings) { PreviewBackdrop() }
        return
    }
    val context = LocalContext.current
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val previewPadding = with(density) { 24.dp.roundToPx() }
    val offlineMaps = (context.applicationContext as TrackingApp).offlineMaps
    val downloaded by offlineMaps.state.collectAsStateWithLifecycle()
    val online = mapNetworkAvailable(context.getSystemService(ConnectivityManager::class.java))
    val location = track.position?.let { LatLng(it.latitude(), it.longitude()) }
    val preview = onOpenReplay != null
    val live = !preview && !analysis
    val routeBounds = remember(live, track.segments) {
        if (live || track.segments.isEmpty()) null else LatLngBounds.Builder().apply {
            track.segments.forEach { line -> line.forEach { include(LatLng(it.latitude(), it.longitude())) } }
        }.build()
    }
    val plannedBounds = remember(plannedSegments) {
        if (plannedSegments.isEmpty()) null else LatLngBounds.Builder().apply {
            plannedSegments.forEach { line -> line.forEach { include(LatLng(it.latitude(), it.longitude())) } }
        }.build()
    }
    val useBasemap = online || downloaded.areas.any { region ->
        val bounds = region.bounds
        routeBounds?.let { bounds.intersect(it) != null } == true ||
            plannedBounds?.let { bounds.intersect(it) != null } == true ||
            location?.let { bounds.contains(it) } == true
    }
    var failedBasemap by remember { mutableStateOf(false) }
    val showBasemap = useBasemap && !failedBasemap
    val darkApp = useDarkAppearance()
    val darkMap = when (mapAppearance?.theme) {
        Appearance.DARK -> true
        Appearance.LIGHT -> false
        else -> darkApp
    }
    val highContrast = mapAppearance?.highContrast == true
    val background = "#" + context.rgbHex(when {
        !darkMap -> R.color.platinum
        mapAppearance != null -> recordingNightBackground(highContrast)
        else -> R.color.prussian_blue
    })

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val mapView = remember(context) { trackMapView(context).apply { onCreate(null); enableNightIcons() } }
    if (live) FrameMapViewport(mapView, mapInsets, bottomControls = bottomOverlay)
    var map by remember(mapView) { mutableStateOf<MapLibreMap?>(null) }
    var style by remember(mapView) { mutableStateOf<Style?>(null) }
    var follow by rememberSaveable(workoutId) { mutableStateOf(live) }
    var centered by remember(mapView) { mutableStateOf(false) }
    var plannedFramed by remember(map, plannedBounds) { mutableStateOf(false) }

    DisposableEffect(mapView, lifecycle) {
        val observer = object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) = mapView.onStart()
            override fun onResume(owner: LifecycleOwner) = mapView.onResume()
            override fun onPause(owner: LifecycleOwner) = mapView.onPause()
            override fun onStop(owner: LifecycleOwner) = mapView.onStop()
        }
        lifecycle.addObserver(observer)
        val onError = MapView.OnDidFailLoadingMapListener { failedBasemap = true }
        mapView.addOnDidFailLoadingMapListener(onError)
        mapView.getMapAsync { ready ->
            map = ready
            ready.addOnCameraMoveStartedListener { reason ->
                if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) follow = false
            }
        }
        onDispose {
            lifecycle.removeObserver(observer)
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) mapView.onPause()
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) mapView.onStop()
            mapView.removeOnDidFailLoadingMapListener(onError)
            mapView.onDestroy()
        }
    }

    LaunchedEffect(useBasemap) { if (!useBasemap) failedBasemap = false }
    LaunchedEffect(map, showBasemap, background, highContrast) {
        val ready = map ?: return@LaunchedEffect
        style = null
        val builder = Style.Builder()
        if (showBasemap) builder.fromUri(MAP_STYLE_URL)
        else builder.fromJson("""{"version":8,"sources":{},"layers":[{"id":"background","type":"background","paint":{"background-color":"$background"}}]}""")
        ready.setStyle(builder) { loaded ->
            if (showBasemap) {
                if (darkMap) loaded.applyDarkMap(context, recording = mapAppearance != null, highContrast = highContrast)
                else if (highContrast) loaded.increaseDayMapContrast(context)
            }
            if (live) loaded.addPlannedRouteLayer(context, darkMap)
            loaded.addTrackLayers(context, recording = mapAppearance != null)
            style = loaded
        }
    }
    LaunchedEffect(style, plannedSegments) { style?.drawPlannedRoute(plannedSegments) }
    LaunchedEffect(style, track.segments) {
        val loaded = style ?: return@LaunchedEffect
        if (preview && track.segments.isNotEmpty() && ValueAnimator.areAnimatorsEnabled()) {
            val count = track.segments.sumOf { it.size }
            val started = android.os.SystemClock.elapsedRealtime()
            do {
                val fraction = ((android.os.SystemClock.elapsedRealtime() - started) / 900f).coerceIn(0f, 1f)
                var remaining = (count * fraction).toInt()
                val partial = track.segments.mapNotNull { segment ->
                    val size = remaining.coerceIn(0, segment.size)
                    remaining -= size
                    segment.take(size).takeIf { it.size >= 2 }
                }
                loaded.drawTrack(partial)
                kotlinx.coroutines.delay(32)
            } while (fraction < 1f)
        }
        loaded.drawTrack(track.segments)
    }
    if (overlay != null) TrackColors(style, overlay)
    LaunchedEffect(style, track.position, freshFix) { style?.drawPosition(track.position.takeIf { freshFix }) }
    val routeOverview = plannedBounds != null && (workoutId == null || location == null)
    LaunchedEffect(map, plannedBounds, routeOverview, mapInsets, bottomOverlay) {
        val ready = map ?: return@LaunchedEffect
        val bounds = plannedBounds ?: return@LaunchedEffect
        if (!routeOverview || (plannedFramed && !follow)) return@LaunchedEffect
        withFrameNanos { }
        val framing = with(density) {
            val left = (mapInsets.calculateLeftPadding(direction) + 24.dp).roundToPx()
            val top = (mapInsets.calculateTopPadding() + 56.dp).roundToPx()
            val right = (mapInsets.calculateRightPadding(direction) + 60.dp).roundToPx()
            val bottom = (mapInsets.calculateBottomPadding() + bottomOverlay).roundToPx()
            if (left + right >= mapView.width || top + bottom >= mapView.height ||
                (bounds.latitudeSpan == 0.0 && bounds.longitudeSpan == 0.0)) {
                CameraUpdateFactory.newLatLngZoom(bounds.center, 15.0)
            } else CameraUpdateFactory.newLatLngBounds(bounds, left, top, right, bottom)
        }
        ready.moveCamera(framing)
        plannedFramed = true
    }
    LaunchedEffect(map, location, follow, routeBounds, routeOverview) {
        val ready = map ?: return@LaunchedEffect
        if (analysis && follow && location != null) {
            ready.moveCamera(CameraUpdateFactory.newLatLngZoom(location, maxOf(ready.cameraPosition.zoom, 15.0)))
            centered = true
        } else if (routeBounds != null && !centered) {
            val framing = CameraUpdateFactory.newLatLngBounds(routeBounds,
                previewPadding, previewPadding, previewPadding, if (analysis) previewPadding * 3 else previewPadding)
            if (preview && ValueAnimator.areAnimatorsEnabled()) ready.animateCamera(framing, 600) else ready.moveCamera(framing)
            centered = true
        } else if (live && location != null && !routeOverview && (follow || !centered)) {
            ready.moveCamera(if (centered) CameraUpdateFactory.newLatLng(location)
                else CameraUpdateFactory.newLatLngZoom(location, 15.0))
            centered = true
        }
    }

    WorkoutMapContent(track, trackReadFailed, onOpenReplay, header, constantSpeedReplay, mapInsets,
        bottomOverlay, analysis, overlay, { MapCompass(map, it) }, showBasemap, follow, onFollow = {
            if (analysis && follow) centered = false
            follow = it
        }, onMapSettings = onMapSettings) {
        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())
        if (overlay != null) map?.let { LandmarkPins(it, overlay, location.takeIf { analysis }, Modifier.matchParentSize()) }
    }
}

@Composable
internal fun mapNetworkAvailable(connectivity: ConnectivityManager): Boolean {
    fun current() = connectivity.getNetworkCapabilities(connectivity.activeNetwork)
        ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    return produceState(current(), connectivity) {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                launch { value = current() }
            }

            override fun onLost(network: Network) {
                launch { value = current() }
            }
        }
        connectivity.registerDefaultNetworkCallback(callback)
        awaitDispose { connectivity.unregisterNetworkCallback(callback) }
    }.value
}

internal data class WorkoutTrack(val segments: List<List<Point>>, val position: Point?)

internal fun List<TrackPoint>.toWorkoutTrack(imported: Boolean = false): WorkoutTrack {
    val lines = mutableListOf<MutableList<Point>>()
    var previous: TrackPoint? = null
    for (point in this) {
        val last = previous
        if (last == null || !last.connectsTo(point, imported)) {
            lines.add(mutableListOf())
        }
        val coordinate = Point.fromLngLat(point.longitude, point.latitude)
        val line = lines.last()
        if (line.lastOrNull() != coordinate) line.add(coordinate)
        previous = point
    }
    return WorkoutTrack(lines.filter { it.size >= 2 }, lines.lastOrNull()?.lastOrNull())
}

internal fun TrackPoint.connectsTo(next: TrackPoint, imported: Boolean): Boolean =
    segment == next.segment && (imported || next.activeMillis - activeMillis <= MAX_GPS_GAP_MILLIS)

@Composable
internal fun AnalysisMap(overlay: WorkoutOverlay, selection: ChartSelection?) {
    val marker = selection?.let { Point.fromLngLat(it.longitude, it.latitude) }
    WorkoutMap(overlay.data.workout.id, overlay.data.replay.track.copy(position = marker), trackReadFailed = false,
        freshFix = marker != null, analysis = true, overlay = overlay)
}
