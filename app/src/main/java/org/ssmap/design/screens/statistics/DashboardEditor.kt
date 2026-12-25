package org.ssmap.design.screens.statistics

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import kotlin.math.abs
import kotlinx.coroutines.isActive
import org.ssmap.design.components.PrimaryButton
import org.ssmap.*
import org.ssmap.design.components.SportLabel
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.ScreenPreview
import org.ssmap.design.theme.Spacing

private enum class EditorAction { ADD, COPY, REPLACE, RESET, DELETE, CONFIGURE }

@Composable
private fun layoutName(sport: Sport?) = stringResource(sport?.label ?: R.string.dashboard_general)

@Composable
internal fun DashboardEditor(layout: Sport?, blocks: List<DashboardBlock>, loadLayout: (Sport?) -> List<DashboardBlock>,
    dismiss: () -> Unit, save: (List<DashboardBlock>) -> Unit) {
    var action by rememberSaveable { mutableStateOf<EditorAction?>(null) }
    var source by rememberSaveable { mutableStateOf<Sport?>(null) }
    var selected by rememberSaveable { mutableIntStateOf(-1) }
    val cancel = { action = null }
    val block = blocks.getOrNull(selected)
    val name = layoutName(layout)
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.padding(Spacing.panel)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = dismiss) {
                        Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.profile_back))
                    }
                    SportLabel(layout, Modifier.weight(1f)) {
                        Text(stringResource(R.string.dashboard_layout, name), style = MaterialTheme.typography.titleLarge)
                    }
                    IconButton(onClick = { action = EditorAction.COPY }) {
                        Icon(painterResource(R.drawable.ic_copy), stringResource(R.string.dashboard_copy))
                    }
                    IconButton(onClick = { action = EditorAction.RESET }) {
                        Icon(painterResource(R.drawable.ic_replay_restart), stringResource(R.string.dashboard_reset))
                    }
                }
                BlockOrder(blocks, Modifier.weight(1f), save, configure = {
                    selected = it
                    action = EditorAction.CONFIGURE
                }, remove = {
                    selected = it
                    action = EditorAction.DELETE
                })
                PrimaryButton(onClick = { action = EditorAction.ADD }, Modifier.fillMaxWidth()) {
                    Icon(painterResource(R.drawable.ic_add), null)
                    Text(stringResource(R.string.dashboard_add), Modifier.padding(start = 8.dp))
                }
            }
        }
        when (action) {
            EditorAction.ADD -> Choices(stringResource(R.string.dashboard_add), cancel) {
                for (family in BlockFamily.entries) TextButton(onClick = {
                    selected = blocks.size
                    save(blocks.insert(family))
                    action = if (family.section == null) EditorAction.CONFIGURE else null
                }, Modifier.fillMaxWidth()) { Text(stringResource(family.label)) }
            }
            EditorAction.COPY -> Choices(stringResource(R.string.dashboard_copy_from), cancel) {
                for (sport in listOf(null) + Sport.entries) if (sport != layout) TextButton(onClick = {
                    source = sport
                    action = EditorAction.REPLACE
                }, Modifier.fillMaxWidth()) { SportLabel(sport) { Text(layoutName(sport)) } }
            }
            EditorAction.REPLACE, EditorAction.RESET -> AlertDialog(onDismissRequest = cancel,
                title = { Text(stringResource(R.string.dashboard_replace, name)) },
                text = { Text(if (action == EditorAction.RESET) stringResource(R.string.dashboard_replace_default)
                    else stringResource(R.string.dashboard_replace_copy, layoutName(source))) },
                confirmButton = {
                    TextButton(onClick = {
                        save(if (action == EditorAction.RESET) defaultDashboard else loadLayout(source))
                        cancel()
                    }) { Text(stringResource(R.string.dashboard_replace_action)) }
                }, dismissButton = { Cancel(cancel) })
            EditorAction.DELETE -> if (block != null) AlertDialog(onDismissRequest = cancel,
                title = { Text(stringResource(R.string.dashboard_confirm_remove, stringResource(block.family.label))) },
                confirmButton = {
                    TextButton(onClick = { save(blocks - block); cancel() }) { Text(stringResource(R.string.dashboard_delete)) }
                }, dismissButton = { Cancel(cancel) })
            EditorAction.CONFIGURE -> if (block != null) ConfigureBlock(block, cancel) { updated ->
                save(blocks.toMutableList().apply { set(selected, updated) })
            }
            null -> Unit
        }
    }
}

@Composable
private fun Cancel(dismiss: () -> Unit) {
    TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) }
}

@Composable
private fun Choices(label: String, dismiss: () -> Unit, choices: @Composable () -> Unit) {
    AlertDialog(onDismissRequest = dismiss, title = { Text(label) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) { choices() }
    }, confirmButton = { Cancel(dismiss) })
}

