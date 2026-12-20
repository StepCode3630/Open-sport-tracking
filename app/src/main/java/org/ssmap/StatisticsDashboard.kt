package org.ssmap

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val shortDate = DateTimeFormatter.ofPattern("dd/MM/yy", Locale.FRENCH)
private val allSports = Sport.entries.toSet()

@Composable
internal fun periodLabel(period: StatisticsPeriod?): String = when (period) {
    null -> stringResource(R.string.dashboard_global)
    is StatisticsPeriod.Custom -> stringResource(R.string.dashboard_range,
        period.from.format(shortDate), period.through.format(shortDate))
    else -> stringResource(relativePeriods.getValue(period))
}

@Composable
internal fun localCalendar(): Pair<ZoneId, LocalDate> {
    val context = LocalContext.current
    fun now() = ZoneId.systemDefault().let { it to LocalDate.now(it) }
    var calendar by remember { mutableStateOf(now()) }
    LifecycleResumeEffect(context) {
        calendar = now()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) { calendar = now() }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onPauseOrDispose { context.unregisterReceiver(receiver) }
    }
    return calendar
}

private enum class DashboardDialog { SPORTS, PERIOD, EDIT }

@Composable
internal fun StatisticsDashboard(preferences: SharedPreferences, source: StateFlow<Result<StatisticsHistory>?>,
    openWorkout: (Long) -> Unit, retry: () -> Unit,
    summary: @Composable (ProfileSection, Set<Sport>) -> Unit) {
    var sports by remember {
        val saved = preferences.getStringSet("dashboardSports", null).orEmpty()
        mutableStateOf(allSports.filter { it.name in saved }.toSet().ifEmpty { allSports })
    }
    var period by remember {
        mutableStateOf(decodePeriod(preferences.getString("dashboardPeriod", null)) ?: StatisticsPeriod.ThisWeek)
    }
    val layout = sports.singleOrNull()
    var blocks by remember(layout) { mutableStateOf(preferences.dashboard(layout)) }
    var dialog by rememberSaveable { mutableStateOf<DashboardDialog?>(null) }
    val dismiss = { dialog = null }
    when (dialog) {
        DashboardDialog.SPORTS -> SportSelection(sports, dismiss) { selection ->
            sports = selection
            preferences.edit { putStringSet("dashboardSports", sports.map { it.name }.toSet()) }
            dismiss()
        }
        DashboardDialog.PERIOD -> PeriodSelection(period, false, dismiss) {
            period = requireNotNull(it)
            preferences.edit { putString("dashboardPeriod", period.encodePeriod()) }
            dismiss()
        }
        DashboardDialog.EDIT -> DashboardEditor(layout, blocks, preferences, dismiss) {
            blocks = it
            preferences.saveDashboard(layout, it)
        }
        null -> Unit
    }

    var attempt by remember { mutableIntStateOf(0) }
    val history by source.collectAsStateWithLifecycle()
    val (zone, today) = localCalendar()
    val regular = blocks.filter { it.family.section == null }
    val results = regular.map { it.period ?: period }.distinct().associateWith { range ->
        key(history, sports, zone, today, range, attempt) {
            val stats by produceState<Result<PeriodStatistics>?>(null) {
                val data = history?.getOrNull() ?: return@produceState
                value = try {
                    Result.success(data.calculate(range, sports, zone, today))
                } catch (failure: CancellationException) {
                    throw failure
                } catch (failure: Exception) {
                    Result.failure(failure)
                }
            }
            stats
        }
    }
    var focus by rememberSaveable { mutableStateOf<DashboardFocus?>(null) }
    val selection = focus
    val selectedBlock = blocks.find { it.id == selection?.blockId }
    val sportLabel = if (sports == allSports) stringResource(R.string.dashboard_sports)
        else sports.map { stringResource(it.label) }.joinToString(" + ")
    if (selection != null && selectedBlock != null) {
        val range = selectedBlock.period ?: period
        results[range]?.getOrNull()?.let { stats ->
            DashboardAnalysis(selectedBlock, stats, selection, periodLabel(range), sportLabel,
                { focus = it }, openWorkout)
        }
    }
    DashboardContent(blocks, period, sports, sportLabel, results, history?.isFailure == true,
        { if (history?.isFailure == true) retry() else attempt++ }, { dialog = it }, { focus = it }, summary)
}

