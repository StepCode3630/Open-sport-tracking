package org.ssmap.design.screens.replay

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import org.ssmap.*
import org.ssmap.design.components.ActionLabel
import org.ssmap.design.components.MapIconButton
import org.ssmap.design.components.SportLabel
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.PreviewBackdrop
import org.ssmap.design.preview.Samples
import org.ssmap.design.preview.ScreenPreview
import org.ssmap.design.theme.Spacing

@Composable
internal fun ReplayStatus(loading: Boolean, back: () -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(Spacing.panel),
            verticalArrangement = Arrangement.spacedBy(Spacing.panel)) {
            TextButton(onClick = back) { Text(stringResource(R.string.replay_back)) }
            Text(stringResource(if (loading) R.string.replay_loading
                else R.string.replay_not_enough_points))
        }
    }
}

@Composable
internal fun ReplayControls(
    modifier: Modifier, sport: Sport?, replay: WorkoutReplay, finished: Boolean,
    panelLimit: Dp, panelHeight: Int, onHeader: (Int) -> Unit, onPanel: (Int) -> Unit,
    back: () -> Unit, options: () -> Unit, edit: () -> Unit, mapReady: Boolean, recenter: () -> Unit,
    camera: ReplayCamera, onCamera: (ReplayCamera) -> Unit,
    memory: WorkoutMemory?, highlight: ReplayHighlight?, details: @Composable () -> Unit,
    buttons: @Composable BoxScope.() -> Unit,
) {
    Box(modifier.padding(Spacing.panel)) {
        val edge = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        val iconEdge = Modifier.border(edge, CircleShape)
        Column(Modifier.align(Alignment.TopCenter).widthIn(max = 500.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(Spacing.gap)) {
            ReplayHeader(Modifier.fillMaxWidth(), sport, replay, finished, edge, iconEdge, onHeader, back, options, edit)
            Box {
                var choosing by remember { mutableStateOf(false) }
                MapIconButton(R.drawable.ic_layers, R.string.replay_camera, { choosing = true }, iconEdge)
                DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
                    ReplayCamera.entries.forEach { mode ->
                        DropdownMenuItem(
                            modifier = Modifier.semantics { selected = mode == camera },
                            text = { Text(stringResource(mode.label)) },
                            leadingIcon = { if (mode == camera) Icon(painterResource(R.drawable.ic_check), null) },
                            onClick = { choosing = false; onCamera(mode) },
                        )
                    }
                }
            }
        }
        val panelBottom = with(LocalDensity.current) { panelHeight.toDp() }
        MapIconButton(R.drawable.ic_locate, R.string.live_map_recenter, recenter,
            Modifier.align(Alignment.BottomEnd).padding(bottom = panelBottom + 8.dp).then(iconEdge), enabled = mapReady)
        if (memory != null) {
            Surface(Modifier.align(Alignment.Center).widthIn(max = 360.dp).padding(20.dp),
                shape = MaterialTheme.shapes.large, shadowElevation = 4.dp) {
                Column(Modifier.padding(Spacing.panel), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (memory.hasPhoto) MemoryPhoto(memory.id, Modifier.fillMaxWidth().heightIn(max = 160.dp))
                    if (memory.text.isNotBlank()) Text(memory.text, maxLines = 4,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
            }
        } else if (highlight != null) {
            Surface(Modifier.align(Alignment.BottomCenter)
                .padding(bottom = panelBottom + 64.dp),
                color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.large) {
                Text(stringResource(R.string.replay_summary, stringResource(highlight.label), highlightValue(highlight)),
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.labelLarge)
            }
        }
        ReplayPanel(Modifier.align(Alignment.BottomCenter), panelLimit, edge, onPanel, details, buttons)
    }
}

@Composable
internal fun BoxScope.ShareButton(compact: Boolean, enabled: Boolean, share: () -> Unit) {
    TextButton(onClick = share, enabled = enabled, modifier = Modifier.align(Alignment.CenterStart)) {
        if (compact) {
            Icon(painterResource(R.drawable.ic_share), stringResource(R.string.replay_share))
        } else ActionLabel(R.drawable.ic_share, R.string.replay_share)
    }
}

@Composable
internal fun BoxScope.ReplayPanelButtons(enabled: Boolean, collapsed: Boolean, toggle: () -> Unit, reset: () -> Unit) {
    Row(Modifier.align(Alignment.CenterStart)) {
        IconButton(onClick = reset, enabled = enabled) {
            Icon(painterResource(R.drawable.ic_replay_restart), stringResource(R.string.replay_reset))
        }
        IconButton(onClick = toggle) {
            Icon(painterResource(R.drawable.ic_chevron_right),
                stringResource(if (collapsed) R.string.replay_expand else R.string.replay_collapse),
                Modifier.rotate(if (collapsed) -90f else 90f))
        }
    }
}

@Composable
private fun ReplayHeader(modifier: Modifier, sport: Sport?, replay: WorkoutReplay, finished: Boolean,
    edge: BorderStroke, iconEdge: Modifier, onHeight: (Int) -> Unit, back: () -> Unit,
    options: () -> Unit, edit: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(modifier
        .onSizeChanged { onHeight(it.height) }, horizontalArrangement = Arrangement.spacedBy(Spacing.gap),
        verticalAlignment = Alignment.CenterVertically) {
        MapIconButton(R.drawable.ic_arrow_back, R.string.replay_back, back, iconEdge)
        Surface(modifier = Modifier.weight(1f), shape = MaterialTheme.shapes.large, border = edge, shadowElevation = 3.dp) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                SportLabel(sport) {
                    val title = if (finished) R.string.replay_finished else sport?.label ?: R.string.gpx_route
                    Text(stringResource(R.string.replay_summary, stringResource(title),
                        distance(replay.at(replay.durationMillis).distanceMeters)), style = MaterialTheme.typography.titleMedium)
                }
                Text(stringResource(if (replay.constantSpeed) R.string.replay_speed_constant else R.string.replay_speed_recorded),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
        Box {
            MapIconButton(R.drawable.ic_map_tools, R.string.replay_actions, { menu = true }, iconEdge)
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text(stringResource(R.string.replay_options)) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_settings), null) },
                    onClick = { menu = false; options() })
                if (sport != null) DropdownMenuItem(text = { Text(stringResource(R.string.video_edit)) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_video), null) },
                    onClick = { menu = false; edit() })
            }
        }
    }
}

