package org.ssmap.design.screens.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import org.ssmap.*
import org.ssmap.design.components.sport
import org.ssmap.design.preview.ComponentPreview
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.ScreenPreview
import org.ssmap.design.screens.map.FilterChoice
import org.ssmap.design.screens.map.FilterDate
import org.ssmap.design.theme.Spacing

@Composable
internal fun LibraryTools(
    section: ProfileSection,
    display: LibraryOptions,
    query: LibraryQuery,
    update: (LibraryQuery) -> Unit,
    onImport: (() -> Unit)?,
) {
    val workouts = section == ProfileSection.WORKOUTS
    var searching by rememberSaveable { mutableStateOf(query.text.isNotEmpty()) }
    var sorting by remember { mutableStateOf(false) }
    var filtering by rememberSaveable { mutableStateOf(false) }
    if (filtering) LibraryFilters(workouts, query, { filtering = false }, update)
    fun label(sort: LibrarySort) = when (sort) {
        LibrarySort.DATE -> if (workouts) R.string.library_date else R.string.library_added
        LibrarySort.NAME -> R.string.library_name
        LibrarySort.DISTANCE -> R.string.distance
        LibrarySort.DURATION -> R.string.active_time
    }
    Column {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Box {
                IconButton(onClick = { sorting = true }) {
                    Icon(painterResource(R.drawable.ic_swap_vertical), stringResource(R.string.recording_status,
                        stringResource(R.string.library_sort), stringResource(label(query.sort))))
                }
                DropdownMenu(sorting, { sorting = false }) {
                    @Composable
                    fun Option(label: Int, selected: Boolean, value: LibraryQuery) {
                        DropdownMenuItem(text = { Text(stringResource(label)) }, onClick = {
                            update(value)
                            sorting = false
                        }, trailingIcon = { if (selected) Icon(painterResource(R.drawable.ic_check), null) })
                    }
                    LibrarySort.entries.forEach { sort ->
                        if (workouts || sort != LibrarySort.DURATION) {
                            Option(label(sort), query.sort == sort, query.copy(sort = sort))
                        }
                    }
                    HorizontalDivider()
                    Option(R.string.library_ascending, query.ascending, query.copy(ascending = true))
                    Option(R.string.library_descending, !query.ascending, query.copy(ascending = false))
                }
            }
            IconButton(onClick = {
                searching = !searching
                if (!searching) update(query.copy(text = ""))
            }) {
                Icon(painterResource(R.drawable.ic_map_search),
                    stringResource(if (searching) R.string.library_search_close else R.string.place_search_submit))
            }
            IconToggleButton(query.favorites, { update(query.copy(favorites = it)) }) {
                Icon(painterResource(if (query.favorites) R.drawable.ic_star else R.drawable.ic_star_outline),
                    stringResource(R.string.library_only_favorites))
            }
            if (query.filtered) FilledIconButton(onClick = { filtering = true }) {
                Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.library_filters))
            } else IconButton(onClick = { filtering = true }) {
                Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.library_filters))
            }
            DisplayMenu(section, display)
            if (onImport != null) FilledIconButton(onClick = onImport) {
                Icon(painterResource(R.drawable.ic_add), stringResource(if (workouts) R.string.gpx_import else R.string.library_import_route))
            }
        }
        if (searching) {
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { focus.requestFocus() }
            OutlinedTextField(query.text, { update(query.copy(text = it)) },
                modifier = Modifier.fillMaxWidth().focusRequester(focus), singleLine = true,
                label = { Text(stringResource(R.string.library_search)) })
        }
    }
}

@Composable
private fun LibraryFilters(workouts: Boolean, query: LibraryQuery, dismiss: () -> Unit, update: (LibraryQuery) -> Unit) {
    var draft by rememberSaveable { mutableStateOf(query) }
    val invalidDates = draft.until?.let { draft.from?.isAfter(it) } == true
    AlertDialog(onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.library_filters)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                if (workouts) {
                    FilterChoice(R.string.sport_label, draft.sport, Sport.entries, { stringResource(it.label) }, sportFor = { it }) {
                        draft = draft.copy(sport = it)
                    }
                    FilterChoice(R.string.library_source, draft.imported, listOf(false, true), {
                        stringResource(if (it) R.string.gpx_source else R.string.library_recorded)
                    }) { draft = draft.copy(imported = it) }
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                        FilterDate(R.string.map_memories_from, draft.from, Modifier.weight(1f)) { draft = draft.copy(from = it) }
                        FilterDate(R.string.map_memories_until, draft.until, Modifier.weight(1f)) { draft = draft.copy(until = it) }
                    }
                    if (invalidDates) Text(stringResource(R.string.map_memories_dates_invalid), color = MaterialTheme.colorScheme.error)
                } else {
                    FilterChoice(R.string.library_type, draft.profile, ItineraryProfile.entries, { stringResource(it.label) },
                        sportFor = { it.sport }) {
                        draft = draft.copy(profile = it)
                    }
                }
                Text(stringResource(R.string.distance), style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                    val keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    OutlinedTextField(draft.minimum, { draft = draft.copy(minimum = it) }, Modifier.weight(1f),
                        label = { Text(stringResource(R.string.library_min)) }, singleLine = true, keyboardOptions = keyboard)
                    OutlinedTextField(draft.maximum, { draft = draft.copy(maximum = it) }, Modifier.weight(1f),
                        label = { Text(stringResource(R.string.library_max)) }, singleLine = true, keyboardOptions = keyboard)
                }
                if (!draft.validDistances) Text(stringResource(R.string.library_invalid_range), color = MaterialTheme.colorScheme.error)
                TextButton(onClick = {
                    draft = LibraryQuery(text = query.text, favorites = query.favorites, sort = query.sort, ascending = query.ascending)
                }) { Text(stringResource(R.string.map_memories_reset)) }
            }
        },
        confirmButton = {
            TextButton(onClick = { update(draft); dismiss() }, enabled = !invalidDates && draft.validDistances) {
                Text(stringResource(R.string.split_apply))
            }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) } })
}

@ScreenPreview
@Composable
private fun LibraryToolsPanelPreview() = DesignPreview {
    LibraryFilters(true, LibraryQuery(), {}, {})
}

@ComponentPreview
@Composable
private fun LibraryToolbarPreview() = DesignPreview {
    LibraryTools(ProfileSection.WORKOUTS, sampleDisplay(), LibraryQuery(), {}, {})
}
