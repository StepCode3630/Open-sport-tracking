package org.ssmap

import android.net.ConnectivityManager
import android.animation.ValueAnimator
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.geojson.Point

@Composable
internal fun LiveWorkoutMap(
    workoutId: Long?,
    observeTrack: (Long) -> Flow<List<TrackPoint>>,
    freshFix: Boolean,
    mapInsets: PaddingValues,
    bottomOverlay: Dp,
) {
    var trackReadFailed by remember(workoutId) { mutableStateOf(false) }
    val track by remember(workoutId) {
        (if (workoutId == null) flowOf(emptyList()) else observeTrack(workoutId))
            .map { it.toWorkoutTrack() }.distinctUntilChanged().flowOn(Dispatchers.Default)
            .onEach { trackReadFailed = false }
            .catch { trackReadFailed = true }
    }.collectAsStateWithLifecycle(initialValue = WorkoutTrack(emptyList(), null))
    WorkoutMap(workoutId, track, trackReadFailed, freshFix, mapInsets = mapInsets, bottomOverlay = bottomOverlay)
}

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
) {
    if (androidx.compose.ui.platform.LocalInspectionMode.current) {
        WorkoutMapContent(track, trackReadFailed, onOpenReplay, header, constantSpeedReplay, mapInsets,
            bottomOverlay, analysis, overlay, null, true, false, {}) { PreviewBackdrop() }
        return
    }
    val context = LocalContext.current
    val previewPadding = with(LocalDensity.current) { 24.dp.roundToPx() }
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
    val useBasemap = online || downloaded.regions.any { region ->
        val bounds = region.definition.bounds ?: return@any false
        if (routeBounds != null) bounds.intersect(routeBounds) != null else location != null && bounds.contains(location)
    }
    var failedBasemap by remember { mutableStateOf(false) }
    val showBasemap = useBasemap && !failedBasemap
    val darkMap = useDarkAppearance()
    val background = "#" + context.rgbHex(if (darkMap) R.color.prussian_blue else R.color.platinum)

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val mapView = remember(context) { trackMapView(context).apply { onCreate(null); enableNightIcons() } }
    if (live) FrameMapViewport(mapView, mapInsets, bottomControls = bottomOverlay)
    var map by remember(mapView) { mutableStateOf<MapLibreMap?>(null) }
    var style by remember(mapView) { mutableStateOf<Style?>(null) }
    var follow by rememberSaveable(workoutId) { mutableStateOf(live) }
    var centered by remember(mapView) { mutableStateOf(false) }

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
    LaunchedEffect(map, showBasemap, background) {
        val ready = map ?: return@LaunchedEffect
        style = null
        val builder = Style.Builder()
        if (showBasemap) builder.fromUri(MAP_STYLE_URL)
        else builder.fromJson("""{"version":8,"sources":{},"layers":[{"id":"background","type":"background","paint":{"background-color":"$background"}}]}""")
        ready.setStyle(builder) { loaded ->
            if (darkMap && showBasemap) loaded.applyDarkMap(context)
            loaded.addTrackLayers(context)
            style = loaded
        }
    }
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
    LaunchedEffect(map, location, follow, routeBounds) {
        val ready = map ?: return@LaunchedEffect
        if (analysis && follow && location != null) {
            ready.moveCamera(CameraUpdateFactory.newLatLngZoom(location, maxOf(ready.cameraPosition.zoom, 15.0)))
            centered = true
        } else if (routeBounds != null && !centered) {
            val framing = CameraUpdateFactory.newLatLngBounds(routeBounds,
                previewPadding, previewPadding, previewPadding, if (analysis) previewPadding * 3 else previewPadding)
            if (preview && ValueAnimator.areAnimatorsEnabled()) ready.animateCamera(framing, 600) else ready.moveCamera(framing)
            centered = true
        } else if (live && location != null && (follow || !centered)) {
            ready.moveCamera(if (centered) CameraUpdateFactory.newLatLng(location)
                else CameraUpdateFactory.newLatLngZoom(location, 15.0))
            centered = true
        }
    }

    WorkoutMapContent(track, trackReadFailed, onOpenReplay, header, constantSpeedReplay, mapInsets,
        bottomOverlay, analysis, overlay, map, showBasemap, follow, onFollow = {
            if (analysis && follow) centered = false
            follow = it
        }) {
        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())
        if (overlay != null) map?.let { LandmarkPins(it, overlay, location.takeIf { analysis }, Modifier.matchParentSize()) }
    }
}

