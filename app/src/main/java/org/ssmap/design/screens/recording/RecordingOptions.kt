package org.ssmap.design.screens.recording

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.ssmap.*
import org.ssmap.design.components.SportLabel
import org.ssmap.design.components.sport
import org.ssmap.design.preview.ComponentPreview
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.theme.Spacing

@Composable
internal fun AutoPauseHelp(dismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.auto_pause)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                Text(stringResource(R.string.auto_pause_explanation))
                Text(stringResource(R.string.auto_pause_manual_explanation))
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.dismiss)) } },
    )
}

@Composable
internal fun RecordingMapSettings(
    appearance: RecordingMapAppearance, change: (RecordingMapAppearance) -> Unit, dismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.recording_map_appearance)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                Column(Modifier.selectableGroup()) {
                    Appearance.entries.forEach { option ->
                        val checked = appearance.theme == option
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(checked, role = Role.RadioButton) {
                            change(appearance.copy(theme = option))
                        }, verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                            RadioButton(checked, onClick = null)
                            Text(stringResource(if (option == Appearance.SYSTEM) R.string.recording_map_match_app else option.label))
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(appearance.highContrast, role = Role.Switch) {
                    change(appearance.copy(highContrast = it))
                }, verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.recording_map_high_contrast))
                        Text(stringResource(R.string.recording_map_high_contrast_description),
                            style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(appearance.highContrast, onCheckedChange = null)
                }
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.dismiss)) } },
    )
}

@Composable
internal fun RecordingMetricPicker(
    sport: Sport, metrics: List<RecordingMetric>, dismiss: () -> Unit, save: (List<RecordingMetric>) -> Unit,
) {
    var draft by rememberSaveable(sport) { mutableStateOf<List<RecordingMetric>>(ArrayList(metrics)) }
    var openSlot by rememberSaveable { mutableStateOf<Int?>(null) }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { SportLabel(sport) { Text(stringResource(R.string.recording_metrics_title, stringResource(sport.label))) } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                draft.forEachIndexed { slot, metric ->
                    Text(stringResource(when (slot) {
                        0 -> R.string.recording_metric_primary
                        1 -> R.string.recording_metric_secondary
                        else -> R.string.recording_metric_third
                    }))
                    Box {
                        OutlinedButton(onClick = { openSlot = slot }, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(metric.label(sport)))
                        }
                        DropdownMenu(expanded = openSlot == slot, onDismissRequest = { openSlot = null }) {
                            RecordingMetric.entries.forEach { choice ->
                                DropdownMenuItem(text = { Text(stringResource(choice.label(sport))) }, onClick = {
                                    draft = ArrayList(draft.selectMetric(slot, choice))
                                    openSlot = null
                                })
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { save(draft) }) { Text(stringResource(R.string.profile_save)) } },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
internal fun RecordingItineraryPicker(
    itineraries: List<ItinerarySummary>?, failed: Boolean, selected: Long?,
    dismiss: () -> Unit, choose: (Long?) -> Unit,
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.recording_choose_itinerary)) },
        text = {
            when {
                failed -> Text(stringResource(R.string.itinerary_open_error))
                itineraries == null -> Text(stringResource(R.string.recording_itineraries_loading))
                itineraries.isEmpty() -> Text(stringResource(R.string.itineraries_empty))
                else -> LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(itineraries, key = { it.id }) { route ->
                        DropdownMenuItem(text = {
                            Column {
                                Text(route.title(context))
                                SportLabel(route.profile.sport) {
                                    Text(stringResource(R.string.recording_itinerary_summary,
                                        stringResource(route.profile.label), distance(route.distanceMeters)))
                                }
                            }
                        }, trailingIcon = if (route.id == selected) {
                            { Icon(painterResource(R.drawable.ic_check), stringResource(R.string.recording_selected_itinerary)) }
                        } else null, onClick = { choose(route.id) })
                    }
                }
            }
        },
        confirmButton = {
            if (selected != null) TextButton(onClick = { choose(null) }) { Text(stringResource(R.string.recording_no_itinerary)) }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@ComponentPreview
@Composable
private fun RecordingMetricPickerPreview() = DesignPreview {
    RecordingMetricPicker(Sport.RUNNING, RecordingMetric.restore(Sport.RUNNING, null), {}, {})
}

@ComponentPreview
@Composable
private fun RecordingItineraryPickerPreview() = DesignPreview {
    RecordingItineraryPicker(listOf(ItinerarySummary(1, "Lausanne", "Morges", ItineraryProfile.BIKE,
        13_400.0, "", "", false)), false, null, {}, {})
}

@ComponentPreview
@Composable
private fun RecordingMapSettingsPreview() = DesignPreview {
    RecordingMapSettings(RecordingMapAppearance(Appearance.SYSTEM, false), {}, {})
}

@ComponentPreview
@Composable
private fun AutoPauseHelpPreview() = DesignPreview { AutoPauseHelp {} }
