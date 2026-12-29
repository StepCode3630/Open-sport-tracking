package org.ssmap

import android.net.Uri
import android.os.SystemClock
import android.text.format.DateFormat
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.withContext
import org.maplibre.geojson.Point
import org.ssmap.design.components.AppLayout
import org.ssmap.design.components.AppTab
import org.ssmap.design.components.SportPicker
import org.ssmap.design.screens.recording.AutoPauseOption
import org.ssmap.design.screens.recording.CurrentWorkoutContent
import org.ssmap.design.screens.recording.DepartureHeader
import org.ssmap.design.screens.recording.FavoriteSports
import org.ssmap.design.screens.recording.RoutePicker
import org.ssmap.design.screens.recording.routeTabs
import org.ssmap.design.screens.profile.ImportProgressDialog
import org.ssmap.design.screens.recording.RecordingMap
import org.ssmap.design.components.MapSettingsDialog
import org.ssmap.design.screens.recording.RecordingMetricPicker
import org.ssmap.design.screens.recording.RecordingSetup
import org.ssmap.design.screens.recording.RecordingTouchLock
import org.ssmap.design.screens.recording.RecordingWarning
import org.ssmap.design.screens.recording.StartControls
import org.ssmap.design.screens.workout.WorkoutDetailContent

internal data class SavedWorkouts(val open: Workout?, val history: List<Workout>, val readFailed: Boolean = false)

