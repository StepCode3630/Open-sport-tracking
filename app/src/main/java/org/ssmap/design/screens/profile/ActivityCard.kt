package org.ssmap.design.screens.profile

import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.ssmap.*
import org.ssmap.design.components.SportLabel
import org.ssmap.design.components.sport
import org.ssmap.design.preview.ComponentPreview
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.Samples
import org.ssmap.design.theme.Spacing

@Composable
internal fun LibraryCard(item: LibraryItem, mode: LibraryMode, showMap: Boolean,
    metrics: List<SummaryMetric>, preview: LibraryPreview?, onOpen: () -> Unit, onEdit: (() -> Unit)?,
    onExpand: () -> Unit, onFavorite: () -> Unit, departureMeters: Double? = null, chosen: Boolean = false, map: @Composable () -> Unit) {
    val title = item.title(LocalContext.current)
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(colors.surfaceContainerLow)
        .border(1.dp, colors.outlineVariant, MaterialTheme.shapes.medium)
        .clickable(role = Role.Button, onClick = onOpen)) {
        Row(Modifier.padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(top = 10.dp, bottom = 4.dp)) {
                val sport = when (item) {
                    is Workout -> item.sport
                    is ItinerarySummary -> item.profile.sport
                }
                SportLabel(sport) {
                    Text(title, style = MaterialTheme.typography.titleMedium,
                        maxLines = if (showMap) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
                }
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
            }
            if (chosen) Icon(painterResource(R.drawable.ic_check), stringResource(R.string.recording_selected_itinerary))
            if (onEdit != null) IconButton(onClick = onEdit) {
                Icon(painterResource(R.drawable.ic_edit), stringResource(R.string.library_edit_item, title))
            }
            IconToggleButton(checked = item.favorite, onCheckedChange = { onFavorite() }) {
                Icon(painterResource(if (item.favorite) R.drawable.ic_star else R.drawable.ic_star_outline),
                    stringResource(if (item.favorite) R.string.remove_favorite_sport else R.string.add_favorite_sport, title),
                    tint = if (item.favorite) colors.primary else colors.onSurfaceVariant)
            }
            if (mode == LibraryMode.EXPANDABLE) IconButton(onClick = onExpand) {
                Icon(painterResource(R.drawable.ic_chevron_right),
                    stringResource(if (showMap) R.string.library_collapse else R.string.library_expand, title),
                    Modifier.rotate(if (showMap) -90f else 90f))
            }
        }
        if (showMap && item is ItinerarySummary && item.name.isNotBlank()) {
            Text(item.defaultTitle(LocalContext.current), Modifier.padding(horizontal = 14.dp), style = MaterialTheme.typography.bodyMedium)
        }
        if (item.description.isNotBlank()) Text(item.description, Modifier.padding(horizontal = 14.dp),
            maxLines = if (showMap) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        SummaryValues(item, metrics, preview, compact = !showMap)
        if (departureMeters != null) Text(departureDistance(departureMeters),
            Modifier.padding(start = 14.dp, bottom = 10.dp), style = MaterialTheme.typography.bodyMedium)
        if (showMap) map()
    }
}

@Composable
internal fun SummaryValues(item: LibraryItem, metrics: List<SummaryMetric>, preview: LibraryPreview?, compact: Boolean) {
    val workout = item as? Workout
    val running = workout?.sport == Sport.RUNNING
    val alignColumns = !compact && LocalDensity.current.fontScale <= 1.15f
    FlowRow(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 18.dp else 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
        maxItemsInEachRow = 3) {
        for (metric in metrics) {
            val value = when (metric) {
                SummaryMetric.DISTANCE -> distance(item.distanceMeters)
                SummaryMetric.TIME -> workoutDuration(checkNotNull(workout))
                SummaryMetric.AVERAGE -> performance(workout?.averageSpeed, running)
                SummaryMetric.GAIN -> elevation(preview?.gain)
                SummaryMetric.LOSS -> elevation(preview?.loss)
                SummaryMetric.PEAK -> performance(preview?.peak, running)
            }
            val label = stringResource(metric.label(running))
            val short = stringResource(if (running && metric == SummaryMetric.PEAK) R.string.library_best else metric.short)
            val cell = if (alignColumns) Modifier.weight(1f) else Modifier
            Column(cell.clearAndSetSemantics { text = AnnotatedString("$label $value") }) {
                if (!compact) Text(short, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val prefix = compact && (metric == SummaryMetric.GAIN || metric == SummaryMetric.LOSS || metric == SummaryMetric.PEAK)
                Text(if (prefix) "$short $value" else value, style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"))
            }
        }
    }
}

@Composable
internal fun EditLibraryItem(item: LibraryItem, saving: Boolean, dismiss: () -> Unit, save: (String, String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(item.name) }
    var description by rememberSaveable { mutableStateOf(item.description) }
    AlertDialog(onDismissRequest = { if (!saving) dismiss() },
        title = { Text(stringResource(R.string.library_edit)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.panel)) {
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

@ComponentPreview
@Composable
private fun WorkoutCardPreview() = DesignPreview {
    LibraryCard(Samples.workout, LibraryMode.EXPANDABLE, false,
        listOf(SummaryMetric.DISTANCE, SummaryMetric.TIME, SummaryMetric.AVERAGE), null, {}, {}, {}, {}) {}
}

@ComponentPreview
@Composable
private fun ExpandedCardPreview() = DesignPreview {
    val trace = Samples.replay.preview(true)
    LibraryCard(Samples.workout, LibraryMode.MAP, true, listOf(SummaryMetric.DISTANCE, SummaryMetric.GAIN),
        trace, {}, {}, {}, {}) { RouteTrace(trace.trace, null, true) }
}

@ComponentPreview
@Composable
private fun ItinerariesPreview() = DesignPreview {
    val route = ItinerarySummary(2, "Lausanne", "Morges", ItineraryProfile.BIKE, 14300.0, "", "Par le lac", false)
    Column(Modifier.padding(Spacing.page), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LibraryTools(ProfileSection.ROUTES, sampleDisplay(), LibraryQuery(), {}, {})
        LibraryCard(route, LibraryMode.EXPANDABLE, false, listOf(SummaryMetric.DISTANCE), null, {}, {}, {}, {}) {}
    }
}