@Composable
private fun WorkoutMapContent(
    track: WorkoutTrack, trackReadFailed: Boolean, onOpenReplay: (() -> Unit)?,
    header: (@Composable (Boolean) -> Unit)?, constantSpeedReplay: Boolean,
    mapInsets: PaddingValues, bottomOverlay: Dp, analysis: Boolean, overlay: WorkoutOverlay?,
    map: MapLibreMap?, showBasemap: Boolean, follow: Boolean, onFollow: (Boolean) -> Unit,
    background: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    val preview = onOpenReplay != null
    val live = !preview && !analysis
    Column(Modifier.fillMaxWidth()) {
        header?.invoke(track.position != null && !trackReadFailed)
        Box(if (preview) Modifier.fillMaxWidth().height(232.dp).clip(MaterialTheme.shapes.large) else Modifier.fillMaxSize()) {
            background()
            val warning = when {
                trackReadFailed -> R.string.live_map_track_unavailable
                preview && track.segments.isEmpty() -> R.string.replay_not_enough_points
                !showBasemap -> R.string.live_map_no_basemap
                else -> null
            }
            Box(Modifier.matchParentSize().padding(mapInsets).padding(bottom = bottomOverlay)) {
                MapCompass(map, Modifier.align(Alignment.CenterEnd).padding(end = 8.dp))
                if (overlay != null && !trackReadFailed && track.segments.isNotEmpty()) {
                    TrackMenu(overlay, Modifier.align(Alignment.TopEnd).padding(6.dp))
                }
                if (warning != null) {
                    Surface(shape = MaterialTheme.shapes.small, modifier = Modifier.align(Alignment.TopStart)
                        .padding(Spacing.gap).then(if (overlay == null) Modifier else Modifier.fillMaxWidth(.55f))) {
                        Text(stringResource(warning), modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (onOpenReplay != null && track.segments.isNotEmpty() && !trackReadFailed) {
                    Surface(
                        onClick = onOpenReplay,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(Spacing.panel).size(48.dp),
                        shape = CircleShape, shadowElevation = 4.dp,
                        color = colorResource(R.color.sunflower_gold),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(painterResource(R.drawable.ic_replay_play),
                                stringResource(if (constantSpeedReplay) R.string.flyover_open else R.string.replay_open),
                                tint = colorResource(R.color.prussian_blue))
                        }
                    }
                }
                if (analysis) {
                    FilledTonalButton(
                        onClick = {
                            onFollow(!follow)
                        },
                        enabled = follow || track.position != null,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(Spacing.gap),
                    ) {
                        if (follow) ActionLabel(R.drawable.ic_tab_map, R.string.analysis_overview)
                        else ActionLabel(R.drawable.ic_locate, R.string.analysis_follow)
                    }
                }
                if (live && !follow && track.position != null) {
                    MapIconButton(R.drawable.ic_locate, R.string.live_map_recenter, { onFollow(true) },
                        Modifier.align(Alignment.BottomEnd).padding(Spacing.gap), floating = true)
                }
            }
        }
        if (overlay != null && preview) TrackLegend(overlay)
        if (preview && track.segments.isNotEmpty() && !trackReadFailed) {
            Text(stringResource(if (constantSpeedReplay) R.string.replay_speed_constant else R.string.replay_speed_recorded),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp))
        }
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

@ComponentPreview
@Composable
private fun WorkoutMapPreview() = DesignPreview {
    WorkoutMap(1, Samples.replay.track, false, onOpenReplay = {}, overlay = rememberWorkoutOverlay(1, Samples.insights))
}