@Composable
private fun DashboardContent(
    blocks: List<DashboardBlock>, period: StatisticsPeriod, sports: Set<Sport>, sportLabel: String,
    results: Map<StatisticsPeriod, Result<PeriodStatistics>?>, historyFailed: Boolean,
    retry: () -> Unit, show: (DashboardDialog) -> Unit, select: (DashboardFocus) -> Unit,
    summary: @Composable (ProfileSection, Set<Sport>) -> Unit,
) {
    val regular = blocks.filter { it.family.section == null }
    val empty = results.values.all { result ->
        val stats = result?.getOrNull()
        stats != null && stats.activities.isEmpty() && stats.undatedDistances.isEmpty()
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(Spacing.small)) {
                    if (regular.isNotEmpty() || blocks.isEmpty()) FilterButton(periodLabel(period)) { show(DashboardDialog.PERIOD) }
                    FilterButton(sportLabel) { show(DashboardDialog.SPORTS) }
                }
                FilledTonalIconButton(onClick = { show(DashboardDialog.EDIT) }) {
                    Icon(painterResource(R.drawable.ic_edit), stringResource(R.string.dashboard_edit))
                }
            }
        }
        if (blocks.isEmpty()) item {
            Text(stringResource(R.string.dashboard_empty_layout))
            TextButton(onClick = { show(DashboardDialog.EDIT) }) { Text(stringResource(R.string.dashboard_add)) }
        }
        val failed = historyFailed || results.values.any { it?.isFailure == true }
        if (regular.isNotEmpty() && failed) item {
            Text(stringResource(R.string.dashboard_error))
            TextButton(onClick = { retry() }) {
                Text(stringResource(R.string.dashboard_retry))
            }
        } else if (regular.isNotEmpty() && empty) item {
            Text(stringResource(if (regular.size == blocks.size) R.string.dashboard_empty else R.string.dashboard_empty_periods),
                Modifier.padding(vertical = 24.dp))
        }
        items(blocks, key = { it.id }) { block ->
            val section = block.family.section
            if (section != null) {
                HorizontalDivider()
                Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) { summary(section, sports) }
                return@items
            }
            if (failed || empty) return@items
            val stats = results[block.period ?: period]?.getOrNull()
            if (stats == null) LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 16.dp))
            else DashboardSection(block, stats) { select(it) }
        }
    }
}

@Composable
private fun FilterButton(label: String, action: () -> Unit) {
    TextButton(onClick = action) {
        Text(label, Modifier.weight(1f, fill = false))
        Icon(painterResource(R.drawable.ic_chevron_right), null, Modifier.rotate(90f))
    }
}

@Composable
private fun SportSelection(sports: Set<Sport>, dismiss: () -> Unit, apply: (Set<Sport>) -> Unit) {
    var selected by rememberSaveable { mutableStateOf(sports.toList()) }
    AlertDialog(onDismissRequest = dismiss, title = { Text(stringResource(R.string.dashboard_choose_sports)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                CheckRow(stringResource(R.string.dashboard_sports), selected.size == allSports.size) {
                    selected = if (it) allSports.toList() else emptyList()
                }
                HorizontalDivider()
                for (sport in allSports) CheckRow(stringResource(sport.label), sport in selected) {
                    selected = if (it) selected + sport else selected - sport
                }
            }
        }, confirmButton = {
            TextButton(enabled = selected.isNotEmpty(), onClick = { apply(allSports.intersect(selected.toSet())) }) {
                Text(stringResource(R.string.split_apply))
            }
        }, dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) } })
}

@Composable
internal fun CheckRow(label: String, checked: Boolean, enabled: Boolean = true, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, enabled, Role.Checkbox, onValueChange = change),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.panel)) {
        Checkbox(checked, onCheckedChange = null, enabled = enabled)
        Text(label)
    }
}

@Composable
internal fun PeriodSelection(period: StatisticsPeriod?, allowGlobal: Boolean, dismiss: () -> Unit,
    apply: (StatisticsPeriod?) -> Unit) {
    var custom by rememberSaveable { mutableStateOf(period is StatisticsPeriod.Custom) }
    var from by rememberSaveable { mutableStateOf((period as? StatisticsPeriod.Custom)?.from) }
    var through by rememberSaveable { mutableStateOf((period as? StatisticsPeriod.Custom)?.through) }
    val reversed = from != null && through != null && from!! > through!!
    AlertDialog(onDismissRequest = dismiss, title = { Text(stringResource(R.string.dashboard_period)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                    if (allowGlobal) FilterChip(period == null && !custom, { apply(null) }, { Text(periodLabel(null)) })
                    for (option in relativePeriods.keys) FilterChip(period == option && !custom,
                        { apply(option) }, { Text(periodLabel(option)) })
                    FilterChip(custom, { custom = true }, { Text(stringResource(R.string.dashboard_dates)) })
                }
                if (custom) {
                    FilterDate(R.string.map_memories_from, from, Modifier.fillMaxWidth()) { from = it }
                    FilterDate(R.string.map_memories_until, through, Modifier.fillMaxWidth()) { through = it }
                    if (reversed) Text(stringResource(R.string.map_memories_dates_invalid), color = MaterialTheme.colorScheme.error)
                }
            }
        }, confirmButton = {
            if (custom) TextButton(enabled = from != null && through != null && !reversed,
                onClick = { apply(StatisticsPeriod.Custom(requireNotNull(from), requireNotNull(through))) }) {
                Text(stringResource(R.string.split_apply))
            }
        }, dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) } })
}

@ComponentPreview
@Composable
private fun StatisticsDashboardPreview() = DesignPreview {
    Row {
        FilterButton("Cette semaine") {}
        FilterButton("Tous les sports") {}
    }
}

@Composable
internal fun DashboardSample() {
    val period = StatisticsPeriod.Last7Days
    DashboardContent(listOf(Samples.block, Samples.calendar), period, allSports,
        stringResource(R.string.dashboard_sports), mapOf(period to Result.success(Samples.stats)),
        false, {}, {}, {}) { _, _ -> }
}

@ScreenPreview
@Composable
private fun DashboardPreview() = DesignPreview {
    DashboardSample()
}
