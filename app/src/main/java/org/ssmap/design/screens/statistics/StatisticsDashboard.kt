package org.ssmap.design.screens.statistics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.ssmap.*
import org.ssmap.design.components.SportLabel
import org.ssmap.design.preview.ComponentPreview
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.Samples
import org.ssmap.design.preview.ScreenPreview
import org.ssmap.design.screens.map.FilterDate
import org.ssmap.design.theme.Spacing

private val shortDate = DateTimeFormatter.ofPattern("dd/MM/yy", Locale.FRENCH)

@Composable
internal fun periodLabel(period: StatisticsPeriod?): String = when (period) {
    null -> stringResource(R.string.dashboard_global)
    is StatisticsPeriod.Custom -> stringResource(R.string.dashboard_range,
        period.from.format(shortDate), period.through.format(shortDate))
    else -> stringResource(relativePeriods.getValue(period))
}

@Composable
internal fun DashboardContent(
    blocks: List<DashboardBlock>, period: StatisticsPeriod, sports: Set<Sport>, sportLabel: String,
    results: Map<StatisticsPeriod, Result<PeriodStatistics>?>, historyFailed: Boolean,
    retry: () -> Unit, show: (DashboardDialog) -> Unit, select: (DashboardFocus) -> Unit,
    summary: @Composable (ProfileSection, Set<Sport>, String) -> Unit,
    loadLayout: (Sport?) -> List<DashboardBlock>, preview: (List<DashboardBlock>) -> Unit,
    save: (List<DashboardBlock>) -> Unit,
) {
    val visible = blocks.filterNot { it.hidden }
    val regular = visible.filter { it.family.section == null }
    val empty = regular.all { block ->
        val result = results[block.period ?: period]
        val stats = result?.getOrNull()
        stats != null && stats.activities.isEmpty() && stats.undatedDistances.isEmpty()
    }
    val failed = historyFailed || regular.any { results[it.period ?: period]?.isFailure == true }
    DashboardEditor(sports.singleOrNull(), blocks, loadLayout, preview, save, empty || failed,
        header = { edit ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(Spacing.small)) {
                    if (regular.isNotEmpty() || visible.isEmpty()) FilterButton(periodLabel(period)) { show(DashboardDialog.PERIOD) }
                    FilterButton(sportLabel, sports.singleOrNull()) { show(DashboardDialog.SPORTS) }
                }
                FilledTonalIconButton(onClick = edit) {
                    Icon(painterResource(R.drawable.ic_edit), stringResource(R.string.dashboard_edit))
                }
            }
            TextButton(onClick = { show(DashboardDialog.MONTHS) }) {
                Text(stringResource(R.string.dashboard_compare_months))
            }
            if (visible.isEmpty()) {
                Text(stringResource(R.string.dashboard_empty_layout))
                TextButton(onClick = edit) { Text(stringResource(R.string.dashboard_add)) }
            }
            if (regular.isNotEmpty() && failed) {
                Text(stringResource(R.string.dashboard_error))
                TextButton(onClick = { retry() }) {
                    Text(stringResource(R.string.dashboard_retry))
                }
            } else if (regular.isNotEmpty() && empty) {
                Text(stringResource(if (regular.size == visible.size) R.string.dashboard_empty else R.string.dashboard_empty_periods),
                    Modifier.padding(vertical = 24.dp))
            }
        }) { block ->
        val section = block.family.section
        val stats = results[block.period ?: period]
        when {
            section != null -> {
                HorizontalDivider()
                Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) { summary(section, sports, block.title) }
            }
            historyFailed || stats?.isFailure == true -> Text(stringResource(R.string.dashboard_error))
            stats == null -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 16.dp))
            else -> DashboardSection(block, stats.getOrThrow(), select)
        }
    }
}

@Composable
private fun FilterButton(label: String, sport: Sport? = null, action: () -> Unit) {
    TextButton(onClick = action) {
        SportLabel(sport, Modifier.weight(1f, fill = false)) { Text(label) }
        Icon(painterResource(R.drawable.ic_chevron_right), null, Modifier.rotate(90f))
    }
}

@Composable
internal fun SportSelection(sports: Set<Sport>, dismiss: () -> Unit, apply: (Set<Sport>) -> Unit) {
    var selected by rememberSaveable { mutableStateOf(sports.toList()) }
    AlertDialog(onDismissRequest = dismiss, title = { Text(stringResource(R.string.dashboard_choose_sports)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                CheckRow(stringResource(R.string.dashboard_sports), selected.size == allSports.size) {
                    selected = if (it) allSports.toList() else emptyList()
                }
                HorizontalDivider()
                for (sport in allSports) CheckRow(stringResource(sport.label), sport in selected, sport = sport) {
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
internal fun CheckRow(label: String, checked: Boolean, enabled: Boolean = true, sport: Sport? = null, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, enabled, Role.Checkbox, onValueChange = change),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.panel)) {
        Checkbox(checked, onCheckedChange = null, enabled = enabled)
        SportLabel(sport) { Text(label) }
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
        false, {}, {}, {}, { _, _, _ -> }, { defaultDashboard }, {}, {})
}

@ScreenPreview
@Composable
private fun DashboardPreview() = DesignPreview {
    DashboardSample()
}

@Composable
internal fun MonthComparison(months: List<MonthTotals>?, failed: Boolean, dismiss: () -> Unit) {
    AlertDialog(onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.dashboard_compare_months)) },
        text = {
            when {
                failed -> Text(stringResource(R.string.dashboard_error))
                months == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                else -> Column(Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
                    val date = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.FRENCH)
                    for (sport in months.first().sports.keys) {
                        SportLabel(sport) {
                            Text(stringResource(sport.label), style = MaterialTheme.typography.titleMedium)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.small)) {
                            for (month in months) {
                                val totals = month.sports.getValue(sport)
                                Column(Modifier.weight(1f)) {
                                    Text(if (month.through.dayOfMonth == 1) month.through.format(date)
                                        else stringResource(R.string.dashboard_month_span, month.through.format(date)),
                                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                    Text(stringResource(R.string.dashboard_month_count, totals.count))
                                    Text(distance(totals.distanceMeters))
                                    Text(if (totals.count == 0) duration(0) else totals.activeMillis?.let(::duration)
                                        ?: stringResource(R.string.no_speed))
                                }
                            }
                        }
                        HorizontalDivider()
                    }
                    Text(stringResource(R.string.dashboard_month_hint), style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.itinerary_close)) } })
}

@ComponentPreview
@Composable
private fun MonthComparisonPreview() = DesignPreview {
    val day = java.time.LocalDate.of(2026, 1, 14)
    MonthComparison(listOf(MonthTotals(day, mapOf(Sport.RUNNING to ActivityTotals(3, 13200.0, 4200000L))),
        MonthTotals(day.minusMonths(1), mapOf(Sport.RUNNING to ActivityTotals()))), false, {})
}
