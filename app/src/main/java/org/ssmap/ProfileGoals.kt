package org.ssmap

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.floor

private val monthFormat = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.FRENCH)
private val dayFormat = DateTimeFormatter.ofPattern("d MMMM", Locale.FRENCH)
internal fun YearMonth.label() = format(monthFormat)
private val MonthlyGoal.key get() = "$seriesId/$month"
private enum class GoalAction { CREATE, EDIT, REMOVE }

internal fun MonthlyGoal.scheduledChange(goals: List<GoalProgress>, current: YearMonth): MonthlyGoal? {
    if (editable(current)) return this
    if (!recurring || month != current || result != null) return null
    return goals.firstOrNull { it.goal.seriesId == seriesId && it.goal.editable(current) }?.goal
}

@Composable
private fun GoalMetric.format(amount: Double, precision: Double? = null): String = when (this) {
    GoalMetric.DISTANCE, GoalMetric.ASCENT -> {
        val unit = if (this == GoalMetric.DISTANCE) R.string.distance_value else R.string.target_metres
        val measured = if (precision == null) amount else {
            val digits = BigDecimal.valueOf(precision).stripTrailingZeros().scale().coerceAtLeast(0)
            BigDecimal.valueOf(amount).setScale(digits, RoundingMode.DOWN).toDouble()
        }
        stringResource(unit, targetNumber(this, measured))
    }
    GoalMetric.ACTIVE_TIME -> duration(amount.toLong())
    else -> amount.toLong().toString()
}

@Composable
internal fun ProfileGoals(store: MonthlyGoalStore, workouts: List<Workout>, openWorkout: (Long) -> Unit,
    summary: Set<Sport>?, showAll: () -> Unit) {
    val calendar = localCalendar()
    val current = YearMonth.from(calendar.second)
    var attempt by remember { mutableIntStateOf(0) }
    val flow = remember(store, calendar, attempt) {
        store.observeProgress().map { Result.success(it) }.catch { emit(Result.failure(it)) }
    }
    val loaded by key(flow) { flow.collectAsStateWithLifecycle(initialValue = null) }
    val goals = loaded?.getOrNull()
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var action by rememberSaveable { mutableStateOf<GoalAction?>(null) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    if (summary != null) ProgressHeading(stringResource(R.string.goals)) {
        TextButton(onClick = showAll) { Text(stringResource(R.string.goals_all)) }
    }
    if (goals == null) {
        if (loaded == null) LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 16.dp))
        else {
            Caption(stringResource(R.string.goals_error))
            TextButton(onClick = { attempt++ }) { Text(stringResource(R.string.dashboard_retry)) }
        }
        return
    }
    fun dismiss() {
        action = null
        failed = false
    }
    fun submit(work: suspend () -> Boolean) {
        if (busy) return
        busy = true
        failed = false
        scope.launch {
            try {
                if (work()) {
                    if (action == GoalAction.REMOVE && selected == editing) selected = null
                    dismiss()
                } else failed = true
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                failed = true
            } finally {
                busy = false
            }
        }
    }
    val focus = goals.find { it.goal.key == selected }
    fun select(row: GoalProgress) { selected = row.goal.key }
    if (focus != null) key(focus.goal.key) {
        GoalDetail(focus, goals, current, workouts, openWorkout, ::select, { selected = null }) { mode, goal ->
            editing = goal.key
            action = mode
        }
    }
    val goal = goals.find { it.goal.key == editing }?.goal
    val cancel = { if (!busy) dismiss() }
    when (action) {
        GoalAction.CREATE -> GoalEditor(null, current, busy, failed, cancel) { month, target, recurring ->
            submit { store.create(month, target, recurring); true }
        }
        GoalAction.EDIT -> if (goal != null && goal.editable(current)) {
            GoalEditor(goal, current, busy, failed, cancel) { _, target, _ -> submit { store.edit(goal, target) } }
        } else GoalChanged(cancel)
        GoalAction.REMOVE -> if (goal != null && goal.removable(current)) {
            val label = if (goal.recurring) R.string.goal_stop else R.string.goal_remove
            AlertDialog(onDismissRequest = cancel, title = { Text(stringResource(label)) },
                text = {
                    Column {
                        Text(stringResource(if (goal.recurring) R.string.goal_stop_message else R.string.goal_remove_message,
                            goal.month.label(), stringResource(goal.target.metric.label),
                            stringResource(goal.target.sport?.label ?: R.string.dashboard_sports),
                            goal.target.metric.format(goal.target.amount)))
                        if (failed) Text(stringResource(R.string.goal_failed), color = MaterialTheme.colorScheme.error)
                    }
                }, confirmButton = {
                    TextButton(onClick = { submit { store.remove(goal) } }, enabled = !busy) {
                        Text(stringResource(label), color = MaterialTheme.colorScheme.error)
                    }
                }, dismissButton = { TextButton(onClick = cancel, enabled = !busy) { Text(stringResource(R.string.cancel)) } })
        } else GoalChanged(cancel)
        null -> Unit
    }
    if (summary != null) {
        Caption(current.label())
        val rows = goals.filter { it.visibleIn(current, summary) }
        if (rows.isEmpty()) Caption(stringResource(R.string.goals_none_current))
        for (row in rows) GoalRow(row, ::select)
        return
    }
    GoalList(goals, current, ::select) { action = GoalAction.CREATE }
}

