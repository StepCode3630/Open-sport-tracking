package org.ssmap.design.screens.map

import android.app.DatePickerDialog
import android.content.DialogInterface
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.roundToInt
import org.ssmap.*
import org.ssmap.R
import org.ssmap.design.screens.statistics.CheckRow
import org.ssmap.design.preview.PreviewBackdrop
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.Samples
import org.ssmap.design.preview.ScreenPreview
import org.ssmap.design.theme.Spacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MapMemoryDialog(
    data: MapMemoryData?,
    settings: MapMemorySettings,
    mapReady: Boolean,
    onDismiss: () -> Unit,
    onApply: (MapMemorySettings, List<WorkoutMemory>) -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        MemoryOptions(data, settings, mapReady, onDismiss, onApply)
    }
}

@Composable
private fun MemoryOptions(
    data: MapMemoryData?,
    settings: MapMemorySettings,
    mapReady: Boolean,
    onDismiss: () -> Unit,
    onApply: (MapMemorySettings, List<WorkoutMemory>) -> Unit,
) {
    var draft by rememberSaveable { mutableStateOf(settings) }
    var filter by rememberSaveable { mutableStateOf(settings.filter) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var showList by rememberSaveable { mutableStateOf(false) }
    val matches = remember(data, filter) { data?.let { filter.select(it.memories, it.workouts) }.orEmpty() }
    val valid = filter.from?.isAfter(filter.until ?: LocalDate.MAX) != true
    val activeFilters = listOfNotNull(filter.workoutId, filter.sport, filter.from, filter.until, filter.category, filter.hasPhoto).size
    if (showList && data != null) MapMemoryDetails(matches, data.workouts) { showList = false }
    Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.page).padding(bottom = Spacing.panel)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_memory), null, tint = MaterialTheme.colorScheme.primary)
            Text(stringResource(R.string.map_memories), Modifier.weight(1f).padding(start = Spacing.gap),
                style = MaterialTheme.typography.headlineSmall)
            if (matches.isNotEmpty()) TextButton(onClick = { showList = true }) {
                Text(stringResource(R.string.map_memories_list, matches.size))
            }
        }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Spacing.gap)) {
            when {
                data == null -> Text(stringResource(R.string.loading))
                data.readFailed -> Text(stringResource(R.string.map_memories_failed))
                data.memories.isEmpty() -> Text(stringResource(R.string.map_memories_empty))
                !valid -> Text(stringResource(R.string.map_memories_dates_invalid), color = MaterialTheme.colorScheme.error)
                matches.isEmpty() -> Text(stringResource(R.string.map_memories_no_match))
            }
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Column(Modifier.padding(horizontal = Spacing.panel, vertical = Spacing.small)) {
                    CheckRow(stringResource(R.string.map_memories_show), draft.pins) { draft = draft.copy(pins = it) }
                    HorizontalDivider()
                    CheckRow(stringResource(R.string.map_memories_nearby), draft.nearby) { draft = draft.copy(nearby = it) }
                    if (draft.nearby) {
                        Text(stringResource(R.string.map_memories_gps, draft.meters * 3 / 2),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                            for (meters in listOf(50, 100, 150, 250)) {
                                FilterChip(selected = meters == draft.meters, onClick = { draft = draft.copy(meters = meters) },
                                    label = { Text(stringResource(R.string.target_metres, meters.toString())) })
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.panel)) {
                            Box(Modifier.weight(1f)) {
                                CheckRow(stringResource(R.string.map_memories_photos), draft.photos, draft.notes) {
                                    draft = draft.copy(photos = it)
                                }
                            }
                            Box(Modifier.weight(1f)) {
                                CheckRow(stringResource(R.string.map_memories_text), draft.notes, draft.photos) {
                                    draft = draft.copy(notes = it)
                                }
                            }
                        }
                    }
                }
            }
            if (data != null && !data.readFailed && data.memories.isNotEmpty()) {
                TextButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.library_filters), Modifier.weight(1f))
                    Text(if (activeFilters == 0) stringResource(R.string.map_memories_all) else activeFilters.toString())
                    Icon(painterResource(R.drawable.ic_chevron_right), null, Modifier.rotate(if (expanded) -90f else 90f))
                }
                if (expanded) {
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
                    TextButton(onClick = { filter = MapMemoryFilter() }) { Text(stringResource(R.string.map_memories_reset)) }
                }
            }
            if (matches.isNotEmpty()) {
                OutlinedButton(onClick = { onApply(draft.copy(filter = filter, pins = true), matches) },
                    enabled = mapReady, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.map_memories_frame))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = Spacing.gap), horizontalArrangement = Arrangement.spacedBy(Spacing.gap)) {
            TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.cancel)) }
            Button(onClick = { onApply(draft.copy(filter = filter), emptyList()) }, enabled = valid,
                modifier = Modifier.weight(1f)) { Text(stringResource(R.string.split_apply)) }
        }
    }
}

