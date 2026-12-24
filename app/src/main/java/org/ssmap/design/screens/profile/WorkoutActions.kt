package org.ssmap.design.screens.profile

import androidx.annotation.PluralsRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.ssmap.*
import org.ssmap.design.components.SportLabel
import org.ssmap.design.preview.ComponentPreview
import org.ssmap.design.preview.DesignPreview

internal enum class WorkoutAction { EDIT, DELETE, IMPORT }

@Composable
internal fun WorkoutPage(id: Long, imported: Boolean, content: @Composable () -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp)) {
        item(key = id) {
            if (imported) {
                Text(stringResource(R.string.gpx_import_success), color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            content()
        }
    }
}

@Composable
internal fun ImportProgressDialog() {
    AlertDialog(onDismissRequest = {}, confirmButton = {},
        title = { Text(stringResource(R.string.gpx_import_loading)) },
        text = { LinearProgressIndicator(Modifier.fillMaxWidth()) })
}

@Composable
internal fun WorkoutActionDialog(
    currentAction: WorkoutAction, selected: Workout?, newSport: Sport?, select: (Sport) -> Unit,
    busy: Boolean, failed: Boolean, canSubmit: Boolean, records: Int?, goals: Int?,
    keepRecords: Boolean, keepGoals: Boolean, onRecords: (Boolean) -> Unit, onGoals: (Boolean) -> Unit,
    dismiss: () -> Unit, confirm: () -> Unit,
) {
    val importing = currentAction == WorkoutAction.IMPORT
    AlertDialog(
        onDismissRequest = { if (!busy) dismiss() },
        title = {
            Text(stringResource(when (currentAction) {
                WorkoutAction.EDIT -> R.string.edit_workout_sport
                WorkoutAction.DELETE -> R.string.delete_workout
                WorkoutAction.IMPORT -> R.string.gpx_import
            }))
        },
        text = {
            val contentModifier = if (currentAction == WorkoutAction.DELETE) Modifier.verticalScroll(rememberScrollState())
                else Modifier.selectableGroup()
            Column(contentModifier) {
                if (currentAction != WorkoutAction.DELETE) {
                    if (importing) Text(stringResource(R.string.gpx_import_sport))
                    if (importing && busy) {
                        Text(stringResource(R.string.gpx_import_loading), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 8.dp))
                    }
                    Sport.entries.forEach { sport ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .selectable(newSport == sport, enabled = !busy, role = Role.RadioButton) { select(sport) },
                            verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = newSport == sport, onClick = null, enabled = !busy)
                            SportLabel(sport, Modifier.padding(start = 10.dp)) { Text(stringResource(sport.label)) }
                        }
                    }
                } else if (selected != null) {
                    Text(stringResource(R.string.delete_workout_message,
                        selected.name.ifBlank { stringResource(selected.sport.label) }, workoutDateLabel(selected)))
                    if (!failed && (records == null || busy)) {
                        LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 16.dp))
                    } else if (!failed && records != null && goals != null) {
                        RetentionChoice(R.plurals.keep_records, records, keepRecords, onRecords)
                        RetentionChoice(R.plurals.keep_goals, goals, keepGoals, onGoals)
                    }
                }
                if (failed) Text(stringResource(when (currentAction) {
                    WorkoutAction.EDIT -> R.string.workout_change_error
                    WorkoutAction.DELETE -> R.string.delete_workout_error
                    WorkoutAction.IMPORT -> R.string.gpx_import_error
                }),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
        },
        confirmButton = {
            TextButton(onClick = confirm, enabled = !busy && canSubmit, colors = ButtonDefaults.textButtonColors(
                contentColor = if (currentAction == WorkoutAction.DELETE && !failed) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.primary,
            )) {
                when (currentAction) {
                    WorkoutAction.EDIT -> Text(stringResource(R.string.save_workout_sport))
                    WorkoutAction.DELETE -> Text(stringResource(if (failed) R.string.delete_workout_retry else R.string.confirm_delete_workout))
                    WorkoutAction.IMPORT -> Text(stringResource(if (busy) R.string.gpx_import_loading else R.string.gpx_import_confirm))
                }
            }
        },
        dismissButton = { TextButton(onClick = dismiss, enabled = !busy) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun RetentionChoice(@PluralsRes label: Int, count: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    if (count == 0) return
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, role = Role.Checkbox, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked, onCheckedChange = null)
        Text(pluralStringResource(label, count, count), Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp))
    }
}

@ComponentPreview
@Composable
private fun RetentionPreview() = DesignPreview {
    Column {
        RetentionChoice(R.plurals.keep_records, 2, true) {}
        RetentionChoice(R.plurals.keep_goals, 1, false) {}
    }
}
