package org.ssmap

import android.net.Uri
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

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
    onResume: () -> Unit,
    onPause: () -> Unit,
    onFinish: () -> Unit,
    onDismissError: () -> Unit,
    onOpenSettings: (Int) -> Unit,
    mapContent: @Composable () -> Unit,
    changeWorkoutSport: suspend (Long, Sport) -> Int,
    deleteWorkout: suspend (Long) -> Int,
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
    var tab by rememberSaveable { mutableStateOf(AppTab.RECORD) }
    val tabState = rememberSaveableStateHolder()
    val justFinished = saved?.history?.firstOrNull { it.id == finishingId }

    LaunchedEffect(justFinished?.id, error) {
        if (justFinished != null) {
            selectedId = justFinished.id
            tab = AppTab.PROFILE
        }
        if (justFinished != null || error != null) finishingId = null
    }
    BackHandler(enabled = tab != AppTab.RECORD) {
        if (tab == AppTab.PROFILE && selectedId != null) selectedId = null else tab = AppTab.RECORD
    }
    TrackingTheme {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.surface,
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    AppTab.entries.forEach { item ->
                        NavigationBarItem(
                            selected = tab == item,
                            onClick = {
                                if (tab == item && item == AppTab.PROFILE) selectedId = null
                                tab = item
                            },
                            icon = { Icon(painterResource(item.icon), contentDescription = null) },
                            label = { Text(stringResource(item.label)) },
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                            ),
                        )
                    }
                }
            },
        ) { insets ->
            Box(Modifier.fillMaxSize().padding(insets)) {
                when (tab) {
                    AppTab.MAP -> tabState.SaveableStateProvider(tab.name) { mapContent() }
                    AppTab.RECORD -> {
                        val open = saved?.open
                        val warning = error ?: R.string.recording_error.takeIf { saved?.readFailed == true }
                        val showWarning: @Composable () -> Unit = {
                            if (warning != null) RecordingWarning(warning, onDismissError, onOpenSettings)
                        }
                        if (open == null) {
                            BoxWithConstraints(Modifier.fillMaxSize()) {
                                val dockLimit = maxHeight * 0.55f
                                Column {
                                    WorkoutMap(null, observeTrack, modifier = Modifier.fillMaxWidth().weight(1f))
                                    Column(Modifier.fillMaxWidth().heightIn(max = dockLimit).verticalScroll(rememberScrollState())) {
                                        showWarning()
                                        StartControls(sport, favorites, { sport = it }, { showSportPicker = true },
                                            onStart, enabled = saved != null && saved?.readFailed != true)
                                    }
                                }
                            }
                        } else {
                            CurrentWorkout(open, live?.takeIf { it.workoutId == open.id }, observeTrack, onPause, onResume,
                                warning = showWarning) {
                                finishingId = open.id
                                onFinish()
                            }
                        }
                    }
                    AppTab.PROFILE -> ProfileScreen(
                        saved = saved,
                        selectedId = selectedId,
                        onSelect = { selectedId = it },
                        observeTrack = observeTrack,
                        onOpenReplay = onOpenReplay,
                        changeWorkoutSport = changeWorkoutSport,
                        deleteWorkout = deleteWorkout,
                        importWorkout = importWorkout,
                    )
                }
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

private enum class AppTab(val label: Int, val icon: Int) {
    MAP(R.string.tab_map, R.drawable.ic_tab_map),
    RECORD(R.string.record_title, R.drawable.ic_tab_record),
    PROFILE(R.string.tab_profile, R.drawable.ic_tab_profile),
}

@Composable
internal fun Heading(text: String, compact: Boolean = false) {
    Text(text, modifier = Modifier.semantics { heading() }, fontWeight = FontWeight.SemiBold,
        style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineLarge)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StartControls(
    sport: Sport,
    favorites: Set<Sport>,
    onSelect: (Sport) -> Unit,
    onOpenPicker: () -> Unit,
    onStart: (Sport) -> Unit,
    enabled: Boolean,
) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.sport_label), style = MaterialTheme.typography.titleMedium)
            OutlinedButton(onClick = onOpenPicker, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                Text(stringResource(sport.label), modifier = Modifier.weight(1f))
                Icon(painterResource(R.drawable.ic_chevron_right), stringResource(R.string.choose_sport),
                    Modifier.size(20.dp).rotate(90f))
            }
            if (favorites.isNotEmpty()) {
                Text(stringResource(R.string.favorite_sports), style = MaterialTheme.typography.labelLarge)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Sport.entries.filter { it in favorites }.forEach { choice ->
                    FilterChip(selected = sport == choice, onClick = { onSelect(choice) }, enabled = enabled,
                        label = { Text(stringResource(choice.label)) }, modifier = Modifier.heightIn(min = 48.dp),
                        border = FilterChipDefaults.filterChipBorder(enabled, sport == choice,
                            borderColor = MaterialTheme.colorScheme.outline),
                        leadingIcon = if (sport == choice) {
                            { Icon(painterResource(R.drawable.ic_check), null, Modifier.size(16.dp)) }
                        } else null)
                }
            }
            PrimaryRecordingButton(R.string.start_recording, onClick = { onStart(sport) }, enabled = enabled)
        }
    }
}

