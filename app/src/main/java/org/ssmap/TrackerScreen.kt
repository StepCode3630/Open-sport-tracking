package org.ssmap

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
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

private val LightColors = lightColorScheme(
    primary = Color(0xFF156B59),
    onPrimary = Color.White,
    secondaryContainer = Color(0xFFD2EEE3),
    onSecondaryContainer = Color(0xFF173E33),
    surface = Color(0xFFF5F7F3),
    surfaceContainerLow = Color(0xFFEFF4EE),
    surfaceContainer = Color(0xFFE8F0EA),
    onSurface = Color(0xFF16241F),
    onSurfaceVariant = Color(0xFF425951),
    outline = Color(0xFF647C73),
    outlineVariant = Color(0xFFCAD9D0),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF89D6BF),
    onPrimary = Color(0xFF07382D),
    secondaryContainer = Color(0xFF244D41),
    onSecondaryContainer = Color(0xFFD2EEE3),
    surface = Color(0xFF111E19),
    surfaceContainerLow = Color(0xFF182822),
    surfaceContainer = Color(0xFF1C3028),
    onSurface = Color(0xFFE2EFE8),
    onSurfaceVariant = Color(0xFFADC5BA),
    outline = Color(0xFF829F92),
    outlineVariant = Color(0xFF3D564B),
)

