package org.ssmap

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import org.xmlpull.v1.XmlPullParserException
import java.io.IOException

private enum class WorkoutAction { EDIT, DELETE, IMPORT }

@Composable
internal fun ProfileScreen(
    saved: SavedWorkouts?,
    selectedId: Long?,
    onSelect: (Long?) -> Unit,
    observeTrack: (Long) -> Flow<List<TrackPoint>>,
    onOpenReplay: (Long) -> Unit,
    itineraries: Flow<List<ItinerarySummary>>,
    onOpenItinerary: (Long) -> Unit,
    changeWorkoutSport: suspend (Long, Sport) -> Int,
    deleteWorkout: suspend (Long) -> Int,
    onExportWorkout: (Workout) -> Unit,
    importWorkout: suspend (Uri, Sport) -> Long,
) {
    val context = LocalContext.current
    AppearanceSettings.load(context.applicationContext)
    var showAppearance by rememberSaveable { mutableStateOf(false) }
    if (showAppearance) {
        AlertDialog(onDismissRequest = { showAppearance = false },
            title = { Text(stringResource(R.string.appearance)) },
            text = {
                Column(Modifier.selectableGroup()) {
                    Appearance.entries.forEach { option ->
                        Row(Modifier.fillMaxWidth().selectable(
                            selected = AppearanceSettings.choice == option,
                            role = Role.RadioButton,
                            onClick = {
                                AppearanceSettings.set(context.applicationContext, option)
                                showAppearance = false
                            }).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = AppearanceSettings.choice == option, onClick = null)
                            Text(stringResource(option.label), Modifier.padding(start = 12.dp))
                        }
                    }
                }
            }, confirmButton = {
                TextButton(onClick = { showAppearance = false }) { Text(stringResource(R.string.cancel)) }
            })
    }
    var showItineraries by rememberSaveable { mutableStateOf(false) }
    if (showItineraries) {
        val routes by itineraries.collectAsStateWithLifecycle(initialValue = null)
        BackHandler { showItineraries = false }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                TextButton(onClick = { showItineraries = false }) { Text(stringResource(R.string.tab_profile)) }
                Heading(stringResource(R.string.itineraries))
            }
            when {
                routes == null -> item { Text(stringResource(R.string.loading)) }
                routes.orEmpty().isEmpty() -> item { Text(stringResource(R.string.itineraries_empty)) }
            }
            items(routes.orEmpty(), key = { it.id }) { route ->
                ListItem(
                    headlineContent = {
                        Text(if (route.profile == ItineraryProfile.GPX) route.departure
                        else stringResource(R.string.itinerary_between, route.departure, route.arrival))
                    },
                    supportingContent = {
                        Text(stringResource(R.string.recording_status, stringResource(route.profile.label),
                            distance(route.distanceMeters)))
                    },
                    trailingContent = {
                        Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null,
                            modifier = Modifier.size(20.dp))
                    },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
                        .clickable(role = Role.Button) { onOpenItinerary(route.id) },
                )
            }
        }
        return
    }

    val selected = saved?.history?.firstOrNull { it.id == selectedId }
    var action by rememberSaveable(selectedId) { mutableStateOf<WorkoutAction?>(null) }
    var newSport by rememberSaveable(selectedId) { mutableStateOf<Sport?>(null) }
    var pendingGpx by rememberSaveable { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var importedId by rememberSaveable { mutableStateOf<Long?>(null) }
    LaunchedEffect(importedId) {
        if (importedId != null) {
            delay(4_000)
            importedId = null
        }
    }
    val scope = rememberCoroutineScope()
    val openGpx = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            pendingGpx = uri
            newSport = null
            failed = false
            action = WorkoutAction.IMPORT
        }
    }

    fun submit(work: suspend () -> Boolean) {
        if (busy) return
        busy = true
        failed = false
        scope.launch {
            try {
                if (work()) action = null else failed = true
            } catch (error: CancellationException) {
                throw error
            } catch (_: RuntimeException) {
                failed = true
            } catch (_: IOException) {
                failed = true
            } catch (_: XmlPullParserException) {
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
                if (selected.id == importedId) {
                    Text(stringResource(R.string.gpx_import_success), color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
                WorkoutDetails(selected, observeTrack, onBack = { onSelect(null) },
                    onOpenReplay = { onOpenReplay(selected.id) }, onExport = { onExportWorkout(selected) },
                    busy = busy, onEdit = {
                        newSport = selected.sport
                        failed = false
                        action = WorkoutAction.EDIT
                    }, onDelete = {
                        failed = false
                        action = WorkoutAction.DELETE
                    })
            }
        } else {
            item { Heading(stringResource(R.string.tab_profile)) }
            item {
                Button(onClick = { openGpx.launch(arrayOf("*/*")) }, enabled = !busy) {
                    Text(stringResource(R.string.gpx_import))
                }
            }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.itineraries)) },
                    trailingContent = {
                        Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null,
                            modifier = Modifier.size(20.dp))
                    },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
                        .clickable(role = Role.Button) { showItineraries = true },
                )
            }
            item {
                ListItem(headlineContent = { Text(stringResource(R.string.appearance)) },
                    supportingContent = { Text(stringResource(AppearanceSettings.choice.label)) },
                    trailingContent = { Icon(painterResource(R.drawable.ic_chevron_right), null, Modifier.size(20.dp)) },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
                        .clickable(role = Role.Button) { showAppearance = true })
            }
            item { Heading(stringResource(R.string.history), compact = true) }
            if (saved == null) item { Text(stringResource(R.string.loading)) }
            else if (saved.readFailed) item { Text(stringResource(R.string.recording_error)) }
            else if (saved.history.isEmpty()) item { Text(stringResource(R.string.history_empty)) }
            items(saved?.history.orEmpty(), key = { it.id }) { workout ->
                ListItem(
                    headlineContent = { Text(stringResource(workout.sport.label)) },
                    supportingContent = { Text(workoutDateLabel(workout)) },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(distance(workout.distanceMeters), fontWeight = FontWeight.SemiBold)
                                Text(workoutDuration(workout), style = MaterialTheme.typography.bodySmall)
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

    val currentAction = action ?: return
    val importing = currentAction == WorkoutAction.IMPORT
    val gpx = pendingGpx
    if (importing) {
        if (gpx == null) return
    } else if (selected == null) return
    fun dismiss() {
        pendingGpx = null
        action = null
    }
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
            Column(Modifier.selectableGroup()) {
                if (currentAction != WorkoutAction.DELETE) {
                    if (importing) Text(stringResource(R.string.gpx_import_sport))
                    if (importing && busy) {
                        Text(stringResource(R.string.gpx_import_loading), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 8.dp))
                    }
                    Sport.entries.forEach { sport ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .selectable(newSport == sport, enabled = !busy, role = Role.RadioButton) { newSport = sport },
                            verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = newSport == sport, onClick = null, enabled = !busy)
                            Text(stringResource(sport.label), Modifier.padding(start = 10.dp))
                        }
                    }
                } else if (selected != null) Text(stringResource(R.string.delete_workout_message,
                    stringResource(selected.sport.label), workoutDate(selected.startedAt)))
                if (failed) Text(stringResource(if (importing) R.string.gpx_import_error else R.string.workout_change_error),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
        },
        confirmButton = {
            val sport = newSport
            val canSubmit = when (currentAction) {
                WorkoutAction.EDIT -> sport != null && sport != selected?.sport
                WorkoutAction.DELETE -> true
                WorkoutAction.IMPORT -> sport != null
            }
            TextButton(onClick = {
                when (currentAction) {
                    WorkoutAction.EDIT -> if (selected != null && sport != null) {
                        submit { changeWorkoutSport(selected.id, sport) == 1 }
                    }
                    WorkoutAction.DELETE -> if (selected != null) submit {
                        val deleted = deleteWorkout(selected.id) == 1
                        if (deleted) onSelect(null)
                        deleted
                    }
                    WorkoutAction.IMPORT -> if (gpx != null && sport != null) submit {
                        val id = importWorkout(gpx, sport)
                        importedId = id
                        pendingGpx = null
                        onSelect(id)
                        true
                    }
                }
            }, enabled = !busy && canSubmit) {
                when (currentAction) {
                    WorkoutAction.EDIT -> Text(stringResource(R.string.save_workout_sport))
                    WorkoutAction.DELETE -> Text(stringResource(R.string.confirm_delete_workout), color = MaterialTheme.colorScheme.error)
                    WorkoutAction.IMPORT -> Text(stringResource(if (busy) R.string.gpx_import_loading else R.string.gpx_import_confirm))
                }
            }
        },
        dismissButton = { TextButton(onClick = ::dismiss, enabled = !busy) { Text(stringResource(R.string.cancel)) } },
    )
}
