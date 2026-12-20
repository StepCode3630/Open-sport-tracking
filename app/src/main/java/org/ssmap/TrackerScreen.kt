package org.ssmap

import android.net.Uri
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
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
    val mapTab = tab != AppTab.PROFILE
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
        derivedStateOf { lastFix != null && now.value - lastFix < 15_000L }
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
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.surface,
            bottomBar = {
                val signal = when (tab) {
                    AppTab.MAP -> mapBanner
                    AppTab.RECORD -> recordBanner
                    AppTab.PROFILE -> null
                }
                AppNavigation(tab, signal) { item ->
                    if (tab == item && item == AppTab.PROFILE) selectedId = null
                    tab = item
                }
            },
        ) { insets ->
            Box(Modifier.fillMaxSize().then(if (mapTab) Modifier else Modifier.padding(insets))
                .graphicsLayer { alpha = tabOpacity.value }) {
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
                                RecordingMap(null, observeTrack, insets, details = if (warning != null || favorites.isNotEmpty()) {
                                    {
                                        showWarning()
                                        FavoriteSports(sport, favorites, { sport = it }, canStart)
                                    }
                                } else null) {
                                    StartControls(sport, { showSportPicker = true }, onStart, canStart)
                                }
                            } else {
                                CurrentWorkout(open, activeRecording, now.value, freshFix, observeTrack, insets, onPause, onResume,
                                    warning = showWarning) {
                                    finishingId = open.id
                                    onFinish()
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
                if (mapTab) MapSystemBarBackgrounds()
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

@Composable
private fun RecordingMap(
    workoutId: Long?,
    observeTrack: (Long) -> Flow<List<TrackPoint>>,
    insets: PaddingValues,
    freshFix: Boolean = false,
    details: (@Composable () -> Unit)?,
    controls: @Composable () -> Unit,
) {
    var dockHeight by remember { mutableIntStateOf(0) }
    val dockOffset = with(LocalDensity.current) { dockHeight.toDp() } + 24.dp
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val availableHeight = (maxHeight - insets.calculateTopPadding() - insets.calculateBottomPadding())
            .coerceAtLeast(0.dp)
        LiveWorkoutMap(workoutId, observeTrack, freshFix = freshFix, mapInsets = insets, bottomOverlay = dockOffset)
        Surface(
            modifier = Modifier.align(Alignment.BottomCenter).padding(insets).padding(horizontal = 12.dp)
                .padding(bottom = 8.dp).widthIn(max = 500.dp).fillMaxWidth()
                .onSizeChanged { dockHeight = it.height }.animateContentSize(tween(220)),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 4.dp,
        ) {
            Column(Modifier.padding(Spacing.panel), verticalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                if (details != null) {
                    Column(Modifier.fillMaxWidth().heightIn(max = availableHeight * 0.32f)
                        .verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                        details()
                    }
                }
                controls()
            }
        }
    }
}

@Composable
private fun StartControls(sport: Sport, onOpenPicker: () -> Unit, onStart: (Sport) -> Unit, enabled: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.gap), verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = onOpenPicker, enabled = enabled, modifier = Modifier.weight(1f).heightIn(min = 56.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
            Text(stringResource(sport.label), modifier = Modifier.weight(1f))
            Icon(painterResource(R.drawable.ic_chevron_right), stringResource(R.string.choose_sport),
                Modifier.size(20.dp).rotate(90f))
        }
        PrimaryRecordingButton(R.string.start_recording, onClick = { onStart(sport) },
            modifier = Modifier.weight(1f), enabled = enabled)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FavoriteSports(sport: Sport, favorites: Set<Sport>, onSelect: (Sport) -> Unit, enabled: Boolean) {
    if (favorites.isEmpty()) return
    Text(stringResource(R.string.favorite_sports), style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.gap),
        verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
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
        AnimatedContent(targetState = label, label = "recording action") { currentLabel ->
            Text(stringResource(currentLabel))
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun CurrentWorkout(
    workout: Workout,
    live: LiveRecording?,
    now: Long,
    freshFix: Boolean,
    observeTrack: (Long) -> Flow<List<TrackPoint>>,
    insets: PaddingValues,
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

    RecordingMap(workout.id, observeTrack, insets, freshFix, details = {
        warning()
        AnimatedContent(targetState = state, label = "recording status",
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) { currentState ->
            Text(stringResource(R.string.recording_status, stringResource(workout.sport.label), stringResource(currentState)),
                style = MaterialTheme.typography.bodyMedium)
        }
        if (interrupted) Text(stringResource(R.string.recovery_message))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.page),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Metric(R.string.active_time, duration(activeMillis))
            Metric(R.string.distance, distance(workout.distanceMeters))
            Metric(R.string.current_speed, speed(live?.speedMetersPerSecond?.takeIf { freshFix }))
        }
    }) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.gap)) {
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

@Composable
internal fun ActionLabel(icon: Int, label: Int) {
    Icon(painterResource(icon), null, Modifier.size(20.dp))
    Spacer(Modifier.size(8.dp))
    Text(stringResource(label))
}

@Composable
internal fun WorkoutDetails(workout: Workout, observeTrack: (Long) -> Flow<List<TrackPoint>>,
                            onBack: () -> Unit, onOpenReplay: () -> Unit, onExport: () -> Unit,
                            busy: Boolean, onEdit: () -> Unit, onDelete: () -> Unit) {
    val context = LocalContext.current
    var gallery by rememberSaveable(workout.id) { mutableStateOf(false) }
    var menu by remember(workout.id) { mutableStateOf(false) }
    var readFailed by remember(workout.id) { mutableStateOf(false) }
    val data by remember(workout) {
        observeTrack(workout.id).map { WorkoutInsights(workout, WorkoutReplay(it, workout.imported, workout.usesConstantSpeedReplay)) }
            .flowOn(Dispatchers.Default).onEach { readFailed = false }.catch { readFailed = true }
    }.collectAsStateWithLifecycle(initialValue = if (androidx.compose.ui.platform.LocalInspectionMode.current) Samples.insights else null)
    val overlay = rememberWorkoutOverlay(workout.id, data)
    val track = data?.replay?.track ?: WorkoutTrack(emptyList(), null)
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.panel)) {
        WorkoutMap(workout.id, track, readFailed, overlay = overlay, onOpenReplay = onOpenReplay,
            constantSpeedReplay = workout.usesConstantSpeedReplay, header = { canExport ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.back))
                    }
                    Column(Modifier.weight(1f).padding(horizontal = 8.dp, vertical = 12.dp)) {
                        Heading(workout.name.ifBlank { stringResource(workout.sport.label) })
                        if (workout.name.isNotBlank()) Text(stringResource(workout.sport.label))
                        Text(workoutDateLabel(workout), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Box {
                        IconButton(onClick = { menu = true }) {
                            Icon(painterResource(R.drawable.ic_map_tools), stringResource(R.string.workout_actions))
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            @Composable
                            fun Action(icon: Int, label: Int, enabled: Boolean = true, click: () -> Unit) {
                                val colors = if (label == R.string.delete_workout) {
                                    MenuDefaults.itemColors(
                                        textColor = MaterialTheme.colorScheme.error,
                                        leadingIconColor = MaterialTheme.colorScheme.error)
                                } else MenuDefaults.itemColors()
                                DropdownMenuItem(text = { Text(stringResource(label)) }, colors = colors,
                                    leadingIcon = { Icon(painterResource(icon), null) },
                                    enabled = enabled, onClick = { menu = false; click() })
                            }
                            Action(R.drawable.ic_video, R.string.video_edit, track.segments.isNotEmpty() && !readFailed) {
                                context.startActivity(android.content.Intent(context, ReplayActivity::class.java)
                                    .putExtra(ReplayActivity.WORKOUT_ID, workout.id)
                                    .putExtra(ReplayActivity.OPEN_VIDEO, true))
                            }
                            Action(R.drawable.ic_memory, R.string.memory_gallery) { gallery = true }
                            Action(R.drawable.ic_download, R.string.gpx_export, canExport, onExport)
                            Action(R.drawable.ic_edit, R.string.edit_workout_sport, !busy, onEdit)
                            HorizontalDivider()
                            Action(R.drawable.ic_delete, R.string.delete_workout, !busy, onDelete)
                        }
                    }
                }
            })
        if (gallery) {
            val points by remember(workout.id) { observeTrack(workout.id) }.collectAsStateWithLifecycle(emptyList())
            MemoryGallery(workout, points) { gallery = false }
        }
        if (workout.description.isNotBlank()) Text(workout.description)
        WorkoutStatistics(workout, overlay)
    }
}

