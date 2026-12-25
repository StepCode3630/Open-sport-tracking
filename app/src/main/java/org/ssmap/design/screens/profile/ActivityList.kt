package org.ssmap.design.screens.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.ssmap.*
import org.ssmap.design.components.Heading
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.Samples
import org.ssmap.design.preview.ScreenPreview

private val monthFormat = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.FRENCH)

@Composable
internal fun ActivityList(
    section: ProfileSection, query: LibraryQuery, update: (LibraryQuery) -> Unit, display: LibraryOptions,
    onImport: (() -> Unit)?, dated: List<Workout>, undated: List<Workout>, months: Map<YearMonth, List<Workout>>,
    itineraries: List<ItinerarySummary>, failed: Boolean, loading: Boolean,
    suggestions: List<LibraryItem>? = null, entry: @Composable (LibraryItem) -> Unit,
) {
    val favorites = section == ProfileSection.FAVORITES
    val showWorkouts = section != ProfileSection.ROUTES
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (!favorites) item { LibraryTools(section, display, query, update, onImport) }
        if (failed) item { Text(stringResource(R.string.recording_error)) }
        else if (loading) item { Text(stringResource(R.string.loading)) }
        else if (suggestions != null) {
            if (suggestions.isEmpty()) item { Text(stringResource(R.string.no_route_suggestions)) }
            items(suggestions, key = { it.key }) { entry(it) }
        }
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
                    if (searching) TextButton(onClick = { update(LibraryQuery(sort = query.sort, ascending = query.ascending)) }) {
                        Text(stringResource(R.string.map_memories_reset))
                    }
                }
            }
        }
        if (suggestions != null) return@LazyColumn
        if (favorites && (dated.isNotEmpty() || undated.isNotEmpty())) item { Heading(stringResource(R.string.history), true) }
        if (months.isEmpty()) items(dated, key = { it.key }) { entry(it) }
        else months.forEach { (month, workouts) ->
            item { Heading(month.format(monthFormat).replaceFirstChar { it.titlecase(Locale.FRENCH) }, true) }
            items(workouts, key = { it.key }) { entry(it) }
        }
        if (undated.isNotEmpty()) {
            item { Heading(stringResource(R.string.workout_unknown_date), true) }
            items(undated, key = { it.key }) { entry(it) }
        }
        if (favorites && itineraries.isNotEmpty()) item { Heading(stringResource(R.string.itineraries), true) }
        items(itineraries, key = { it.key }) { entry(it) }
    }
}

@ScreenPreview
@Composable
private fun ActivitiesPreview() = DesignPreview {
    ActivityList(ProfileSection.WORKOUTS, LibraryQuery(), {}, sampleDisplay(), {},
        Samples.stats.activities.map { it.workout }, emptyList(), emptyMap(), emptyList(), false, false) {
        LibraryCard(it, LibraryMode.EXPANDABLE, false, listOf(SummaryMetric.DISTANCE, SummaryMetric.TIME), null,
            {}, {}, {}, {}) {}
    }
}
