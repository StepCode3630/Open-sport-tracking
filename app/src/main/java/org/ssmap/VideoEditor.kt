package org.ssmap

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Choices(values: List<T>, selected: T, label: @Composable (T) -> String, select: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        values.forEach { choice ->
            FilterChip(selected = choice == selected, onClick = { select(choice) }, label = { Text(label(choice)) })
        }
    }
}

@Composable
private fun VideoSwitch(label: Int, checked: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = change)
        .padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(label), Modifier.weight(1f))
        Switch(checked, onCheckedChange = null)
    }
}

@Composable
internal fun MemorySelection(memories: List<WorkoutMemory>, selected: Set<Long>, limit: Int, change: (Set<Long>) -> Unit) {
    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 280.dp)) {
        itemsIndexed(memories, key = { _, memory -> memory.id }) { index, memory ->
            val checked = memory.id in selected
            val enabled = checked || selected.size < limit
            Row(Modifier.fillMaxWidth().toggleable(checked, enabled, Role.Checkbox) {
                change(if (it) selected + memory.id else selected - memory.id)
            }.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked, onCheckedChange = null, enabled = enabled)
                if (memory.hasPhoto) MemoryPhoto(memory.id, Modifier.size(44.dp))
                Text(memory.text.ifBlank { stringResource(R.string.video_memory_label, index + 1) },
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun HeadingText(label: Int) {
    HorizontalDivider(Modifier.padding(vertical = 8.dp))
    Text(stringResource(label), style = MaterialTheme.typography.titleMedium)
}

@Composable
internal fun VideoEditor(
    workout: Workout, points: List<TrackPoint>, replay: WorkoutReplay, memories: List<TimedMemory>,
    memoriesLoaded: Boolean, onRender: (VideoTimeline) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val dao = (context.applicationContext as TrackingApp).database.memories()
    val scope = rememberCoroutineScope()
    var id by rememberSaveable { mutableLongStateOf(0L) }
    var name by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    fun message(label: Int) = Toast.makeText(context, label, Toast.LENGTH_SHORT).show()
    val saved by remember(dao, workout.id) {
        dao.observePresentations(workout.id).catch { message(R.string.video_presentation_error) }
    }.collectAsStateWithLifecycle(emptyList())
    val (settings, onChange) = rememberSaveable(
        stateSaver = Saver<VideoSettings, String>(save = { it.encode() }, restore = { VideoSettings.decode(it) }),
    ) { mutableStateOf(VideoSettings()) }
    val selected = memories.filter { it.memory.id in settings.memoryIds }
    val selectedIds = selected.mapTo(mutableSetOf()) { it.memory.id }
    val resolved = selectedIds == settings.memoryIds
    fun store(delete: Boolean = false, duplicate: Boolean = false) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                if (delete) {
                    dao.deletePresentation(id)
                    id = 0
                    name = ""
                } else {
                    val title = if (duplicate) context.getString(R.string.video_copy, name.trim()) else name.trim()
                    val presentation = VideoPresentation(if (duplicate) 0 else id, workout.id, title,
                        settings.copy(memoryIds = selectedIds).encode())
                    id = dao.save(presentation)
                    name = title
                    message(R.string.video_presentation_saved)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                message(R.string.video_presentation_error)
            } finally {
                busy = false
            }
        }
    }
    if (deleting) AlertDialog(onDismissRequest = { deleting = false },
        title = { Text(stringResource(R.string.video_delete)) },
        text = { Text(saved.firstOrNull { it.id == id }?.name ?: name) },
        confirmButton = { TextButton(onClick = { deleting = false; store(delete = true) }) {
            Text(stringResource(R.string.confirm_delete_workout))
        } },
        dismissButton = { TextButton(onClick = { deleting = false }) { Text(stringResource(R.string.cancel)) } },
    )

    // Key the result by radius to prevent a newly masked export from using the previous geometry.
    val visible = androidx.compose.runtime.key(settings.radius) {
        val candidate by produceState<WorkoutReplay?>(if (settings.radius == 0) replay else null) {
            if (settings.radius > 0) value = withContext(Dispatchers.Default) {
                WorkoutReplay(visibleVideoPoints(points, settings.radius, workout.imported),
                    workout.imported, replay.constantSpeed)
            }
        }
        candidate
    }
    val meters = visible?.samples?.lastOrNull()?.frame?.distanceMeters ?: 0.0
    val video = VideoExport(settings.quality, meters, settings.format)
    val limit = video.memoryLimit(settings.scenes)
    val valid = visible != null && visible.durationMillis > 0 && visible.track.segments.isNotEmpty() && meters > 0
    val canRender = valid && resolved && selected.size <= limit && !busy
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 12.dp)) {
        TextButton(onClick = onBack) { Text(stringResource(R.string.video_return)) }
        Text(stringResource(R.string.video_title), style = MaterialTheme.typography.headlineSmall)
        if (valid) {
            Text(stringResource(R.string.video_duration, video.seconds, distance(meters)))
            Text(stringResource(R.string.video_size, video.estimatedMegabytes))
            Text(stringResource(R.string.video_details, video.width, video.height, video.quality.fps),
                style = MaterialTheme.typography.bodySmall)
        } else if (visible != null) Text(stringResource(R.string.video_empty), color = MaterialTheme.colorScheme.error)
        Text(stringResource(if (settings.radius == 0) R.string.video_visible else R.string.video_hidden),
            style = MaterialTheme.typography.bodySmall)
        if (selected.size > limit) Text(stringResource(R.string.video_many), color = MaterialTheme.colorScheme.error)
        if (!resolved && memoriesLoaded) {
            TextButton(onClick = { onChange(settings.copy(memoryIds = selectedIds)) }) {
                Text(stringResource(R.string.video_remove_missing))
            }
        }
        Button(onClick = { onRender(VideoTimeline(video, checkNotNull(visible), settings, selected)) },
            enabled = canRender, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            Text(stringResource(R.string.video_render))
        }

        HeadingText(R.string.video_presentations)
        if (saved.isNotEmpty()) Choices(listOf(0L) + saved.map { it.id }, id, { item ->
            saved.find { it.id == item }?.name ?: stringResource(R.string.video_new)
        }) { next ->
            if (!busy) {
                val item = saved.find { it.id == next }
                try {
                    val value = if (item != null) VideoSettings.decode(item.settings) else VideoSettings()
                    onChange(value)
                    id = next
                    name = item?.name.orEmpty()
                } catch (_: Exception) {
                    message(R.string.video_presentation_error)
                }
            }
        }
        OutlinedTextField(name, { name = it.take(80) }, enabled = !busy, singleLine = true,
            label = { Text(stringResource(R.string.video_name)) }, modifier = Modifier.fillMaxWidth())
        val canSave = !busy && resolved && name.isNotBlank() && selected.size <= limit
        TextButton(onClick = { store() }, enabled = canSave) {
            Text(stringResource(if (id == 0L) R.string.video_save_settings else R.string.video_update))
        }
        if (id != 0L) Row {
            TextButton(onClick = { store(duplicate = true) }, enabled = canSave) { Text(stringResource(R.string.video_duplicate)) }
            TextButton(onClick = { deleting = true }, enabled = !busy) { Text(stringResource(R.string.confirm_delete_workout)) }
        }

        HeadingText(R.string.video_presets)
        Choices(VideoPreset.entries, settings.preset, { stringResource(it.label) }) { onChange(settings.applyPreset(it)) }
        HeadingText(R.string.video_format)
        Choices(VideoFormat.entries, settings.format, { stringResource(it.label) }) { onChange(settings.copy(format = it)) }
        Choices(VideoQuality.entries, settings.quality, { stringResource(it.label) }) { onChange(settings.copy(quality = it)) }
        HeadingText(R.string.video_privacy)
        Choices(privacyRadii, settings.radius, { if (it == 0) stringResource(R.string.video_full) else "$it m" }) {
            if (it != settings.radius) onChange(settings.copy(radius = it, memoryIds = emptySet()))
        }
        Text(stringResource(if (settings.radius == 0) R.string.video_visible else R.string.video_hidden),
            style = MaterialTheme.typography.bodySmall)
        HeadingText(R.string.video_map)
        VideoSwitch(R.string.video_dark, settings.dark) { onChange(settings.copy(dark = it)) }
        Choices(VideoLine.entries, settings.line, { stringResource(it.label) }) { onChange(settings.copy(line = it)) }
        Choices(listOf(2, 4, 6), settings.thickness, {
            stringResource(when (it) { 2 -> R.string.video_thin; 4 -> R.string.video_normal; else -> R.string.video_thick })
        }) { onChange(settings.copy(thickness = it)) }
        HeadingText(R.string.replay_camera)
        Choices(listOf(false, true), settings.overhead, {
            stringResource(if (it) R.string.replay_overhead else R.string.replay_cinematic)
        }) { onChange(settings.copy(overhead = it)) }
        VideoSwitch(R.string.video_scenes, settings.scenes) { onChange(settings.copy(scenes = it)) }
        if (settings.scenes) VideoSwitch(R.string.video_smooth, settings.smooth) { onChange(settings.copy(smooth = it)) }
        VideoSwitch(R.string.replay_highlights, settings.highlights) { onChange(settings.copy(highlights = it)) }
        VideoSwitch(R.string.video_logo, settings.logo) { onChange(settings.copy(logo = it)) }
        val available = visible?.availableMetrics.orEmpty()
        val metrics = settings.metrics.filter { it in available }
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Text(stringResource(R.string.replay_metrics, metrics.size), style = MaterialTheme.typography.titleMedium)
        available.forEach { metric ->
            val checked = metric in metrics
            val enabled = checked || metrics.size < 3
            Row(Modifier.fillMaxWidth().toggleable(checked, enabled, Role.Checkbox) {
                onChange(settings.copy(metrics = if (it) metrics + metric else metrics - metric))
            }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked, onCheckedChange = null, enabled = enabled)
                Text(stringResource(metric.label), Modifier.padding(start = 12.dp))
            }
        }
        if (settings.radius == 0) {
            HeadingText(R.string.video_memories)
            if (memories.isEmpty()) Text(stringResource(R.string.video_add_memory)) else {
                Text(stringResource(R.string.video_count, selected.size, limit))
                MemorySelection(memories.map { it.memory }, selectedIds, limit) { onChange(settings.copy(memoryIds = it)) }
            }
        }
    }
}
