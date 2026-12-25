package org.ssmap

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.ssmap.design.screens.profile.ActivityList
import org.ssmap.design.screens.profile.EditLibraryItem
import org.ssmap.design.screens.profile.LibraryCard
import org.ssmap.design.screens.profile.LibraryOptions

internal val LibraryItem.key get() = if (this is Workout) "workout-$id" else "route-$id"

internal fun LibraryItem.defaultTitle(context: Context) = when (this) {
    is Workout -> context.getString(sport.label)
    is ItinerarySummary -> if (profile == ItineraryProfile.GPX) departure
        else context.getString(R.string.itinerary_between, departure, arrival)
}

internal fun LibraryItem.title(context: Context) = name.ifBlank { defaultTitle(context) }

@Composable
internal fun ProfileLibrary(
    section: ProfileSection,
    saved: SavedWorkouts?,
    routes: List<ItinerarySummary>?,
    database: WorkoutDatabase,
    display: LibraryDisplay,
    maps: LibraryMaps,
    onImport: (() -> Unit)?,
    onOpen: (LibraryItem) -> Unit,
    distances: Map<String, Double>? = null,
    selectedKey: String? = null,
    suggested: List<LibraryItem>? = null,
) {
    val context = LocalContext.current
    val favorites = section == ProfileSection.FAVORITES
    val showWorkouts = section != ProfileSection.ROUTES && suggested == null
    val showRoutes = section != ProfileSection.WORKOUTS && suggested == null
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

    var expanded by rememberSaveable(display.mode(true), display.mode(false)) { mutableStateOf<String?>(null) }
    @Composable
    fun Entry(item: LibraryItem) {
        val mode = display.mode(item is Workout)
        val showMap = mode == LibraryMode.MAP || (mode == LibraryMode.EXPANDABLE && expanded == item.key)
        val selected = if (item is Workout) display.metrics.getValue(item.sport) else listOf(SummaryMetric.DISTANCE)
        val needsTrack = showMap || selected.any { it == SummaryMetric.GAIN || it == SummaryMetric.LOSS || it == SummaryMetric.PEAK }
        val preview = if (needsTrack) key(showMap) {
            produceState<LibraryPreview?>(null, item.key) { value = database.preview(item, showMap) }.value
        } else null
        LibraryCard(item, mode, showMap, item.summary(selected, preview, showMap), preview,
            onOpen = { onOpen(item) }, onEdit = if (distances != null) null else ({ editing = item.key }),
            departureMeters = distances?.get(item.key), chosen = selectedKey == item.key,
            onExpand = { expanded = if (showMap) null else item.key },
            onFavorite = {
                write({
                    when (item) {
                        is Workout -> database.workouts().toggleFavorite(item.id)
                        is ItinerarySummary -> database.itineraries().toggleFavorite(item.id)
                    }
                })
            }) { LibraryMap(preview, maps) }
    }

    val options = LibraryOptions(display.mode(showWorkouts), display.metrics, { display.select(section, it) }, display::save)
    ActivityList(section, query, { query = it }, options, onImport, dated, undated, months, itineraries,
        suggestions = suggested, failed = showWorkouts && saved?.readFailed == true,
        loading = (showWorkouts && saved == null) || (showRoutes && routes == null)) { Entry(it) }
}
