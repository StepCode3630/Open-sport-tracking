package org.ssmap.design.screens.map

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import org.ssmap.design.components.PrimaryButton
import org.ssmap.design.theme.mapPreviewFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import org.ssmap.*
import org.ssmap.R
import org.ssmap.design.preview.*
import org.ssmap.design.theme.Spacing

internal typealias AreaImage = @Composable (OfflineArea) -> Unit

@Composable
internal fun AreaThumbnail(area: OfflineArea, bitmap: Bitmap?, loading: Boolean) {
    val ink = colorResource(R.color.prussian_blue)
    val gold = colorResource(R.color.sunflower_gold)
    val outdoor = AppearanceSettings.map.outdoor
    val frame = remember(area.bounds) { area.bounds.thumbnail()?.lines?.first() }
    val path = remember(area.lines) {
        Path().apply {
            for (line in area.lines) {
                moveTo(line[0], line[1])
                for (i in 2 until line.size step 2) lineTo(line[i], line[i + 1])
            }
        }
    }
    Box(Modifier.fillMaxWidth().aspectRatio(PREVIEW_WIDTH.toFloat() / PREVIEW_HEIGHT)
        .background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
        if (bitmap != null) Image(bitmap.asImageBitmap(), null, Modifier.matchParentSize(), colorFilter = mapPreviewFilter())
        Canvas(Modifier.matchParentSize()) {
            scale(size.width / PREVIEW_WIDTH, pivot = Offset.Zero) {
                if (frame != null) {
                    val origin = Offset(frame[0], frame[1])
                    val span = Size(frame[2] - frame[0], frame[3] - frame[1])
                    drawRect(ink, origin, span, style = Stroke(3f))
                    drawRect(gold, origin, span, style = Stroke(1.5f))
                }
                drawPath(path, ink, style = Stroke(if (outdoor) 9f else 6f))
                drawPath(path, gold, style = Stroke(if (outdoor) 5f else 3f))
            }
        }
        if (bitmap == null) {
            if (loading) CircularProgressIndicator(Modifier.size(22.dp))
            else if (area.lines.isEmpty()) Text(stringResource(R.string.area_no_image),
                style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun volume(bytes: Long) = stringResource(R.string.area_bytes, decimal(bytes / 1e6, 2))

@Composable
private fun dimensions(area: OfflineArea) = with(area.bounds) {
    val lat = center.latitude
    stringResource(R.string.area_size,
        decimal(routeDistance(lat, longitudeWest, lat, longitudeEast) / 1000, 2),
        decimal(routeDistance(latitudeNorth, longitudeWest, latitudeSouth, longitudeWest) / 1000, 2))
}

@Composable
internal fun AreaProgress(state: OfflineMapsState, image: AreaImage, show: (OfflineArea) -> Unit,
    dismiss: () -> Unit, cancel: () -> Unit) {
    val area = state.active ?: state.ready ?: return
    var expanded by remember(area.id) { mutableStateOf(true) }
    val progress = state.progress
    val label = when {
        state.ready != null -> stringResource(R.string.offline_map_ready)
        progress == null -> stringResource(R.string.offline_map_downloading)
        else -> stringResource(R.string.offline_map_progress, progress)
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.gap)) {
        if (expanded) Box(Modifier.width(104.dp)) { image(area) }
        Column(Modifier.weight(1f)) {
            Text(area.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(label, style = MaterialTheme.typography.bodySmall)
            if (state.downloading) {
                if (progress == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                else LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                if (expanded) Text(volume(area.bytes), style = MaterialTheme.typography.labelSmall)
            }
        }
        if (state.downloading) IconButton({ expanded = !expanded }) {
            Icon(painterResource(R.drawable.ic_chevron_right),
                stringResource(if (expanded) R.string.gpx_collapse else R.string.library_expand, area.name))
        }
    }
    if (state.ready != null) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton({ show(area); dismiss() }) { Text(stringResource(R.string.offline_map_view)) }
            TextButton(dismiss) { Text(stringResource(R.string.dismiss)) }
        }
    } else if (expanded) TextButton(cancel) { Text(stringResource(R.string.area_cancel)) }
}

@ComponentPreview
@Composable
private fun AreaProgressPreview() = DesignPreview {
    Column(Modifier.padding(Spacing.panel)) {
        AreaProgress(OfflineMapsState(ready = Samples.area), { Box(Modifier.aspectRatio(2f)) { PreviewBackdrop() } },
            {}, {}, {})
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AreaLibrary(state: OfflineMapsState, image: AreaImage, onDismiss: () -> Unit, onMap: () -> Unit,
    onNew: () -> Unit, show: (OfflineArea) -> Unit, refresh: (OfflineArea) -> Unit,
    rename: (OfflineArea, String) -> Unit, remove: (OfflineArea) -> Unit) {
    var editing by remember { mutableStateOf<OfflineArea?>(null) }
    var deleting by remember { mutableStateOf<OfflineArea?>(null) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LazyColumn(contentPadding = PaddingValues(Spacing.page), verticalArrangement = Arrangement.spacedBy(Spacing.panel)) {
            item {
                Text(stringResource(R.string.offline_maps_title), style = MaterialTheme.typography.headlineSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                    PrimaryButton(onNew, enabled = !state.downloading) { Text(stringResource(R.string.area_new)) }
                    OutlinedButton(onMap, enabled = state.areas.isNotEmpty() || state.downloading) {
                        Text(stringResource(R.string.tab_map))
                    }
                }
                if (state.areas.isEmpty()) Text(stringResource(R.string.offline_maps_empty))
                else {
                    Text(stringResource(R.string.area_total, volume(state.areas.sumOf { it.bytes })),
                        style = MaterialTheme.typography.titleSmall)
                    if (state.areas.size > 1) Text(stringResource(R.string.area_shared), style = MaterialTheme.typography.bodySmall)
                }
                if (state.downloading) Text(stringResource(R.string.offline_map_downloading) + " " + state.active?.name)
                if (state.message == R.string.offline_map_error) Text(stringResource(R.string.offline_map_error),
                    color = MaterialTheme.colorScheme.error)
            }
            items(state.areas, key = { it.id }) { area ->
                AreaCard(area, image, state.downloading, show = { show(area) }, refresh = { refresh(area) },
                    rename = { editing = area }, remove = { deleting = area })
            }
            item { TextButton(onDismiss) { Text(stringResource(R.string.dismiss)) } }
        }
    }
    editing?.let { area ->
        var name by remember(area) { mutableStateOf(area.name) }
        AlertDialog(onDismissRequest = { editing = null }, title = { Text(stringResource(R.string.area_rename)) },
            text = { AreaName(name) { name = it } },
            confirmButton = {
                TextButton({ rename(area, name); editing = null }, enabled = name.isNotBlank()) {
                    Text(stringResource(R.string.profile_save))
                }
            }, dismissButton = { TextButton({ editing = null }) { Text(stringResource(R.string.cancel)) } })
    }
    deleting?.let { area ->
        AlertDialog(onDismissRequest = { deleting = null }, title = { Text(stringResource(R.string.area_remove, area.name)) },
            confirmButton = {
                TextButton({ remove(area); deleting = null }) {
                    Text(stringResource(R.string.offline_map_delete), color = MaterialTheme.colorScheme.error)
                }
            }, dismissButton = { TextButton({ deleting = null }) { Text(stringResource(R.string.cancel)) } })
    }
}

@Composable
private fun AreaCard(area: OfflineArea, image: AreaImage, busy: Boolean, show: () -> Unit, refresh: () -> Unit,
    rename: () -> Unit, remove: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.clickable(onClickLabel = stringResource(R.string.offline_map_view), onClick = show)) {
            image(area)
            Row(Modifier.padding(start = Spacing.panel), verticalAlignment = Alignment.CenterVertically) {
                Text(area.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Box {
                    IconButton({ menu = true }) {
                        Icon(painterResource(R.drawable.ic_more), stringResource(R.string.area_actions, area.name))
                    }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem({ Text(stringResource(R.string.area_rename)) }, { menu = false; rename() }, enabled = !busy)
                        DropdownMenuItem({ Text(stringResource(R.string.area_refresh)) }, { menu = false; refresh() }, enabled = !busy)
                        DropdownMenuItem({ Text(stringResource(R.string.offline_map_delete)) }, { menu = false; remove() }, enabled = !busy)
                    }
                }
            }
            Column(Modifier.padding(horizontal = Spacing.panel).padding(bottom = Spacing.panel),
                verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
                Text(dimensions(area) + " · " + volume(area.bytes), style = MaterialTheme.typography.bodyMedium)
                area.distance?.let { Text(stringResource(R.string.area_gpx, distance(it)), style = MaterialTheme.typography.labelLarge) }
                if (area.date > 0) Text(stringResource(R.string.area_date, area.date), style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.library_attribution), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun AreaName(name: String, change: (String) -> Unit) {
    OutlinedTextField(name, { change(it.take(100)) }, Modifier.fillMaxWidth(), singleLine = true,
        label = { Text(stringResource(R.string.area_title)) })
}

@Composable
internal fun AreaForm(area: OfflineArea, areas: List<OfflineArea>, online: Boolean, cancel: () -> Unit,
    download: (OfflineArea) -> Unit, preview: (@Composable () -> Unit)? = null) {
    var name by remember { mutableStateOf<String?>(null) }
    val title = name ?: area.name
    val duplicate = remember(area.bounds, areas) { area.bounds.coveredBy(areas.map { it.bounds }) }
    val overlap = areas.any { it.bounds.intersect(area.bounds) != null }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(Spacing.panel),
        verticalArrangement = Arrangement.spacedBy(Spacing.gap)) {
        preview?.invoke()
        AreaName(title) { name = it }
        Text(dimensions(area), style = MaterialTheme.typography.titleMedium)
        val warning = when {
            !online -> R.string.offline_map_requires_network
            duplicate -> R.string.area_duplicate
            !area.fits -> if (area.distance != null) R.string.gpx_area_too_large else R.string.offline_map_zoom_in
            overlap -> R.string.area_overlap
            else -> R.string.area_limit
        }
        val enabled = online && !duplicate && area.fits
        Text(stringResource(warning), style = MaterialTheme.typography.bodySmall,
            color = if (enabled || duplicate) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error)
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(cancel) { Text(stringResource(R.string.cancel)) }
            PrimaryButton({ download(area.copy(name = title.trim())) }, enabled = enabled && title.isNotBlank()) {
                Text(stringResource(R.string.area_download))
            }
        }
    }
}

@Composable
internal fun RouteAreaDialog(area: OfflineArea, areas: List<OfflineArea>, online: Boolean, cancel: () -> Unit,
    download: (OfflineArea) -> Unit, image: AreaImage) {
    Dialog(onDismissRequest = cancel) {
        Surface(shape = MaterialTheme.shapes.large) {
            AreaForm(area, areas, online, cancel, download) {
                image(area)
                Text(stringResource(R.string.library_attribution), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@ScreenPreview
@Composable
private fun AreaCardPreview() = DesignPreview {
    Column(Modifier.padding(Spacing.page)) {
        AreaCard(Samples.area, { Box(Modifier.aspectRatio(2f)) { PreviewBackdrop() } }, false, {}, {}, {}, {})
        AreaForm(Samples.area, emptyList(), true, {}, {})
    }
}