@Composable
internal fun TrackerScreen(
    savedWorkouts: Flow<SavedWorkouts>,
    liveRecording: StateFlow<LiveRecording?>,
    recordingError: StateFlow<Int?>,
    observeTrack: (Long) -> Flow<List<TrackPoint>>,
    initialSport: Sport,
    initialFavorites: Set<Sport>,
    onFavoritesChanged: (Set<Sport>) -> Unit,
    initialRecordingMetrics: Map<Sport, List<RecordingMetric>>,
    onRecordingMetricsChanged: (Map<Sport, List<RecordingMetric>>) -> Unit,
    initialRecordingItinerary: String?,
    onRecordingItineraryChanged: (String?) -> Unit,
    database: WorkoutDatabase,
    onStart: (Sport) -> Unit,
    initialAutoPause: Map<Sport, Boolean>,
    onAutoPauseChanged: (Sport, Boolean) -> Unit,
    onRequestLocation: () -> Unit,
    onResume: () -> Unit,
    onPause: () -> Unit,
    onFinish: () -> Unit,
    onDismissError: () -> Unit,
    onOpenSettings: (Int) -> Unit,
    mapCachedMinutes: Int?,
    mapGpsSignalFound: Boolean?,
    mapContent: @Composable (PaddingValues, ((Long) -> Unit)?) -> Unit,
    itineraries: Flow<List<ItinerarySummary>>,
    onOpenItinerary: (Long) -> Unit,
    monthlyGoals: MonthlyGoalStore,
    onExportWorkout: (Workout) -> Unit,
    importWorkout: suspend (Uri, Sport) -> Long,
    onOpenReplay: (Long) -> Unit,
) {
    val saved by savedWorkouts.collectAsStateWithLifecycle(initialValue = null)
    val live by liveRecording.collectAsStateWithLifecycle()
    val error by recordingError.collectAsStateWithLifecycle()
    var autoPause by remember { mutableStateOf(initialAutoPause) }
    var showMapSettings by rememberSaveable { mutableStateOf(false) }
    var departureExpanded by rememberSaveable { mutableStateOf(true) }
    var lockedWorkout by rememberSaveable { mutableStateOf<Long?>(null) }
    val view = LocalView.current
    var previousLive by remember { mutableStateOf(live) }
    LaunchedEffect(live?.workoutId, live?.autoPaused) {
        if (live?.workoutId != previousLive?.workoutId || live?.autoPaused != previousLive?.autoPaused) {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        }
        previousLive = live
    }
    var sport by rememberSaveable { mutableStateOf(initialSport) }
    var favorites by remember { mutableStateOf(initialFavorites) }
    var showSportPicker by rememberSaveable { mutableStateOf(false) }
    var showItineraryPicker by rememberSaveable { mutableStateOf(false) }
    var editMetricsFor by rememberSaveable { mutableStateOf<Sport?>(null) }
    var recordingMetrics by remember { mutableStateOf(initialRecordingMetrics) }
    var routeKey by rememberSaveable { mutableStateOf(initialRecordingItinerary) }
    var panelSize by rememberSaveable { mutableStateOf(RecordingPanelSize.STANDARD) }
    var selectedId by rememberSaveable { mutableStateOf<Long?>(null) }
    var finishingId by rememberSaveable { mutableStateOf<Long?>(null) }
    val recordingPanel = remember { MutableTransitionState(true) }
    var tab by rememberSaveable { mutableStateOf(AppTab.RECORD) }
    val tabState = rememberSaveableStateHolder()
    val justFinished = saved?.history?.firstOrNull { it.id == finishingId }
    val tabOpacity = remember { Animatable(1f) }
    LaunchedEffect(tab) {
        tabOpacity.snapTo(0.65f)
        tabOpacity.animateTo(1f, tween(180))
    }
    val activeRecording = live?.takeIf { it.workoutId == saved?.open?.id }
    val showClock = tab == AppTab.RECORD && saved?.open?.let { workout ->
        panelSize == RecordingPanelSize.EXPANDED ||
            (panelSize == RecordingPanelSize.STANDARD && RecordingMetric.CLOCK in recordingMetrics.getValue(workout.sport))
    } == true
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val now = produceState(SystemClock.elapsedRealtime(), activeRecording?.segmentStartedAt, lifecycle, showClock) {
        if (activeRecording != null || showClock) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = SystemClock.elapsedRealtime()
                delay(500L)
            }
        }
    }
    val lastFix = activeRecording?.lastFixAt
    val freshFix by remember(lastFix, now) {
        derivedStateOf { lastFix != null && now.value - lastFix < RECORDING_FIX_VALIDITY_MILLIS }
    }
    val mapBanner = visibleGpsSignal(mapGpsSignalFound)
    var frameRequest by remember { mutableIntStateOf(0) }
    fun chooseRoute(key: String?) {
        routeKey = key
        onRecordingItineraryChanged(routeKey)
        showItineraryPicker = false
        frameRequest++
    }
    val routeRead by key(routeKey, tab == AppTab.RECORD) {
        produceState<Result<RecordingRoute>?>(null) {
            if (tab != AppTab.RECORD) return@produceState
            val selectedKey = routeKey ?: return@produceState
            value = withContext(Dispatchers.Default) {
                try {
                    val route = database.recordingRoute(selectedKey)
                    check(route.segments.any { it.size >= 2 })
                    Result.success(route)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: RuntimeException) {
                    Result.failure(error)
                }
            }
        }
    }
    val route = routeRead?.getOrNull()
    var lastOpenWorkout by remember { mutableStateOf<Workout?>(null) }
    LaunchedEffect(saved?.open) {
        if (saved?.open != null) lastOpenWorkout = saved?.open
    }
    val open = saved?.open ?: lastOpenWorkout?.takeIf { finishingId == it.id }
    val departureGps = if (tab == AppTab.RECORD && open == null) rememberRecordingGps().value else null
    val recordBanner = visibleGpsSignal(if (open != null) {
        freshFix.takeIf { activeRecording?.autoPaused == false }
    } else {
        when (departureGps) {
            RecordingGps.Searching -> false
            is RecordingGps.Ready -> true
            else -> null
        }
    })

    LaunchedEffect(justFinished?.id, error, tab) {
        if (justFinished != null) {
            if (tab == AppTab.RECORD) {
                recordingPanel.targetState = false
                snapshotFlow { recordingPanel.isIdle && !recordingPanel.currentState }.first { it }
            }
            selectedId = justFinished.id
            tab = AppTab.PROFILE
            recordingPanel.targetState = true
        }
        if (error != null) recordingPanel.targetState = true
        if (justFinished != null || error != null) finishingId = null
    }
    BackHandler(enabled = tab != AppTab.RECORD) {
        if (tab == AppTab.PROFILE && selectedId != null) selectedId = null else tab = AppTab.RECORD
    }
    val locked = tab == AppTab.RECORD && lockedWorkout != null && lockedWorkout == saved?.open?.id
    BackHandler(enabled = locked) {}
    TrackingTheme {
        val signal = when (tab) {
            AppTab.MAP -> mapBanner
            AppTab.RECORD -> recordBanner
            AppTab.PROFILE -> null
        }
        AppLayout(tab, signal, { tabOpacity.value }, locked = locked, cachedMinutes = mapCachedMinutes.takeIf { tab == AppTab.MAP }, select = { item ->
            if (tab == item && item == AppTab.PROFILE) selectedId = null
            tab = item
        }) { insets ->
            when (tab) {
                AppTab.MAP -> tabState.SaveableStateProvider(tab.name) {
                    mapContent(insets, if (saved == null || saved?.readFailed == true || open != null || live != null) null
                    else { id ->
                        if (tab == AppTab.MAP && saved?.open == null && live == null) {
                            chooseRoute("route-$id")
                            departureExpanded = true
                            tab = AppTab.RECORD
                        }
                    })
                }
                AppTab.RECORD -> {
                    val warning = error ?: R.string.recording_error.takeIf { saved?.readFailed == true }
                    val showWarning: @Composable () -> Unit = {
                        if (warning != null) RecordingWarning(warning, onDismissError, onOpenSettings)
                    }
                    AnimatedVisibility(visibleState = recordingPanel,
                        enter = fadeIn(tween(160)), exit = fadeOut(tween(180))) {
                        if (open == null) {
                            val canStart = saved != null && saved?.readFailed != true
                            val position = (departureGps as? RecordingGps.Ready)?.let { Point.fromLngLat(it.longitude, it.latitude) }
                            val start = route?.segments?.firstOrNull { it.size >= 2 }?.first()
                            val meters = if (position != null && start != null) routeDistance(position.latitude(),
                                position.longitude(), start.latitude(), start.longitude()) else null
                            val failedRoute = routeRead?.isFailure == true
                            RecordingMap(insets, size = if (departureExpanded) RecordingPanelSize.STANDARD else RecordingPanelSize.COMPACT,
                                resize = { departureExpanded = it != RecordingPanelSize.COMPACT }, map = { offset ->
                                WorkoutMap(null, WorkoutTrack(emptyList(), position), false, position != null,
                                    mapInsets = insets, bottomOverlay = offset, plannedSegments = route?.segments.orEmpty(), frameRequest = frameRequest,
                                    onMapSettings = { showMapSettings = true })
                            }, header = {
                                DepartureHeader(departureGps.takeUnless {
                                    warning == R.string.location_required || warning == R.string.location_disabled
                                }, onRequestLocation) { onOpenSettings(R.string.location_disabled) }
                            }, notice = {
                                showWarning()
                                if (route != null) {
                                    val maps = (LocalContext.current.applicationContext as TrackingApp).offlineMaps
                                    val downloads by maps.state.collectAsStateWithLifecycle()
                                    val covered by produceState<Boolean?>(null, route, downloads.areas) {
                                        value = null
                                        value = withContext(Dispatchers.Default) {
                                            coversRoute(downloads.areas.map { it.bounds }, route.segments)
                                        }
                                    }
                                    covered?.let { Text(stringResource(if (it) R.string.area_covered else R.string.area_incomplete)) }
                                }
                                if (failedRoute) RecordingWarning(R.string.itinerary_open_error, dismiss = {
                                    chooseRoute(null)
                                }, openSettings = {})
                            }, details = {
                                RecordingSetup(route, sport, recordingMetrics.getValue(sport),
                                    { showItineraryPicker = true }, { editMetricsFor = sport },
                                    meters, { chooseRoute(null) }, {
                                        departureExpanded = false
                                        frameRequest++
                                    })
                                AutoPauseOption(sport, autoPause.getValue(sport)) {
                                    autoPause = autoPause + (sport to it)
                                    onAutoPauseChanged(sport, it)
                                }
                                FavoriteSports(sport, favorites, { sport = it }, canStart)
                            }) {
                                StartControls(sport, { showSportPicker = true }, onStart, canStart)
                            }
                        } else {
                            key(open.id) {
                                CurrentWorkout(open, activeRecording, now.value, freshFix, observeTrack, insets,
                                    recordingMetrics.getValue(open.sport), panelSize, { panelSize = it },
                                    { editMetricsFor = open.sport }, route,
                                    { showMapSettings = true },
                                    finishing = finishingId == open.id, onPause, onResume, { lockedWorkout = open.id },
                                    warning = showWarning.takeIf { warning != null }) {
                                    if (finishingId == null) {
                                        finishingId = open.id
                                        onFinish()
                                    }
                                }
                            }
                        }
                    }
                }
                AppTab.PROFILE -> ProfileScreen(
                    saved = saved,
                    selectedId = selectedId,
                    onSelect = { selectedId = it },
                    observeTrack = observeTrack,
                    onOpenReplay = onOpenReplay,
                    itineraries = itineraries,
                    onOpenItinerary = { id ->
                        onOpenItinerary(id)
                        tab = AppTab.MAP
                    },
                    monthlyGoals = monthlyGoals,
                    importWorkout = importWorkout,
                    onExportWorkout = onExportWorkout,
                )
            }
        }
        if (locked) RecordingTouchLock { lockedWorkout = null }
        if (tab == AppTab.RECORD && showMapSettings && !locked) {
            MapSettingsDialog { showMapSettings = false }
        }
        if (showSportPicker && saved?.open == null && tab == AppTab.RECORD) {
            SportPicker(sport, favorites, onDismiss = { showSportPicker = false }, onSelect = {
                sport = it
                showSportPicker = false
            }, onToggleFavorite = { choice ->
                favorites = if (choice in favorites) favorites - choice else favorites + choice
                onFavoritesChanged(favorites)
            })
        }
        if (tab == AppTab.RECORD && showItineraryPicker && saved?.open == null) {
            RecordingLibrary(database, saved, itineraries, sport, departureGps as? RecordingGps.Ready,
                routeKey, { showItineraryPicker = false }, { chooseRoute(it?.key) })
        }
        if (tab == AppTab.RECORD) editMetricsFor?.let { editing ->
            RecordingMetricPicker(editing, recordingMetrics, dismiss = { editMetricsFor = null }, map = { offset ->
                val location = (departureGps as? RecordingGps.Ready)?.let { Point.fromLngLat(it.longitude, it.latitude) }
                WorkoutMap(null, WorkoutTrack(emptyList(), location), false, location != null,
                    bottomOverlay = offset, plannedSegments = route?.segments.orEmpty())
            }) {
                recordingMetrics = it
                onRecordingMetricsChanged(it)
                editMetricsFor = null
            }
        }
    }
}

