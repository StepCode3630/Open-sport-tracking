package org.ssmap

import android.Manifest
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.RectF
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.os.Looper
import android.provider.Settings
import android.util.Xml
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.edit
import androidx.core.os.BundleCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import java.io.FileNotFoundException
import java.io.IOException
import kotlin.math.pow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.geojson.Point
import org.ssmap.design.screens.map.*
import org.xmlpull.v1.XmlPullParserException

internal enum class MapFocus(val action: Int) {
    FREE(R.string.route_map_locate), LOCATE(R.string.route_map_follow), FOLLOW(R.string.route_map_suspend);

    fun next() = when (this) {
        FREE -> LOCATE
        LOCATE -> FOLLOW
        FOLLOW -> FREE
    }
}

internal class RouteMapController(private val activity: ComponentActivity) : LocationListener {
    private val database get() = (activity.application as TrackingApp).database
    private val offlineMaps get() = (activity.application as TrackingApp).offlineMaps
    private val routeFile by lazy { activity.preparedRouteFile() }
    private val locations by lazy { activity.getSystemService(LocationManager::class.java) }
    private val mapPreferences by lazy { activity.getSharedPreferences("map", Context.MODE_PRIVATE) }
    private var preset by mutableStateOf(MapPreset.STANDARD)
    private var mapPresets: MapPresets? = null
    private var darkMap = false
    private var appearance = MapAppearance()
    private var camera: CameraPosition? = null
    private var routeRestored = false
    private var map by mutableStateOf<MapLibreMap?>(null)
    private var preparedGpx by mutableStateOf<PreparedGpx?>(null)
    private val snackbar = SnackbarHostState()
    private var removal: Job? = null
    private var gpxExpanded by mutableStateOf(true)
    private var position: Location? = null
    private var cachedPosition: Location? = null
    private var frameCachedPosition = false
    var cachedMinutes by mutableStateOf<Int?>(null)
        private set
    private var trackingRequested = false
    private var memoryLocation = false
    private var focus by mutableStateOf(MapFocus.FREE)
    private var centerOnFix = false
    private var staleFix: Job? = null
    private var areaMode by mutableStateOf<AreaMode?>(null)
    private var mapReady by mutableStateOf(false)
    private var confirmation: Job? = null
    private var readingRoute by mutableStateOf(true)
    private var mapError by mutableStateOf(false)
    private var frameRequest by mutableIntStateOf(0)
    private var message by mutableStateOf<Int?>(null)
    var gpsSignalFound by mutableStateOf<Boolean?>(null)
        private set

    private val planner: ItineraryPlanner by lazy {
        ItineraryPlanner(
            database.itineraries(), activity.lifecycleScope,
            activity.getString(R.string.itinerary_gps), onUseGps = { requestPosition(MapFocus.FREE) },
            onFollow = {
                requestPosition(MapFocus.FOLLOW)
                if (planner.gpx != null) gpxExpanded = false
            }, onStopFollow = ::releaseCamera,
            onMapChanged = ::updateRoute,
            onFrame = { frameRequest++ },
        )
    }

    fun openItinerary(id: Long) {
        snackbar.currentSnackbarData?.dismiss()
        releaseCamera()
        gpxExpanded = true
        planner.open(id)
    }

