package org.ssmap.design.screens.recording

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import org.ssmap.design.screens.profile.SummaryValues
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.ssmap.design.components.PrimaryButton
import org.ssmap.*
import org.ssmap.design.components.ActionLabel
import org.ssmap.design.components.AppLayout
import org.ssmap.design.components.AppTab
import org.ssmap.design.components.Metric
import org.ssmap.design.components.SportIcon
import org.ssmap.design.components.SportLabel
import org.ssmap.design.preview.ComponentPreview
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.PreviewBackdrop
import org.ssmap.design.preview.ScreenPreview
import org.ssmap.design.theme.Spacing

@Composable
internal fun RecordingMap(
    insets: PaddingValues,
    map: @Composable (Dp) -> Unit,
    details: (@Composable () -> Unit)?,
    header: (@Composable () -> Unit)? = null,
    expanded: Boolean = false,
    controls: @Composable () -> Unit,
) {
    var dockHeight by remember { mutableIntStateOf(0) }
    val dockOffset = with(LocalDensity.current) { dockHeight.toDp() } + 24.dp
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val availableHeight = (maxHeight - insets.calculateTopPadding() - insets.calculateBottomPadding())
            .coerceAtLeast(0.dp)
        map(dockOffset)
        Surface(
            modifier = Modifier.align(Alignment.BottomCenter).padding(insets).padding(horizontal = 12.dp)
                .padding(bottom = 8.dp).widthIn(max = 500.dp).fillMaxWidth()
                .onSizeChanged { dockHeight = it.height }.animateContentSize(tween(220)),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shadowElevation = 4.dp,
        ) {
            Column(Modifier.padding(Spacing.panel), verticalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                header?.invoke()
                if (details != null) {
                    Column(Modifier.weight(1f, fill = false).fillMaxWidth()
                        .heightIn(max = availableHeight * if (expanded) 0.60f else 0.40f)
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
internal fun RecordingGpsStatus(gps: RecordingGps?, requestLocation: () -> Unit, openLocationSettings: () -> Unit,
                                modifier: Modifier = Modifier) {
    if (gps == null) return
    val label = when (gps) {
        RecordingGps.Searching -> return
        RecordingGps.PermissionNeeded -> R.string.recording_gps_permission
        RecordingGps.Disabled -> R.string.recording_gps_disabled
        is RecordingGps.Ready -> if (gps.accuracyMeters <= PRECISE_RECORDING_ACCURACY_METERS)
            R.string.recording_gps_ready else R.string.recording_gps_limited
    }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.small)) {
        Icon(painterResource(R.drawable.ic_locate), null, Modifier.size(20.dp),
            tint = if (label == R.string.recording_gps_ready) MaterialTheme.colorScheme.tertiary
                else MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(label), Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        when (gps) {
            RecordingGps.PermissionNeeded -> TextButton(onClick = requestLocation) {
                Text(stringResource(R.string.recording_allow_location))
            }
            RecordingGps.Disabled -> TextButton(onClick = openLocationSettings) {
                Text(stringResource(R.string.settings))
            }
            is RecordingGps.Ready -> Text(stringResource(R.string.recording_gps_accuracy, gps.accuracyMeters),
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            RecordingGps.Searching -> Unit
        }
    }
}

@Composable
internal fun DepartureHeader(
    gps: RecordingGps?, expanded: Boolean, toggle: () -> Unit,
    requestLocation: () -> Unit, openLocationSettings: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        RecordingGpsStatus(gps, requestLocation, openLocationSettings, Modifier.weight(1f))
        if (gps == null || gps == RecordingGps.Searching) Text(stringResource(R.string.recording_departure), Modifier.weight(1f),
            style = MaterialTheme.typography.titleSmall)
        IconButton(onClick = toggle) {
            Icon(painterResource(R.drawable.ic_chevron_right),
                stringResource(if (expanded) R.string.recording_hide_setup else R.string.recording_show_setup),
                Modifier.rotate(if (expanded) 90f else -90f))
        }
    }
}

@Composable
internal fun StartControls(sport: Sport, onOpenPicker: () -> Unit, onStart: (Sport) -> Unit, enabled: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.gap), verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = onOpenPicker, enabled = enabled, modifier = Modifier.weight(1f).heightIn(min = if (AppearanceSettings.map.outdoor) 64.dp else 56.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)) {
            SportLabel(sport, Modifier.weight(1f)) { Text(stringResource(sport.label)) }
            Icon(painterResource(R.drawable.ic_chevron_right), stringResource(R.string.choose_sport),
                Modifier.size(16.dp).rotate(90f))
        }
        PrimaryRecordingButton(R.string.start_recording, onClick = { onStart(sport) },
            modifier = Modifier.weight(1f), enabled = enabled)
    }
}

@Composable
internal fun RecordingSetup(
    route: RecordingRoute?, sport: Sport, metrics: List<RecordingMetric>, chooseItinerary: () -> Unit, editMetrics: () -> Unit,
    meters: Double? = null, clear: () -> Unit = {}, frame: () -> Unit = {},
) {
    Column {
        if (route == null) {
            TextButton(onClick = chooseItinerary, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(painterResource(R.drawable.ic_track), null, Modifier.size(20.dp))
                Text(stringResource(R.string.recording_choose_itinerary), Modifier.padding(start = Spacing.small))
            }
        } else Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLow) {
            val item = route.item
            Column {
                Row(Modifier.padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    val title = if (item is Workout && item.name.isBlank()) {
                        val detail = if (item.activityTimeMillis == null) stringResource(R.string.gpx_source)
                            else workoutDateLabel(item)
                        stringResource(R.string.recording_status, stringResource(item.sport.label), detail)
                    } else item.title(LocalContext.current)
                    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = clear) {
                        Icon(painterResource(R.drawable.ic_remove), stringResource(R.string.gpx_remove))
                    }
                }
                val metricsToShow = listOf(SummaryMetric.DISTANCE, SummaryMetric.GAIN, SummaryMetric.LOSS)
                SummaryValues(item, item.summary(metricsToShow, route.preview, false), route.preview, true)
                if (meters != null) Text(departureDistance(meters), Modifier.padding(start = 14.dp),
                    style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.fillMaxWidth()) {
                    TextButton(onClick = frame, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.route_show)) }
                    TextButton(onClick = chooseItinerary, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.route_change)) }
                }
            }
        }
        TextButton(onClick = editMetrics, modifier = Modifier.heightIn(min = 48.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.small), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_settings), null, Modifier.size(20.dp))
                Column {
                    Text(stringResource(R.string.recording_metrics))
                    Text(metrics.map { stringResource(it.label(sport)) }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FavoriteSports(sport: Sport, favorites: Set<Sport>, onSelect: (Sport) -> Unit, enabled: Boolean) {
    if (favorites.isEmpty() || favorites == setOf(sport)) return
    Text(stringResource(R.string.favorite_sports), style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.gap),
        verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
        Sport.entries.filter { it in favorites }.forEach { choice ->
            FilterChip(selected = sport == choice, onClick = { onSelect(choice) }, enabled = enabled,
                label = { Text(stringResource(choice.label)) }, modifier = Modifier.heightIn(min = 48.dp),
                border = FilterChipDefaults.filterChipBorder(enabled, sport == choice,
                    borderColor = MaterialTheme.colorScheme.outline,
                    selectedBorderColor = MaterialTheme.colorScheme.primary, selectedBorderWidth = 2.dp),
                leadingIcon = { SportIcon(choice) },
                trailingIcon = if (sport == choice) {
                    { Icon(painterResource(R.drawable.ic_check), null, Modifier.size(16.dp)) }
                } else null)
        }
    }
}

@Composable
private fun PrimaryRecordingButton(label: Int, onClick: () -> Unit, modifier: Modifier = Modifier,
                                   enabled: Boolean = true) {
    PrimaryButton(onClick, modifier.fillMaxWidth(), enabled) {
        AnimatedContent(targetState = label, label = "recording action") { currentLabel ->
            Text(stringResource(currentLabel), fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun CurrentWorkoutContent(
    insets: PaddingValues, sport: Sport, state: Int, interrupted: Boolean, paused: Boolean,
    elapsed: String, distance: String, metrics: List<Pair<Int, String>>,
    size: RecordingPanelSize, resize: (RecordingPanelSize) -> Unit, editMetrics: () -> Unit,
    onPause: () -> Unit, onResume: () -> Unit, onFinish: () -> Unit,
    warning: (@Composable () -> Unit)? = null, finishing: Boolean = false,
    lock: () -> Unit = {}, autoPaused: Boolean = false,
    editor: MetricEditor? = null, map: @Composable (Dp) -> Unit,
) {
    val expanded = size == RecordingPanelSize.EXPANDED
    @Composable
    fun Reading(index: Int, label: Int, value: String, style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.headlineLarge) {
        if (editor != null && index < 3) editor.Reading(index, label, value, style)
        else Metric(label, value, valueStyle = style)
    }
    RecordingMap(insets, map, details = if (metrics.isEmpty() && warning == null && !interrupted) null else {
        {
            warning?.invoke()
            if (interrupted) Text(stringResource(R.string.recovery_message))
            if (!paused) metrics.firstOrNull()?.let { (label, value) ->
                val large = AppearanceSettings.map.outdoor
                val prominent = label == R.string.current_speed || label == R.string.pace
                val size = if (prominent && large) 56 else if (prominent) 48 else if (large) 36 else 32
                Reading(0, label, value, MaterialTheme.typography.headlineLarge.copy(
                    fontSize = size.sp, lineHeight = (size + 6).sp))
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.page),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                (if (paused) metrics else metrics.drop(1)).forEachIndexed { index, (label, value) ->
                    Reading(index + 1, label, value)
                }
            }
            if (expanded && editor == null) TextButton(onClick = editMetrics) {
                ActionLabel(R.drawable.ic_settings, R.string.recording_metrics)
            }
        }
    }, header = { RecordingPanelHeader(sport, state, size, resize, lock.takeIf { editor == null }) }, expanded = expanded) {
        PrimaryRecordingButton(
            label = if (paused) R.string.resume_recording else R.string.pause_recording,
            onClick = if (paused) onResume else onPause,
            enabled = !finishing && editor == null,
        )
        if (autoPaused) {
            TextButton(onClick = onPause, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.manual_pause))
            }
        } else if (paused && !finishing) {
            var confirming by rememberSaveable { mutableStateOf(false) }
            TextButton(onClick = { confirming = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.finish_recording))
            }
            if (confirming) FinishRecordingDialog(distance, elapsed, dismiss = { confirming = false }) {
                confirming = false
                onFinish()
            }
        }
    }
}

@Composable
private fun RecordingPanelHeader(sport: Sport, state: Int, size: RecordingPanelSize, resize: (RecordingPanelSize) -> Unit, lock: (() -> Unit)?) {
    val resizePanel by rememberUpdatedState(resize)
    Row(Modifier.fillMaxWidth().pointerInput(size) {
        var drag = 0f
        detectVerticalDragGestures(onDragStart = { drag = 0f }, onDragEnd = {
            if (drag < -24.dp.toPx()) resizePanel(size.step(expand = true))
            if (drag > 24.dp.toPx()) resizePanel(size.step(expand = false))
        }) { change, amount ->
            change.consume()
            drag += amount
        }
    }, verticalAlignment = Alignment.CenterVertically) {
        AnimatedContent(targetState = state, label = "recording status",
            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }) { currentState ->
            SportLabel(sport) {
                Text(stringResource(R.string.recording_status, stringResource(sport.label), stringResource(currentState)),
                    style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (lock != null) IconButton(onClick = lock) {
            Icon(painterResource(R.drawable.ic_touch_lock), stringResource(R.string.touch_lock))
        }
        if (size != RecordingPanelSize.COMPACT) IconButton(onClick = { resize(size.step(expand = false)) }) {
            Icon(painterResource(R.drawable.ic_chevron_right), stringResource(R.string.recording_panel_collapse),
                Modifier.rotate(90f))
        }
        if (size != RecordingPanelSize.EXPANDED) IconButton(onClick = { resize(size.step(expand = true)) }) {
            Icon(painterResource(R.drawable.ic_chevron_right), stringResource(R.string.recording_panel_expand),
                Modifier.rotate(-90f))
        }
    }
}

@Composable
private fun FinishRecordingDialog(distance: String, elapsed: String, dismiss: () -> Unit, finish: () -> Unit) {
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.recording_finish_title)) },
        text = { Text(stringResource(R.string.recording_finish_summary, distance, elapsed)) },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) } },
        confirmButton = { TextButton(onClick = finish) { Text(stringResource(R.string.finish_recording)) } },
    )
}

