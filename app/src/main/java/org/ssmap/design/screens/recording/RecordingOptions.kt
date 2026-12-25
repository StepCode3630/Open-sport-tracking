package org.ssmap.design.screens.recording

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.ssmap.*
import org.ssmap.design.components.SportLabel
import org.ssmap.design.preview.ComponentPreview
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.ScreenPreview
import org.ssmap.design.screens.profile.ProfileBackTitle
import org.ssmap.design.screens.profile.ProfileTabs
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

@ComponentPreview
@Composable
private fun RecordingMetricPickerPreview() = DesignPreview {
    RecordingMetricPicker(Sport.RUNNING, RecordingMetric.restore(Sport.RUNNING, null), {}, {})
}

@ComponentPreview
@Composable
private fun AutoPauseHelpPreview() = DesignPreview { AutoPauseHelp {} }

internal val routeTabs = listOf(ProfileSection.FAVORITES, ProfileSection.ROUTES, ProfileSection.WORKOUTS)

@Composable
internal fun RoutePicker(page: Int, select: (Int) -> Unit, back: () -> Unit, clear: () -> Unit,
                         library: @Composable () -> Unit) {
    Dialog(onDismissRequest = back, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding()) {
                ProfileBackTitle(R.string.recording_choose_itinerary, back)
                ProfileTabs(routeTabs, page, suggestions = true, onSelect = select)
                Box(Modifier.weight(1f)) { library() }
                TextButton(onClick = clear, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.recording_no_itinerary))
                }
            }
        }
    }
}

@ScreenPreview
@Composable
private fun RoutePickerPreview() = DesignPreview {
    RoutePicker(0, {}, {}, {}) {
        Text(stringResource(R.string.no_route_suggestions), Modifier.padding(Spacing.panel))
    }
}
