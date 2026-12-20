package org.ssmap

import android.content.Context
import android.net.Uri
import android.util.Xml
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
    monthlyGoals: MonthlyGoalStore,
    onExportWorkout: (Workout) -> Unit,
    importWorkout: suspend (Uri, Sport) -> Long,
) {
    val context = LocalContext.current
    val preferences = remember(context) { context.getSharedPreferences("profile", Context.MODE_PRIVATE) }
    val database = (context.applicationContext as TrackingApp).database
    val display = remember(preferences) { LibraryDisplay(preferences) }
    val records = remember(preferences) { RecordSettings(preferences) }
    val libraries = rememberSaveableStateHolder()
    var openedId by rememberSaveable { mutableStateOf<Long?>(null) }
    var openedFrom by rememberSaveable { mutableStateOf(ProfileSection.WORKOUTS) }
    LaunchedEffect(selectedId) { if (selectedId == null) openedId = null }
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
    var attempt by remember { mutableIntStateOf(0) }
    val statistics = remember(database, attempt) {
        database.workouts().observeStatistics().map { Result.success(it) }.catch { emit(Result.failure(it)) }
            .stateIn(scope, SharingStarted.Lazily, null)
    }
    val openGpx = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            pendingGpx = uri
            newSport = null
            failed = false
            action = WorkoutAction.IMPORT
        }
    }

    val openRoute = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            try {
                val route = withContext(Dispatchers.IO) {
                    val bytes = context.contentResolver.openInputStream(uri)?.use(::readGpxBytes) ?: throw IOException()
                    PreparedGpx.fromTrack(context.gpxName(uri), parseGpx(bytes.inputStream(), Xml.newPullParser())).itinerary
                }
                database.itineraries().insert(route)
                Toast.makeText(context, R.string.library_route_saved, Toast.LENGTH_SHORT).show()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                Toast.makeText(context, R.string.gpx_import_error, Toast.LENGTH_LONG).show()
            } finally {
                busy = false
            }
        }
    }
    if (busy && action == null) AlertDialog(onDismissRequest = {}, confirmButton = {},
        title = { Text(stringResource(R.string.gpx_import_loading)) },
        text = { LinearProgressIndicator(Modifier.fillMaxWidth()) })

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

    if (selected != null) {
        LaunchedEffect(selected.id) {
            val origin = if (selected.id == openedId) openedFrom else ProfileSection.WORKOUTS
            preferences.edit { putString("section", origin.name) }
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp)) {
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
        }
    } else {
        val routes by itineraries.collectAsStateWithLifecycle(initialValue = null)
        val maps = remember { LibraryMaps() }
        ProfileNavigation(preferences) { section, navigate ->
            libraries.SaveableStateProvider(section.name) {
                fun openWorkout(id: Long) {
                    openedId = id
                    openedFrom = section
                    onSelect(id)
                }
                @Composable fun progress(target: ProfileSection, sports: Set<Sport>?) {
                    val history = saved?.history.orEmpty()
                    if (target == ProfileSection.RECORDS) {
                        ProfileRecords(records, statistics, history, ::openWorkout, { attempt++ }, sports) { navigate(target) }
                    } else {
                        ProfileGoals(monthlyGoals, history, ::openWorkout, sports) { navigate(target) }
                    }
                }
                if (section == ProfileSection.STATISTICS) {
                    StatisticsDashboard(preferences, statistics, ::openWorkout, { attempt++ }) { target, sports ->
                        progress(target, sports)
                    }
                    return@SaveableStateProvider
                }
                if (section == ProfileSection.RECORDS || section == ProfileSection.GOALS) {
                    progress(section, null)
                    return@SaveableStateProvider
                }
                ProfileLibrary(section, saved, routes, database, display, maps, onImport = {
                    if (section == ProfileSection.ROUTES) openRoute.launch(arrayOf("*/*"))
                    else openGpx.launch(arrayOf("*/*"))
                }, onOpen = { item ->
                    when (item) {
                        is Workout -> openWorkout(item.id)
                        is ItinerarySummary -> onOpenItinerary(item.id)
                    }
                })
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
    var keepRecords by rememberSaveable(selectedId) { mutableStateOf(true) }
    var keepGoals by rememberSaveable(selectedId) { mutableStateOf(true) }
    var deletionAttempt by remember { mutableIntStateOf(0) }
    var preview by remember(selected, deletionAttempt) { mutableStateOf<WorkoutDeletion?>(null) }
    if (currentAction == WorkoutAction.DELETE && selected != null) {
        LaunchedEffect(selected, deletionAttempt) {
            try {
                preview = monthlyGoals.prepareDeletion(selected, records.events(selected.sport))
            } catch (error: CancellationException) {
                throw error
            } catch (_: RuntimeException) {
                failed = true
            }
        }
    }
    val deletion = preview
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
                            .selectable(newSport == sport, enabled = !busy, role = Role.RadioButton) { newSport = sport },
                            verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = newSport == sport, onClick = null, enabled = !busy)
                            Text(stringResource(sport.label), Modifier.padding(start = 10.dp))
                        }
                    }
                } else if (selected != null) {
                    Text(stringResource(R.string.delete_workout_message,
                        selected.name.ifBlank { stringResource(selected.sport.label) }, workoutDateLabel(selected)))
                    if (!failed && (deletion == null || busy)) {
                        LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 16.dp))
                    } else if (!failed && deletion != null) {
                        RetentionChoice(R.plurals.keep_records, deletion.records.size, keepRecords) { keepRecords = it }
                        RetentionChoice(R.plurals.keep_goals, deletion.goalIds.size, keepGoals) { keepGoals = it }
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
            val sport = newSport
            val canSubmit = when (currentAction) {
                WorkoutAction.EDIT -> sport != null && sport != selected?.sport
                WorkoutAction.DELETE -> failed || deletion != null
                WorkoutAction.IMPORT -> sport != null
            }
            TextButton(onClick = {
                when (currentAction) {
                    WorkoutAction.EDIT -> if (selected != null && sport != null) {
                        submit { monthlyGoals.changeSport(selected.id, sport) == 1 }
                    }
                    WorkoutAction.DELETE -> if (failed) {
                        failed = false
                        deletionAttempt++
                    } else if (deletion != null) submit {
                        val deleted = monthlyGoals.deleteWorkout(deletion, keepRecords, keepGoals)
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
            }, enabled = !busy && canSubmit, colors = ButtonDefaults.textButtonColors(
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
        dismissButton = { TextButton(onClick = ::dismiss, enabled = !busy) { Text(stringResource(R.string.cancel)) } },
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