@Composable
private fun visibleGpsSignal(found: Boolean?): Boolean? {
    var showConfirmation by rememberSaveable(found) { mutableStateOf(found == true) }
    LaunchedEffect(found) {
        if (showConfirmation) {
            delay(4_000L)
            showConfirmation = false
        }
    }
    return found.takeUnless { it == true && !showConfirmation }
}

@Composable
private fun RecordingLibrary(database: WorkoutDatabase, saved: SavedWorkouts?, itineraries: Flow<List<ItinerarySummary>>,
                             sport: Sport, gps: RecordingGps.Ready?, selected: String?, back: () -> Unit,
                             choose: (LibraryItem?) -> Unit) {
    val context = LocalContext.current
    val display = remember { LibraryDisplay(context.getSharedPreferences("profile", android.content.Context.MODE_PRIVATE)) }
    val maps = remember { LibraryMaps() }
    var page by rememberSaveable { mutableIntStateOf(0) }
    val pages = rememberSaveableStateHolder()
    var failed by remember { mutableStateOf(false) }
    val routes by remember(itineraries) { itineraries.catch { failed = true } }.collectAsStateWithLifecycle(null)
    val starts by produceState<Map<String, RouteStart>?>(null, routes?.size, saved?.history?.size) {
        if (routes == null || saved == null) return@produceState
        try {
            value = withContext(Dispatchers.Default) { database.routeStarts() }
        } catch (error: CancellationException) {
            throw error
        } catch (_: RuntimeException) {
            failed = true
        }
    }
    val distances = remember(starts, gps) {
        if (gps == null) emptyMap() else starts.orEmpty().mapValues { it.value.distanceFrom(gps) }
    }
    val history = remember(saved, starts) { saved?.copy(history = saved.history.filter { it.key in starts.orEmpty() }) }
    var importing by remember { mutableStateOf(false) }
    val importRoute = rememberRouteImport(database) { importing = it }
    RoutePicker(page, { page = it }, back, { choose(null) }) {
        val section = routeTabs[page]
        when {
            failed || saved?.readFailed == true -> Text(stringResource(R.string.itinerary_open_error))
            starts == null || history == null || routes == null -> Text(stringResource(R.string.loading))
            else -> pages.SaveableStateProvider(section.name) {
                val picks = remember(history, routes, distances, sport, section) {
                    if (section == ProfileSection.FAVORITES) suggestions(history.history + routes.orEmpty(), sport, distances)
                    else null
                }
                ProfileLibrary(section, history, routes, database, display, maps,
                    onImport = importRoute.takeIf { section == ProfileSection.ROUTES }, onOpen = choose,
                    distances = distances, selectedKey = selected, suggested = picks)
            }
        }
        if (importing) ImportProgressDialog()
    }
}