internal fun memoryBubbleArea(
    pin: IntOffset, gps: IntOffset, bounds: IntRect, width: Int, gap: Int, preferredHeight: Int,
): IntRect {
    val left = (pin.x - width / 2).coerceIn(bounds.left, bounds.right - width)
    val right = left + width
    val inColumn = gps.x in (left - gap)..(right + gap)
    val top = if (inColumn && gps.y < pin.y) maxOf(bounds.top, gps.y + gap) else bounds.top
    val bottom = if (inColumn && gps.y > pin.y) minOf(bounds.bottom, gps.y - gap) else bounds.bottom
    val above = IntRect(left, top, right, pin.y - gap)
    val below = IntRect(left, pin.y + gap, right, bottom)
    return if (above.height >= preferredHeight || above.height >= below.height) above else below
}

@Composable
internal fun NearbyMemoryCard(
    preview: MemoryPreview?, bounds: IntRect,
    onOpen: (Long) -> Unit, onRecenter: (WorkoutMemory) -> Unit, onDismiss: () -> Unit,
) {
    val density = LocalDensity.current
    // Keep the compass, GPS and route buttons accessible.
    val safe = bounds.copy(right = bounds.right - with(density) { 56.dp.roundToPx() })
    if (safe.width < with(density) { 128.dp.roundToPx() } || safe.height < with(density) { 48.dp.roundToPx() }) return
    AnimatedContent(preview, contentKey = { it?.pages?.first()?.memory?.id },
        transitionSpec = { (fadeIn() togetherWith fadeOut()).using(null) }) { frame ->
        if (frame == null) return@AnimatedContent
        val pages = frame.pages
        val pager = rememberPagerState { pages.size }
        val page = pager.settledPage.coerceIn(pages.indices)
        val (memory, workout, pin, canOpenPhoto) = pages[page]
        val gps = frame.gps ?: pin
        @Composable fun title(index: Int): String = when {
            pages.size > 1 -> stringResource(R.string.map_memories_page, index + 1, pages.size)
            frame.distance != null -> stringResource(R.string.map_memories_distance, frame.distance.roundToInt())
            else -> stringResource(R.string.map_memories)
        }
        val preferred = if (pages.any { it.memory.hasPhoto }) 236.dp else 140.dp
        val area = with(density) {
            memoryBubbleArea(pin, gps, safe, minOf(252.dp.roundToPx(), safe.width), 24.dp.roundToPx(),
                preferred.roundToPx())
        }
        val height = with(density) { area.height.toDp() }
        val closeButton: @Composable () -> Unit = {
            IconButton(onClick = onDismiss) {
                Icon(painterResource(R.drawable.ic_add), stringResource(R.string.dismiss), Modifier.rotate(45f))
            }
        }
        val actions: @Composable () -> Unit = {
            Row {
                IconButton(onClick = { onRecenter(memory) }) {
                    Icon(painterResource(R.drawable.ic_memory_recenter), stringResource(R.string.map_memories_recenter))
                }
                closeButton()
            }
        }
        Box(Modifier.fillMaxSize()) {
            if (bounds.contains(pin) && height >= 48.dp) {
                val above = area.bottom < pin.y
                val color = MaterialTheme.colorScheme.surface
                Box(Modifier.absoluteOffset { area.topLeft }.size(with(density) { area.width.toDp() }, height),
                    contentAlignment = if (above) Alignment.BottomCenter else Alignment.TopCenter) {
                    Surface(
                        color = color, shape = MaterialTheme.shapes.large, shadowElevation = 5.dp,
                        modifier = Modifier.fillMaxWidth().drawBehind {
                            val y = if (above) size.height else 0f
                            val x = (pin.x - area.left).toFloat()
                            val base = x.coerceIn(24.dp.toPx(), size.width - 24.dp.toPx())
                            drawPath(Path().apply {
                                moveTo(base - 10.dp.toPx(), y)
                                lineTo(x, y + (if (above) 1 else -1) * 15.dp.toPx())
                                lineTo(base + 10.dp.toPx(), y)
                                close()
                            }, color)
                        }.then(if (canOpenPhoto) Modifier.clickable { onOpen(memory.id) } else Modifier),
                    ) {
                        val compact = height < 176.dp * density.fontScale
                        if (pages.size == 1) {
                            MemoryBubbleContent(memory, workout, title(0), compact, actions)
                        } else {
                            val carouselHeight = minOf(height, if (compact) 88.dp * density.fontScale else preferred)
                            Box(Modifier.height(carouselHeight)) {
                                HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1,
                                    key = { pages[it].memory.id }) { index ->
                                    val entry = pages[index]
                                    MemoryBubbleContent(entry.memory, entry.workout, title(index), compact, null)
                                }
                                Box(Modifier.align(Alignment.TopEnd)) { actions() }
                            }
                        }
                    }
                }
            } else {
                var chip by remember { mutableStateOf(IntSize.Zero) }
                val left = (pin.x - chip.width / 2).coerceIn(safe.left, maxOf(safe.left, safe.right - chip.width))
                val top = if (pin.y in safe.top..safe.bottom && pin.x in bounds.left..bounds.right) {
                    if (gps.y > safe.center.y) safe.top else safe.bottom - chip.height
                } else (pin.y - chip.height / 2).coerceIn(safe.top, maxOf(safe.top, safe.bottom - chip.height))
                val angle = atan2((pin.y - top - chip.height / 2).toDouble(), (pin.x - left - chip.width / 2).toDouble())
                Surface(onClick = { onRecenter(memory) }, shape = MaterialTheme.shapes.large, shadowElevation = 3.dp,
                    modifier = Modifier.absoluteOffset { IntOffset(left, top) }.onSizeChanged { chip = it }
                        .widthIn(max = with(density) { safe.width.toDp() })) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_chevron_right), null,
                            Modifier.padding(start = Spacing.gap).rotate(Math.toDegrees(angle).toFloat()))
                        Text(title(page), Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelLarge)
                        Icon(painterResource(R.drawable.ic_memory_recenter), stringResource(R.string.map_memories_recenter),
                            Modifier.padding(start = Spacing.panel))
                        closeButton()
                    }
                }
            }
        }
    }
}

