package org.ssmap.design.screens.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import java.time.YearMonth
import org.ssmap.design.components.PrimaryButton
import org.ssmap.*
import org.ssmap.design.components.SportIcon
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.Samples
import org.ssmap.design.preview.ScreenPreview
import org.ssmap.design.screens.statistics.Caption
import org.ssmap.design.screens.statistics.CheckRow
import org.ssmap.design.screens.statistics.StepButton
import org.ssmap.design.theme.Spacing

@Composable
internal fun GoalEditor(goal: MonthlyGoal?, current: YearMonth, busy: Boolean, failed: Boolean,
    dismiss: () -> Unit, submit: (YearMonth, GoalTarget, Boolean) -> Unit) {
    var sport by rememberSaveable { mutableStateOf(goal?.target?.sport) }
    var metric by rememberSaveable { mutableStateOf(goal?.target?.metric ?: GoalMetric.DISTANCE) }
    var recurring by rememberSaveable { mutableStateOf(goal?.recurring ?: false) }
    var month by rememberSaveable { mutableStateOf(goal?.month ?: current.plusMonths(1)) }
    ProfileDetail(if (goal == null) R.string.goal_create else R.string.goal_edit, dismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(Spacing.page),
            verticalArrangement = Arrangement.spacedBy(Spacing.gap)) {
            if (goal == null) {
                Text(stringResource(R.string.goal_start), style = MaterialTheme.typography.titleMedium)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    StepButton(true, month > current.plusMonths(1), month = true) { month = month.minusMonths(1) }
                    Text(month.label(), Modifier.weight(1f), textAlign = TextAlign.Center)
                    StepButton(false, true, month = true) { month = month.plusMonths(1) }
                }
                CheckRow(stringResource(R.string.goal_repeat), recurring) { recurring = it }
            } else Caption(if (recurring) stringResource(R.string.goal_future_changes, month.label()) else month.label())
            Text(stringResource(R.string.sport_label), style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                for (item in listOf(null) + Sport.entries) FilterChip(sport == item, { sport = item },
                    { Text(stringResource(item?.label ?: R.string.dashboard_sports)) }, leadingIcon = item?.let { { SportIcon(it) } })
            }
            Text(stringResource(R.string.dashboard_measure), style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                for (item in GoalMetric.entries) FilterChip(metric == item, { metric = item },
                    { Text(stringResource(item.label)) })
            }
            val amount = targetFields(metric, goal?.target?.takeIf { it.metric == metric }?.amount)
            val target = amount?.let { GoalTarget(metric, it, sport) }
            val valid = target?.validFor(month, recurring) == true
            when {
                month <= current -> Text(stringResource(R.string.goal_bad_month), color = MaterialTheme.colorScheme.error)
                target != null && !valid -> Text(stringResource(R.string.goal_max_days, maxActiveDays(month, recurring)),
                    color = MaterialTheme.colorScheme.error)
                metric == GoalMetric.ACTIVE_DAYS && recurring && amount != null && amount > 28 ->
                    Caption(stringResource(R.string.goal_short_months))
            }
            if (failed) Text(stringResource(R.string.goal_failed), color = MaterialTheme.colorScheme.error)
            PrimaryButton(onClick = { if (target != null) submit(month, target, recurring) },
                enabled = !busy && valid && month > current && target != goal?.target, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.profile_save))
            }
        }
    }
}

@ScreenPreview
@Composable
private fun GoalEditorPanelPreview() = DesignPreview {
    GoalEditor(null, java.time.YearMonth.from(Samples.day), false, false, {}) { _, _, _ -> }
}