private data class RecordingTrack(val track: WorkoutTrack, val altitude: Double?, val gain: Double?)

@Composable
private fun CurrentWorkout(
    workout: Workout,
    live: LiveRecording?,
    now: Long,
    freshFix: Boolean,
    observeTrack: (Long) -> Flow<List<TrackPoint>>,
    insets: PaddingValues,
    metrics: List<RecordingMetric>,
    panelSize: RecordingPanelSize,
    resize: (RecordingPanelSize) -> Unit,
    editMetrics: () -> Unit,
    route: RecordingRoute?,
    onMapSettings: () -> Unit,
    finishing: Boolean,
    onPause: () -> Unit,
    onResume: () -> Unit,
    lock: () -> Unit,
    warning: (@Composable () -> Unit)?,
    onFinish: () -> Unit,
) {
    val interrupted = live == null && workout.status == WorkoutStatus.RECORDING
    val paused = live == null || live.autoPaused
    val state = when {
        live?.autoPaused == true -> R.string.auto_paused
        live != null -> R.string.recording
        interrupted -> R.string.interrupted
        else -> R.string.paused
    }
    val activeMillis = if (live == null || live.autoPaused) workout.activeMillis else
        maxOf(workout.activeMillis, live.activeMillisBeforeSegment + (now - live.segmentStartedAt).coerceAtLeast(0))

    val visibleMetrics = metrics.visibleMetrics(panelSize, paused)
    val needsGain = RecordingMetric.GAIN in visibleMetrics
    var trackReadFailed by remember(workout.id) { mutableStateOf(false) }
    val recordingTrack by remember(workout.id, needsGain, observeTrack) {
        observeTrack(workout.id).map { points ->
            val replay = if (needsGain) WorkoutReplay(points) else null
            RecordingTrack(replay?.track ?: points.toWorkoutTrack(), points.lastOrNull()?.altitudeMeters,
                replay?.samples?.lastOrNull()?.frame?.elevationGainMeters)
        }.flowOn(Dispatchers.Default).onEach { trackReadFailed = false }.catch { trackReadFailed = true }
    }.collectAsStateWithLifecycle(initialValue = null)
    val context = LocalContext.current
    val position = recordingTrack?.track?.position?.takeIf { freshFix && !paused && !trackReadFailed }
    var progress by remember(route) { mutableStateOf<RouteProgress?>(null) }
    LaunchedEffect(route, position) {
        val previous = progress?.meters
        progress = if (route == null || position == null) null else withContext(Dispatchers.Default) {
            route.replay.routeProgress(position, previous)
        }
    }
    val running = workout.sport == Sport.RUNNING
    val elapsed = duration(activeMillis)
    val distance = distance(workout.distanceMeters)
    val values = metrics.visibleMetrics(RecordingPanelSize.EXPANDED, paused).map { metric ->
        metric.label(workout.sport) to when (metric) {
            RecordingMetric.CURRENT -> performance(live?.speedMetersPerSecond?.takeIf { freshFix }, running)
            RecordingMetric.DISTANCE -> distance
            RecordingMetric.TIME -> elapsed
            RecordingMetric.AVERAGE -> performance(activeMillis.takeIf { it > 0 }?.let {
                workout.distanceMeters * 1000 / it
            }, running)
            RecordingMetric.ALTITUDE -> elevation(recordingTrack?.altitude?.takeIf { freshFix || live == null })
            RecordingMetric.GAIN -> elevation(recordingTrack?.gain)
            RecordingMetric.CLOCK -> DateFormat.getTimeFormat(context).format(System.currentTimeMillis())
        }
    }
    CurrentWorkoutContent(insets, workout.sport, state, interrupted, paused,
        elapsed, distance, values, panelSize, resize, editMetrics, onPause, onResume, onFinish, warning, finishing,
        lock, autoPaused = live?.autoPaused == true, gpsLost = live?.gpsLost(freshFix) == true,
        progress = progress.takeIf { position != null },
        primaryCount = metrics.visibleMetrics(RecordingPanelSize.STANDARD, paused).size) { offset ->
        WorkoutMap(workout.id, recordingTrack?.track ?: WorkoutTrack(emptyList(), null), trackReadFailed, freshFix,
            mapInsets = insets, bottomOverlay = offset, plannedSegments = route?.segments.orEmpty(),
            onMapSettings = onMapSettings)
    }
}

