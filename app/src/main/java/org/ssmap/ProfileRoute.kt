package org.ssmap

import android.content.Context
import android.net.Uri
import android.util.Xml
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.ssmap.design.screens.profile.ArchiveConfirmation
import org.ssmap.design.screens.profile.ArchiveSettings
import org.ssmap.design.screens.profile.StravaConfirmation
import org.ssmap.design.screens.profile.ImportProgressDialog
import org.ssmap.design.screens.profile.WorkoutAction
import org.ssmap.design.screens.profile.WorkoutActionDialog
import org.ssmap.design.screens.profile.WorkoutPage
import org.xmlpull.v1.XmlPullParserException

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

    val openRoute = rememberRouteImport(database) { busy = it }
    if (busy && action == null) ImportProgressDialog()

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
        WorkoutPage(selected.id, importedId == selected.id) {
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
        val routes by itineraries.collectAsStateWithLifecycle(initialValue = null)
        val maps = remember { LibraryMaps() }
        ProfileNavigation(preferences) { section, navigate ->
            libraries.SaveableStateProvider(section.name) {
                fun openWorkout(id: Long) {
                    openedId = id
                    openedFrom = section
                    onSelect(id)
                }
                @Composable fun progress(target: ProfileSection, sports: Set<Sport>?, title: String = "") {
                    val history = saved?.history.orEmpty()
                    if (target == ProfileSection.RECORDS) {
                        ProfileRecords(records, statistics, history, ::openWorkout, { attempt++ }, sports, title) { navigate(target) }
                    } else {
                        ProfileGoals(monthlyGoals, history, ::openWorkout, sports, title) { navigate(target) }
                    }
                }
                if (section == ProfileSection.STATISTICS) {
                    StatisticsDashboard(preferences, statistics, ::openWorkout, { attempt++ }) { target, sports, title ->
                        progress(target, sports, title)
                    }
                    return@SaveableStateProvider
                }
                if (section == ProfileSection.RECORDS || section == ProfileSection.GOALS) {
                    progress(section, null)
                    return@SaveableStateProvider
                }
                ProfileLibrary(section, saved, routes, database, display, maps, onImport = {
                    if (section == ProfileSection.ROUTES) openRoute()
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
    val sport = newSport
    val canSubmit = when (currentAction) {
        WorkoutAction.EDIT -> sport != null && sport != selected?.sport
        WorkoutAction.DELETE -> failed || deletion != null
        WorkoutAction.IMPORT -> sport != null
    }
    WorkoutActionDialog(currentAction, selected, newSport, { newSport = it }, busy, failed, canSubmit,
        deletion?.records?.size, deletion?.goalIds?.size, keepRecords, keepGoals,
        { keepRecords = it }, { keepGoals = it }, ::dismiss) {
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
    }
}

@Composable
internal fun rememberRouteImport(database: WorkoutDatabase, setBusy: (Boolean) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val openRoute = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            setBusy(true)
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
                setBusy(false)
            }
        }
    }
    return { openRoute.launch(arrayOf("*/*")) }
}

@Composable
internal fun ArchiveActions(
    content: @Composable (Boolean, String?, () -> Unit, () -> Unit, () -> Unit) -> Unit = { busy, message, export, restore, strava ->
        ArchiveSettings(busy, message, export, restore, strava)
    },
) {
    val context = LocalContext.current
    val app = context.applicationContext as TrackingApp
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    var pending by remember { mutableStateOf<Pair<ArchivePlan, CompletableDeferred<Boolean>>?>(null) }
    pending?.let { (plan, decision) ->
        ArchiveConfirmation(plan) { confirmed ->
            pending = null
            decision.complete(confirmed)
        }
    }

    var strava by remember { mutableStateOf<Pair<List<StravaRow>, CompletableDeferred<Set<Int>>>?>(null) }
    strava?.let { (rows, decision) ->
        StravaConfirmation(rows) { confirmed ->
            strava = null
            decision.complete(confirmed)
        }
    }

    fun transfer(uri: Uri?, restore: Boolean, fromStrava: Boolean = false) {
        if (uri == null || busy) return
        busy = true
        message = null
        scope.launch {
            try {
                message = withContext(Dispatchers.IO) {
                    val file = File.createTempFile("library-", ".ost", app.cacheDir)
                    try {
                        if (restore) {
                            checkNotNull(app.contentResolver.openInputStream(uri)).use { it.copyArchiveTo(file) }
                            if (fromStrava) {
                                val rows = scanStrava(file, app.database.workouts().stravaStarts(), Xml::newPullParser)
                                val answer = CompletableDeferred<Set<Int>>()
                                withContext(Dispatchers.Main) { strava = rows to answer }
                                val selected = answer.await()
                                if (selected.isEmpty()) return@withContext null
                                val added = app.importStrava(file, rows, selected, Xml::newPullParser)
                                return@withContext context.getString(R.string.strava_success, added)
                            }
                            val plan = app.previewArchive(file)
                            val decision = CompletableDeferred<Boolean>()
                            withContext(Dispatchers.Main) { pending = plan to decision }
                            if (decision.await()) context.getString(R.string.archive_restored, app.restoreArchive(file, plan))
                            else null
                        } else {
                            app.database.exportArchive(file)
                            checkNotNull(app.contentResolver.openOutputStream(uri, "wt")).use { output ->
                                file.inputStream().use { it.copyTo(output) }
                            }
                            context.getString(R.string.archive_exported)
                        }
                    } finally {
                        file.delete()
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                message = context.getString(when {
                    fromStrava -> R.string.strava_error
                    restore -> R.string.archive_restore_error
                    else -> R.string.archive_export_error
                })
            } finally {
                busy = false
            }
        }
    }

    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) {
        transfer(it, false)
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { transfer(it, true) }
    val zip = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { transfer(it, true, true) }
    content(busy, message,
        { export.launch("OpenSportTracking.ost") }, { restore.launch(arrayOf("*/*")) },
        { zip.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) })
}