@Composable
private fun MemoryBubbleContent(
    memory: WorkoutMemory, workout: Workout?, title: String, compact: Boolean, actions: (@Composable () -> Unit)?,
) {
    val carousel = actions == null
    Column(if (carousel) Modifier.fillMaxSize() else Modifier) {
        Row(if (compact && carousel) Modifier.fillMaxHeight() else Modifier,
            verticalAlignment = Alignment.CenterVertically) {
            if (compact && memory.hasPhoto) MemoryPhoto(memory.id, Modifier.size(48.dp))
            Column(Modifier.weight(1f).padding(start = Spacing.panel)) {
                Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                if (compact && memory.text.isNotBlank()) Text(memory.text,
                    style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (actions == null) Spacer(Modifier.width(96.dp).height(48.dp)) else actions()
        }
        if (!compact) {
            if (memory.hasPhoto) MemoryPhoto(memory.id, Modifier.fillMaxWidth().weight(1f, fill = false).height(112.dp))
            val noteOnly = carousel && !memory.hasPhoto
            Column(Modifier.padding(horizontal = Spacing.panel).padding(bottom = Spacing.panel),
                verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
                if (memory.text.isNotBlank()) {
                    Box(if (noteOnly) Modifier.weight(1f) else Modifier, contentAlignment = Alignment.CenterStart) {
                        Text(memory.text, style = MaterialTheme.typography.bodyMedium,
                            maxLines = if (noteOnly) 7 else 3, overflow = TextOverflow.Ellipsis)
                    }
                }
                workout?.let {
                    Text(workoutDateLabel(it), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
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
internal fun MapMemoryPhoto(id: Long, onDismiss: () -> Unit) {
    MemoryPhoto(id, Modifier.fillMaxSize().background(Color.Black)
        .semantics { dismiss { onDismiss(); true } }
        .pointerInput(id) {
            detectDragGestures(onDragEnd = onDismiss) { change, _ -> change.consume() }
        }, maxEdge = 1280)
}

@ScreenPreview
@Composable
private fun MapMemoryPhotoPreview() = DesignPreview {
    MapMemoryPhoto(Samples.memory.id) {}
}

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
    MemoryOptions(data, MapMemorySettings(pins = true, nearby = true), true, {}) { _, _ -> }
}

@ScreenPreview
@Composable
private fun NearbyMemoryPreview() = DesignPreview {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        PreviewBackdrop()
        val center = IntOffset(constraints.maxWidth / 2, constraints.maxHeight / 2)
        val pages = listOf(MemoryPage(Samples.memory.copy(hasPhoto = true), Samples.workout, center, true),
            MemoryPage(Samples.memory.copy(id = 2), Samples.workout, center, false))
        NearbyMemoryCard(MemoryPreview(pages, null, null), IntRect(0, 0, constraints.maxWidth, constraints.maxHeight), {}, {}, {})
    }
}