@Composable
internal fun WorkoutDetails(workout: Workout, observeTrack: (Long) -> Flow<List<TrackPoint>>,
                            onBack: () -> Unit, onOpenReplay: () -> Unit, onExport: () -> Unit,
                            busy: Boolean, onEdit: () -> Unit, onDelete: () -> Unit) {
    val context = LocalContext.current
    var gallery by rememberSaveable(workout.id) { mutableStateOf(false) }
    var readFailed by remember(workout.id) { mutableStateOf(false) }
    val data by remember(workout) {
        observeTrack(workout.id).map { WorkoutInsights(workout, WorkoutReplay(it, workout.imported, workout.usesConstantSpeedReplay)) }
            .flowOn(Dispatchers.Default).onEach { readFailed = false }.catch { readFailed = true }
    }.collectAsStateWithLifecycle(initialValue = null)
    val overlay = rememberWorkoutOverlay(workout.id, data)
    val track = data?.replay?.track ?: WorkoutTrack(emptyList(), null)
    WorkoutDetailContent(workout, track, readFailed, overlay, onBack, onOpenReplay, onExport, busy, onEdit, onDelete,
        onGallery = { gallery = true }, onVideo = {
            context.startActivity(android.content.Intent(context, ReplayActivity::class.java)
                .putExtra(ReplayActivity.WORKOUT_ID, workout.id)
                .putExtra(ReplayActivity.OPEN_VIDEO, true))
        })
    if (gallery) {
        val points by remember(workout.id) { observeTrack(workout.id) }.collectAsStateWithLifecycle(emptyList())
        MemoryGallery(workout, points) { gallery = false }
    }
}

