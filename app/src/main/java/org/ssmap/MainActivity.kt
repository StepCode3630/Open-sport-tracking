package org.ssmap

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Xml
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.edit
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import java.io.IOException

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(base: android.content.Context) = super.attachBaseContext(base.localized())

    private val app get() = application as TrackingApp
    private val routeMap = RouteMapController(this)
    private var pendingStart: Intent? = null

    private var pendingExport: Long? = null
    private val createGpx = registerForActivityResult(ActivityResultContracts.CreateDocument("application/gpx+xml")) { uri ->
        val id = pendingExport
        pendingExport = null
        if (uri != null && id != null) exportWorkout(id, uri)
    }

    private val locationPermission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (hasPreciseLocation()) askForNotificationsOrStart() else reportLocationPermission()
    }

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        startPendingRecording()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawableResource(
            if (effectiveDarkAppearance(this)) R.color.prussian_blue else R.color.app_day)
        routeMap.restoreState(savedInstanceState)
        pendingExport = savedInstanceState?.getLong(PENDING_EXPORT)?.takeIf { it > 0 }
        val pendingAction = savedInstanceState?.getString(PENDING_ACTION)
        if (pendingAction != null) {
            pendingStart = serviceIntent(pendingAction).putExtra(RecordingService.SPORT,
                savedInstanceState?.getString(RecordingService.SPORT))
        }
        enableEdgeToEdge()
        val dao = app.database.workouts()
        val savedWorkouts = combine(dao.observeOpenWorkout(), dao.observeHistory()) { open, history ->
            SavedWorkouts(open, history)
        }.distinctUntilChanged().catch {
            emit(SavedWorkouts(null, emptyList(), readFailed = true))
        }
        val itineraries = app.database.itineraries().observeList()
        val preferences = getPreferences(MODE_PRIVATE)
        val onboarding = OnboardingPreferences(preferences)
        val recordingOptions = getSharedPreferences(RecordingService.RECORDING_OPTIONS, MODE_PRIVATE)
        setContent {
            FirstLaunch(onboarding, savedWorkouts, itineraries, pendingStart != null || pendingExport != null,
                existingSettings = {
                    preferences.contains(FAVORITE_SPORTS) || recordingOptions.all.isNotEmpty() ||
                        getSharedPreferences("profile", MODE_PRIVATE).all.isNotEmpty() ||
                        getSharedPreferences("appearance", MODE_PRIVATE).contains("theme")
                }) {
                TrackerScreen(
                    savedWorkouts = savedWorkouts,
                    liveRecording = app.liveRecording,
                    recordingError = app.recordingError,
                    observeTrack = dao::observeTrackPoints,
                    initialSport = lastRecordingSport(recordingOptions.getString(LAST_RECORDING_SPORT, null),
                        preferences.getString(INITIAL_SPORT, null)),
                    initialFavorites = onboarding.favorites,
                    onFavoritesChanged = { favorites ->
                        preferences.edit { putStringSet(FAVORITE_SPORTS, favorites.map { it.name }.toSet()) }
                    },
                    initialRecordingMetrics = Sport.entries.associateWith { sport ->
                        RecordingMetric.restore(sport, preferences.getString("recording-metrics-${sport.name}", null))
                    },
                    onRecordingMetricsChanged = { configurations ->
                        preferences.edit {
                            configurations.forEach { (sport, metrics) ->
                                putString("recording-metrics-${sport.name}", metrics.joinToString(",") { it.name })
                            }
                        }
                    },
                    initialRecordingItinerary = preferences.getString("recording-route-key", null)
                        ?: preferences.getLong(RECORDING_ITINERARY, 0L).takeIf { it > 0 }?.let { "route-$it" },
                    onRecordingItineraryChanged = { id ->
                        preferences.edit {
                            remove(RECORDING_ITINERARY)
                            putString("recording-route-key", id)
                        }
                    },
                    database = app.database,
                    onStart = { sport ->
                        requestRecording(serviceIntent(RecordingService.START).putExtra(RecordingService.SPORT, sport.name))
                    },
                    initialAutoPause = Sport.entries.associateWith { autoPauseEnabled(it, recordingOptions::getBoolean) },
                    onAutoPauseChanged = { sport, enabled ->
                        recordingOptions.edit { putBoolean(autoPauseKey(sport), enabled) }
                    },
                    onRequestLocation = ::requestLocation,
                    onResume = { requestRecording(serviceIntent(RecordingService.RESUME)) },
                    onPause = { sendCommand(RecordingService.PAUSE) },
                    onFinish = { sendCommand(RecordingService.FINISH) },
                    onDismissError = { app.recordingError.value = null },
                    onOpenSettings = ::openSettings,
                    mapCachedMinutes = routeMap.cachedMinutes,
                    mapGpsSignalFound = routeMap.gpsSignalFound,
                    mapContent = { insets, record -> routeMap.Content(insets, record) },
                    itineraries = itineraries,
                    onOpenItinerary = routeMap::openItinerary,
                    monthlyGoals = app.monthlyGoals,
                    importWorkout = ::importWorkout,
                    onExportWorkout = { workout ->
                        pendingExport = workout.id
                        createGpx.launch(workout.gpxFileName())
                    },
                    onOpenReplay = { workoutId ->
                        startActivity(Intent(this, ReplayActivity::class.java).putExtra(ReplayActivity.WORKOUT_ID, workoutId))
                    },
                )
            }
        }
    }

    private fun exportWorkout(id: Long, uri: Uri) {
        lifecycleScope.launch {
            val message = try {
                withContext(Dispatchers.IO) {
                    val dao = app.database.workouts()
                    val workout = checkNotNull(dao.finishedWorkout(id))
                    val points = dao.finishedTrackPoints(id)
                    check(points.isNotEmpty())
                    val stream = contentResolver.openOutputStream(uri, "wt") ?: throw IOException()
                    stream.buffered().use { writeGpx(workout, points, it, Xml.newSerializer()) }
                }
                R.string.gpx_export_success
            } catch (error: CancellationException) {
                throw error
            } catch (_: IOException) {
                R.string.gpx_export_error
            } catch (_: RuntimeException) {
                R.string.gpx_export_error
            }
            Toast.makeText(this@MainActivity, message, Toast.LENGTH_LONG).show()
        }
    }

    private suspend fun importWorkout(uri: Uri, sport: Sport): Long {
        val imported = withContext(Dispatchers.IO) {
            val bytes = contentResolver.openInputStream(uri)?.use(::readGpxBytes) ?: throw IOException()
            gpxWorkout(parseGpx(bytes.inputStream(), Xml.newPullParser()), sport, System.currentTimeMillis())
        }
        return app.monthlyGoals.importWorkout(imported)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        pendingExport?.let { outState.putLong(PENDING_EXPORT, it) }
        outState.putString(PENDING_ACTION, pendingStart?.action)
        routeMap.saveState(outState)
        outState.putString(RecordingService.SPORT, pendingStart?.getStringExtra(RecordingService.SPORT))
        super.onSaveInstanceState(outState)
    }

    private fun serviceIntent(action: String): Intent = Intent(this, RecordingService::class.java).setAction(action)

    private fun requestRecording(intent: Intent) {
        app.recordingError.value = null
        pendingStart = intent
        if (hasPreciseLocation()) {
            askForNotificationsOrStart()
        } else {
            requestLocation()
        }
    }

    private fun requestLocation() {
        app.recordingError.value = null
        locationPermission.launch(arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ))
    }

    private fun hasPreciseLocation(): Boolean =
        checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun reportLocationPermission() {
        pendingStart = null
        app.recordingError.value = R.string.location_required
    }

    private fun askForNotificationsOrStart() {
        if (pendingStart == null) return
        val preferences = getPreferences(MODE_PRIVATE)
        if (Build.VERSION.SDK_INT >= 33 && !preferences.getBoolean(REQUESTED_NOTIFICATIONS, false) &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            preferences.edit().putBoolean(REQUESTED_NOTIFICATIONS, true).apply()
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            startPendingRecording()
        }
    }

    private fun startPendingRecording() {
        val intent = pendingStart ?: return
        pendingStart = null
        if (!hasPreciseLocation()) {
            reportLocationPermission()
            return
        }
        if (!getSystemService(LocationManager::class.java).isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            app.recordingError.value = R.string.location_disabled
            return
        }
        try {
            startForegroundService(intent)
        } catch (_: SecurityException) {
            reportLocationPermission()
        } catch (_: IllegalStateException) {
            app.recordingError.value = R.string.recording_error
        }
    }

    private fun sendCommand(action: String) {
        app.recordingError.value = null
        try {
            startService(serviceIntent(action))
        } catch (_: IllegalStateException) {
            app.recordingError.value = R.string.recording_error
        }
    }

    private fun openSettings(error: Int) {
        val intent = if (error == R.string.location_disabled) {
            Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
        }
        startActivity(intent)
    }

    companion object {
        private const val RECORDING_ITINERARY = "recording-itinerary"
        private const val PENDING_EXPORT = "pendingExport"
        private const val PENDING_ACTION = "pendingAction"
        private const val REQUESTED_NOTIFICATIONS = "requestedNotifications"
    }
}
