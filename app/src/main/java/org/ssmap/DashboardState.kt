package org.ssmap

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.StateFlow
import org.ssmap.design.screens.statistics.DashboardAnalysis
import org.ssmap.design.screens.statistics.DashboardContent
import org.ssmap.design.screens.statistics.MonthComparison
import org.ssmap.design.screens.statistics.PeriodSelection
import org.ssmap.design.screens.statistics.SportSelection
import org.ssmap.design.screens.statistics.periodLabel

internal val allSports = Sport.entries.toSet()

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

internal enum class DashboardDialog { SPORTS, PERIOD, MONTHS }

@Composable
internal fun StatisticsDashboard(preferences: SharedPreferences, source: StateFlow<Result<StatisticsHistory>?>,
    openWorkout: (Long) -> Unit, retry: () -> Unit,
    summary: @Composable (ProfileSection, Set<Sport>, String) -> Unit) {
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
    val history by source.collectAsStateWithLifecycle()
    val (zone, today) = localCalendar()
    when (dialog) {
        DashboardDialog.MONTHS -> key(history, sports, zone, today) {
            val months by produceState<List<MonthTotals>?>(null) {
                value = history?.getOrNull()?.compareMonths(sports, zone, today)
            }
            MonthComparison(months, history?.isFailure == true, dismiss)
        }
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
        null -> Unit
    }

    var attempt by remember { mutableIntStateOf(0) }
    var preview by remember { mutableStateOf(emptyList<DashboardBlock>()) }
    val regular = (blocks + preview).filter { it.family.section == null }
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
        { if (history?.isFailure == true) retry() else attempt++ }, { dialog = it }, { focus = it }, summary,
        preferences::dashboard, { preview = it }) {
        blocks = it
        preferences.saveDashboard(layout, it)
    }
}
