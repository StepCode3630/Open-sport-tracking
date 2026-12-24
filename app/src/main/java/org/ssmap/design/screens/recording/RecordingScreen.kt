package org.ssmap.design.screens.recording

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.ssmap.*
import org.ssmap.design.components.AppLayout
import org.ssmap.design.components.AppTab
import org.ssmap.design.components.Metric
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
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 4.dp,
        ) {
            Column(Modifier.padding(Spacing.panel), verticalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                if (details != null) {
                    Column(Modifier.fillMaxWidth().heightIn(max = availableHeight * 0.40f)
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
internal fun RecordingGpsStatus(gps: RecordingGps?, requestLocation: () -> Unit, openLocationSettings: () -> Unit) {
    if (gps == null) return
    val label = when (gps) {
        RecordingGps.Searching -> R.string.waiting_for_gps
        RecordingGps.PermissionNeeded -> R.string.recording_gps_permission
        RecordingGps.Disabled -> R.string.recording_gps_disabled
        is RecordingGps.Ready -> R.string.recording_gps_ready
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.small)) {
        Text(stringResource(label), Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.labelLarge)
        when (gps) {
            RecordingGps.PermissionNeeded -> TextButton(onClick = requestLocation) {
                Text(stringResource(R.string.recording_allow_location))
            }
            RecordingGps.Disabled -> TextButton(onClick = openLocationSettings) {
                Text(stringResource(R.string.settings))
            }
            is RecordingGps.Ready -> Text(stringResource(R.string.recording_gps_accuracy, gps.accuracyMeters),
                style = MaterialTheme.typography.bodyMedium)
            RecordingGps.Searching -> Unit
        }
    }
}

@Composable
internal fun StartControls(sport: Sport, onOpenPicker: () -> Unit, onStart: (Sport) -> Unit, enabled: Boolean) {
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
internal fun FavoriteSports(sport: Sport, favorites: Set<Sport>, onSelect: (Sport) -> Unit, enabled: Boolean) {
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
internal fun CurrentWorkoutContent(
    insets: PaddingValues, sport: Sport, state: Int, interrupted: Boolean, paused: Boolean,
    elapsed: String, distance: String, speed: String,
    onPause: () -> Unit, onResume: () -> Unit, onFinish: () -> Unit,
    warning: @Composable () -> Unit, finishing: Boolean = false, map: @Composable (Dp) -> Unit,
) {
    RecordingMap(insets, map, details = {
        warning()
        AnimatedContent(targetState = state, label = "recording status",
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) { currentState ->
            Text(stringResource(R.string.recording_status, stringResource(sport.label), stringResource(currentState)),
                style = MaterialTheme.typography.bodyMedium)
        }
        if (interrupted) Text(stringResource(R.string.recovery_message))
        if (!paused) Metric(R.string.current_speed, speed, valueStyle = MaterialTheme.typography.headlineLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.page),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Metric(R.string.distance, distance)
            Metric(R.string.active_time, elapsed)
        }
    }) {
        PrimaryRecordingButton(
            label = if (paused) R.string.resume_recording else R.string.pause_recording,
            onClick = if (paused) onResume else onPause,
            enabled = !finishing,
        )
        if (paused && !finishing) {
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
    AppLayout(AppTab.RECORD, null, { 1f }, {}) { insets ->
        RecordingMap(insets, { PreviewBackdrop() }, details = {
            FavoriteSports(Sport.CYCLING, Sport.entries.toSet(), {}, true)
        }) {
            RecordingGpsStatus(RecordingGps.Ready(5), {}, {})
            StartControls(Sport.CYCLING, {}, {}, true)
        }
    }
}

@ScreenPreview
@Composable
private fun RecordingPreview() = DesignPreview {
    AppLayout(AppTab.RECORD, true, { 1f }, {}) { insets ->
        CurrentWorkoutContent(insets, Sport.CYCLING, R.string.recording, false, false,
            "00:15:00", "5,40 km", "21,6 km/h", {}, {}, {}, {}) { PreviewBackdrop() }
    }
}

@ScreenPreview
@Composable
private fun PausedRecordingPreview() = DesignPreview {
    AppLayout(AppTab.RECORD, null, { 1f }, {}) { insets ->
        CurrentWorkoutContent(insets, Sport.CYCLING, R.string.paused, false, true,
            "00:15:00", "5,40 km", "—", {}, {}, {}, {}) { PreviewBackdrop() }
    }
}

@ComponentPreview
@Composable
private fun RecordingControlsPreview() = DesignPreview {
    Column {
        StartControls(Sport.CYCLING, {}, {}, true)
        RecordingGpsStatus(RecordingGps.PermissionNeeded, {}, {})
        RecordingWarning(R.string.recording_error, {}, {})
    }
}

@ComponentPreview
@Composable
private fun FinishRecordingDialogPreview() = DesignPreview {
    FinishRecordingDialog("5,40 km", "00:15:00", {}, {})
}
