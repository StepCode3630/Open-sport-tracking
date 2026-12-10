package org.ssmap

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.maplibre.android.maps.MapView
import org.maplibre.android.offline.OfflineRegion

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RouteMapScreen(
    mapView: MapView,
    mapReady: Boolean,
    routeLoaded: Boolean,
    readingRoute: Boolean,
    message: Int?,
    mapError: Boolean,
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
    TrackingTheme {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                OutlinedButton(onClick = { showSearch = true }, modifier = Modifier.fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp).heightIn(min = 48.dp)) {
                    Text(visitedPlace ?: stringResource(R.string.search_place), maxLines = 2)
                }
                AndroidView(factory = { mapView }, modifier = Modifier.fillMaxWidth().weight(1f))
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (mapError) {
                        Text(stringResource(R.string.offline_map_unavailable))
                        TextButton(onClick = onRetryMap) { Text(stringResource(R.string.offline_map_retry)) }
                    }
                    val status = message ?: downloads.message
                    if (status != null) {
                        Text(stringResource(status), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    } else if (routeLoaded) {
                        Text(stringResource(R.string.gpx_loaded), style = MaterialTheme.typography.bodyMedium)
                    }
                    if (downloads.downloading) {
                        val progress = downloads.progress
                        Text(
                            if (progress == null) stringResource(R.string.offline_map_downloading)
                            else stringResource(R.string.offline_map_progress, progress),
                        )
                        if (progress == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                        else LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onOpenGpx, enabled = !readingRoute) { Text(stringResource(R.string.gpx_open)) }
                        OutlinedButton(onClick = onLocate) { Text(stringResource(R.string.route_map_locate)) }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onDownload, enabled = mapReady && !downloads.downloading) {
                            Text(stringResource(R.string.offline_map_download))
                        }
                        TextButton(onClick = { showRegions = true }) { Text(stringResource(R.string.offline_maps_title)) }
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
}
