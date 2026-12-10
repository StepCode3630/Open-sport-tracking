package org.ssmap

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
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
    onBack: () -> Unit,
    onOpenGpx: () -> Unit,
    onLocate: () -> Unit,
    onDownload: () -> Unit,
    onRetryMap: () -> Unit,
    onViewRegion: (OfflineRegion) -> Unit,
    onDeleteRegion: (OfflineRegion) -> Unit,
) {
    var showRegions by rememberSaveable { mutableStateOf(false) }
    TrackingTheme {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    TextButton(onClick = onBack) { Text(stringResource(R.string.route_map_back)) }
                    Text(stringResource(R.string.route_map_title), style = MaterialTheme.typography.titleLarge)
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