    private val openGpx = activity.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            routeRestored = true
            loadRoute(uri)
        }
    }

    private val permission = activity.registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (hasLocationPermission()) {
            if (trackingRequested) requestPosition(focus) else if (memoryLocation) setMemoryLocation(true)
        } else {
            releaseCamera()
            message = R.string.location_required
        }
    }

    fun restoreState(state: Bundle?) {
        val savedPreset = mapPreferences.getString("preset", null)
        preset = MapPreset.entries.firstOrNull { it.name == savedPreset } ?: MapPreset.STANDARD
        camera = state?.let { BundleCompat.getParcelable(it, "exploreCamera", CameraPosition::class.java) }
        trackingRequested = state?.getBoolean("exploreLocating") == true
        focus = MapFocus.entries.firstOrNull { it.name == state?.getString("mapFocus") } ?: MapFocus.FREE
        centerOnFix = state?.getBoolean("centerOnFix") == true
    }

    fun saveState(state: Bundle) {
        state.putParcelable("exploreCamera", map?.cameraPosition ?: camera)
        state.putBoolean("exploreLocating", trackingRequested)
        state.putString("mapFocus", focus.name)
        state.putBoolean("centerOnFix", centerOnFix)
    }

    @Composable
    fun Content(insets: PaddingValues, onRecord: ((Long) -> Unit)?) {
        val current = AppearanceSettings.map
        val currentDark = current.isDark(useDarkAppearance())
        LaunchedEffect(currentDark, current) {
            if (darkMap != currentDark || appearance != current) {
                appearance = current
                darkMap = currentDark
                if (map != null) loadStyle()
            }
        }
        val maps = offlineMaps
        val downloads by maps.state.collectAsStateWithLifecycle()
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        val view = remember { trackMapView(activity).apply { onCreate(null); enableNightIcons() } }
        var showMemories by rememberSaveable { mutableStateOf(false) }
        DisposableEffect(view, lifecycle) {
            val observer = object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) = view.onStart()
                override fun onResume(owner: LifecycleOwner) {
                    view.onResume()
                    if (!trackingRequested && hasLocationPermission() &&
                        locations.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                        trackingRequested = true
                        centerOnFix = camera == null
                    }
                    if (trackingRequested || memoryLocation) startLocating()
                }

                override fun onPause(owner: LifecycleOwner) {
                    locations.removeUpdates(this@RouteMapController)
                    clearPosition(null)
                    view.onPause()
                }

                override fun onStop(owner: LifecycleOwner) = view.onStop()
            }
            lifecycle.addObserver(observer)
            view.addOnDidFailLoadingMapListener {
                mapError = true
                if (!mapReady) {
                    map?.setStyle(Style.Builder().fromJson(
                        """{"version":8,"sources":{},"layers":[{"id":"background","type":"background","paint":{"background-color":"#${activity.rgbHex(R.color.platinum)}"}}]}""",
                    ), ::onStyleLoaded)
                }
            }
            view.getMapAsync { readyMap ->
                map = readyMap
                camera?.let { readyMap.moveCamera(CameraUpdateFactory.newCameraPosition(it)) }
                readyMap.addOnCameraMoveStartedListener { reason ->
                    if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) releaseCamera()
                }
                readyMap.addOnMapClickListener { location ->
                    if (areaMode != null) return@addOnMapClickListener false
                    if (planner.picker?.second == EndpointPicker.MAP) {
                        planner.select(MapPlace(activity.getString(R.string.itinerary_map_point),
                            location.latitude, location.longitude, readyMap.cameraPosition.zoom))
                        true
                    } else if (planner.gpx != null && !gpxExpanded) {
                        val point = readyMap.projection.toScreenLocation(location)
                        val radius = 16 * activity.resources.displayMetrics.density
                        val hit = RectF(point.x - radius, point.y - radius, point.x + radius, point.y + radius)
                        readyMap.queryRenderedFeatures(hit, "route-line").isNotEmpty().also {
                            if (it) showGpxDetails()
                        }
                    } else false
                }
                loadStyle()
            }
            if (!routeRestored) {
                routeRestored = true
                loadRoute(null)
            }
            onDispose {
                camera = map?.cameraPosition ?: camera
                map = null
                mapPresets = null
                mapReady = false
                lifecycle.removeObserver(observer)
                locations.removeUpdates(this@RouteMapController)
                clearPosition(null)
                if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) view.onPause()
                if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) view.onStop()
                view.onDestroy()
            }
        }
        val route = planner.gpx
        val fix = planner.position
        val following = planner.following
        var progress by remember(route, following) { mutableStateOf<Double?>(null) }
        LaunchedEffect(route) {
            if (route != null && !trackingRequested && hasLocationPermission() &&
                locations.isProviderEnabled(LocationManager.GPS_PROVIDER)) requestPosition(MapFocus.FREE)
        }
        LaunchedEffect(route, following, fix) {
            if (route != null && following && fix != null) {
                val previous = progress
                progress = withContext(Dispatchers.Default) { route.replay.progressAt(fix, previous) }
            }
        }
        val online = mapNetworkAvailable(activity.getSystemService(ConnectivityManager::class.java))
        var size by remember { mutableStateOf(IntSize.Zero) }
        val covered by produceState<Boolean?>(null, route, downloads.areas) {
            value = null
            if (route != null) value = withContext(Dispatchers.Default) {
                coversRoute(downloads.areas.map { it.bounds }, route.segments)
            }
        }
        fun closeAreas() { areaMode = null }
        fun show(area: OfflineArea) {
            closeAreas()
            showBounds(area.bounds)
        }
        fun download(area: OfflineArea) {
            closeAreas()
            message = null
            maps.download(area)
        }
        fun select() {
            releaseCamera()
            areaMode = AreaMode.SELECT
        }
        val image: AreaImage = { area ->
            var bitmap by remember(area.id, area.bounds) { mutableStateOf<Bitmap?>(null) }
            var loading by remember(area.id, area.bounds) { mutableStateOf(true) }
            LaunchedEffect(area.id, area.bounds, online, downloads.downloading) {
                bitmap = maps.thumbnails.load(area)
                loading = false
            }
            AreaThumbnail(area, bitmap, loading)
        }
        val overlay = areaMode == AreaMode.SELECT || areaMode == AreaMode.OVERVIEW
        val memoryCard = mapMemories(database, mapPreferences, map.takeIf { mapReady }, planner, showMemories,
            onDismiss = { showMemories = false }, onLocation = ::setMemoryLocation,
            onRequestPermission = { if (!hasLocationPermission()) requestLocationPermission() }, onFrame = ::showBounds,
            onRecenter = { memory, height ->
                map?.let { ready ->
                    releaseCamera()
                    val projection = ready.projection
                    val point = projection.toScreenLocation(LatLng(memory.latitude, memory.longitude))
                    val zoom = ready.cameraPosition.zoom
                    val targetZoom = maxOf(16.0, zoom)
                    // Convert the final bubble clearance to pixels at the current zoom.
                    val offset = minOf(height * 0.1f, 56f * activity.resources.displayMetrics.density)
                    point.offset(0f, -offset * 2.0.pow(zoom - targetZoom).toFloat())
                    val target = CameraUpdateFactory.newLatLngZoom(projection.fromScreenLocation(point), targetZoom)
                    if (ValueAnimator.areAnimatorsEnabled()) ready.easeCamera(target, 700) else ready.moveCamera(target)
                }
            })
        var showZoom by remember { mutableStateOf(mapPreferences.getBoolean("zoomControls", true)) }
        var showScale by remember { mutableStateOf(mapPreferences.getBoolean("metricScale", true)) }
        RouteMapScreen(
            zoomState = rememberMapZoom(map.takeIf { mapReady && (showZoom || showScale) }),
            showZoom = showZoom, showScale = showScale,
            onShowZoom = { showZoom = it; mapPreferences.edit { putBoolean("zoomControls", it) } },
            onShowScale = { showScale = it; mapPreferences.edit { putBoolean("metricScale", it) } },
            onZoom = { map?.stepZoom(it) },
            memoryCard = memoryCard,
            snackbar = snackbar,
            gpxProgress = progress.takeIf { fix != null },
            reversed = planner.originalGpx != null,
            onReverse = planner::reverseGpx,
            onPreview = {
                val source = planner.originalGpx ?: route
                if (source != null) activity.startActivity(Intent(activity, ReplayActivity::class.java)
                    .putExtra(ReplayActivity.GPX_ID, source.itinerary.id)
                    .putExtra(ReplayActivity.GPX_REVERSED, planner.originalGpx != null))
            },
            onInspect = { frame ->
                map?.style?.drawInspection(frame?.let { Point.fromLngLat(it.longitude, it.latitude) })
            },
            onDownloadGpx = { areaMode = AreaMode.GPX },
            background = { top, bottom ->
                FrameMapViewport(view, insets, topControls = top, bottomControls = bottom)
                AndroidView(factory = { view }, modifier = Modifier.matchParentSize().onSizeChanged { size = it })
            },
            compass = { MapCompass(map, it) },
            insets = insets,
            mapReady = mapReady,
            canFrameGpx = mapReady && planner.gpx != null,
            onFrameGpx = ::frameGpx,
            gpxAvailable = preparedGpx != null && planner.gpx == null,
            gpxExpanded = gpxExpanded,
            onShowGpx = ::showGpxDetails,
            onCollapseGpx = { gpxExpanded = false },
            onRemoveGpx = ::removeGpx,
            readingRoute = readingRoute,
            message = message ?: downloads.message,
            mapError = mapError,
            downloads = downloads, covered = covered, overlay = overlay,
            progressCard = { AreaProgress(downloads, image, ::show, maps::dismiss, maps::cancel) },
            onOpenGpx = { openGpx.launch(arrayOf("*/*")) },
            onMemories = { showMemories = true },
            preset = preset,
            onSelectPreset = { selected ->
                if (preset != selected) {
                    preset = selected
                    mapPreferences.edit { putString("preset", selected.name) }
                    mapPresets?.select(selected)
                }
            },
            focus = focus,
            searching = gpsSignalFound == false,
            onLocate = {
                val next = focus.next()
                if (next == MapFocus.FREE) releaseCamera() else requestPosition(next)
            },
            onDownload = ::select,
            onRetryMap = ::loadStyle,
            onLibrary = { areaMode = AreaMode.LIST },
            planner = with(planner) {
                ItineraryPanelState(preview, gpx, draft, selected, picker, loading, saving,
                    following, this.message, isOpen, if (gpx != null) {
                        val start = departurePin
                        if (fix != null && start != null) routeDistance(fix.latitude(), fix.longitude(),
                            start.latitude(), start.longitude()) else null
                    } else if (draft != null || selected != null) distanceToPlace() else null,
                    ::cancelPicking, ::close, ::follow, ::stopFollowing,
                    { save() }, ::edit, ::swap, ::calculate, ::start, ::selectProfile, ::changeEndpoint, ::pick,
                    record = onRecord?.let { record ->
                        { id -> if (id == 0L) save(record) else record(id) }
                    })
            },
            frameRequest = frameRequest,
            onFrameItinerary = ::frameItinerary,
            onVisitPlace = { place ->
                snackbar.currentSnackbarData?.dismiss()
                planner.select(place)
                releaseCamera()
                if (!trackingRequested && hasLocationPermission() && locations.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                    requestPosition(MapFocus.FREE)
                }
                val target = CameraUpdateFactory.newLatLngZoom(LatLng(place.latitude, place.longitude), place.zoom)
                if (ValueAnimator.areAnimatorsEnabled()) map?.animateCamera(target, 700) else map?.moveCamera(target)
            },
        )
        when (areaMode) {
            AreaMode.LIST -> AreaLibrary(downloads, image, ::closeAreas, onMap = {
                releaseCamera()
                areaMode = AreaMode.OVERVIEW
            }, ::select, ::show, refresh = { area ->
                closeAreas()
                message = if (online) null else R.string.offline_map_requires_network
                if (online) maps.refresh(area)
            }, maps::rename, maps::remove)
            AreaMode.SELECT, AreaMode.OVERVIEW -> map?.let {
                OfflineViewport(it, size, insets, areaMode == AreaMode.SELECT, downloads, planner.selected,
                    online, ::closeAreas, ::download, { areaMode = AreaMode.LIST }, ::showBounds)
            }
            AreaMode.GPX -> if (route != null) {
                val area = remember(route) { routeArea(route) }
                RouteAreaDialog(area, downloads.areas, online, ::closeAreas, ::download, image)
            }
            null -> Unit
        }
    }

    private fun loadStyle() {
        mapError = false
        mapReady = false
        mapPresets = null
        map?.setStyle(MAP_STYLE_URL, ::onStyleLoaded)
    }

    private fun onStyleLoaded(style: Style) {
        style.addSportPointsOfInterest(activity, darkMap)
        style.applyMapAppearance(activity, darkMap, appearance)
        mapPresets = MapPresets(style, activity, darkMap).apply { select(preset) }
        style.addTrackLayers(activity, appearance.outdoor)
        style.addMemoryPins(activity)
        style.addItineraryPins(activity)
        mapReady = true
        updateRoute()
        if (position == null) showCachedPosition() else position?.let(::updatePosition)
    }

    private fun frameItinerary(padding: IntArray) {
        if (areaMode != null || planner.segments.isEmpty() || focus == MapFocus.FOLLOW) return
        centerOnFix = false
        val bounds = trackBounds(planner.segments)
        if (bounds.latitudeSpan == 0.0 && bounds.longitudeSpan == 0.0) showBounds(bounds)
        else map?.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, padding[0], padding[1], padding[2], padding[3]))
    }

    private fun cacheRoute(bytes: ByteArray, name: String) {
        val output = routeFile.startWrite()
        try {
            output.write(bytes)
            routeFile.finishWrite(output)
        } catch (error: IOException) {
            routeFile.failWrite(output)
            throw error
        }
        mapPreferences.edit { putString("gpxName", name) }
    }

    private fun loadRoute(uri: Uri?) {
        removal?.cancel()
        snackbar.currentSnackbarData?.dismiss()
        readingRoute = true
        activity.lifecycleScope.launch {
            try {
                val route = withContext(Dispatchers.IO) {
                    if (uri == null) {
                        try {
                            val track = routeFile.openRead().use { parseGpx(it, Xml.newPullParser()) }
                            PreparedGpx.fromTrack(mapPreferences.getString("gpxName", null)
                                ?: activity.getString(R.string.gpx_route), track)
                        } catch (_: FileNotFoundException) {
                            null
                        }
                    } else {
                        val bytes = activity.contentResolver.openInputStream(uri)?.use(::readGpxBytes) ?: throw IOException()
                        val track = parseGpx(bytes.inputStream(), Xml.newPullParser())
                        val prepared = PreparedGpx.fromTrack(activity.gpxName(uri), track)
                        cacheRoute(bytes, prepared.itinerary.departure)
                        prepared
                    }
                }
                preparedGpx = route
                message = null
                if (uri != null) {
                    releaseCamera()
                    confirmation?.cancel()
                    message = R.string.gpx_loaded
                    confirmation = activity.lifecycleScope.launch {
                        delay(3_000)
                        if (message == R.string.gpx_loaded) message = null
                    }
                }
                if (route != null && (uri != null || !planner.isOpen)) {
                    if (uri != null) gpxExpanded = true
                    planner.openGpx(route)
                } else updateRoute()
            } catch (_: IllegalArgumentException) {
                message = R.string.gpx_error
            } catch (_: IOException) {
                message = R.string.gpx_error
            } catch (_: XmlPullParserException) {
                message = R.string.gpx_error
            } catch (_: SecurityException) {
                message = R.string.gpx_error
            } finally {
                readingRoute = false
            }
        }
    }

    private fun showGpxDetails() {
        gpxExpanded = true
        if (planner.gpx == null) preparedGpx?.let(planner::openGpx)
    }

    private fun removeGpx() {
        if (readingRoute) return
        val source = planner.originalGpx ?: planner.gpx ?: return
        val cached = preparedGpx?.takeIf { it.itinerary.departure == source.itinerary.departure &&
            it.itinerary.geometry == source.itinerary.geometry }
        val restore = planner.gpxRestorer()
        val shown = planner.gpx
        removal?.cancel()
        removal = activity.lifecycleScope.launch {
            readingRoute = true
            val bytes = try {
                if (cached == null) null else withContext(Dispatchers.IO) {
                    val backup = routeFile.openRead().use(::readGpxBytes)
                    routeFile.delete()
                    if (routeFile.baseFile.exists()) throw IOException()
                    mapPreferences.edit { remove("gpxName") }
                    backup
                }
            } catch (_: IOException) {
                message = R.string.gpx_remove_error
                return@launch
            } finally {
                readingRoute = false
            }
            if (cached != null) preparedGpx = null
            if (planner.gpx !== shown) return@launch
            planner.close()
            message = null
            val result = snackbar.showSnackbar(activity.getString(R.string.gpx_removed),
                activity.getString(R.string.cancel), duration = SnackbarDuration.Long)
            if (result != SnackbarResult.ActionPerformed) return@launch
            readingRoute = true
            try {
                if (bytes != null && cached != null) {
                    withContext(Dispatchers.IO) { cacheRoute(bytes, cached.itinerary.departure) }
                    preparedGpx = cached
                }
                restore()
            } catch (_: IOException) {
                message = R.string.gpx_restore_error
            } finally {
                readingRoute = false
            }
        }
    }

    private fun updateRoute() {
        val style = map?.style ?: return
        style.drawItineraryPins(planner.departurePin, planner.arrivalPin, planner.gpx != null)
        style.drawTrack(planner.segments)
    }

    private fun frameGpx() {
        releaseCamera()
        frameRequest++
    }

    private fun trackBounds(segments: List<List<Point>>): LatLngBounds {
        val bounds = LatLngBounds.Builder()
        segments.forEach { segment -> segment.forEach { bounds.include(LatLng(it.latitude(), it.longitude())) } }
        return bounds.build()
    }

    private fun showBounds(bounds: LatLngBounds) {
        releaseCamera()
        if (bounds.latitudeSpan == 0.0 && bounds.longitudeSpan == 0.0) {
            map?.moveCamera(CameraUpdateFactory.newLatLngZoom(bounds.center, 15.0))
        } else {
            map?.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, (32 * activity.resources.displayMetrics.density).toInt()))
        }
    }

    private fun routeArea(route: PreparedGpx): OfflineArea {
        val bounds = trackBounds(route.segments)
        val south = (bounds.latitudeSouth - 0.005).coerceAtLeast(-90.0)
        val north = (bounds.latitudeNorth + 0.005).coerceAtMost(90.0)
        val west = (bounds.longitudeWest - 0.007).coerceAtLeast(-180.0)
        val east = (bounds.longitudeEast + 0.007).coerceAtMost(180.0)
        val box = LatLngBounds.from(north, east, south, west)
        return OfflineArea(box, route.itinerary.name.ifBlank { route.itinerary.departure }.take(100),
            distance = route.itinerary.distanceMeters, lines = box.thumbnail(route.segments)?.lines.orEmpty().drop(1))
    }

    private fun releaseCamera() {
        focus = MapFocus.FREE
        centerOnFix = false
        planner.suspendFollow()
    }

    private fun requestLocationPermission() {
        permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    private fun setMemoryLocation(enabled: Boolean) {
        memoryLocation = enabled
        if (trackingRequested) return
        if (!enabled) {
            locations.removeUpdates(this)
            clearPosition(null)
            if (message == R.string.location_required || message == R.string.location_disabled) message = null
        } else if (!hasLocationPermission()) {
            message = R.string.location_required
        } else if (!locations.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            message = R.string.location_disabled
        } else if (activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            startLocating()
        }
    }

    private fun requestPosition(mode: MapFocus) {
        trackingRequested = true
        focus = mode
        centerOnFix = mode != MapFocus.FREE
        if (!hasLocationPermission()) {
            requestLocationPermission()
        } else if (!locations.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            message = R.string.location_disabled
            activity.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        } else if (gpsSignalFound == true) {
            position?.let(::updatePosition)
        } else {
            startLocating()
        }
    }

    @SuppressLint("MissingPermission")
    private fun startLocating() {
        if (!hasLocationPermission() || !locations.isProviderEnabled(LocationManager.GPS_PROVIDER)) return releaseCamera()
        try {
            if (position == null) {
                cachedPosition = locations.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                frameCachedPosition = centerOnFix
                staleFix?.cancel()
                cachedPosition?.let { cached ->
                    staleFix = activity.lifecycleScope.launch {
                        while (true) {
                            val age = (SystemClock.elapsedRealtimeNanos() - cached.elapsedRealtimeNanos) / 1_000_000
                            cachedMinutes = cachedMapMinutes(age)
                            showCachedPosition()
                            if (cachedMinutes == null) break
                            delay(60_000L - age % 60_000L)
                        }
                    }
                }
            }
            locations.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1_000L, 0f, this, Looper.getMainLooper())
            if (message == R.string.location_disabled || message == R.string.location_required) message = null
            gpsSignalFound = false
        } catch (_: SecurityException) {
            releaseCamera()
            clearPosition(null)
            message = R.string.location_required
        }
    }

    private fun hasLocationPermission() =
        activity.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun showCachedPosition() {
        val cached = cachedPosition ?: return
        val ready = map?.takeIf { mapReady } ?: return
        if (frameCachedPosition && centerOnFix) {
            ready.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(cached.latitude, cached.longitude),
                maxOf(15.0, ready.cameraPosition.zoom)))
            frameCachedPosition = false
        }
        ready.style?.drawPosition(Point.fromLngLat(cached.longitude, cached.latitude).takeIf { cachedMinutes != null },
            provisional = true)
    }

    override fun onLocationChanged(location: Location) {
        val remaining = recordingFixValidityMillis(location.elapsedRealtimeNanos / 1_000_000L, SystemClock.elapsedRealtime())
        if (remaining == 0L) return
        cachedPosition = null
        cachedMinutes = null
        position = location
        planner.position = Point.fromLngLat(location.longitude, location.latitude)
        gpsSignalFound = true
        updatePosition(location)
        staleFix?.cancel()
        staleFix = activity.lifecycleScope.launch {
            delay(remaining)
            clearPosition(false)
        }
    }

    private fun clearPosition(signal: Boolean?) {
        staleFix?.cancel()
        gpsSignalFound = signal
        cachedPosition = null
        cachedMinutes = null
        position = null
        planner.position = null
        map?.style?.drawPosition(null)
    }

    override fun onProviderDisabled(provider: String) {
        message = R.string.location_disabled
        releaseCamera()
        clearPosition(null)
    }

    override fun onProviderEnabled(provider: String) {
        if (trackingRequested || memoryLocation) {
            if (message == R.string.location_disabled) message = null
            gpsSignalFound = false
        }
    }

    private fun updatePosition(location: Location) {
        val ready = map?.takeIf { mapReady } ?: return
        ready.style?.drawPosition(Point.fromLngLat(location.longitude, location.latitude))
        val point = LatLng(location.latitude, location.longitude)
        if (centerOnFix) {
            centerOnFix = false
            val target = CameraUpdateFactory.newLatLngZoom(point, maxOf(15.0, ready.cameraPosition.zoom))
            val current = ready.cameraPosition
            if (current.zoom < 15 || (current.target?.distanceTo(point) ?: Double.MAX_VALUE) > 10) {
                if (ValueAnimator.areAnimatorsEnabled()) ready.animateCamera(target, 700) else ready.moveCamera(target)
            }
        } else if (focus == MapFocus.FOLLOW) {
            ready.moveCamera(CameraUpdateFactory.newLatLng(point))
        }
    }
}

internal fun cachedMapMinutes(ageMillis: Long): Int? =
    if (ageMillis in 0L until 15 * 60_000L) (ageMillis / 60_000L).toInt() else null
