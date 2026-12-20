package org.ssmap.design.screens.map

import android.app.DatePickerDialog
import android.content.DialogInterface
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.ssmap.*
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.Samples
import org.ssmap.design.preview.ScreenPreview
import org.ssmap.design.theme.Spacing

@Composable
internal fun MapMemoryDialog(
    data: MapMemoryData?,
    active: MapMemoryFilter?,
    mapReady: Boolean,
    onDismiss: () -> Unit,
    onHide: () -> Unit,
    onShow: (MapMemoryFilter, List<WorkoutMemory>) -> Unit,
) {
    var filter by rememberSaveable { mutableStateOf(active ?: MapMemoryFilter()) }
    var showList by rememberSaveable { mutableStateOf(false) }
    val matches = remember(data, filter) { data?.let { filter.select(it.memories, it.workouts) }.orEmpty() }
    if (showList && data != null) {
        MapMemoryDetails(matches, data.workouts) { showList = false }
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.map_memories)) },
        text = {
            when {
                data == null -> Text(stringResource(R.string.loading))
                data.readFailed -> Text(stringResource(R.string.map_memories_failed))
                data.memories.isEmpty() -> Text(stringResource(R.string.map_memories_empty))
                else -> Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChoice(R.string.map_memories_workout, filter.workoutId, data.workouts.keys, { id ->
                        data.workouts[id]?.let { workoutLabel(it) } ?: stringResource(R.string.no_speed)
                    }) { filter = filter.copy(workoutId = it) }
                    FilterChoice(R.string.sport_label, filter.sport, Sport.entries, { stringResource(it.label) }) {
                        filter = filter.copy(sport = it)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterDate(R.string.map_memories_from, filter.from, Modifier.weight(1f)) { filter = filter.copy(from = it) }
                        FilterDate(R.string.map_memories_until, filter.until, Modifier.weight(1f)) { filter = filter.copy(until = it) }
                    }
                    FilterChoice(R.string.map_memories_category, filter.category, data.memories.map { it.category }.toSortedSet(),
                        { it.ifBlank { stringResource(R.string.map_memories_uncategorized) } }) { filter = filter.copy(category = it) }
                    FilterChoice(R.string.map_memories_media, filter.hasPhoto, listOf(true, false), {
                        stringResource(if (it) R.string.map_memories_photos else R.string.map_memories_notes)
                    }) { filter = filter.copy(hasPhoto = it) }
                    when {
                        filter.from?.isAfter(filter.until ?: LocalDate.MAX) == true ->
                            Text(stringResource(R.string.map_memories_dates_invalid), color = MaterialTheme.colorScheme.error)
                        matches.isEmpty() -> Text(stringResource(R.string.map_memories_no_match))
                        else -> TextButton(onClick = { showList = true }) {
                            Text(stringResource(R.string.map_memories_list, matches.size))
                        }
                    }
                    TextButton(onClick = { filter = MapMemoryFilter() }) { Text(stringResource(R.string.map_memories_reset)) }
                }
            }
        },
        confirmButton = {
            if (matches.isNotEmpty()) {
                TextButton(onClick = { onShow(filter, matches) }, enabled = mapReady) {
                    Text(stringResource(R.string.map_memories_show))
                }
            } else {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.dismiss)) }
            }
        },
        dismissButton = {
            if (active != null) {
                TextButton(onClick = onHide) { Text(stringResource(R.string.map_memories_hide)) }
            } else if (matches.isNotEmpty()) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}

@Composable
internal fun <T : Any> FilterChoice(
    @StringRes label: Int,
    value: T?,
    options: Collection<T>,
    display: @Composable (T) -> String,
    onChange: (T?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val all = stringResource(R.string.map_memories_all)
    Box {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.map_memories_choice, stringResource(label), value?.let { display(it) } ?: all))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text(all) }, onClick = { expanded = false; onChange(null) })
            options.forEach { option ->
                DropdownMenuItem(text = { Text(display(option)) }, onClick = { expanded = false; onChange(option) })
            }
        }
    }
}

private val shortDate = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.FRENCH)

@Composable
internal fun FilterDate(@StringRes label: Int, value: LocalDate?, modifier: Modifier, onChange: (LocalDate?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, modifier = modifier) {
        Text(stringResource(label, value?.format(shortDate) ?: stringResource(R.string.no_speed)))
    }
    if (open) {
        val context = LocalContext.current
        DisposableEffect(context) {
            val date = value ?: LocalDate.now()
            val picker = DatePickerDialog(context.frenchCalendar(), { _, year, month, day ->
                onChange(LocalDate.of(year, month + 1, day))
            }, date.year, date.monthValue - 1, date.dayOfMonth)
            picker.setButton(DialogInterface.BUTTON_NEUTRAL, context.getString(R.string.map_memories_clear)) { _, _ -> onChange(null) }
            picker.setOnDismissListener { open = false }
            picker.show()
            onDispose { picker.dismiss() }
        }
    }
}

@Composable
private fun workoutLabel(workout: Workout): String =
    stringResource(R.string.map_memories_choice, stringResource(workout.sport.label), workoutDateLabel(workout))

@Composable
internal fun MapMemoryDetails(memories: List<WorkoutMemory>, workouts: Map<Long, Workout>, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.map_memories)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(Spacing.panel)) {
                items(memories, key = { it.id }) { memory ->
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
                        workouts[memory.workoutId]?.let { Text(workoutLabel(it), style = MaterialTheme.typography.titleSmall) }
                        if (memory.category.isNotBlank()) Text(memory.category, style = MaterialTheme.typography.labelMedium)
                        if (memory.hasPhoto) MemoryPhoto(memory.id, Modifier.fillMaxWidth().height(200.dp))
                        if (memory.text.isNotBlank()) Text(memory.text)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.dismiss)) } },
    )
}

@ScreenPreview
@Composable
private fun MapMemoriesDialogPanelPreview() = DesignPreview {
    MapMemoryDetails(listOf(Samples.memory), mapOf(1L to Samples.workout)) {}
}

@ScreenPreview
@Composable
private fun MemoryFiltersPreview() = DesignPreview {
    val data = MapMemoryData(listOf(Samples.memory), mapOf(1L to Samples.workout))
    MapMemoryDialog(data, null, true, {}, {}) { _, _ -> }
}