@Composable
internal fun BoxScope.PlaybackButtons(
    playing: Boolean, finished: Boolean, atEnd: Boolean, mapReady: Boolean, pace: ReplayPace,
    playbackTimes: Map<ReplayPace, Long>, memories: Int, select: (ReplayPace) -> Unit, toggle: () -> Unit,
) {
    FilledIconButton(
        onClick = toggle,
        enabled = mapReady,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        modifier = Modifier.size(56.dp),
    ) {
        val icon = when {
            finished -> R.drawable.ic_replay_restart
            playing -> R.drawable.ic_replay_pause
            else -> R.drawable.ic_replay_play
        }
        val label = when {
            playing -> R.string.replay_pause
            atEnd -> R.string.replay_restart
            else -> R.string.replay_play
        }
        Icon(painterResource(icon), stringResource(label), Modifier.size(28.dp))
    }
    Box(Modifier.align(Alignment.CenterEnd).fillMaxWidth(0.36f), contentAlignment = Alignment.CenterEnd) {
        PaceButton(pace, playbackTimes, memories, select)
    }
}

@Composable
private fun PaceButton(pace: ReplayPace, times: Map<ReplayPace, Long>, memories: Int, select: (ReplayPace) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Box(Modifier.widthIn(min = 56.dp).heightIn(min = 48.dp).clip(MaterialTheme.shapes.medium)
            .combinedClickable(
                role = Role.Button,
                onClickLabel = stringResource(R.string.replay_next_pace),
                onLongClickLabel = stringResource(R.string.replay_choose_pace),
                onLongClick = { expanded = true },
                onClick = { select(pace.next()) },
            ), contentAlignment = Alignment.Center) {
            Text(stringResource(pace.label), style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.primary)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            val seconds = java.text.NumberFormat.getNumberInstance(java.util.Locale.FRENCH)
            ReplayPace.entries.forEach { option ->
                val millis = times.getValue(option) + memories * 3000L
                val estimate = if (millis >= 60000) duration(millis)
                    else stringResource(R.string.replay_estimate_seconds, seconds.format(millis / 1000.0))
                DropdownMenuItem(
                    modifier = Modifier.semantics { selected = option == pace },
                    text = { Text(stringResource(option.label)) },
                    leadingIcon = { if (option == pace) Icon(painterResource(R.drawable.ic_check), null) },
                    trailingIcon = { Text(estimate) },
                    onClick = { select(option); expanded = false },
                )
            }
        }
    }
}

@Composable
private fun ReplayPanel(modifier: Modifier, panelLimit: Dp, edge: BorderStroke,
    onHeight: (Int) -> Unit, details: @Composable () -> Unit,
    buttons: @Composable BoxScope.() -> Unit) {
    Surface(modifier = modifier.widthIn(max = 500.dp).fillMaxWidth()
        .onSizeChanged { onHeight(it.height) }, shape = MaterialTheme.shapes.extraLarge, border = edge, shadowElevation = 4.dp) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Column(Modifier.heightIn(max = (panelLimit - 56.dp).coerceAtLeast(64.dp)).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                details()
            }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                buttons()
            }
        }
    }
}

@ScreenPreview
@Composable
private fun ReplayPlayerPreview() = DesignPreview {
    val replay = Samples.replay
    val time = 300000L
    BoxWithConstraints(Modifier.fillMaxSize()) {
        PreviewBackdrop("Survol 3D")
        var height by remember { mutableIntStateOf(0) }
        ReplayControls(Modifier.matchParentSize(), Sport.CYCLING, replay, false, maxHeight * 0.45f,
            height, {}, { height = it }, {}, {}, {}, true, {}, ReplayCamera.CINEMATIC, {}, null, null, details = {
            ReplayMetrics(replay, replay.at(time), time, Samples.metrics, false) {}
            ReplayTimeline(replay, time, replay.at(time), ReplayMetric.ALTITUDE, false,
                remember { MutableInteractionSource() }) {}
        }) {
            ReplayPanelButtons(true, false, {}) {}
            PlaybackButtons(false, false, false, true, ReplayPace.AUTO,
                ReplayPace.entries.associateWith { 30000L }, 0, {}) {}
        }
    }
}
