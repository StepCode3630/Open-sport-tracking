package org.ssmap

import android.Manifest
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import android.os.Looper
import android.provider.Settings
import android.util.AtomicFile
import android.util.Xml
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.os.BundleCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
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
import org.xmlpull.v1.XmlPullParserException
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

internal class RouteMapController(private val activity: ComponentActivity) : LocationListener {
    private val database get() = (activity.application as TrackingApp).database
    private val offlineMaps get() = (activity.application as TrackingApp).offlineMaps
    private val routeFile by lazy { AtomicFile(File(activity.noBackupFilesDir, "prepared-route.gpx")) }
    private val locations by lazy { activity.getSystemService(LocationManager::class.java) }
    private var darkMap = false
    private var camera: CameraPosition? = null
    private var routeRestored = false
    private var map: MapLibreMap? = null
    private var route = emptyList<List<RoutePoint>>()
    private var position: Location? = null
    private var trackingRequested = false
    private var centerOnFix = false
    private var frameRoute = true
    private var mapReady by mutableStateOf(false)
    private var routeLoaded by mutableStateOf(false)
    private var confirmation: Job? = null
    private var readingRoute by mutableStateOf(true)
    private var mapError by mutableStateOf(false)
    private var frameRequest by mutableIntStateOf(0)
    private var message by mutableStateOf<Int?>(null)
    var gpsSignalFound by mutableStateOf<Boolean?>(null)
        private set

    private val planner by lazy {
        ItineraryPlanner(
            database.itineraries(), activity.lifecycleScope,
            activity.getString(R.string.itinerary_gps), onUseGps = { requestPosition(center = false) },
            onFollow = { requestPosition(center = true) }, onMapChanged = ::updateRoute,
            onFrame = { frameRequest++ },
        )
    }

    fun openItinerary(id: Long) = planner.open(id)

