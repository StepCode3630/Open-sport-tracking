package org.ssmap

import android.content.SharedPreferences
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
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.StateFlow
import org.ssmap.RecordEvent.*
import org.ssmap.design.screens.profile.AddEvent
import org.ssmap.design.screens.profile.ProgressStatus
import org.ssmap.design.screens.profile.RecordDetail
import org.ssmap.design.screens.profile.RecordList
import org.ssmap.design.screens.profile.RecordsSummary
import org.ssmap.design.screens.profile.RemoveRecordDialog
import org.ssmap.design.screens.profile.SummaryHeading

internal val recordCodec = RecordEvents()

internal fun customRecordEvents(sport: Sport, saved: Set<String>) = saved.mapNotNull { key ->
    runCatching { recordCodec.decode(key) }.getOrNull()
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
        preferences.edit { putStringSet("events-${item.name}", events.map(recordCodec::encode).toSet()) }
    }
}

internal typealias RecordHistory = Map<RecordEvent, List<PersonalRecord>>

internal fun RecordHistory.recent() = values.map { it.last() }.sortedByDescending { it.startedAt }.take(3)

@Composable
internal fun ProfileRecords(settings: RecordSettings, source: StateFlow<Result<StatisticsHistory>?>,
    workouts: List<Workout>, openWorkout: (Long) -> Unit, retry: () -> Unit,
    summary: Set<Sport>? = null, title: String = "", showAll: () -> Unit = {}) {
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
        detailKey = recordCodec.encode(record.event)
    }
    if (summary != null) SummaryHeading(R.string.records, R.string.records_all, showAll, title)
    if (results == null) {
        ProgressStatus(data == null, R.string.dashboard_error) {
            if (history?.isFailure == true) retry() else attempt++
        }
        return
    }
    val detail = detailKey?.let { results[detailSport]?.get(recordCodec.decode(it)) }
    if (detail != null) RecordDetail(detail, workouts, openWorkout) { detailKey = null }
    else if (detailKey != null) LaunchedEffect(detailKey) { detailKey = null }
    if (summary != null) {
        RecordsSummary(results, ::open)
        return
    }

    val records = results.getValue(selected)
    val custom = settings.events(selected)
    val all = events.getValue(selected)
    if (adding) AddEvent(selected, all, { adding = false }) {
        settings.save(selected, custom + it)
        adding = false
    }
    val remove = removing?.let(recordCodec::decode)
    if (remove != null) RemoveRecordDialog(remove, { removing = null }) {
        settings.save(selected, custom - remove)
        removing = null
    }
    RecordList(selected, records, all, custom, { selected = it }, { adding = true }, { removing = recordCodec.encode(it) }, ::open)
}
