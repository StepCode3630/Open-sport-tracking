package org.ssmap.design.screens.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.ssmap.*
import org.ssmap.design.preview.ComponentPreview
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.screens.replay.profilePaths
import org.ssmap.design.theme.Spacing

internal class ItineraryPanelState(
    val preview: SavedItinerary?, val gpx: PreparedGpx?, val draft: ItineraryDraft?, val selected: MapPlace?,
    val picker: Pair<ItineraryEnd, EndpointPicker>?, val loading: Boolean, val saving: Boolean,
    val following: Boolean, val message: Int?, val isOpen: Boolean, val straightDistance: Double?,
    val cancelPicking: () -> Unit, val close: () -> Unit, val follow: () -> Unit, val stopFollowing: () -> Unit,
    val save: () -> Unit, val edit: () -> Unit, val swap: () -> Unit, val calculate: () -> Unit,
    val start: () -> Unit, val selectProfile: (ItineraryProfile) -> Unit,
    val changeEndpoint: (ItineraryEnd, MapPlace?) -> Unit, val pick: (ItineraryEnd, EndpointPicker) -> Unit,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ItineraryPanel(
    state: ItineraryPanelState,
    modifier: Modifier,
    onCollapseGpx: () -> Unit,
    onRemoveGpx: () -> Unit,
    readingGpx: Boolean,
) {
    val preview = state.preview
    val gpx = state.gpx
    val draft = state.draft
    val place = state.selected
    val choosingOnMap = state.picker?.second == EndpointPicker.MAP
    Surface(modifier, color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.large,
        shadowElevation = 4.dp) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when {
                        choosingOnMap -> stringResource(R.string.itinerary_tap_map)
                        gpx != null -> gpx.itinerary.name.ifBlank { gpx.itinerary.departure }
                        state.following -> stringResource(R.string.itinerary_following)
                        preview != null && preview.name.isNotBlank() -> preview.name
                        preview != null || draft != null || place == null -> stringResource(R.string.itinerary)
                        else -> place.name
                    },
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                TextButton(onClick = when {
                    choosingOnMap -> state.cancelPicking
                    gpx != null -> onCollapseGpx
                    else -> state.close
                }) {
                    Text(stringResource(when {
                        choosingOnMap -> R.string.cancel
                        gpx != null -> R.string.gpx_collapse
                        else -> R.string.itinerary_close
                    }))
                }
            }
            if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            state.message?.let {
                Text(stringResource(it), color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            when {
                choosingOnMap -> Unit
                preview != null -> {
                    if (preview.description.isNotBlank()) Text(preview.description, style = MaterialTheme.typography.bodyMedium)
                    if (gpx == null) Text(stringResource(R.string.itinerary_between, preview.departure, preview.arrival),
                        style = MaterialTheme.typography.bodyMedium)
                    Text(stringResource(R.string.itinerary_route_distance, distance(preview.distanceMeters)),
                        style = MaterialTheme.typography.titleMedium)
                    if (gpx == null) Text(stringResource(preview.profile.label), style = MaterialTheme.typography.bodyMedium)
                    else GpxElevation(gpx.replay, preview.distanceMeters)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                        if (state.following) {
                            Button(onClick = state.stopFollowing) {
                                Text(stringResource(R.string.itinerary_stop_follow))
                            }
                        } else Button(onClick = state.follow) {
                            Text(stringResource(R.string.itinerary_follow))
                        }
                        if (preview.id == 0L) {
                            OutlinedButton(onClick = state.save, enabled = !state.saving) {
                                Text(stringResource(R.string.itinerary_save))
                            }
                        } else {
                            Text(stringResource(R.string.itinerary_saved), Modifier.align(Alignment.CenterVertically),
                                style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    if (draft != null) FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                        TextButton(onClick = state.edit, enabled = !state.saving) {
                            Text(stringResource(R.string.itinerary_edit))
                        }
                        TextButton(onClick = state.swap, enabled = !state.saving) {
                            Text(stringResource(R.string.itinerary_swap))
                        }
                    }
                    if (gpx == null) ItineraryAttribution()
                    else TextButton(onClick = onRemoveGpx, enabled = !readingGpx && !state.saving) {
                        Text(stringResource(R.string.gpx_remove))
                    }
                }
                draft != null -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.small)) {
                        Column(Modifier.weight(1f)) {
                            ItineraryEndpoint(state, draft, ItineraryEnd.DEPARTURE, R.string.itinerary_departure)
                            ItineraryEndpoint(state, draft, ItineraryEnd.ARRIVAL, R.string.itinerary_arrival)
                        }
                        IconButton(onClick = state.swap, enabled = !state.loading) {
                            Icon(painterResource(R.drawable.ic_swap_vertical), stringResource(R.string.itinerary_swap))
                        }
                    }
                    StraightDistance(state)
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                        ItineraryProfile.entries.filter { it.serverPath != null }.forEach { profile ->
                            FilterChip(selected = draft.profile == profile, enabled = !state.loading,
                                onClick = { state.selectProfile(profile) }, label = { Text(stringResource(profile.label)) })
                        }
                    }
                    Button(onClick = state.calculate, enabled = !state.loading) {
                        Text(stringResource(R.string.itinerary_calculate))
                    }
                    Text(stringResource(R.string.itinerary_online_notice), style = MaterialTheme.typography.bodySmall)
                    ItineraryAttribution()
                }
                place != null -> {
                    Text(place.address.ifBlank { stringResource(R.string.itinerary_no_address) },
                        style = MaterialTheme.typography.bodyMedium)
                    StraightDistance(state)
                    Button(onClick = state.start) { Text(stringResource(R.string.itinerary)) }
                }
            }

        }
    }
}

