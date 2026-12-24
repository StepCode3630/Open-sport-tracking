package org.ssmap.design.screens.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.ssmap.*
import org.ssmap.design.components.SportIcon
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.ScreenPreview

internal class LibraryOptions(
    val mode: LibraryMode,
    val metrics: Map<Sport, List<SummaryMetric>>,
    val select: (LibraryMode) -> Unit,
    val save: (Map<Sport, List<SummaryMetric>>) -> Unit,
)

@Composable
internal fun DisplayMenu(section: ProfileSection, display: LibraryOptions) {
    var open by remember { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val workouts = section == ProfileSection.WORKOUTS
    val selected = display.mode
    Box {
        IconButton(onClick = { open = true }) {
            Icon(painterResource(selected.icon), stringResource(R.string.library_display, stringResource(selected.label)))
        }
        DropdownMenu(open, { open = false }) {
            LibraryMode.entries.forEach { mode ->
                DropdownMenuItem(text = { Text(stringResource(mode.label)) },
                    leadingIcon = { Icon(painterResource(mode.icon), null) },
                    trailingIcon = { if (mode == selected) Icon(painterResource(R.drawable.ic_check), null) },
                    onClick = {
                        display.select(mode)
                        open = false
                    })
            }
            if (workouts) {
                HorizontalDivider()
                DropdownMenuItem(text = { Text(stringResource(R.string.library_metrics)) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_workouts), null) },
                    onClick = { open = false; editing = true })
            }
        }
    }
    if (editing) SummaryEditor(display) { editing = false }
}

@Composable
private fun SummaryEditor(display: LibraryOptions, dismiss: () -> Unit) {
    var sport by rememberSaveable { mutableStateOf(Sport.CYCLING) }
    var draft by rememberSaveable { mutableStateOf(Sport.entries.associateWith { display.metrics.getValue(it) }) }
    val selected = draft.getValue(sport)
    AlertDialog(onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.library_metrics)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Sport.entries.forEach {
                        FilterChip(selected = it == sport, onClick = { sport = it },
                            label = { Text(stringResource(it.label)) }, leadingIcon = { SportIcon(it) })
                    }
                }
                Text(stringResource(R.string.library_metric_count, selected.size), Modifier.padding(vertical = 8.dp),
                    style = MaterialTheme.typography.bodyMedium)
                SummaryMetric.entries.forEach { metric ->
                    val checked = metric in selected
                    val enabled = if (checked) selected.size > 2 else selected.size < 3
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, enabled, Role.Checkbox) {
                        val values = if (it) selected + metric else selected - metric
                        draft = draft + (sport to values.sorted())
                    }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked, onCheckedChange = null, enabled = enabled)
                        Text(stringResource(metric.label(sport == Sport.RUNNING)), Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { display.save(draft); dismiss() }) { Text(stringResource(R.string.profile_save)) } },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) } })
}

@ScreenPreview
@Composable
private fun LibraryMetricsPreview() = DesignPreview {
    SummaryEditor(sampleDisplay()) {}
}

internal fun sampleDisplay() = LibraryOptions(
    LibraryMode.EXPANDABLE, Sport.entries.associateWith { SummaryMetric.restore(null) }, {}, {},
)
