package org.ssmap

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val monthFormat = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.FRENCH)
private val LibraryItem.key get() = if (this is Workout) "workout-$id" else "route-$id"

private fun LibraryItem.defaultTitle(context: Context) = when (this) {
    is Workout -> context.getString(sport.label)
    is ItinerarySummary -> if (profile == ItineraryProfile.GPX) departure
        else context.getString(R.string.itinerary_between, departure, arrival)
}

private fun LibraryItem.title(context: Context) = name.ifBlank { defaultTitle(context) }

@Composable
internal fun ProfileLibrary(
    section: ProfileSection,
    saved: SavedWorkouts?,
    routes: List<ItinerarySummary>?,
    database: WorkoutDatabase,
    onImport: () -> Unit,
    onOpen: (LibraryItem) -> Unit,
) {
    val context = LocalContext.current
    val favorites = section == ProfileSection.FAVORITES
    val showWorkouts = section != ProfileSection.ROUTES
    val showRoutes = section != ProfileSection.WORKOUTS
    var query by rememberSaveable { mutableStateOf(LibraryQuery(favorites = favorites)) }
    val zone = ZoneId.systemDefault()
    val (dated, undated) = remember(saved?.history, query, zone) {
        val history = if (showWorkouts) saved?.history.orEmpty() else emptyList()
        query.select(history, zone) { it.title(context) }.partition { it.activityTimeMillis != null }
    }
    val months = remember(dated, query.sort, zone) {
        if (query.sort != LibrarySort.DATE || favorites) emptyMap() else dated.groupBy {
            YearMonth.from(Instant.ofEpochMilli(it.startedAt).atZone(zone))
        }
    }
    val itineraries = remember(routes, query) {
        if (showRoutes) query.select(routes.orEmpty(), zone) { it.title(context) } else emptyList()
    }

    val scope = rememberCoroutineScope()
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    fun write(change: suspend () -> Int, done: () -> Unit = {}) {
        scope.launch {
            try {
                check(change() == 1)
                done()
            } catch (error: CancellationException) {
                throw error
            } catch (_: RuntimeException) {
                Toast.makeText(context, R.string.library_failed, Toast.LENGTH_LONG).show()
            } finally {
                saving = false
            }
        }
    }
    editing?.let { key ->
        val item = saved?.history?.find { it.key == key } ?: routes?.find { it.key == key }
        if (item != null) EditLibraryItem(item, saving, { editing = null }) { name, description ->
            saving = true
            write({
                when (item) {
                    is Workout -> database.workouts().editDetails(item.id, name, description)
                    is ItinerarySummary -> database.itineraries().editDetails(item.id, name, description)
                }
            }) { editing = null }
        }
    }

    val colors = MaterialTheme.colorScheme
    @Composable
    fun Entry(item: LibraryItem) {
        val title = item.title(context)
        Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(colors.surfaceContainerLow)
            .clickable(role = Role.Button) { onOpen(item) }.padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val detail = when (item) {
                    is Workout -> {
                        val date = when {
                            item.activityTimeMillis == null -> stringResource(R.string.gpx_source)
                            item.imported -> stringResource(R.string.gpx_source_date, workoutDateLabel(item))
                            else -> workoutDateLabel(item)
                        }
                        if (item.name.isBlank()) date else stringResource(R.string.recording_status, stringResource(item.sport.label), date)
                    }
                    is ItinerarySummary -> stringResource(item.profile.label)
                }
                Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                if (item.description.isNotBlank()) Text(item.description, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                val distance = distance(item.distanceMeters)
                Text(if (item is Workout) stringResource(R.string.recording_status, distance, workoutDuration(item))
                    else distance, style = MaterialTheme.typography.labelLarge)
            }
            IconButton(onClick = { editing = item.key }) {
                Icon(painterResource(R.drawable.ic_edit), stringResource(R.string.library_edit_item, title))
            }
            IconToggleButton(checked = item.favorite, onCheckedChange = {
                write({
                    when (item) {
                        is Workout -> database.workouts().toggleFavorite(item.id)
                        is ItinerarySummary -> database.itineraries().toggleFavorite(item.id)
                    }
                })
            }) {
                Icon(painterResource(if (item.favorite) R.drawable.ic_star else R.drawable.ic_star_outline),
                    stringResource(if (item.favorite) R.string.remove_favorite_sport else R.string.add_favorite_sport, title),
                    tint = if (item.favorite) colors.primary else colors.onSurfaceVariant)
            }
        }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (!favorites) item { LibraryTools(showWorkouts, query, { query = it }, onImport) }
        if (showWorkouts && saved?.readFailed == true) item { Text(stringResource(R.string.recording_error)) }
        else if ((showWorkouts && saved == null) || (showRoutes && routes == null)) item { Text(stringResource(R.string.loading)) }
        else if (dated.isEmpty() && undated.isEmpty() && itineraries.isEmpty()) {
            item {
                Column(Modifier.padding(vertical = 16.dp)) {
                    val searching = query.filtered || (query.favorites && !favorites) || query.text.isNotBlank()
                    Text(stringResource(when {
                        searching -> R.string.library_no_results
                        favorites -> R.string.library_no_favorites
                        showWorkouts -> R.string.history_empty
                        else -> R.string.itineraries_empty
                    }))
                    if (searching) TextButton(onClick = { query = LibraryQuery(sort = query.sort, ascending = query.ascending) }) {
                        Text(stringResource(R.string.map_memories_reset))
                    }
                }
            }
        }
        if (favorites && (dated.isNotEmpty() || undated.isNotEmpty())) item { Heading(stringResource(R.string.history), true) }
        if (months.isEmpty()) items(dated, key = { it.key }) { Entry(it) }
        else months.forEach { (month, workouts) ->
            item { Heading(month.format(monthFormat).replaceFirstChar { it.titlecase(Locale.FRENCH) }, true) }
            items(workouts, key = { it.key }) { Entry(it) }
        }
        if (undated.isNotEmpty()) {
            item { Heading(stringResource(R.string.workout_unknown_date), true) }
            items(undated, key = { it.key }) { Entry(it) }
        }
        if (favorites && itineraries.isNotEmpty()) item { Heading(stringResource(R.string.itineraries), true) }
        items(itineraries, key = { it.key }) { Entry(it) }
    }
}

@Composable
private fun EditLibraryItem(item: LibraryItem, saving: Boolean, dismiss: () -> Unit, save: (String, String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(item.name) }
    var description by rememberSaveable { mutableStateOf(item.description) }
    AlertDialog(onDismissRequest = { if (!saving) dismiss() },
        title = { Text(stringResource(R.string.library_edit)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it }, singleLine = true, enabled = !saving,
                    label = { Text(stringResource(R.string.library_name)) },
                    placeholder = { Text(item.defaultTitle(LocalContext.current)) })
                OutlinedTextField(description, { description = it }, minLines = 3, maxLines = 6, enabled = !saving,
                    label = { Text(stringResource(R.string.library_description)) })
            }
        },
        confirmButton = {
            TextButton(onClick = { save(name.trim(), description.trim()) }, enabled = !saving) {
                Text(stringResource(R.string.profile_save))
            }
        },
        dismissButton = { TextButton(onClick = dismiss, enabled = !saving) { Text(stringResource(R.string.cancel)) } })
}