@Composable
private fun GpxElevation(replay: WorkoutReplay, distanceMeters: Double) {
    val gain = replay.samples.lastOrNull()?.frame?.elevationGainMeters ?: return
    val loss = replay.elevationLossMeters
    Text(stringResource(R.string.gpx_elevation_totals, elevation(gain), elevation(loss)),
        style = MaterialTheme.typography.bodyMedium)
    if (distanceMeters <= 0) return
    val low = remember(replay) { replay.samples.minOf { it.frame.altitudeMeters ?: Double.POSITIVE_INFINITY } }
    val high = remember(replay) { replay.samples.maxOf { it.frame.altitudeMeters ?: Double.NEGATIVE_INFINITY } }
    val range = (high - low).coerceAtLeast(1.0)
    val ink = MaterialTheme.colorScheme.primary
    val label = stringResource(R.string.elevation_profile)
    Box(Modifier.fillMaxWidth().height(48.dp).semantics { contentDescription = label }.drawWithCache {
        val (line, area) = replay.profilePaths(size.height,
            { size.width * (it.frame.distanceMeters / distanceMeters).toFloat() },
            { sample -> sample.frame.altitudeMeters?.let { size.height * (0.9 - (it - low) / range * 0.8).toFloat() } })
        onDrawBehind {
            drawPath(area, ink.copy(alpha = 0.15f))
            drawPath(line, ink, style = Stroke(2.dp.toPx()))
        }
    })
}

@Composable
private fun StraightDistance(state: ItineraryPanelState) {
    val meters = state.straightDistance
    Text(if (meters == null) stringResource(R.string.itinerary_distance_waiting)
        else stringResource(R.string.itinerary_straight_distance, distance(meters)),
        style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun ItineraryEndpoint(state: ItineraryPanelState, draft: ItineraryDraft, end: ItineraryEnd, label: Int) {
    var menu by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { menu = true }, modifier = Modifier.fillMaxWidth(), enabled = !state.loading) {
            val place = draft.place(end)?.label ?: stringResource(R.string.itinerary_gps)
            Text(stringResource(R.string.itinerary_endpoint, stringResource(label), place),
                Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text(stringResource(R.string.itinerary_gps)) }, onClick = {
                menu = false
                state.changeEndpoint(end, null)
            })
            DropdownMenuItem(text = { Text(stringResource(R.string.itinerary_search_endpoint)) }, onClick = {
                menu = false
                state.pick(end, EndpointPicker.SEARCH)
            })
            DropdownMenuItem(text = { Text(stringResource(R.string.itinerary_choose_map)) }, onClick = {
                menu = false
                state.pick(end, EndpointPicker.MAP)
            })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ItineraryAttribution() {
    val urls = LocalUriHandler.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.small)) {
        TextButton(onClick = { urls.openUri("https://routing.openstreetmap.de/about.html") }) {
            Text("© OpenStreetMap · OSRM/FOSSGIS", style = MaterialTheme.typography.labelSmall)
        }
        TextButton(onClick = { urls.openUri("https://www.openstreetmap.org/fixthemap") }) {
            Text(stringResource(R.string.itinerary_fix_map), style = MaterialTheme.typography.labelSmall)
        }
    }
}

internal fun sampleItinerary(draft: ItineraryDraft? = null) = ItineraryPanelState(
    null, null, draft, null, null, false, false, false, null, draft != null, null,
    {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, { _, _ -> }, { _, _ -> },
)

@ComponentPreview
@Composable
private fun ItineraryPanelPreview() = DesignPreview {
    val draft = ItineraryDraft(null, MapPlace("Lausanne", 46.52, 6.63, 13.0))
    ItineraryPanel(sampleItinerary(draft), Modifier, {}, {}, false)
}
