package org.ssmap.design.screens.map

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.ssmap.*
import org.ssmap.design.components.CompassButton
import org.ssmap.design.components.compassPosition
import org.ssmap.design.components.MapIconButton
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.PreviewBackdrop
import org.ssmap.design.preview.ScreenPreview
import org.ssmap.design.theme.Spacing

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RouteMapScreen(
    background: @Composable androidx.compose.foundation.layout.BoxScope.(Dp, Dp) -> Unit,
    compass: @Composable (Modifier) -> Unit,
    insets: PaddingValues,
    mapReady: Boolean,
    canFrameGpx: Boolean,
    onFrameGpx: () -> Unit,
    gpxAvailable: Boolean,
    gpxExpanded: Boolean,
    onShowGpx: () -> Unit,
    onCollapseGpx: () -> Unit,
    onRemoveGpx: () -> Unit,
    readingRoute: Boolean,
    message: Int?,
    mapError: Boolean,
    regionIds: List<Long>, downloading: Boolean, downloadProgress: Int?,
    onOpenGpx: () -> Unit,
    onMemories: () -> Unit,
    preset: MapPreset,
    onSelectPreset: (MapPreset) -> Unit,
    focus: MapFocus,
    searching: Boolean,
    onLocate: () -> Unit,
    onDownload: () -> Unit,
    onRetryMap: () -> Unit,
    onViewRegion: (Long) -> Unit,
    onDeleteRegion: (Long) -> Unit,
    planner: ItineraryPanelState,
    frameRequest: Int,
    onFrameItinerary: (IntArray) -> Unit,
    onVisitPlace: (MapPlace) -> Unit,
) {
    var showRegions by rememberSaveable { mutableStateOf(false) }
    var showTools by rememberSaveable { mutableStateOf(false) }
    var showStyles by rememberSaveable { mutableStateOf(false) }
    var toolbarHeight by remember { mutableIntStateOf(0) }
    var panelHeight by remember { mutableIntStateOf(0) }
    val endpointSearch = planner.picker?.second == EndpointPicker.SEARCH
    val panelVisible = planner.isOpen && !endpointSearch
    val toolbarOffset = with(LocalDensity.current) { toolbarHeight.toDp() } + 16.dp
    val panelOffset = with(LocalDensity.current) { if (panelVisible) panelHeight.toDp() else 0.dp }
    BackHandler(enabled = panelVisible && (planner.gpx == null || gpxExpanded)) {
        when {
            planner.picker != null -> planner.cancelPicking()
            planner.gpx != null -> onCollapseGpx()
            else -> planner.close()
        }
    }
    val direction = LocalLayoutDirection.current
    val density = LocalDensity.current
    LaunchedEffect(mapReady, frameRequest, panelHeight, toolbarHeight, insets, panelVisible) {
        if (mapReady && panelVisible && panelHeight > 0 && planner.preview != null && !planner.following) {
            withFrameNanos { }
            onFrameItinerary(with(density) {
                intArrayOf(
                    (insets.calculateLeftPadding(direction) + 24.dp).roundToPx(),
                    (insets.calculateTopPadding() + toolbarOffset + 24.dp).roundToPx(),
                    (insets.calculateRightPadding(direction) + 24.dp).roundToPx(),
                    (insets.calculateBottomPadding() + panelOffset + 64.dp).roundToPx(),
                )
            })
        }
    }
    Box(Modifier.fillMaxSize()) {
        background(toolbarOffset, panelOffset + 8.dp)
        val viewport = Modifier.matchParentSize().padding(insets).consumeWindowInsets(insets).imePadding()
        Box(viewport.padding(bottom = panelOffset)) {
            compass(compassPosition())
        }
        BoxWithConstraints(viewport.padding(Spacing.panel)) {
            val panelMaxHeight = maxHeight * 0.56f
            Column(Modifier.align(Alignment.TopCenter).widthIn(max = 500.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                PlaceSearchBar(
                    onSelect = onVisitPlace, onToolbarHeight = { toolbarHeight = it }, openForEndpoint = endpointSearch,
                    onDismiss = { if (endpointSearch) planner.cancelPicking() },
                ) {
                    Box {
                        MapIconButton(R.drawable.ic_map_tools, R.string.map_tools, { showTools = true }, floating = true)
                        DropdownMenu(expanded = showTools, onDismissRequest = { showTools = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.map_style_current, stringResource(preset.label))) },
                                onClick = { showTools = false; showStyles = true },
                            )
                            DropdownMenuItem(text = { Text(stringResource(R.string.gpx_open)) },
                                onClick = { showTools = false; onOpenGpx() }, enabled = !readingRoute)
                            if (gpxAvailable) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.gpx_details)) },
                                    onClick = { showTools = false; onShowGpx() }, enabled = !readingRoute)
                            }
                            DropdownMenuItem(text = { Text(stringResource(R.string.offline_map_download)) },
                                onClick = { showTools = false; onDownload() }, enabled = mapReady && !downloading)
                            DropdownMenuItem(text = { Text(stringResource(R.string.offline_maps_title)) },
                                onClick = { showTools = false; showRegions = true })
                            DropdownMenuItem(text = { Text(stringResource(R.string.map_memories)) },
                                onClick = { showTools = false; onMemories() })
                        }
                    }
                }
                if (mapError || message != null || downloading) {
                    Surface(shape = MaterialTheme.shapes.medium, shadowElevation = 2.dp) {
                        Column(Modifier.heightIn(max = 144.dp).verticalScroll(rememberScrollState()).padding(Spacing.panel),
                            verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
                            if (mapError) {
                                Text(stringResource(R.string.offline_map_unavailable), style = MaterialTheme.typography.bodySmall)
                                TextButton(onClick = onRetryMap, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Text(stringResource(R.string.offline_map_retry))
                                }
                            }
                            if (message != null) {
                                Text(stringResource(message), style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                            }
                            if (downloading) {
                                val progress = downloadProgress
                                Text(if (progress == null) stringResource(R.string.offline_map_downloading)
                                    else stringResource(R.string.offline_map_progress, progress), style = MaterialTheme.typography.bodySmall)
                                if (progress == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                                else LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
            }
            Column(
                Modifier.align(Alignment.BottomCenter).widthIn(max = 500.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(Spacing.gap),
            ) {
                if (canFrameGpx) {
                    MapIconButton(R.drawable.ic_fit_route, R.string.gpx_frame, onFrameGpx, floating = true)
                }
                MapIconButton(R.drawable.ic_locate, focus.action, onLocate, floating = true,
                    focus = focus, searching = searching)
                if (panelVisible) {
                    val modifier = Modifier.fillMaxWidth().heightIn(max = panelMaxHeight)
                        .onSizeChanged { panelHeight = it.height }
                    if (planner.gpx != null && !gpxExpanded) {
                        Surface(onClick = onShowGpx, modifier = modifier, shape = MaterialTheme.shapes.large,
                            shadowElevation = 4.dp) {
                            Text(stringResource(R.string.gpx_details), Modifier.padding(Spacing.page))
                        }
                    } else {
                        ItineraryPanel(planner, modifier, onCollapseGpx, onRemoveGpx, readingRoute)
                    }
                }
            }
        }
    }

    if (showStyles) {
        AlertDialog(
            onDismissRequest = { showStyles = false },
            title = { Text(stringResource(R.string.map_style)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                    for (option in MapPreset.entries) {
                        val selected = option == preset
                        ListItem(
                            headlineContent = { Text(stringResource(option.label)) },
                            supportingContent = { Text(stringResource(option.description)) },
                            leadingContent = { RadioButton(selected = selected, onClick = null) },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.selectable(selected = selected, role = Role.RadioButton) {
                                onSelectPreset(option)
                                showStyles = false
                            },
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showStyles = false }) { Text(stringResource(R.string.dismiss)) }
            },
        )
    }
    if (showRegions) {
        AlertDialog(
            onDismissRequest = { showRegions = false },
            title = { Text(stringResource(R.string.offline_maps_title)) },
            text = {
                if (regionIds.isEmpty()) {
                    Text(stringResource(R.string.offline_maps_empty))
                } else {
                    LazyColumn(Modifier.heightIn(max = 320.dp)) {
                        items(regionIds, key = { it }) { region ->
                            Text(stringResource(R.string.offline_map_name, region))
                            FlowRow {
                                TextButton(onClick = { onViewRegion(region); showRegions = false }) {
                                    Text(stringResource(R.string.offline_map_view))
                                }
                                TextButton(onClick = { onDeleteRegion(region) }) {
                                    Text(stringResource(R.string.offline_map_delete))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showRegions = false }) { Text(stringResource(R.string.dismiss)) }
            },
        )
    }
}

@ScreenPreview
@Composable
private fun RouteMapScreenPreview() = DesignPreview {
    RouteMapScreen(background = { _, _ -> PreviewBackdrop() },
        compass = { CompassButton(0f, false, it) {} }, insets = PaddingValues(0.dp), mapReady = true,
        canFrameGpx = false, onFrameGpx = {}, gpxAvailable = false, gpxExpanded = false,
        onShowGpx = {}, onCollapseGpx = {}, onRemoveGpx = {}, readingRoute = false,
        message = null, mapError = false, regionIds = emptyList(), downloading = false, downloadProgress = null, onOpenGpx = {},
        onMemories = {}, preset = MapPreset.entries.first(), onSelectPreset = {}, focus = MapFocus.FREE,
        searching = false, onLocate = {}, onDownload = {}, onRetryMap = {}, onViewRegion = {},
        onDeleteRegion = {}, planner = sampleItinerary(), frameRequest = 0, onFrameItinerary = {}, onVisitPlace = {})
}