@Composable
internal fun RecordingWarning(warning: Int, dismiss: () -> Unit, openSettings: (Int) -> Unit) {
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

@ScreenPreview
@Composable
private fun StartRecordingPreview() = DesignPreview {
    AppLayout(AppTab.RECORD, false, { 1f }, {}) { insets ->
        RecordingMap(insets, { PreviewBackdrop() }, header = {
            DepartureHeader(RecordingGps.Searching, true, {}, {}, {})
        }, details = {
            RecordingSetup(null, Sport.CYCLING, RecordingMetric.restore(Sport.CYCLING, null), {}, {})
            AutoPauseOption(Sport.CYCLING, true) {}
            FavoriteSports(Sport.CYCLING, Sport.entries.toSet(), {}, true)
        }) {
            StartControls(Sport.CYCLING, {}, {}, true)
        }
    }
}

@ScreenPreview
@Composable
private fun RecordingPreview() = DesignPreview {
    AppLayout(AppTab.RECORD, true, { 1f }, {}) { insets ->
        CurrentWorkoutContent(insets, Sport.CYCLING, R.string.recording, false, false,
            "00:15:00", "5,40 km", sampleMetrics, RecordingPanelSize.STANDARD, {}, {}, {}, {}, {}) { PreviewBackdrop() }
    }
}

@ScreenPreview
@Composable
private fun ExpandedRecordingPreview() = DesignPreview {
    AppLayout(AppTab.RECORD, null, { 1f }, {}) { insets ->
        CurrentWorkoutContent(insets, Sport.CYCLING, R.string.recording, false, false,
            "00:15:00", "5,40 km", sampleMetrics + listOf(
                R.string.average_speed to "20,4 km/h", R.string.replay_height to "680 m",
                R.string.replay_elevation_gain to "160 m", R.string.recording_clock to "10:30"),
            RecordingPanelSize.EXPANDED, {}, {}, {}, {}, {}) { PreviewBackdrop() }
    }
}

@ScreenPreview
@Composable
private fun PausedRecordingPreview() = DesignPreview {
    AppLayout(AppTab.RECORD, null, { 1f }, {}) { insets ->
        CurrentWorkoutContent(insets, Sport.CYCLING, R.string.paused, false, true,
            "00:15:00", "5,40 km", sampleMetrics.drop(1), RecordingPanelSize.STANDARD, {}, {}, {}, {}, {}) { PreviewBackdrop() }
    }
}

private val sampleMetrics = listOf(R.string.current_speed to "21,6 km/h", R.string.distance to "5,40 km",
    R.string.active_time to "00:15:00")

@ComponentPreview
@Composable
private fun RecordingControlsPreview() = DesignPreview {
    Column {
        StartControls(Sport.CYCLING, {}, {}, true)
        RecordingGpsStatus(RecordingGps.Ready(5, 46.948, 7.447), {}, {})
        RecordingGpsStatus(RecordingGps.PermissionNeeded, {}, {})
        RecordingWarning(R.string.recording_error, {}, {})
    }
}

@ComponentPreview
@Composable
private fun FinishRecordingDialogPreview() = DesignPreview {
    FinishRecordingDialog("5,40 km", "00:15:00", {}, {})
}

@Composable
internal fun AutoPauseOption(sport: Sport, enabled: Boolean, change: (Boolean) -> Unit) {
    var showHelp by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).heightIn(min = 48.dp).toggleable(enabled, role = Role.Switch, onValueChange = change),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.small)) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.auto_pause), style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold)
                Text(stringResource(sport.label), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = enabled, onCheckedChange = null)
        }
        IconButton(onClick = { showHelp = true }) {
            Icon(painterResource(R.drawable.ic_info), stringResource(R.string.auto_pause_info))
        }
    }
    if (showHelp) AutoPauseHelp { showHelp = false }
}

@Composable
internal fun RecordingTouchLock(unlock: () -> Unit) {
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures {} },
        contentAlignment = Alignment.BottomCenter) {
        Surface(Modifier.navigationBarsPadding().padding(Spacing.page).widthIn(max = 500.dp).fillMaxWidth(),
            shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.primaryContainer) {
            Box(Modifier.heightIn(min = 72.dp).combinedClickable(
                role = Role.Button, onLongClickLabel = stringResource(R.string.touch_unlock),
                onLongClick = unlock, onClick = {},
            ).padding(Spacing.panel), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.touch_unlock))
            }
        }
    }
}

@ScreenPreview
@Composable
private fun LockedRecordingPreview() = DesignPreview {
    Box {
        PreviewBackdrop()
        RecordingTouchLock {}
    }
}
