package org.ssmap

import android.content.SharedPreferences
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
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.StateFlow
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.ssmap.RecordEvent.*

private val codec = RecordEvents()

internal fun customRecordEvents(sport: Sport, saved: Set<String>) = saved.mapNotNull { key ->
    runCatching { codec.decode(key) }.getOrNull()
}.toSet() - defaultRecordEvents(sport)

internal class RecordSettings(private val preferences: SharedPreferences) {
    private val custom = mutableStateMapOf<Sport, Set<RecordEvent>>()
    init {
        for (item in Sport.entries) custom[item] = customRecordEvents(item,
            preferences.getStringSet("events-${item.name}", null).orEmpty())
    }

    fun initialSport() = Sport.entries.find { it.name == preferences.getString("recordsSport", null) }
        ?: ProfileIdentity(preferences).favoriteSport ?: Sport.CYCLING

    fun select(item: Sport) = preferences.edit { putString("recordsSport", item.name) }

    fun events(item: Sport) = custom.getValue(item)

    fun save(item: Sport, events: Set<RecordEvent>) {
        custom[item] = events
        preferences.edit { putStringSet("events-${item.name}", events.map(codec::encode).toSet()) }
    }
}

internal typealias RecordHistory = Map<RecordEvent, List<PersonalRecord>>

internal fun RecordHistory.recent() = values.map { it.last() }.sortedByDescending { it.startedAt }.take(3)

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
internal fun ProfileRecords(settings: RecordSettings, source: StateFlow<Result<StatisticsHistory>?>,
    workouts: List<Workout>, openWorkout: (Long) -> Unit, retry: () -> Unit,
    summary: Set<Sport>? = null, showAll: () -> Unit = {}) {
    val history by source.collectAsStateWithLifecycle()
    var selected by rememberSaveable { mutableStateOf(settings.initialSport()) }
    if (summary == null) LaunchedEffect(selected) { settings.select(selected) }
    val sports = summary ?: setOf(selected)
    val events = sports.associateWith { defaultRecordEvents(it) + settings.events(it) }
    var attempt by remember { mutableIntStateOf(0) }
    val data = key(history, events, attempt) {
        produceState<Result<Map<Sport, RecordHistory>>?>(null) {
            val loaded = history ?: return@produceState
            value = try {
                val records = loaded.getOrThrow()
                Result.success(events.mapValues { (sport, targets) -> records.records(sport, targets) })
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                Result.failure(failure)
            }
        }.value
    }
    var detailSport by rememberSaveable { mutableStateOf(selected) }
    var detailKey by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var removing by rememberSaveable { mutableStateOf<String?>(null) }
    val results = data?.getOrNull()
    fun open(record: PersonalRecord) {
        detailSport = record.sport
        detailKey = codec.encode(record.event)
    }
    if (summary != null) ProgressHeading(stringResource(R.string.records)) {
        TextButton(onClick = showAll) { Text(stringResource(R.string.records_all)) }
    }
    if (results == null) {
        if (data == null) LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 16.dp))
        else {
            Caption(stringResource(R.string.dashboard_error))
            TextButton(onClick = { if (history?.isFailure == true) retry() else attempt++ }) {
                Text(stringResource(R.string.dashboard_retry))
            }
        }
        return
    }
    val detail = detailKey?.let { results[detailSport]?.get(codec.decode(it)) }
    if (detail != null) RecordDetail(detail, workouts, openWorkout) { detailKey = null }
    else if (detailKey != null) LaunchedEffect(detailKey) { detailKey = null }
    if (summary != null) {
        Caption(stringResource(R.string.dashboard_all_time))
        if (results.values.all { it.isEmpty() }) Caption(stringResource(R.string.records_empty))
        for ((sport, historyByEvent) in results) if (historyByEvent.isNotEmpty()) {
            ProgressHeading(stringResource(sport.label))
            for (record in historyByEvent.recent()) RecordRow(record.event, record, ::open)
        }
        return
    }

    val records = results.getValue(selected)
    val custom = settings.events(selected)
    val all = events.getValue(selected)
    if (adding) AddEvent(selected, all, { adding = false }) {
        settings.save(selected, custom + it)
        adding = false
    }
    val remove = removing?.let(codec::decode)
    if (remove != null) AlertDialog(onDismissRequest = { removing = null },
        title = { Text(stringResource(R.string.record_stop, remove.title())) },
        text = { Text(stringResource(R.string.record_stop_message)) },
        confirmButton = { TextButton(onClick = {
            settings.save(selected, custom - remove)
            removing = null
        }) { Text(stringResource(R.string.record_remove)) } },
        dismissButton = { TextButton(onClick = { removing = null }) { Text(stringResource(R.string.cancel)) } })
    RecordList(selected, records, all, custom, { selected = it }, { adding = true }, { removing = codec.encode(it) }, ::open)
}

@Composable
private fun RecordList(selected: Sport, records: RecordHistory, all: Set<RecordEvent>, custom: Set<RecordEvent>,
    select: (Sport) -> Unit, add: () -> Unit, remove: (RecordEvent) -> Unit, open: (PersonalRecord) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (sport in Sport.entries) FilterChip(sport == selected, { select(sport) },
                        { Text(stringResource(sport.label)) })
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
            items(group, key = codec::encode) { event ->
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
private fun RecordRow(event: RecordEvent, record: PersonalRecord?, open: (PersonalRecord) -> Unit) {
    ProgressRow(event.title(), record?.let { workoutDate(it.startedAt) },
        if (record == null) stringResource(R.string.no_speed) else event.format(record.value),
        if (record == null) null else ({ open(record) }))
}

@Composable
private fun RecordDetail(records: List<PersonalRecord>, workouts: List<Workout>, open: (Long) -> Unit, dismiss: () -> Unit) {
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
                Caption(stringResource(R.string.dashboard_series, stringResource(best.sport.label), event.title()))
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
                    if (source == null) null else ({ open(source.id) }))
            }
        }
    }
}

@Composable
private fun AddEvent(sport: Sport, events: Set<RecordEvent>, dismiss: () -> Unit, add: (RecordEvent) -> Unit) {
    var metric by rememberSaveable { mutableStateOf(GoalMetric.DISTANCE) }
    ProfileDetail(R.string.record_add, dismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(Spacing.page),
            verticalArrangement = Arrangement.spacedBy(Spacing.gap)) {
            Text(stringResource(sport.label), style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                for (option in listOf(GoalMetric.DISTANCE, GoalMetric.ACTIVE_TIME)) {
                    FilterChip(metric == option, { metric = option }, { Text(stringResource(option.label)) })
                }
            }
            Caption(stringResource(if (metric == GoalMetric.DISTANCE) R.string.record_time_hint else R.string.record_distance_hint))
            val amount = targetFields(metric)
            val event = amount?.let { if (metric == GoalMetric.DISTANCE) Fastest(it) else Farthest(it.toLong()) }
            if (event in events) Text(stringResource(R.string.record_duplicate), color = MaterialTheme.colorScheme.error)
            Button(onClick = { if (event != null) add(event) }, enabled = event != null && event !in events,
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
