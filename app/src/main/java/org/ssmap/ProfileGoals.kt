package org.ssmap

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.YearMonth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.ssmap.design.screens.profile.GoalChanged
import org.ssmap.design.screens.profile.GoalDetail
import org.ssmap.design.screens.profile.GoalEditor
import org.ssmap.design.screens.profile.GoalList
import org.ssmap.design.screens.profile.GoalsSummary
import org.ssmap.design.screens.profile.ProgressStatus
import org.ssmap.design.screens.profile.RemoveGoalDialog
import org.ssmap.design.screens.profile.SummaryHeading

internal val MonthlyGoal.key get() = "$seriesId/$month"
internal enum class GoalAction { CREATE, EDIT, REMOVE }

internal fun MonthlyGoal.scheduledChange(goals: List<GoalProgress>, current: YearMonth): MonthlyGoal? {
    if (editable(current)) return this
    if (!recurring || month != current || result != null) return null
    return goals.firstOrNull { it.goal.seriesId == seriesId && it.goal.editable(current) }?.goal
}

@Composable
internal fun ProfileGoals(store: MonthlyGoalStore, workouts: List<Workout>, openWorkout: (Long) -> Unit,
    summary: Set<Sport>?, title: String = "", showAll: () -> Unit) {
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
    if (summary != null) SummaryHeading(R.string.goals, R.string.goals_all, showAll, title)
    if (goals == null) {
        ProgressStatus(loaded == null, R.string.goals_error) { attempt++ }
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
            RemoveGoalDialog(goal, failed, busy, cancel) { submit { store.remove(goal) } }
        } else GoalChanged(cancel)
        null -> Unit
    }
    if (summary != null) {
        GoalsSummary(current, goals.filter { it.visibleIn(current, summary) }, ::select)
        return
    }
    GoalList(goals, current, ::select) { action = GoalAction.CREATE }
}