@Composable
internal fun Metric(label: Int, value: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
        Text(stringResource(label), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun RecordingWarning(warning: Int, dismiss: () -> Unit, openSettings: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val buttonColors = ButtonDefaults.textButtonColors(contentColor = colors.onErrorContainer)
    Surface(color = colors.errorContainer, contentColor = colors.onErrorContainer,
        shape = MaterialTheme.shapes.medium) {
        Column(Modifier.fillMaxWidth().padding(Spacing.panel)) {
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

@Composable
private fun AppNavigation(tab: AppTab, signal: Boolean?, select: (AppTab) -> Unit) {
    val targetBackdrop = when (signal) {
        true -> colorResource(R.color.sunflower_gold)
        false -> colorResource(R.color.prussian_blue)
        null -> Color.Transparent
    }
    var lastSignal by remember { mutableStateOf(false) }
    LaunchedEffect(signal) {
        if (signal != null) lastSignal = signal
    }
    val backdrop by animateColorAsState(targetBackdrop, animationSpec = tween(220), label = "gps banner color")
    val navigationShape = RoundedCornerShape(40.dp)
    val barModifier = Modifier.padding(horizontal = 12.dp).padding(bottom = 16.dp).widthIn(max = 500.dp)
    val colors = MaterialTheme.colorScheme
    val dark = useDarkAppearance()
    val navSize = if (LocalDensity.current.fontScale <= 1.1f) Modifier.height(72.dp) else Modifier
    Box(Modifier.fillMaxWidth().windowInsetsPadding(
        WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
        contentAlignment = Alignment.Center) {
        Column(barModifier.fillMaxWidth().clip(navigationShape).background(backdrop)) {
            // Keep the locate button under the user's thumb while the GPS badge appears.
            Box(Modifier.heightIn(min = if (tab == AppTab.MAP) 44.dp else 0.dp),
                contentAlignment = Alignment.BottomCenter) {
                androidx.compose.animation.AnimatedVisibility(visible = signal != null,
                    enter = expandVertically(tween(220)) + fadeIn(tween(150)),
                    exit = shrinkVertically(tween(180)) + fadeOut(tween(120))) {
                    GpsSignalBanner(signal ?: lastSignal)
                }
            }
            NavigationBar(
                modifier = navSize.clip(navigationShape)
                    .border(1.dp, colors.outlineVariant, navigationShape),
                windowInsets = WindowInsets(0),
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                AppTab.entries.forEach { item ->
                    NavigationBarItem(
                        selected = tab == item,
                        onClick = { select(item) },
                        icon = { Icon(painterResource(item.icon), contentDescription = null) },
                        label = { Text(stringResource(item.label)) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = colors.primaryContainer,
                            selectedTextColor = colors.primary,
                            indicatorColor = if (dark) colors.secondaryContainer else colors.onSurface,
                            unselectedIconColor = colors.onSurfaceVariant,
                            unselectedTextColor = colors.onSurfaceVariant,
                        ),
                    )
                }
            }
        }
    }
}

@ComponentPreview
@Composable
private fun NavigationPreview() = DesignPreview {
    AppNavigation(AppTab.MAP, true) {}
}

@ScreenPreview
@Composable
private fun StartRecordingPreview() = DesignPreview {
    Scaffold(bottomBar = { AppNavigation(AppTab.RECORD, null) {} }) { insets ->
        RecordingMap(null, { kotlinx.coroutines.flow.flowOf(emptyList()) }, insets, details = {
            FavoriteSports(Sport.CYCLING, Sport.entries.toSet(), {}, true)
        }) { StartControls(Sport.CYCLING, {}, {}, true) }
    }
}

@ScreenPreview
@Composable
private fun RecordingPreview() = DesignPreview {
    Scaffold(bottomBar = { AppNavigation(AppTab.RECORD, true) {} }) { insets ->
        CurrentWorkout(Samples.workout.copy(status = WorkoutStatus.RECORDING, finishedAt = null),
            LiveRecording(1, 0, 0, 900000, 6.0), 900000, true,
            { kotlinx.coroutines.flow.flowOf(Samples.points) }, insets, {}, {}, {}, {})
    }
}

@ScreenPreview
@Composable
private fun WorkoutDetailsPreview() = DesignPreview {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(Spacing.page)) {
        WorkoutDetails(Samples.workout, { kotlinx.coroutines.flow.flowOf(Samples.points) }, {}, {}, {}, false, {}, {})
    }
}

@ComponentPreview
@Composable
private fun RecordingControlsPreview() = DesignPreview {
    Column {
        StartControls(Sport.CYCLING, {}, {}, true)
        Metric(R.string.distance, "5,4 km")
        RecordingWarning(R.string.recording_error, {}, {})
    }
}