@Composable
private fun GoalList(goals: List<GoalProgress>, current: YearMonth, select: (GoalProgress) -> Unit, create: () -> Unit) {
    val grouped = goals.groupBy { it.goal.month }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
        item {
            ProgressHeading(stringResource(R.string.dashboard_series, stringResource(R.string.dashboard_current), current.label())) {
                FilledTonalIconButton(onClick = create) {
                    Icon(painterResource(R.drawable.ic_add), stringResource(R.string.goal_create))
                }
            }
            if (current !in grouped) Caption(stringResource(R.string.goals_none_current))
            if (goals.isEmpty()) TextButton(onClick = create) { Text(stringResource(R.string.goal_create)) }
        }
        fun LazyListScope.rows(month: YearMonth) {
            items(grouped[month].orEmpty(), key = { it.goal.key }) { row -> GoalRow(row, select) }
        }
        rows(current)
        for ((heading, months) in listOf(
            R.string.goals_future to grouped.keys.filter { it > current }.sorted(),
            R.string.goals_history to grouped.keys.filter { it < current }.sortedDescending(),
        )) {
            if (months.isNotEmpty()) item { ProgressHeading(stringResource(heading)) }
            for (month in months) {
                item { Caption(month.label()) }
                rows(month)
            }
        }
    }
}

@Composable
private fun GoalChanged(dismiss: () -> Unit) {
    AlertDialog(onDismissRequest = dismiss, text = { Text(stringResource(R.string.goal_changed)) },
        confirmButton = { TextButton(onClick = dismiss) { Text(stringResource(android.R.string.ok)) } })
}

@Composable
private fun GoalRow(row: GoalProgress, open: ((GoalProgress) -> Unit)? = null, month: Boolean = false) {
    val goal = row.goal
    val target = goal.target
    val link = if (open == null) Modifier else Modifier.clickable(role = Role.Button) { open(row) }
    val state = when {
        !goal.started -> R.string.goals_future
        goal.pendingDay != null -> R.string.goal_pending
        row.reached -> R.string.goal_met
        goal.result != null -> R.string.goal_missed
        else -> R.string.dashboard_current
    }
    if (open != null) HorizontalDivider()
    Row(Modifier.fillMaxWidth().then(link).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.gap)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (month) Caption(goal.month.label())
            Text(stringResource(R.string.dashboard_series, stringResource(target.metric.label),
                stringResource(target.sport?.label ?: R.string.dashboard_sports)), style = MaterialTheme.typography.titleMedium)
            val amount = target.metric.format(target.amount)
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically) {
                Text(if (goal.started) stringResource(R.string.goal_progress, target.metric.format(row.value, target.amount), amount) else amount,
                    Modifier.padding(end = 8.dp), style = MaterialTheme.typography.titleLarge)
                if (goal.started) Caption(stringResource(R.string.track_share, floor(row.value * 100 / target.amount).toInt()))
            }
            if (goal.started) LinearProgressIndicator(progress = { (row.value / target.amount).toFloat().coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth())
            Caption(stringResource(R.string.dashboard_series, stringResource(state),
                stringResource(if (goal.recurring) R.string.goal_recurring else R.string.goal_once)))
        }
        if (open != null) Icon(painterResource(R.drawable.ic_chevron_right), null)
    }
}

