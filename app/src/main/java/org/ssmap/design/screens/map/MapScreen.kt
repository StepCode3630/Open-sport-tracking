package org.ssmap.design.screens.map

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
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

@Composable
internal fun RouteMapScreen(
    background: @Composable androidx.compose.foundation.layout.BoxScope.(Dp, Dp) -> Unit,
    compass: @Composable (Modifier) -> Unit,
    insets: PaddingValues,
    mapReady: Boolean,
    zoomState: State<MapZoom?>,
    showZoom: Boolean,
    showScale: Boolean,
    onShowZoom: (Boolean) -> Unit,
    onShowScale: (Boolean) -> Unit,
    onZoom: (Double) -> Unit,
    canFrameGpx: Boolean,
    onFrameGpx: () -> Unit,
    gpxAvailable: Boolean,
    gpxExpanded: Boolean,
    onShowGpx: () -> Unit,
    onCollapseGpx: () -> Unit,
    onRemoveGpx: () -> Unit,
    snackbar: SnackbarHostState,
    gpxProgress: Double?,
    reversed: Boolean,
    onReverse: () -> Unit,
    onInspect: (ReplayFrame?) -> Unit,
    onDownloadGpx: () -> Unit,
    onPreview: () -> Unit,
    readingRoute: Boolean,
    message: Int?,
    mapError: Boolean,
    downloads: OfflineMapsState,
    covered: Boolean?,
    overlay: Boolean,
    progressCard: @Composable () -> Unit,
    onOpenGpx: () -> Unit,
    onMemories: () -> Unit,
    memoryCard: @Composable (IntRect) -> Unit,
    preset: MapPreset,
    onSelectPreset: (MapPreset) -> Unit,
    focus: MapFocus,
    searching: Boolean,
    onLocate: () -> Unit,
    onDownload: () -> Unit,
    onRetryMap: () -> Unit,
    onLibrary: () -> Unit,
    planner: ItineraryPanelState,
    frameRequest: Int,
    onFrameItinerary: (IntArray) -> Unit,
    onVisitPlace: (MapPlace) -> Unit,
) {
    val downloading = downloads.downloading
    var showTools by rememberSaveable { mutableStateOf(false) }
    var showStyles by rememberSaveable { mutableStateOf(false) }
    var screen by remember { mutableStateOf(IntSize.Zero) }
    var topHeight by remember { mutableIntStateOf(0) }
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
    var framed by remember(mapReady, panelVisible) { mutableIntStateOf(-1) }
    LaunchedEffect(mapReady, frameRequest, panelHeight, toolbarHeight, insets, panelVisible) {
        if (mapReady && panelVisible && panelHeight > 0 && planner.preview != null && !planner.following) {
            if (planner.gpx != null && framed == frameRequest) return@LaunchedEffect
            withFrameNanos { }
            framed = frameRequest
            // Leave room for the two GPX flags, right-hand controls and map attribution.
            val available = (with(density) { screen.height.toDp() } - insets.calculateTopPadding() -
                insets.calculateBottomPadding() - toolbarOffset - panelOffset).coerceAtLeast(0.dp)
            val roomy = planner.gpx != null && available >= 260.dp
            val topMargin = if (roomy) 48.dp else minOf(24.dp, available * 0.15f)
            val rightMargin = if (planner.gpx != null) 72.dp else 24.dp
            val bottomMargin = when {
                roomy -> 112.dp
                showScale && planner.gpx != null -> minOf(84.dp, available * 0.52f)
                else -> minOf(64.dp, available * 0.3f)
            }
            onFrameItinerary(with(density) {
                intArrayOf(
                    (insets.calculateLeftPadding(direction) + 24.dp).roundToPx(),
                    (insets.calculateTopPadding() + toolbarOffset + topMargin).roundToPx(),
                    (insets.calculateRightPadding(direction) + rightMargin).roundToPx(),
                    (insets.calculateBottomPadding() + panelOffset + bottomMargin).roundToPx(),
                )
            })
        }
    }
    Box(Modifier.fillMaxSize().onSizeChanged { screen = it }) {
        background(toolbarOffset, panelOffset + 8.dp)
        if (overlay) {
            Box(Modifier.matchParentSize().padding(insets).padding(top = 84.dp)) { compass(compassPosition()) }
            return@Box
        }
        val zoom = zoomState.value
        val freeHeight = with(density) { screen.height.toDp() - topHeight.toDp() } -
            insets.calculateTopPadding() - insets.calculateBottomPadding() - panelOffset
        val compactZoom = freeHeight < (if (canFrameGpx) 420.dp else 320.dp)
        val zoomVisible = showZoom && zoom != null && toolbarHeight > 0
        val scaleVisible = showScale && zoom != null && freeHeight >= 110.dp
        val bottomClearance = if (scaleVisible) 84.dp else 48.dp
        if (planner.picker == null && topHeight > 0 && (!panelVisible || panelHeight > 0)) {
            memoryCard(with(density) {
                IntRect(
                    (insets.calculateLeftPadding(direction) + Spacing.panel).roundToPx(),
                    (insets.calculateTopPadding() + Spacing.panel + Spacing.gap).roundToPx() + topHeight,
                    screen.width - (insets.calculateRightPadding(direction) + Spacing.panel).roundToPx(),
                    screen.height - (insets.calculateBottomPadding() + panelOffset + bottomClearance).roundToPx(),
                )
            })
        }
        val viewport = Modifier.matchParentSize().padding(insets).consumeWindowInsets(insets).imePadding()
        Box(viewport.padding(bottom = panelOffset)) {
            if (freeHeight < 206.dp) {
                compass(Modifier.align(Alignment.BottomEnd).padding(end = 68.dp, bottom = 20.dp))
            } else {
                val reserved = when {
                    !zoomVisible -> 0.dp
                    compactZoom -> 124.dp
                    canFrameGpx -> 260.dp
                    else -> 204.dp
                }
                val available = freeHeight + with(density) { topHeight.toDp() }
                val lift = (reserved + 28.dp - available / 2).coerceAtLeast(0.dp)
                Box(Modifier.matchParentSize().padding(bottom = lift * 2)) { compass(compassPosition()) }
            }
            if (scaleVisible) {
                MapScale(zoom.metresPerDp, Modifier.align(Alignment.BottomStart).padding(start = Spacing.panel, bottom = 44.dp))
            }
        }
        BoxWithConstraints(viewport.padding(Spacing.panel)) {
            val panelMaxHeight = maxHeight * 0.56f
            if (zoomVisible) {
                if (compactZoom) {
                    ZoomControls(zoom, true, Modifier.align(Alignment.TopCenter).widthIn(max = (maxWidth - 112.dp).coerceAtLeast(0.dp)), onZoom)
                } else {
                    Box(Modifier.align(Alignment.BottomCenter).widthIn(max = 500.dp).fillMaxWidth()
                        .padding(bottom = panelOffset + if (canFrameGpx) 120.dp else 64.dp),
                        contentAlignment = Alignment.BottomEnd) {
                        ZoomControls(zoom, false, Modifier, onZoom)
                    }
                }
            }
            Column(Modifier.align(Alignment.TopCenter).widthIn(max = 500.dp).fillMaxWidth().onSizeChanged { topHeight = it.height },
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
                            DropdownMenuItem(text = { Text(stringResource(R.string.map_zoom_controls)) },
                                modifier = Modifier.semantics { toggleableState = ToggleableState(showZoom) },
                                trailingIcon = { Checkbox(showZoom, onCheckedChange = null) },
                                onClick = { onShowZoom(!showZoom) })
                            DropdownMenuItem(text = { Text(stringResource(R.string.map_scale)) },
                                modifier = Modifier.semantics { toggleableState = ToggleableState(showScale) },
                                trailingIcon = { Checkbox(showScale, onCheckedChange = null) },
                                onClick = { onShowScale(!showScale) })
                            DropdownMenuItem(text = { Text(stringResource(R.string.gpx_open)) },
                                onClick = { showTools = false; onOpenGpx() }, enabled = !readingRoute)
                            if (gpxAvailable) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.gpx_details)) },
                                    onClick = { showTools = false; onShowGpx() }, enabled = !readingRoute)
                            }
                            DropdownMenuItem(text = { Text(stringResource(R.string.offline_map_download)) },
                                onClick = { showTools = false; onDownload() }, enabled = mapReady && !downloading)
                            DropdownMenuItem(text = { Text(stringResource(R.string.offline_maps_title)) },
                                onClick = { showTools = false; onLibrary() })
                            DropdownMenuItem(text = { Text(stringResource(R.string.map_memories)) },
                                onClick = { showTools = false; onMemories() })
                        }
                    }
                }
                if (mapError || message != null || downloading || downloads.ready != null) {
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
                            progressCard()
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
                    if (planner.gpx != null) {
                        GpxPanel(planner, modifier, gpxExpanded, onShowGpx, onCollapseGpx, onRemoveGpx,
                            readingRoute, reversed, onReverse, gpxProgress, onInspect, downloading, onDownloadGpx, onPreview, covered)
                    } else {
                        ItineraryPanel(planner, modifier)
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(insets))
    }

    if (showStyles) {
        MapStyleSheet(preset, onSelectPreset, onDismiss = { showStyles = false })
    }
}

