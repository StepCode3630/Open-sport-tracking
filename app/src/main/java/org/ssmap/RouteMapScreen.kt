package org.ssmap

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.maplibre.android.maps.MapView
import org.maplibre.android.offline.OfflineRegion

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RouteMapScreen(
    mapView: MapView,
    insets: PaddingValues,
    mapReady: Boolean,
    routeLoaded: Boolean,
    readingRoute: Boolean,
    message: Int?,
    mapError: Boolean,
    gpsSignalFound: Boolean?,
    downloads: OfflineMapsState,
    onOpenGpx: () -> Unit,
    onLocate: () -> Unit,
    onDownload: () -> Unit,
    onRetryMap: () -> Unit,
    onViewRegion: (OfflineRegion) -> Unit,
    onDeleteRegion: (OfflineRegion) -> Unit,
    onVisitPlace: (MapPlace) -> Unit,
) {
    var showRegions by rememberSaveable { mutableStateOf(false) }
    var showSearch by rememberSaveable { mutableStateOf(false) }
    var visitedPlace by rememberSaveable { mutableStateOf<String?>(null) }
    var showTools by rememberSaveable { mutableStateOf(false) }
    var toolbarHeight by remember { mutableIntStateOf(0) }
    var signalHeight by remember { mutableIntStateOf(0) }
    val toolbarOffset = with(LocalDensity.current) { toolbarHeight.toDp() } + 16.dp
    val signalOffset = if (gpsSignalFound == null) 0.dp else with(LocalDensity.current) { signalHeight.toDp() } + 12.dp
    FrameMapViewport(mapView, insets, topControls = toolbarOffset, bottomControls = 8.dp + signalOffset)
    Box(Modifier.fillMaxSize()) {
        AndroidView(factory = { mapView }, modifier = Modifier.matchParentSize())
        Box(Modifier.matchParentSize().padding(insets).padding(12.dp)) {
            Column(Modifier.align(Alignment.TopCenter).widthIn(max = 500.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.onSizeChanged { toolbarHeight = it.height }, horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = { showSearch = true }, modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.onSurface),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 3.dp)) {
                        Icon(painterResource(R.drawable.ic_map_search), null, Modifier.size(22.dp))
                        Text(visitedPlace ?: stringResource(R.string.search_place), modifier = Modifier.weight(1f).padding(start = 12.dp),
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Box {
                        MapIconButton(R.drawable.ic_map_tools, R.string.map_tools, { showTools = true })
                        DropdownMenu(expanded = showTools, onDismissRequest = { showTools = false }) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.gpx_open)) },
                                onClick = { showTools = false; onOpenGpx() }, enabled = !readingRoute)
                            DropdownMenuItem(text = { Text(stringResource(R.string.offline_map_download)) },
                                onClick = { showTools = false; onDownload() }, enabled = mapReady && !downloads.downloading)
                            DropdownMenuItem(text = { Text(stringResource(R.string.offline_maps_title)) },
                                onClick = { showTools = false; showRegions = true })
                        }
                    }
                }
                val status = message ?: downloads.message ?: R.string.gpx_loaded.takeIf { routeLoaded }
                if (mapError || status != null || downloads.downloading) {
                    Surface(shape = MaterialTheme.shapes.medium, shadowElevation = 2.dp) {
                        Column(Modifier.heightIn(max = 144.dp).verticalScroll(rememberScrollState()).padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (mapError) {
                                Text(stringResource(R.string.offline_map_unavailable), style = MaterialTheme.typography.bodySmall)
                                TextButton(onClick = onRetryMap, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Text(stringResource(R.string.offline_map_retry))
                                }
                            }
                            if (status != null) {
                                Text(stringResource(status), style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                            }
                            if (downloads.downloading) {
                                val progress = downloads.progress
                                Text(if (progress == null) stringResource(R.string.offline_map_downloading)
                                    else stringResource(R.string.offline_map_progress, progress), style = MaterialTheme.typography.bodySmall)
                                if (progress == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                                else LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
            }
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MapIconButton(R.drawable.ic_locate, R.string.route_map_locate, onLocate, Modifier.align(Alignment.End))
                if (gpsSignalFound != null) {
                    GpsSignalBanner(gpsSignalFound,
                        Modifier.align(Alignment.CenterHorizontally).widthIn(max = 500.dp).onSizeChanged { signalHeight = it.height })
                }
            }
        }
    }

    if (showSearch) {
        PlaceSearchDialog(onDismiss = { showSearch = false }, onSelect = {
            visitedPlace = it.label
            onVisitPlace(it)
            showSearch = false
        })
    }
    if (showRegions) {
        AlertDialog(
            onDismissRequest = { showRegions = false },
            title = { Text(stringResource(R.string.offline_maps_title)) },
            text = {
                if (downloads.regions.isEmpty()) {
                    Text(stringResource(R.string.offline_maps_empty))
                } else {
                    LazyColumn(Modifier.heightIn(max = 320.dp)) {
                        items(downloads.regions, key = { it.id }) { region ->
                            Text(stringResource(R.string.offline_map_name, region.id))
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