@Composable
internal fun TrackerScreen(
    savedWorkouts: Flow<SavedWorkouts>,
    liveRecording: StateFlow<LiveRecording?>,
    recordingError: StateFlow<Int?>,
    onStart: (Sport) -> Unit,
    onResume: () -> Unit,
    onPause: () -> Unit,
    onFinish: () -> Unit,
    onDismissError: () -> Unit,
    onOpenSettings: (Int) -> Unit,
) {
    val saved by savedWorkouts.collectAsStateWithLifecycle(initialValue = null)
    val live by liveRecording.collectAsStateWithLifecycle()
    val error by recordingError.collectAsStateWithLifecycle()
    var sport by rememberSaveable { mutableStateOf(Sport.CYCLING) }
    var selectedId by rememberSaveable { mutableStateOf<Long?>(null) }
    var finishingId by rememberSaveable { mutableStateOf<Long?>(null) }
    val selected = saved?.history?.firstOrNull { it.id == selectedId }
    val justFinished = saved?.history?.firstOrNull { it.id == finishingId }

    LaunchedEffect(justFinished?.id, error) {
        if (justFinished != null) selectedId = justFinished.id
        if (justFinished != null || error != null) finishingId = null
    }
    BackHandler(enabled = selected != null) { selectedId = null }
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors) {
        Surface(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
                contentAlignment = Alignment.TopCenter) {
                LazyColumn(
                    modifier = Modifier.widthIn(max = 600.dp).fillMaxSize(),
                    contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 28.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (selected != null) {
                        item { WorkoutDetails(selected, onBack = { selectedId = null }) }
                    } else {
                        item { Heading(stringResource(R.string.record_title)) }
                        if (saved == null) {
                            item { Text(stringResource(R.string.loading)) }
                        } else {
                            val state = checkNotNull(saved)
                            val open = state.open
                            val warning = error ?: R.string.recording_error.takeIf { state.readFailed }
                            if (warning != null) {
                                item { RecordingWarning(warning, onDismissError, onOpenSettings) }
                            }
                            if (open == null) {
                                item { StartControls(sport, { sport = it }, onStart, enabled = !state.readFailed) }
                            } else {
                                item {
                                    CurrentWorkout(open, live?.takeIf { it.workoutId == open.id }, onPause, onResume) {
                                        finishingId = open.id
                                        onFinish()
                                    }
                                }
                            }
                            item {
                                Spacer(Modifier.size(12.dp))
                                Heading(stringResource(R.string.history), compact = true)
                            }
                            if (state.history.isEmpty() && !state.readFailed) {
                                item {
                                    Text(stringResource(R.string.history_empty),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            items(state.history, key = { it.id }) { workout ->
                                ListItem(
                                    headlineContent = { Text(stringResource(workout.sport.label)) },
                                    supportingContent = {
                                        Text(workoutDate(workout.startedAt), style = MaterialTheme.typography.bodyMedium)
                                    },
                                    trailingContent = {
                                        Row(verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Column(horizontalAlignment = Alignment.End) {
                                                Text(distance(workout.distanceMeters), fontWeight = FontWeight.SemiBold)
                                                Text(duration(workout.activeMillis), style = MaterialTheme.typography.bodySmall)
                                            }
                                            Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null,
                                                modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    },
                                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                    modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
                                        .clickable(role = Role.Button) { selectedId = workout.id },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Heading(text: String, compact: Boolean = false) {
    Text(text, modifier = Modifier.semantics { heading() }, fontWeight = FontWeight.SemiBold,
        style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineLarge)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StartControls(sport: Sport, onSelect: (Sport) -> Unit, onStart: (Sport) -> Unit, enabled: Boolean) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.sport_label), style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Sport.entries.forEach { choice ->
                    FilterChip(selected = sport == choice, onClick = { onSelect(choice) }, enabled = enabled,
                        label = { Text(stringResource(choice.label)) }, modifier = Modifier.heightIn(min = 48.dp),
                        leadingIcon = if (sport == choice) {
                            { Icon(painterResource(R.drawable.ic_check), null, Modifier.size(16.dp)) }
                        } else null)
                }
            }
            Button(onClick = { onStart(sport) }, enabled = enabled,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Text(stringResource(R.string.start_recording))
            }
        }
    }
}

@Composable
private fun CurrentWorkout(workout: Workout, live: LiveRecording?, onPause: () -> Unit, onResume: () -> Unit,
                           onFinish: () -> Unit) {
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

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(workout.sport.label), style = MaterialTheme.typography.titleLarge)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (freshFix) Box(Modifier.size(8.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
            Text(stringResource(state), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (interrupted) Text(stringResource(R.string.recovery_message))
        WorkoutMetrics(activeMillis, workout.distanceMeters, R.string.current_speed,
            live?.speedMetersPerSecond?.takeIf { freshFix })
        Button(onClick = if (live == null) onResume else onPause,
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Text(stringResource(if (live == null) R.string.resume_recording else R.string.pause_recording))
        }
        OutlinedButton(onClick = onFinish, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(R.string.finish_recording))
        }
    }
}

@Composable
private fun WorkoutDetails(workout: Workout, onBack: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = onBack, contentPadding = PaddingValues(horizontal = 8.dp),
            modifier = Modifier.heightIn(min = 48.dp)) {
            Icon(painterResource(R.drawable.ic_arrow_back), null, Modifier.size(20.dp))
            Spacer(Modifier.size(8.dp))
            Text(stringResource(R.string.back))
        }
        Heading(stringResource(workout.sport.label))
        Text(workoutDate(workout.startedAt), color = MaterialTheme.colorScheme.onSurfaceVariant)
        val average = workout.activeMillis.takeIf { it > 0 }?.let { workout.distanceMeters / (it / 1000.0) }
        WorkoutMetrics(workout.activeMillis, workout.distanceMeters, R.string.average_speed, average)
    }
}

@Composable
private fun WorkoutMetrics(activeMillis: Long, meters: Double, speedLabel: Int, metersPerSecond: Double?) {
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Metric(R.string.active_time, duration(activeMillis), prominent = true)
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
private fun Metric(label: Int, value: String, modifier: Modifier = Modifier, prominent: Boolean = false) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(label), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        val valueStyle = if (prominent) MaterialTheme.typography.displaySmall else MaterialTheme.typography.titleLarge
        Text(value, style = valueStyle.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun RecordingWarning(warning: Int, dismiss: () -> Unit, openSettings: (Int) -> Unit) {
    Surface(color = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = MaterialTheme.shapes.medium) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Text(stringResource(warning), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            if (warning == R.string.location_disabled || warning == R.string.location_required) {
                TextButton(onClick = { openSettings(warning) }) { Text(stringResource(R.string.settings)) }
            }
            TextButton(onClick = dismiss) { Text(stringResource(R.string.dismiss)) }
        }
    }
}

@Composable
private fun distance(meters: Double): String = stringResource(R.string.distance_value, decimal(meters / 1000, 2))

@Composable
private fun speed(metersPerSecond: Double?): String = if (metersPerSecond == null) stringResource(R.string.no_speed)
    else stringResource(R.string.speed_value, decimal(metersPerSecond * 3.6, 1))

private fun decimal(value: Double, digits: Int): String = NumberFormat.getNumberInstance(Locale.FRENCH).apply {
    minimumFractionDigits = digits
    maximumFractionDigits = digits
}.format(value)

private fun duration(millis: Long): String {
    val seconds = millis / 1000
    return String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
}

private fun workoutDate(millis: Long): String = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
    .withLocale(Locale.FRENCH).withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(millis))