@Composable
private fun GoalDetail(row: GoalProgress, goals: List<GoalProgress>, current: YearMonth, workouts: List<Workout>,
    open: (Long) -> Unit, select: (GoalProgress) -> Unit, dismiss: () -> Unit, manage: (GoalAction, MonthlyGoal) -> Unit) {
    val goal = row.goal
    val scheduled = goal.scheduledChange(goals, current)
    val removable = if (goal.recurring) scheduled else goal.takeIf { it.removable(current) }
    val others = goals.filter { it.goal.seriesId == goal.seriesId && it.goal.month != goal.month }
    val sources = remember(workouts) { workouts.associateBy { it.id } }
    ProfileDetail(R.string.goal_detail, dismiss) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
            item {
                ProgressHeading(goal.month.label()) {
                    if (scheduled != null) IconButton(onClick = { manage(GoalAction.EDIT, scheduled) }) {
                        Icon(painterResource(R.drawable.ic_edit), stringResource(R.string.goal_edit))
                    }
                    if (removable != null) IconButton(onClick = { manage(GoalAction.REMOVE, removable) }) {
                        Icon(painterResource(R.drawable.ic_delete),
                            stringResource(if (goal.recurring) R.string.goal_stop else R.string.goal_remove))
                    }
                }
                GoalRow(row)
                when {
                    goal.pendingDay != null -> Caption(stringResource(R.string.goal_pending_message))
                    goal.result != null -> Caption(stringResource(R.string.goal_frozen))
                    goal.started && scheduled != null -> Caption(stringResource(R.string.goal_future_changes, scheduled.month.label()))
                    goal.started && goal.recurring -> Caption(stringResource(R.string.goal_stopped))
                    goal.started -> Caption(stringResource(R.string.goal_locked))
                }
            }
            if (goal.started && goal.pendingDay == null && goal.result == null) {
                item {
                    ProgressHeading(stringResource(R.string.goal_sources))
                    if (row.contributions.isEmpty()) Caption(stringResource(R.string.goal_sources_empty))
                }
                for ((day, rows) in row.contributions.groupBy { it.day }.toSortedMap(reverseOrder())) {
                    item { Caption(day.format(dayFormat)) }
                    items(rows, key = { it.id }) { contribution ->
                        val source = sources[contribution.workoutId]
                        val metric = goal.target.metric
                        val value = if (metric == GoalMetric.ACTIVE_DAYS) "" else
                            metric.format(goal.target.progress(listOf(contribution)), goal.target.amount)
                        val sport = stringResource(contribution.sport.label)
                        val label = if (contribution.workoutId == null) stringResource(R.string.goal_kept)
                            else source?.name.orEmpty().ifBlank { sport }
                        ProgressRow(label, sport.takeUnless { label == sport }, value,
                            if (source == null) null else ({ open(source.id) }))
                    }
                }
            }
            if (others.isNotEmpty()) {
                item { ProgressHeading(stringResource(R.string.goal_series)) }
                items(others, key = { it.goal.key }) { GoalRow(it, select, month = true) }
            }
        }
    }
}

@ComponentPreview
@Composable
private fun ProfileGoalsPreview() = DesignPreview {
    val goal = MonthlyGoal("ride", java.time.YearMonth.from(Samples.day),
        GoalTarget(GoalMetric.DISTANCE, 100000.0, Sport.CYCLING), true)
    GoalRow(GoalProgress(goal, 54000.0), open = {}, month = true)
}

@ScreenPreview
@Composable
private fun GoalsPreview() = DesignPreview {
    val month = YearMonth.from(Samples.day)
    val ride = MonthlyGoal("ride", month, GoalTarget(GoalMetric.DISTANCE, 100000.0, Sport.CYCLING), true)
    GoalList(listOf(GoalProgress(ride, 54000.0), GoalProgress(ride.copy(month = month.minusMonths(1)), 105000.0)),
        month, {}, {})
}
