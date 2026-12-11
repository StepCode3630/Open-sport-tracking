package org.ssmap

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ItineraryPanel(planner: ItineraryPlanner, modifier: Modifier = Modifier) {
    val preview = planner.preview
    val draft = planner.draft
    val place = planner.selected
    val choosingOnMap = planner.picker?.second == EndpointPicker.MAP
    Surface(modifier, color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.large,
        shadowElevation = 4.dp) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when {
                        choosingOnMap -> stringResource(R.string.itinerary_tap_map)
                        planner.following -> stringResource(R.string.itinerary_following)
                        preview != null || draft != null || place == null -> stringResource(R.string.itinerary)
                        else -> place.name
                    },
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                TextButton(onClick = if (choosingOnMap) planner::cancelPicking else planner::close) {
                    Text(stringResource(if (choosingOnMap) R.string.cancel else R.string.itinerary_close))
                }
            }
            if (planner.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            planner.message?.let {
                Text(stringResource(it), color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            when {
                choosingOnMap -> Unit
                preview != null -> {
                    Text(stringResource(R.string.itinerary_between, preview.departure, preview.arrival),
                        style = MaterialTheme.typography.bodyMedium)
                    Text(stringResource(R.string.itinerary_route_distance, distance(preview.distanceMeters)),
                        style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(preview.profile.label), style = MaterialTheme.typography.bodyMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!planner.following) Button(onClick = planner::follow) {
                            Text(stringResource(R.string.itinerary_follow))
                        }
                        if (preview.id == 0L) {
                            OutlinedButton(onClick = planner::save, enabled = !planner.saving) {
                                Text(stringResource(R.string.itinerary_save))
                            }
                        } else {
                            Text(stringResource(R.string.itinerary_saved), Modifier.align(Alignment.CenterVertically),
                                style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    if (draft != null) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = planner::edit, enabled = !planner.saving) {
                            Text(stringResource(R.string.itinerary_edit))
                        }
                        TextButton(onClick = planner::swap, enabled = !planner.saving) {
                            Text(stringResource(R.string.itinerary_swap))
                        }
                    }
                    ItineraryAttribution()
                }
                draft != null -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Column(Modifier.weight(1f)) {
                            ItineraryEndpoint(planner, draft, ItineraryEnd.DEPARTURE, R.string.itinerary_departure)
                            ItineraryEndpoint(planner, draft, ItineraryEnd.ARRIVAL, R.string.itinerary_arrival)
                        }
                        IconButton(onClick = planner::swap, enabled = !planner.loading) {
                            Icon(painterResource(R.drawable.ic_swap_vertical), stringResource(R.string.itinerary_swap))
                        }
                    }
                    StraightDistance(planner)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ItineraryProfile.entries.forEach { profile ->
                            FilterChip(selected = draft.profile == profile, enabled = !planner.loading,
                                onClick = { planner.selectProfile(profile) }, label = { Text(stringResource(profile.label)) })
                        }
                    }
                    Button(onClick = planner::calculate, enabled = !planner.loading) {
                        Text(stringResource(R.string.itinerary_calculate))
                    }
                    Text(stringResource(R.string.itinerary_online_notice), style = MaterialTheme.typography.bodySmall)
                    ItineraryAttribution()
                }
                place != null -> {
                    Text(place.address.ifBlank { stringResource(R.string.itinerary_no_address) },
                        style = MaterialTheme.typography.bodyMedium)
                    StraightDistance(planner)
                    Button(onClick = planner::start) { Text(stringResource(R.string.itinerary)) }
                }
            }

        }
    }
}

@Composable
private fun StraightDistance(planner: ItineraryPlanner) {
    val meters = planner.distanceToPlace()
    Text(if (meters == null) stringResource(R.string.itinerary_distance_waiting)
        else stringResource(R.string.itinerary_straight_distance, distance(meters)),
        style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun ItineraryEndpoint(planner: ItineraryPlanner, draft: ItineraryDraft, end: ItineraryEnd, label: Int) {
    var menu by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { menu = true }, modifier = Modifier.fillMaxWidth(), enabled = !planner.loading) {
            val place = draft.place(end)?.label ?: stringResource(R.string.itinerary_gps)
            Text(stringResource(R.string.itinerary_endpoint, stringResource(label), place),
                Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text(stringResource(R.string.itinerary_gps)) }, onClick = {
                menu = false
                planner.changeEndpoint(end, null)
            })
            DropdownMenuItem(text = { Text(stringResource(R.string.itinerary_search_endpoint)) }, onClick = {
                menu = false
                planner.pick(end, EndpointPicker.SEARCH)
            })
            DropdownMenuItem(text = { Text(stringResource(R.string.itinerary_choose_map)) }, onClick = {
                menu = false
                planner.pick(end, EndpointPicker.MAP)
            })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ItineraryAttribution() {
    val urls = LocalUriHandler.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        TextButton(onClick = { urls.openUri("https://routing.openstreetmap.de/about.html") }) {
            Text("© OpenStreetMap · OSRM/FOSSGIS", style = MaterialTheme.typography.labelSmall)
        }
        TextButton(onClick = { urls.openUri("https://www.openstreetmap.org/fixthemap") }) {
            Text(stringResource(R.string.itinerary_fix_map), style = MaterialTheme.typography.labelSmall)
        }
    }
}
