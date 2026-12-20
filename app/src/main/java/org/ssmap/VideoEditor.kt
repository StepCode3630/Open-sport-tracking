package org.ssmap

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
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
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.gap)) {
        values.forEach { choice ->
            FilterChip(selected = choice == selected, onClick = { select(choice) },
                leadingIcon = if (choice == selected) {
                    { Icon(painterResource(R.drawable.ic_check), null, Modifier.size(16.dp)) }
                } else null, label = { Text(label(choice)) })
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
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, enabled, Role.Checkbox) {
                change(if (it) selected + memory.id else selected - memory.id)
            }.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(Spacing.gap),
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
internal fun videoPrivacyLabel(radius: Int): String =
    if (radius == 0) stringResource(R.string.video_visible) else stringResource(R.string.video_masked, radius)

@Composable
private fun VideoSection(title: Int, summary: String, content: @Composable () -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val state = stringResource(if (expanded) R.string.video_expanded else R.string.video_collapsed)
    HorizontalDivider()
    Row(Modifier.fillMaxWidth().semantics { stateDescription = state }
        .clickable(role = Role.Button) { expanded = !expanded }.padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            Text(summary, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(painterResource(R.drawable.ic_chevron_right), null, Modifier.rotate(if (expanded) 90f else 0f))
    }
    if (expanded) {
        val request = remember { BringIntoViewRequester() }
        Column(Modifier.fillMaxWidth().bringIntoViewRequester(request).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
        LaunchedEffect(request) { request.bringIntoView() }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VideoEditor(
    workout: Workout, points: List<TrackPoint>, replay: WorkoutReplay, memories: List<TimedMemory>,
    memoriesLoaded: Boolean, onRender: (VideoTimeline) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val dao = if (androidx.compose.ui.platform.LocalInspectionMode.current) null
        else (context.applicationContext as TrackingApp).database.memories()
    val scope = rememberCoroutineScope()
    var id by rememberSaveable { mutableLongStateOf(0L) }
    var name by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    fun message(label: Int) = Toast.makeText(context, label, Toast.LENGTH_SHORT).show()
    val saved by remember(dao, workout.id) {
        (dao?.observePresentations(workout.id) ?: kotlinx.coroutines.flow.emptyFlow()).catch { message(R.string.video_presentation_error) }
    }.collectAsStateWithLifecycle(emptyList())
    val (settings, onChange) = rememberSaveable(
        stateSaver = Saver<VideoSettings, String>(save = { it.encode() }, restore = { VideoSettings.decode(it) }),
    ) { mutableStateOf(VideoSettings()) }
    val selected = memories.filter { it.memory.id in settings.memoryIds }
    val selectedIds = selected.mapTo(mutableSetOf()) { it.memory.id }
    val resolved = selectedIds == settings.memoryIds
    fun store(delete: Boolean = false, duplicate: Boolean = false) {
        if (busy || dao == null) return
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
    val available = visible?.availableMetrics.orEmpty()
    val metrics = settings.metrics.filter { it in available }
    val preset = stringResource(settings.preset.label)
    val style = if (settings == settings.applyPreset(settings.preset)) preset
        else stringResource(R.string.video_custom, preset)
    val format = stringResource(settings.format.label)
    val quality = stringResource(settings.quality.label)
    val privacy = videoPrivacyLabel(settings.radius)
    var gallery by rememberSaveable { mutableStateOf(false) }
    if (gallery) MemoryGallery(workout, points) { gallery = false }
    val density = LocalDensity.current
    val compact = LocalWindowInfo.current.containerSize.height < with(density) { 500.dp.roundToPx() } ||
        density.fontScale >= 1.5f

    @Composable
    fun Summary() {
        if (valid) {
            Text(stringResource(R.string.video_summary, video.seconds, distance(meters),
                decimal(video.estimatedMegabytes, 1)), style = MaterialTheme.typography.titleMedium)
        } else if (visible != null) Text(stringResource(R.string.video_empty), color = MaterialTheme.colorScheme.error)
        Text(privacy, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.video_back)) }
            Text(stringResource(R.string.video_title), style = MaterialTheme.typography.titleLarge)
        }
        if (!compact) Column(Modifier.padding(bottom = 12.dp)) { Summary() }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            if (compact) Summary()
            if (valid) {
                Text(stringResource(R.string.video_details, video.width, video.height, video.quality.fps),
                    Modifier.padding(bottom = 12.dp), style = MaterialTheme.typography.bodySmall)
            }
            if (selected.size > limit) Text(stringResource(R.string.video_many), color = MaterialTheme.colorScheme.error)
            if (!resolved && memoriesLoaded) {
                TextButton(onClick = { onChange(settings.copy(memoryIds = selectedIds)) }) {
                    Text(stringResource(R.string.video_remove_missing))
                }
            }
            VideoSection(R.string.video_privacy_title, stringResource(R.string.video_privacy)) {
                Choices(privacyRadii, settings.radius, { if (it == 0) stringResource(R.string.video_full) else "$it m" }) {
                    if (it != settings.radius) onChange(settings.copy(radius = it, memoryIds = emptySet()))
                }
                if (settings.radius != 0) Text(stringResource(R.string.video_hidden),
                    style = MaterialTheme.typography.bodySmall)
            }
            VideoSection(R.string.video_presets, style) {
                Column(Modifier.selectableGroup()) {
                    VideoPreset.entries.forEach { choice ->
                        val checked = settings.preset == choice
                        Row(Modifier.fillMaxWidth().selectable(checked, role = Role.RadioButton) {
                            onChange(settings.applyPreset(choice))
                        }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(checked, onClick = null)
                            Column(Modifier.padding(start = 16.dp)) {
                                Text(stringResource(choice.label), style = MaterialTheme.typography.titleSmall)
                                Text(stringResource(when (choice) {
                                    VideoPreset.CINEMATIC -> R.string.video_style_cinematic
                                    VideoPreset.PERFORMANCE -> R.string.video_style_performance
                                    VideoPreset.MINIMAL -> R.string.video_style_minimal
                                    VideoPreset.MEMORIES -> R.string.video_style_memories
                                }), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            VideoSection(R.string.video_format, "$format · $quality") {
                Choices(VideoFormat.entries, settings.format, { stringResource(it.label) }) {
                    onChange(settings.copy(format = it))
                }
                Choices(VideoQuality.entries, settings.quality, {
                    stringResource(R.string.video_quality_details, stringResource(it.label), it.width, it.fps)
                }) { onChange(settings.copy(quality = it)) }
            }
            val theme = stringResource(if (settings.dark) R.string.video_dark else R.string.video_light)
            VideoSection(R.string.video_map, "$theme · " + stringResource(settings.line.label)) {
                VideoSwitch(R.string.video_dark, settings.dark) { onChange(settings.copy(dark = it)) }
                Choices(VideoLine.entries, settings.line, { stringResource(it.label) }) { onChange(settings.copy(line = it)) }
                Choices(listOf(2, 4, 6), settings.thickness, {
                    stringResource(when (it) { 2 -> R.string.video_thin; 4 -> R.string.video_normal; else -> R.string.video_thick })
                }) { onChange(settings.copy(thickness = it)) }
            }
            VideoSection(R.string.replay_camera,
                stringResource(if (settings.overhead) R.string.replay_overhead else R.string.replay_cinematic)) {
                Choices(listOf(false, true), settings.overhead, {
                    stringResource(if (it) R.string.replay_overhead else R.string.replay_cinematic)
                }) { onChange(settings.copy(overhead = it)) }
                VideoSwitch(R.string.video_scenes, settings.scenes) { onChange(settings.copy(scenes = it)) }
                if (settings.scenes) VideoSwitch(R.string.video_smooth, settings.smooth) { onChange(settings.copy(smooth = it)) }
                VideoSwitch(R.string.replay_highlights, settings.highlights) { onChange(settings.copy(highlights = it)) }
                VideoSwitch(R.string.video_logo, settings.logo) { onChange(settings.copy(logo = it)) }
            }
            val labels = metrics.map { stringResource(it.label) }
            VideoSection(R.string.video_stats, if (labels.isEmpty()) stringResource(R.string.video_no_metrics)
                else labels.joinToString(" · ")) {
                Text(stringResource(R.string.video_metric_limit, metrics.size), style = MaterialTheme.typography.bodyMedium)
                available.forEach { metric ->
                    val checked = metric in metrics
                    val enabled = checked || metrics.size < 3
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, enabled, Role.Checkbox) {
                        onChange(settings.copy(metrics = if (it) metrics + metric else metrics - metric))
                    }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked, onCheckedChange = null, enabled = enabled)
                        Text(stringResource(metric.label), Modifier.padding(start = 12.dp))
                    }
                }
            }
            val memorySummary = when {
                settings.radius != 0 -> stringResource(R.string.video_privacy_memories)
                selected.isEmpty() -> stringResource(R.string.video_no_memories)
                else -> stringResource(R.string.video_count, selected.size, limit)
            }
            VideoSection(R.string.video_memories, memorySummary) {
                if (settings.radius != 0) Text(stringResource(R.string.video_hidden))
                else if (memories.isEmpty()) TextButton(onClick = { gallery = true }) {
                    ActionLabel(R.drawable.ic_memory, R.string.memory_add)
                } else {
                    if (selected.isEmpty()) Text(stringResource(R.string.video_count, 0, limit))
                    MemorySelection(memories.map { it.memory }, selectedIds, limit) {
                        onChange(settings.copy(memoryIds = it))
                    }
                }
            }
            VideoSection(R.string.video_presentations, name.ifBlank { stringResource(R.string.video_new) }) {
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
                    ActionLabel(R.drawable.ic_edit, if (id == 0L) R.string.video_save_settings else R.string.video_update)
                }
                if (id != 0L) FlowRow {
                    TextButton(onClick = { store(duplicate = true) }, enabled = canSave) { ActionLabel(R.drawable.ic_copy, R.string.video_duplicate) }
                    TextButton(onClick = { deleting = true }, enabled = !busy) { ActionLabel(R.drawable.ic_delete, R.string.confirm_delete_workout) }
                }
            }
        }
        HorizontalDivider()
        Button(onClick = { onRender(VideoTimeline(video, checkNotNull(visible), settings, selected)) },
            enabled = canRender, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).heightIn(min = 48.dp)) {
            ActionLabel(R.drawable.ic_video, R.string.video_render)
        }
    }
}

@ScreenPreview
@Composable
private fun VideoEditorPreview() = DesignPreview {
    VideoEditor(Samples.workout, Samples.points, Samples.replay, emptyList(), true, {}, {})
}
