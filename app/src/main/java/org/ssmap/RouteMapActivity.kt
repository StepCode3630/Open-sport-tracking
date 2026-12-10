package org.ssmap

import android.Manifest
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
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.MultiLineString
import org.maplibre.geojson.Point
import org.xmlpull.v1.XmlPullParserException
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

class RouteMapActivity : ComponentActivity(), LocationListener {
    private val offlineMaps get() = (application as TrackingApp).offlineMaps
    private val routeFile by lazy { AtomicFile(File(noBackupFilesDir, "prepared-route.gpx")) }
    private val locations by lazy { getSystemService(LocationManager::class.java) }
    private lateinit var mapView: MapView
    private var map: MapLibreMap? = null
    private var route = emptyList<List<RoutePoint>>()
    private var position: Location? = null
    private var trackingRequested = false
    private var centerOnFix = false
    private var frameRoute = true
    private var mapReady by mutableStateOf(false)
    private var routeLoaded by mutableStateOf(false)
    private var readingRoute by mutableStateOf(true)
    private var mapError by mutableStateOf(false)
    private var message by mutableStateOf<Int?>(null)

    private val openGpx = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) loadRoute(uri)
    }

    private val permission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (hasLocationPermission()) requestPosition() else message = R.string.location_required
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        trackingRequested = savedInstanceState?.getBoolean("locating") == true
        frameRoute = savedInstanceState == null
        val maps = offlineMaps
        mapView = MapView(this, MapLibreMapOptions.createFromAttributes(this)
            .textureMode(true).tiltGesturesEnabled(false).rotateGesturesEnabled(false))
        mapView.onCreate(savedInstanceState)
        mapView.addOnDidFailLoadingMapListener { mapError = true }
        mapView.getMapAsync { readyMap ->
            map = readyMap
            loadStyle()
        }
        loadRoute(null)
        setContent {
            val downloads by maps.state.collectAsStateWithLifecycle()
            RouteMapScreen(
                mapView = mapView,
                mapReady = mapReady,
                routeLoaded = routeLoaded,
                readingRoute = readingRoute,
                message = message,
                mapError = mapError,
                downloads = downloads,
                onBack = ::finish,
                onOpenGpx = { openGpx.launch(arrayOf("*/*")) },
                onLocate = ::requestPosition,
                onDownload = ::downloadViewport,
                onRetryMap = ::loadStyle,
                onViewRegion = { region -> region.definition.bounds?.let(::showBounds) },
                onDeleteRegion = maps::delete,
            )
        }
    }

    override fun onStart() {
        super.onStart()
        mapView.onStart()
    }

    override fun onResume() {
        super.onResume()
        mapView.onResume()
        if (trackingRequested) startLocating()
    }
    override fun onPause() {
        locations.removeUpdates(this)
        mapView.onPause()
        super.onPause()
    }

    override fun onStop() {
        mapView.onStop()
        super.onStop()
    }

    override fun onDestroy() {
        mapView.onDestroy()
        super.onDestroy()
    }

    override fun onLowMemory() {
        mapView.onLowMemory()
        super.onLowMemory()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        mapView.onSaveInstanceState(outState)
        outState.putBoolean("locating", trackingRequested)
    }

    private fun loadStyle() {
        mapError = false
        mapReady = false
        map?.setStyle(MAP_STYLE_URL) { style ->
            style.addSource(GeoJsonSource("prepared-route"))
            style.addSource(GeoJsonSource("gps-position"))
            val outline = getColor(R.color.jet_black)
            val gold = getColor(R.color.golden_bronze)
            style.addLayer(LineLayer("route-outline", "prepared-route").withProperties(
                lineColor(outline), lineWidth(7f), lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND),
            ))
            style.addLayer(LineLayer("route-line", "prepared-route").withProperties(
                lineColor(gold), lineWidth(4f), lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND),
            ))
            style.addLayer(CircleLayer("current-position", "gps-position").withProperties(
                circleColor(outline), circleRadius(7f), circleStrokeColor(getColor(R.color.white)), circleStrokeWidth(2f),
            ))
            mapReady = true
            updateRoute()
            position?.let(::updatePosition)
        }
    }

    private fun loadRoute(uri: Uri?) {
        readingRoute = true
        lifecycleScope.launch {
            try {
                route = withContext(Dispatchers.IO) {
                    if (uri == null) {
                        try {
                            routeFile.openRead().use { parseGpx(it, Xml.newPullParser()) }
                        } catch (_: FileNotFoundException) {
                            emptyList()
                        }
                    } else {
                        val bytes = contentResolver.openInputStream(uri)?.use(::readGpxBytes) ?: throw IOException()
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
                if (uri != null) frameRoute = true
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
        val source = map?.style?.getSourceAs<GeoJsonSource>("prepared-route") ?: return
        if (route.isEmpty()) return
        source.setGeoJson(MultiLineString.fromLngLats(route.map { segment ->
            segment.map { Point.fromLngLat(it.longitude, it.latitude) }
        }))
        if (frameRoute) {
            frameRoute = false
            val bounds = LatLngBounds.Builder()
            route.forEach { segment -> segment.forEach { bounds.include(LatLng(it.latitude, it.longitude)) } }
            showBounds(bounds.build())
        }
    }

    private fun showBounds(bounds: LatLngBounds) {
        if (bounds.isEmptySpan) map?.moveCamera(CameraUpdateFactory.newLatLngZoom(bounds.center, 15.0))
        else map?.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, (32 * resources.displayMetrics.density).toInt()))
    }

    private fun downloadViewport() {
        val readyMap = map ?: return
        val connectivity = getSystemService(ConnectivityManager::class.java)
        val network = connectivity.getNetworkCapabilities(connectivity.activeNetwork)
        if (network?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) != true) {
            message = R.string.offline_map_requires_network
            return
        }
        message = null
        offlineMaps.download(readyMap.projection.visibleRegion.latLngBounds, resources.displayMetrics.density)
    }

    private fun requestPosition() {
        trackingRequested = true
        centerOnFix = true
        if (!hasLocationPermission()) {
            permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        } else if (!locations.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            message = R.string.location_disabled
            startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        } else {
            startLocating()
        }
    }

    @SuppressLint("MissingPermission")
    private fun startLocating() {
        if (!hasLocationPermission() || !locations.isProviderEnabled(LocationManager.GPS_PROVIDER)) return
        try {
            message = R.string.waiting_for_gps
            locations.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1_000L, 0f, this, Looper.getMainLooper())
        } catch (_: SecurityException) {
            message = R.string.location_required
        }
    }

    private fun hasLocationPermission() =
        checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    override fun onLocationChanged(location: Location) {
        position = location
        if (message == R.string.waiting_for_gps) message = null
        updatePosition(location)
        if (centerOnFix && mapReady) {
            centerOnFix = false
            map?.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(location.latitude, location.longitude), 15.0))
        }
    }

    override fun onProviderDisabled(provider: String) {
        message = R.string.location_disabled
        position = null
        map?.style?.getSourceAs<GeoJsonSource>("gps-position")?.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
    }

    private fun updatePosition(location: Location) {
        map?.style?.getSourceAs<GeoJsonSource>("gps-position")?.setGeoJson(Point.fromLngLat(location.longitude, location.latitude))
    }
}
