package org.ssmap.design.screens.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.ssmap.design.components.PrimaryButton
import org.ssmap.*
import org.ssmap.RecordEvent.*
import org.ssmap.design.components.SportIcon
import org.ssmap.design.components.SportLabel
import org.ssmap.design.preview.ComponentPreview
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.Samples
import org.ssmap.design.preview.ScreenPreview
import org.ssmap.design.screens.statistics.Caption
import org.ssmap.design.screens.statistics.Plot
import org.ssmap.design.screens.statistics.PointControls
import org.ssmap.design.theme.Spacing

@Composable
internal fun RemoveRecordDialog(remove: RecordEvent, dismiss: () -> Unit, confirm: () -> Unit) {
    AlertDialog(onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.record_stop, remove.title())) },
        text = { Text(stringResource(R.string.record_stop_message)) },
        confirmButton = { TextButton(onClick = confirm) { Text(stringResource(R.string.record_remove)) } },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) } })
}

@Composable
private fun RecordEvent.title() = when (this) {
    LongestDistance -> stringResource(R.string.distance)
    LongestActiveTime -> stringResource(R.string.active_time)
    GreatestAscent -> stringResource(R.string.replay_elevation_gain)
    is Fastest -> stringResource(R.string.record_fastest, targetNumber(GoalMetric.DISTANCE, meters))
    is Farthest -> stringResource(R.string.record_farthest, duration(millis))
}

@Composable
private fun RecordEvent.format(value: Long) = when (this) {
    LongestActiveTime, is Fastest -> duration(value * 1000)
    GreatestAscent -> stringResource(R.string.replay_elevation_value, value)
    else -> stringResource(R.string.distance_value, targetNumber(GoalMetric.DISTANCE, value.toDouble()))
}

@Composable
internal fun RecordList(selected: Sport, records: RecordHistory, all: Set<RecordEvent>, custom: Set<RecordEvent>,
    select: (Sport) -> Unit, add: () -> Unit, remove: (RecordEvent) -> Unit, open: (PersonalRecord) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (sport in Sport.entries) FilterChip(sport == selected, { select(sport) },
                        { Text(stringResource(sport.label)) }, leadingIcon = { SportIcon(sport) })
                }
                FilledTonalIconButton(onClick = add) {
                    Icon(painterResource(R.drawable.ic_add), stringResource(R.string.record_add))
                }
            }
            if (records.isEmpty()) Caption(stringResource(R.string.records_empty))
        }
        val groups = listOf(
            R.string.records_whole to listOf(LongestDistance, LongestActiveTime, GreatestAscent),
            R.string.records_fastest to all.filterIsInstance<Fastest>().sortedBy { it.meters },
            R.string.records_farthest to all.filterIsInstance<Farthest>().sortedBy { it.millis },
        )
        for ((heading, group) in groups) {
            item { ProgressHeading(stringResource(heading)) }
            items(group, key = recordCodec::encode) { event ->
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { RecordRow(event, records[event]?.last(), open) }
                    if (event in custom) IconButton(onClick = { remove(event) }) {
                        Icon(painterResource(R.drawable.ic_remove), stringResource(R.string.record_stop, event.title()))
                    }
                }
            }
        }
    }
}

@Composable
internal fun RecordRow(event: RecordEvent, record: PersonalRecord?, open: (PersonalRecord) -> Unit) {
    ProgressRow(event.title(), record?.let { workoutDate(it.startedAt) },
        if (record == null) stringResource(R.string.no_speed) else event.format(record.value),
        if (record == null) null else ({ open(record) }))
}