    private val openGpx = activity.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) loadRoute(uri)
    }

    private val permission = activity.registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (hasLocationPermission()) requestPosition(centerOnFix) else message = R.string.location_required
    }

    fun restoreState(state: Bundle?) {
        camera = state?.let { BundleCompat.getParcelable(it, "exploreCamera", CameraPosition::class.java) }
        trackingRequested = state?.getBoolean("exploreLocating") == true
        frameRoute = camera == null
    }

    fun saveState(state: Bundle) {
        state.putParcelable("exploreCamera", map?.cameraPosition ?: camera)
        state.putBoolean("exploreLocating", trackingRequested)
    }

    @Composable
    fun Content(insets: PaddingValues) {
        val currentDark = useDarkAppearance()
        androidx.compose.runtime.LaunchedEffect(currentDark) {
            if (darkMap != currentDark) {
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
                    if (trackingRequested) startLocating()
                }

                override fun onPause(owner: LifecycleOwner) {
                    locations.removeUpdates(this@RouteMapController)
                    gpsSignalFound = null
                    planner.position = null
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
                readyMap.addOnMapClickListener { location ->
                    if (planner.picker?.second != EndpointPicker.MAP) false else {
                        planner.select(MapPlace(activity.getString(R.string.itinerary_map_point),
                            location.latitude, location.longitude, readyMap.cameraPosition.zoom))
                        true
                    }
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
                mapReady = false
                lifecycle.removeObserver(observer)
                locations.removeUpdates(this@RouteMapController)
                gpsSignalFound = null
                planner.position = null
                if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) view.onPause()
                if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) view.onStop()
                view.onDestroy()
            }
        }
        RouteMapScreen(
            mapView = view,
            insets = insets,
            mapReady = mapReady,
            canFrameGpx = routeLoaded && mapReady && !planner.isOpen,
            onFrameGpx = ::frameGpx,
            readingRoute = readingRoute,
            message = message,
            mapError = mapError,
            downloads = downloads,
            onOpenGpx = { openGpx.launch(arrayOf("*/*")) },
            onMemories = { showMemories = true },
            onLocate = { requestPosition() },
            onDownload = ::downloadViewport,
            onRetryMap = ::loadStyle,
            onViewRegion = { region -> region.definition.bounds?.let(::showBounds) },
            onDeleteRegion = maps::delete,
            planner = planner,
            frameRequest = frameRequest,
            onFrameItinerary = ::frameItinerary,
            onVisitPlace = { place ->
                planner.select(place)
                centerOnFix = false
                if (!trackingRequested && hasLocationPermission() && locations.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                    requestPosition(center = false)
                }
                frameRoute = false
                val target = CameraUpdateFactory.newLatLngZoom(LatLng(place.latitude, place.longitude), place.zoom)
                if (ValueAnimator.areAnimatorsEnabled()) map?.animateCamera(target, 700) else map?.moveCamera(target)
            },
        )
        MapMemories(database, map.takeIf { mapReady }, planner, showMemories, onDismiss = { showMemories = false }) { bounds ->
            centerOnFix = false
            frameRoute = false
            showBounds(bounds)
        }
    }

    private fun loadStyle() {
        mapError = false
        mapReady = false
        map?.setStyle(MAP_STYLE_URL, ::onStyleLoaded)
    }

    private fun onStyleLoaded(style: Style) {
        if (darkMap) style.applyDarkMap(activity)
        style.addTrackLayers(activity)
        style.addMemoryPins(activity)
        style.addItineraryPins(activity)
        mapReady = true
        updateRoute()
        position?.let(::updatePosition)
    }

    private fun frameItinerary(padding: IntArray) {
        val points = planner.line?.coordinates().orEmpty()
        if (points.size < 2) return
        val bounds = LatLngBounds.Builder()
        points.forEach { bounds.include(LatLng(it.latitude(), it.longitude())) }
        map?.moveCamera(CameraUpdateFactory.newLatLngBounds(
            bounds.build(), padding[0], padding[1], padding[2], padding[3],
        ))
    }

    private fun loadRoute(uri: Uri?) {
        readingRoute = true
        activity.lifecycleScope.launch {
            try {
                route = withContext(Dispatchers.IO) {
                    if (uri == null) {
                        try {
                            routeFile.openRead().use { parseGpx(it, Xml.newPullParser()) }
                        } catch (_: FileNotFoundException) {
                            emptyList()
                        }
                    } else {
                        val bytes = activity.contentResolver.openInputStream(uri)?.use(::readGpxBytes) ?: throw IOException()
                        val parsed = parseGpx(bytes.inputStream(), Xml.newPullParser())
                        val output = routeFile.startWrite()
                        try {
                            output.write(bytes)
                            routeFile.finishWrite(output)
                        } catch (error: IOException) {
                            routeFile.failWrite(output)
                            throw error
                        }
                        parsed
                    }
                }
                routeLoaded = route.isNotEmpty()
                message = null
                if (uri != null) {
                    planner.close()
                    frameRoute = true
                    confirmation?.cancel()
                    message = R.string.gpx_loaded
                    confirmation = activity.lifecycleScope.launch {
                        delay(3_000)
                        if (message == R.string.gpx_loaded) message = null
                    }
                }
                updateRoute()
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

    private fun updateRoute() {
        val style = map?.style ?: return
        val itinerary = planner.line
        style.drawItineraryPins(planner.departurePin, planner.arrivalPin)
        style.drawTrack(if (itinerary != null) listOf(itinerary.coordinates()) else route.map { segment ->
            segment.map { Point.fromLngLat(it.longitude, it.latitude) }
        })
        if (itinerary == null && frameRoute && route.isNotEmpty()) {
            frameRoute = false
            frameGpx()
        }
    }

    private fun frameGpx() {
        if (route.isEmpty() || planner.line != null) return
        centerOnFix = false
        val bounds = LatLngBounds.Builder()
        route.forEach { segment -> segment.forEach { bounds.include(LatLng(it.latitude, it.longitude)) } }
        showBounds(bounds.build())
    }

    private fun showBounds(bounds: LatLngBounds) {
        if (bounds.latitudeSpan == 0.0 && bounds.longitudeSpan == 0.0) {
            map?.moveCamera(CameraUpdateFactory.newLatLngZoom(bounds.center, 15.0))
        } else {
            map?.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, (32 * activity.resources.displayMetrics.density).toInt()))
        }
    }

    private fun downloadViewport() {
        val readyMap = map ?: return
        val connectivity = activity.getSystemService(ConnectivityManager::class.java)
        val network = connectivity.getNetworkCapabilities(connectivity.activeNetwork)
        if (network?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) != true) {
            message = R.string.offline_map_requires_network
            return
        }
        message = null
        offlineMaps.download(readyMap.projection.visibleRegion.latLngBounds, activity.resources.displayMetrics.density)
    }

    private fun requestPosition(center: Boolean = true) {
        trackingRequested = true
        centerOnFix = center
        if (!hasLocationPermission()) {
            permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        } else if (!locations.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            message = R.string.location_disabled
            activity.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        } else {
            startLocating()
        }
    }

    @SuppressLint("MissingPermission")
    private fun startLocating() {
        if (!hasLocationPermission() || !locations.isProviderEnabled(LocationManager.GPS_PROVIDER)) return
        try {
            locations.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1_000L, 0f, this, Looper.getMainLooper())
            message = null
            gpsSignalFound = false
        } catch (_: SecurityException) {
            gpsSignalFound = null
            message = R.string.location_required
        }
    }

    private fun hasLocationPermission() =
        activity.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    override fun onLocationChanged(location: Location) {
        position = location
        planner.position = Point.fromLngLat(location.longitude, location.latitude)
        gpsSignalFound = true
        updatePosition(location)
        if (centerOnFix && mapReady) {
            centerOnFix = false
            val target = CameraUpdateFactory.newLatLngZoom(LatLng(location.latitude, location.longitude), 15.0)
            if (ValueAnimator.areAnimatorsEnabled()) map?.animateCamera(target, 700) else map?.moveCamera(target)
        }
    }

    override fun onProviderDisabled(provider: String) {
        message = R.string.location_disabled
        gpsSignalFound = null
        position = null
        planner.position = null
        map?.style?.drawPosition(null)
    }

    override fun onProviderEnabled(provider: String) {
        if (trackingRequested) {
            if (message == R.string.location_disabled) message = null
            gpsSignalFound = false
        }
    }

    private fun updatePosition(location: Location) {
        map?.style?.drawPosition(Point.fromLngLat(location.longitude, location.latitude))
    }
}