@Composable
private fun BlockOrder(blocks: List<DashboardBlock>, modifier: Modifier, save: (List<DashboardBlock>) -> Unit,
    configure: (Int) -> Unit, remove: (Int) -> Unit) {
    val scroll = rememberScrollState()
    val centers = remember { mutableStateMapOf<Int, Float>() }
    var moving by remember { mutableStateOf<Int?>(null) }
    var finger by remember { mutableFloatStateOf(0f) }
    val current by rememberUpdatedState(blocks)
    val edge = with(LocalDensity.current) { 48.dp.toPx() }
    fun moveToFinger(id: Int) {
        val from = current.indexOfFirst { it.id == id }
        val to = current.indices.minByOrNull { abs((centers[current[it].id] ?: Float.MAX_VALUE) - scroll.value - finger) }
        if (from >= 0 && to != null && from != to) save(current.move(from, to))
    }
    LaunchedEffect(moving) {
        val id = moving ?: return@LaunchedEffect
        while (isActive) {
            withFrameNanos { }
            val step = when {
                finger < edge -> -edge / 8
                finger > scroll.viewportSize - edge -> edge / 8
                else -> 0f
            }
            if (step != 0f) scroll.scrollBy(step)
            moveToFinger(id)
        }
    }
    Column(modifier.fillMaxWidth().verticalScroll(scroll)) {
        if (blocks.isEmpty()) Text(stringResource(R.string.dashboard_empty_layout), Modifier.padding(Spacing.page))
        blocks.forEachIndexed { index, item ->
            key(item.id) {
                val label = stringResource(item.family.label)
                var menu by remember { mutableStateOf(false) }
                val active = moving == item.id
                Row(Modifier.fillMaxWidth().onPlaced {
                    centers[item.id] = it.positionInParent().y + it.size.height / 2f
                }.zIndex(if (active) 1f else 0f).graphicsLayer {
                    translationY = if (active) finger + scroll.value - (centers[item.id] ?: 0f) else 0f
                }.background(if (active) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box {
                        IconButton(onClick = { menu = true }, modifier = Modifier.draggable(
                            rememberDraggableState { finger += it }, Orientation.Vertical,
                            onDragStarted = {
                                finger = centers.getValue(item.id) - scroll.value
                                moving = item.id
                            }, onDragStopped = {
                                moveToFinger(item.id)
                                moving = null
                            })) {
                            Icon(painterResource(R.drawable.ic_drag), stringResource(R.string.dashboard_move, label))
                        }
                        DropdownMenu(menu, { menu = false }) {
                            for (delta in listOf(-1, 1)) DropdownMenuItem(enabled = index + delta in blocks.indices,
                                text = { Text(stringResource(if (delta < 0) R.string.profile_move_up else R.string.profile_move_down, label)) },
                                onClick = { save(blocks.move(index, index + delta)); menu = false })
                        }
                    }
                    val section = item.family.section
                    val edit = if (section == null) Modifier.clickable(role = Role.Button,
                        onClickLabel = stringResource(R.string.dashboard_modify, label)) { configure(index) } else Modifier
                    Column(Modifier.weight(1f).then(edit).padding(vertical = 12.dp)) {
                        Text(label, style = MaterialTheme.typography.titleMedium)
                        Text(when (section) {
                            ProfileSection.RECORDS -> stringResource(R.string.dashboard_all_time)
                            ProfileSection.GOALS -> stringResource(R.string.dashboard_month)
                            else -> stringResource(R.string.dashboard_series, stringResource(item.chart.label), periodLabel(item.period))
                        },
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (section == null) IconButton(onClick = { configure(index) }) {
                        Icon(painterResource(R.drawable.ic_edit), stringResource(R.string.dashboard_modify, label))
                    }
                    IconButton(onClick = { save(blocks.insert(item.family, index)) }) {
                        Icon(painterResource(R.drawable.ic_copy), stringResource(R.string.dashboard_duplicate, label))
                    }
                    IconButton(onClick = { remove(index) }) {
                        Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.dashboard_remove, label))
                    }
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun ConfigureBlock(block: DashboardBlock, dismiss: () -> Unit, save: (DashboardBlock) -> Unit) {
    var dates by rememberSaveable { mutableStateOf(false) }
    if (dates) PeriodSelection(block.period, true, { dates = false }) {
        save(block.copy(period = it))
        dates = false
    }
    val chart = block.chart != DashboardChart.NONE
    AlertDialog(onDismissRequest = dismiss, title = { Text(stringResource(block.family.label)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.dashboard_period), style = MaterialTheme.typography.titleSmall)
                OutlinedButton(onClick = { dates = true }, Modifier.fillMaxWidth()) { Text(periodLabel(block.period)) }
                if (block.charts.size > 1) Options(R.string.dashboard_chart, block.charts, block.chart, { it.label }) {
                    save(block.display(it))
                }
                if (block.distribution) Options(R.string.dashboard_group, DistributionGroup.entries, block.group, { it.label }) {
                    save(block.copy(group = it))
                }
                if (chart && block.family.series.size > 1) {
                    Options(R.string.dashboard_measure, block.family.series, block.series, { it.label }) {
                        save(block.copy(series = it))
                    }
                }
                if (chart && block.canAccumulate) CheckRow(stringResource(R.string.dashboard_cumulative), block.cumulative) {
                    save(block.copy(cumulative = it))
                }
                Text(stringResource(R.string.dashboard_figures), style = MaterialTheme.typography.titleSmall)
                for (value in block.family.figures) {
                    val checked = value in block.figures
                    val enabled = !checked || chart || block.figures.size > 1
                    CheckRow(stringResource(value.label), checked, enabled) {
                        save(block.copy(figures = if (it) block.figures + value else block.figures - value))
                    }
                }
            }
        }, confirmButton = { TextButton(onClick = dismiss) { Text(stringResource(android.R.string.ok)) } })
}

@Composable
private fun <T> Options(title: Int, choices: List<T>, selected: T?, label: (T) -> Int, select: (T) -> Unit) {
    Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (value in choices) FilterChip(value == selected, { select(value) }, { Text(stringResource(label(value))) })
    }
}

@ScreenPreview
@Composable
private fun DashboardEditorPanelPreview() = DesignPreview {
    BlockOrder(restoreDashboard(null), Modifier, {}, {}, {})
}