@ScreenPreview
@Composable
private fun RouteMapScreenPreview() = DesignPreview {
    RouteMapScreen(background = { _, _ -> PreviewBackdrop() },
        compass = { CompassButton(0f, false, it) {} }, insets = PaddingValues(0.dp), mapReady = true,
        zoomState = remember { mutableStateOf(MapZoom(15.5, 0.0, 22.0, 1.1)) }, showZoom = true, showScale = true,
        onShowZoom = {}, onShowScale = {}, onZoom = {},
        snackbar = remember { SnackbarHostState() }, gpxProgress = null, reversed = false,
        onReverse = {}, onInspect = {}, onDownloadGpx = {}, onPreview = {},
        canFrameGpx = false, onFrameGpx = {}, gpxAvailable = false, gpxExpanded = false,
        onShowGpx = {}, onCollapseGpx = {}, onRemoveGpx = {}, readingRoute = false,
        message = null, mapError = false, downloads = OfflineMapsState(), covered = null, overlay = false, progressCard = {}, onOpenGpx = {},
        onMemories = {}, memoryCard = {}, preset = MapPreset.entries.first(), onSelectPreset = {}, focus = MapFocus.FREE,
        searching = false, onLocate = {}, onDownload = {}, onRetryMap = {}, onLibrary = {}, planner = sampleItinerary(), frameRequest = 0, onFrameItinerary = {}, onVisitPlace = {})
}