@Composable
private fun PrimaryRecordingButton(label: Int, onClick: () -> Unit, modifier: Modifier = Modifier,
                                   enabled: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp),
        colors = ButtonDefaults.buttonColors(containerColor = colors.primaryContainer, contentColor = colors.onPrimaryContainer),
        border = if (enabled) BorderStroke(1.dp, colors.primary) else null,
    ) {
        Text(stringResource(label))
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun CurrentWorkout(
    workout: Workout,
    live: LiveRecording?,
    observeTrack: (Long) -> Flow<List<TrackPoint>>,
    onPause: () -> Unit,
    onResume: () -> Unit,
    warning: @Composable () -> Unit,
    onFinish: () -> Unit,
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val now by produceState(SystemClock.elapsedRealtime(), live?.segmentStartedAt, lifecycle) {
        if (live != null) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = SystemClock.elapsedRealtime()
                delay(500L)
            }
        }
    }
    val freshFix = live?.lastFixAt?.let { now - it < 15_000 } == true
    val interrupted = live == null && workout.status == WorkoutStatus.RECORDING
    val state = when {
        live != null && freshFix -> R.string.recording
        live != null -> R.string.waiting_for_gps
        interrupted -> R.string.interrupted
        else -> R.string.paused
    }
    val activeMillis = if (live == null) workout.activeMillis else
        maxOf(workout.activeMillis, live.activeMillisBeforeSegment + (now - live.segmentStartedAt).coerceAtLeast(0))

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val dockLimit = maxHeight * 0.55f
        Column {
            WorkoutMap(workout.id, observeTrack, modifier = Modifier.fillMaxWidth().weight(1f), freshFix = freshFix)
            Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.fillMaxWidth().heightIn(max = dockLimit).verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    warning()
                    Text(stringResource(R.string.recording_status, stringResource(workout.sport.label), stringResource(state)),
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.bodyMedium)
                    if (interrupted) Text(stringResource(R.string.recovery_message))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Metric(R.string.active_time, duration(activeMillis))
                        Metric(R.string.distance, distance(workout.distanceMeters))
                        Metric(R.string.current_speed, speed(live?.speedMetersPerSecond?.takeIf { freshFix }))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PrimaryRecordingButton(
                            label = if (live == null) R.string.resume_recording else R.string.pause_recording,
                            onClick = if (live == null) onResume else onPause,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedButton(onClick = onFinish, modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                            Text(stringResource(R.string.finish_recording))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun WorkoutDetails(workout: Workout, observeTrack: (Long) -> Flow<List<TrackPoint>>,
                            onBack: () -> Unit, onOpenReplay: () -> Unit, actions: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = onBack, contentPadding = PaddingValues(horizontal = 8.dp),
            modifier = Modifier.heightIn(min = 48.dp)) {
            Icon(painterResource(R.drawable.ic_arrow_back), null, Modifier.size(20.dp))
            Spacer(Modifier.size(8.dp))
            Text(stringResource(R.string.back))
        }
        Heading(stringResource(workout.sport.label))
        Text(workoutDateLabel(workout), color = MaterialTheme.colorScheme.onSurfaceVariant)
        WorkoutMap(workout.id, observeTrack, onOpenReplay = onOpenReplay, imported = workout.imported,
            replayHasTiming = !workout.imported || workout.activeMillis > 0)
        actions()
        val average = workout.activeMillis.takeIf { it > 0 }?.let { workout.distanceMeters / (it / 1000.0) }
        WorkoutMetrics(workoutDuration(workout), workout.distanceMeters, R.string.average_speed, average)
    }
}

@Composable
private fun WorkoutMetrics(activeTime: String, meters: Double, speedLabel: Int, metersPerSecond: Double?) {
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Metric(R.string.active_time, activeTime, prominent = true)
            HorizontalDivider()
            if (LocalDensity.current.fontScale < 1.5f) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Metric(R.string.distance, distance(meters), Modifier.weight(1f))
                    Metric(speedLabel, speed(metersPerSecond), Modifier.weight(1f))
                }
            } else {
                Metric(R.string.distance, distance(meters))
                Metric(speedLabel, speed(metersPerSecond))
            }
        }
    }
}

@Composable
internal fun Metric(label: Int, value: String, modifier: Modifier = Modifier, prominent: Boolean = false) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(label), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        val valueStyle = if (prominent) MaterialTheme.typography.displaySmall else MaterialTheme.typography.titleLarge
        Text(value, style = valueStyle.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun RecordingWarning(warning: Int, dismiss: () -> Unit, openSettings: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val buttonColors = ButtonDefaults.textButtonColors(contentColor = colors.onErrorContainer)
    Surface(color = colors.errorContainer, contentColor = colors.onErrorContainer,
        shape = MaterialTheme.shapes.medium) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Text(stringResource(warning), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            if (warning == R.string.location_disabled || warning == R.string.location_required) {
                TextButton(onClick = { openSettings(warning) }, colors = buttonColors) { Text(stringResource(R.string.settings)) }
            }
            TextButton(onClick = dismiss, colors = buttonColors) { Text(stringResource(R.string.dismiss)) }
        }
    }
}

@Composable
internal fun distance(meters: Double): String = stringResource(R.string.distance_value, decimal(meters / 1000, 2))

@Composable
internal fun workoutDateLabel(workout: Workout): String {
    val date = workoutDate(workout.startedAt)
    return if (workout.imported && workout.finishedAt == null) stringResource(R.string.gpx_import_date, date) else date
}

@Composable
internal fun workoutDuration(workout: Workout): String =
    if (workout.imported && workout.activeMillis == 0L) stringResource(R.string.no_speed) else duration(workout.activeMillis)

@Composable
internal fun speed(metersPerSecond: Double?): String = if (metersPerSecond == null) stringResource(R.string.no_speed)
    else stringResource(R.string.speed_value, decimal(metersPerSecond * 3.6, 1))

private fun decimal(value: Double, digits: Int): String = NumberFormat.getNumberInstance(Locale.FRENCH).apply {
    minimumFractionDigits = digits
    maximumFractionDigits = digits
}.format(value)

internal fun duration(millis: Long): String {
    val seconds = millis / 1000
    return String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
}

internal fun workoutDate(millis: Long): String = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
    .withLocale(Locale.FRENCH).withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(millis))