@Composable
internal fun departureDistance(meters: Double) = stringResource(R.string.route_start_distance,
    if (meters < 1000) stringResource(R.string.route_meters, Math.round(meters)) else distance(meters))

@Composable
internal fun distance(meters: Double): String = stringResource(R.string.distance_value, decimal(meters / 1000, 2))

@Composable
internal fun workoutDateLabel(workout: Workout): String =
    workout.activityTimeMillis?.let(::workoutDate) ?: stringResource(R.string.workout_unknown_date)

@Composable
internal fun workoutDuration(workout: Workout): String =
    workout.measuredActiveMillis?.let(::duration) ?: stringResource(R.string.no_speed)

@Composable
internal fun speed(metersPerSecond: Double?): String = if (metersPerSecond == null) stringResource(R.string.no_speed)
    else stringResource(R.string.speed_value, decimal(metersPerSecond * 3.6, 1))

internal fun decimal(value: Double, digits: Int): String = NumberFormat.getNumberInstance(Locale.FRENCH).apply {
    minimumFractionDigits = digits
    maximumFractionDigits = digits
}.format(value)

internal fun duration(millis: Long): String {
    val seconds = millis / 1000
    return String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
}

internal fun workoutDate(millis: Long): String = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
    .withLocale(Locale.FRENCH).withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(millis))
