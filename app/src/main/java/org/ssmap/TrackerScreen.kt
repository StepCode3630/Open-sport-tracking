package org.ssmap

import android.net.Uri
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import org.ssmap.design.components.AppLayout
import org.ssmap.design.components.AppTab
import org.ssmap.design.components.SportPicker
import org.ssmap.design.screens.recording.CurrentWorkoutContent
import org.ssmap.design.screens.recording.FavoriteSports
import org.ssmap.design.screens.recording.RecordingGpsStatus
import org.ssmap.design.screens.recording.RecordingMap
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
    initialFavorites: Set<Sport>,
    onFavoritesChanged: (Set<Sport>) -> Unit,
    onStart: (Sport) -> Unit,
    onRequestLocation: () -> Unit,
    onResume: () -> Unit,
    onPause: () -> Unit,
    onFinish: () -> Unit,
    onDismissError: () -> Unit,
    onOpenSettings: (Int) -> Unit,
    mapGpsSignalFound: Boolean?,
    mapContent: @Composable (PaddingValues) -> Unit,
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
    var sport by rememberSaveable { mutableStateOf(Sport.CYCLING) }
    var favorites by remember { mutableStateOf(initialFavorites) }
    var showSportPicker by rememberSaveable { mutableStateOf(false) }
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
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val now = produceState(SystemClock.elapsedRealtime(), activeRecording?.segmentStartedAt, lifecycle) {
        if (activeRecording != null) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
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
    val recordBanner = visibleGpsSignal(freshFix.takeIf { activeRecording != null })
    val mapBanner = visibleGpsSignal(mapGpsSignalFound)
    var lastOpenWorkout by remember { mutableStateOf<Workout?>(null) }
    LaunchedEffect(saved?.open) {
        if (saved?.open != null) lastOpenWorkout = saved?.open
    }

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
    TrackingTheme {
        val signal = when (tab) {
            AppTab.MAP -> mapBanner
            AppTab.RECORD -> recordBanner
            AppTab.PROFILE -> null
        }
        AppLayout(tab, signal, { tabOpacity.value }, select = { item ->
            if (tab == item && item == AppTab.PROFILE) selectedId = null
            tab = item
        }) { insets ->
            when (tab) {
                AppTab.MAP -> tabState.SaveableStateProvider(tab.name) { mapContent(insets) }
                AppTab.RECORD -> {
                    val open = saved?.open ?: lastOpenWorkout?.takeIf { finishingId == it.id }
                    val warning = error ?: R.string.recording_error.takeIf { saved?.readFailed == true }
                    val showWarning: @Composable () -> Unit = {
                        if (warning != null) RecordingWarning(warning, onDismissError, onOpenSettings)
                    }
                    AnimatedVisibility(visibleState = recordingPanel,
                        enter = fadeIn(tween(160)), exit = fadeOut(tween(180))) {
                        if (open == null) {
                            val canStart = saved != null && saved?.readFailed != true
                            val gps by rememberRecordingGps()
                            RecordingMap(insets, map = { offset ->
                                LiveWorkoutMap(null, observeTrack, false, insets, offset)
                            }, details = if (warning != null || favorites.isNotEmpty()) {
                                {
                                    showWarning()
                                    FavoriteSports(sport, favorites, { sport = it }, canStart)
                                }
                            } else null) {
                                if (warning != R.string.location_required && warning != R.string.location_disabled) {
                                    RecordingGpsStatus(gps, onRequestLocation) { onOpenSettings(R.string.location_disabled) }
                                }
                                StartControls(sport, { showSportPicker = true }, onStart, canStart)
                            }
                        } else {
                            key(open.id) {
                                CurrentWorkout(open, activeRecording, now.value, freshFix, observeTrack, insets,
                                    finishing = finishingId == open.id, onPause, onResume, warning = showWarning) {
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
        if (showSportPicker && saved?.open == null && tab == AppTab.RECORD) {
            SportPicker(sport, favorites, onDismiss = { showSportPicker = false }, onSelect = {
                sport = it
                showSportPicker = false
            }, onToggleFavorite = { choice ->
                favorites = if (choice in favorites) favorites - choice else favorites + choice
                onFavoritesChanged(favorites)
            })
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
private fun CurrentWorkout(
    workout: Workout,
    live: LiveRecording?,
    now: Long,
    freshFix: Boolean,
    observeTrack: (Long) -> Flow<List<TrackPoint>>,
    insets: PaddingValues,
    finishing: Boolean,
    onPause: () -> Unit,
    onResume: () -> Unit,
    warning: @Composable () -> Unit,
    onFinish: () -> Unit,
) {
    val interrupted = live == null && workout.status == WorkoutStatus.RECORDING
    val state = when {
        live != null -> R.string.recording
        interrupted -> R.string.interrupted
        else -> R.string.paused
    }
    val activeMillis = if (live == null) workout.activeMillis else
        maxOf(workout.activeMillis, live.activeMillisBeforeSegment + (now - live.segmentStartedAt).coerceAtLeast(0))

    CurrentWorkoutContent(insets, workout.sport, state, interrupted, live == null,
        duration(activeMillis), distance(workout.distanceMeters), speed(live?.speedMetersPerSecond?.takeIf { freshFix }),
        onPause, onResume, onFinish, warning, finishing = finishing) { offset ->
        LiveWorkoutMap(workout.id, observeTrack, freshFix, insets, offset)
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