@Composable
internal fun RecordDetail(records: List<PersonalRecord>, workouts: List<Workout>, open: (Long) -> Unit, dismiss: () -> Unit) {
    val best = records.last()
    val event = best.event
    val sources = remember(workouts) { workouts.associateBy { it.id } }
    val zone = localCalendar().first
    val date = DateTimeFormatter.ofPattern("dd/MM/yy", Locale.FRENCH).withZone(zone)
    val values = records.map { it.value.toDouble() }
    var selected by rememberSaveable { mutableStateOf<Long?>(null) }
    val index = records.indexOfFirst { it.value == selected }.takeIf { it >= 0 } ?: records.lastIndex
    ProfileDetail(R.string.record_progression, dismiss) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
            item {
                SportLabel(best.sport) { Caption(stringResource(R.string.dashboard_series, stringResource(best.sport.label), event.title())) }
                Text(event.format(best.value), style = MaterialTheme.typography.headlineMedium)
                if (records.size > 1) {
                    fun select(i: Int) { selected = records[i].value }
                    Plot(DashboardChart.LINE, values, { date.format(Instant.ofEpochMilli(records[it].startedAt)) },
                        true, index, ::select) { event.format(it.toLong()) }
                    PointControls(index, values, ::select) {
                        stringResource(R.string.dashboard_series, workoutDate(records[it].startedAt), event.format(records[it].value))
                    }
                }
            }
            items(records.asReversed(), key = { it.value }) { record ->
                HorizontalDivider()
                val source = sources[record.workoutId]
                val label = if (record.workoutId == null) stringResource(R.string.record_kept)
                    else source?.name.orEmpty().ifBlank { stringResource(record.sport.label) }
                ProgressRow(label, workoutDate(record.startedAt), event.format(record.value),
                    if (source == null) null else ({ open(source.id) }), record.sport)
            }
        }
    }
}

@Composable
internal fun AddEvent(sport: Sport, events: Set<RecordEvent>, dismiss: () -> Unit, add: (RecordEvent) -> Unit) {
    var metric by rememberSaveable { mutableStateOf(GoalMetric.DISTANCE) }
    ProfileDetail(R.string.record_add, dismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(Spacing.page),
            verticalArrangement = Arrangement.spacedBy(Spacing.gap)) {
            SportLabel(sport) { Text(stringResource(sport.label), style = MaterialTheme.typography.titleMedium) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                for (option in listOf(GoalMetric.DISTANCE, GoalMetric.ACTIVE_TIME)) {
                    FilterChip(metric == option, { metric = option }, { Text(stringResource(option.label)) })
                }
            }
            Caption(stringResource(if (metric == GoalMetric.DISTANCE) R.string.record_time_hint else R.string.record_distance_hint))
            val amount = targetFields(metric)
            val event = amount?.let { if (metric == GoalMetric.DISTANCE) Fastest(it) else Farthest(it.toLong()) }
            if (event in events) Text(stringResource(R.string.record_duplicate), color = MaterialTheme.colorScheme.error)
            PrimaryButton(onClick = { if (event != null) add(event) }, enabled = event != null && event !in events,
                modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.profile_save))
            }
        }
    }
}

@ComponentPreview
@Composable
private fun ProfileRecordsPreview() = DesignPreview {
    val event = RecordEvent.Fastest(5000.0)
    RecordRow(event, PersonalRecord(event, Sport.CYCLING, 840, Samples.workout.startedAt, 1)) {}
}

@ScreenPreview
@Composable
private fun RecordsPreview() = DesignPreview {
    val record = PersonalRecord(LongestDistance, Sport.CYCLING, 5400, Samples.workout.startedAt, 1)
    RecordList(record.sport, mapOf(record.event to listOf(record)), defaultRecordEvents(record.sport),
        emptySet(), {}, {}, {}, {})
}

@Composable
internal fun RecordsSummary(results: Map<Sport, RecordHistory>, open: (PersonalRecord) -> Unit) {
    Caption(stringResource(R.string.dashboard_all_time))
    if (results.values.all { it.isEmpty() }) Caption(stringResource(R.string.records_empty))
    for ((sport, historyByEvent) in results) if (historyByEvent.isNotEmpty()) {
        ProgressHeading(stringResource(sport.label), sport)
        for (record in historyByEvent.recent()) RecordRow(record.event, record, open)
    }
}
