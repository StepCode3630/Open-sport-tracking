package org.ssmap

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

private enum class WorkoutAction { EDIT, DELETE }

@Composable
internal fun ProfileScreen(
    saved: SavedWorkouts?,
    selectedId: Long?,
    onSelect: (Long?) -> Unit,
    observeTrack: (Long) -> Flow<List<TrackPoint>>,
    onOpenReplay: (Long) -> Unit,
    changeWorkoutSport: suspend (Long, Sport) -> Int,
    deleteWorkout: suspend (Long) -> Int,
) {
    val selected = saved?.history?.firstOrNull { it.id == selectedId }
    var action by rememberSaveable(selectedId) { mutableStateOf<WorkoutAction?>(null) }
    var newSport by rememberSaveable(selectedId) { mutableStateOf<Sport?>(null) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun submit(work: suspend () -> Int) {
        if (busy) return
        busy = true
        failed = false
        scope.launch {
            try {
                if (work() == 1) action = null else failed = true
            } catch (error: CancellationException) {
                throw error
            } catch (_: RuntimeException) {
                failed = true
            } finally {
                busy = false
            }
        }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (selected != null) {
            item(key = selected.id) {
                WorkoutDetails(selected, observeTrack, onBack = { onSelect(null) }, onOpenReplay = { onOpenReplay(selected.id) }) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            newSport = selected.sport
                            failed = false
                            action = WorkoutAction.EDIT
                        }, enabled = !busy, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.edit_workout_sport))
                        }
                        TextButton(onClick = {
                            failed = false
                            action = WorkoutAction.DELETE
                        }, enabled = !busy, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.delete_workout), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        } else {
            item { Heading(stringResource(R.string.tab_profile)) }
            item { Heading(stringResource(R.string.history), compact = true) }
            if (saved == null) item { Text(stringResource(R.string.loading)) }
            else if (saved.readFailed) item { Text(stringResource(R.string.recording_error)) }
            else if (saved.history.isEmpty()) item { Text(stringResource(R.string.history_empty)) }
            items(saved?.history.orEmpty(), key = { it.id }) { workout ->
                ListItem(
                    headlineContent = { Text(stringResource(workout.sport.label)) },
                    supportingContent = { Text(workoutDate(workout.startedAt)) },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(distance(workout.distanceMeters), fontWeight = FontWeight.SemiBold)
                                Text(duration(workout.activeMillis), style = MaterialTheme.typography.bodySmall)
                            }
                            Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null,
                                modifier = Modifier.size(20.dp))
                        }
                    },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
                        .clickable(role = Role.Button) { onSelect(workout.id) },
                )
            }
        }
    }

    if (selected == null) return
    val currentAction = action ?: return
    val editing = currentAction == WorkoutAction.EDIT
    AlertDialog(
        onDismissRequest = { if (!busy) action = null },
        title = { Text(stringResource(if (editing) R.string.edit_workout_sport else R.string.delete_workout)) },
        text = {
            Column(Modifier.selectableGroup()) {
                if (editing) {
                    Sport.entries.forEach { sport ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .selectable(newSport == sport, enabled = !busy, role = Role.RadioButton) { newSport = sport },
                            verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = newSport == sport, onClick = null, enabled = !busy)
                            Text(stringResource(sport.label), Modifier.padding(start = 10.dp))
                        }
                    }
                } else Text(stringResource(R.string.delete_workout_message, stringResource(selected.sport.label),
                    workoutDate(selected.startedAt)))
                if (failed) Text(stringResource(R.string.workout_change_error), color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
        },
        confirmButton = {
            val sport = newSport ?: selected.sport
            TextButton(onClick = {
                if (editing) submit { changeWorkoutSport(selected.id, sport) }
                else submit {
                    val deleted = deleteWorkout(selected.id)
                    if (deleted == 1) onSelect(null)
                    deleted
                }
            }, enabled = !busy && (!editing || sport != selected.sport)) {
                if (editing) Text(stringResource(R.string.save_workout_sport))
                else Text(stringResource(R.string.confirm_delete_workout), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = { action = null }, enabled = !busy) { Text(stringResource(R.string.cancel)) } },
    )
}
