package org.ssmap.design.screens.statistics

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalWindowInfo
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import kotlinx.coroutines.isActive
import org.ssmap.*
import org.ssmap.design.components.PrimaryButton
import org.ssmap.design.components.SportLabel
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.Samples
import org.ssmap.design.preview.ScreenPreview

private enum class EditorAction { ADD, COPY, REPLACE, RESET, DELETE, CONFIGURE, RENAME, SECTION, TEMPLATES, APPLY_TEMPLATE }

@Composable
private fun layoutName(sport: Sport?) = stringResource(sport?.label ?: R.string.dashboard_general)

@Composable
internal fun DashboardEditor(
    layout: Sport?, blocks: List<DashboardBlock>, loadLayout: (Sport?) -> List<DashboardBlock>,
    preview: (List<DashboardBlock>) -> Unit, save: (List<DashboardBlock>) -> Unit, skipRegular: Boolean,
    header: @Composable (() -> Unit) -> Unit, initiallyEditing: Boolean = false,
    render: @Composable (DashboardBlock) -> Unit,
) {
    var editing by rememberSaveable { mutableStateOf(initiallyEditing) }
    var compact by rememberSaveable { mutableStateOf(false) }
    var undo by rememberSaveable(layout) { mutableStateOf<String?>(null) }
    var action by rememberSaveable { mutableStateOf<EditorAction?>(null) }
    var template by rememberSaveable { mutableStateOf(DashboardTemplate.ESSENTIAL) }
    var source by rememberSaveable { mutableStateOf<Sport?>(null) }
    var selected by rememberSaveable { mutableIntStateOf(-1) }
    var options by remember { mutableStateOf(false) }
    val cancel = { action = null }
    val block = blocks.getOrNull(selected)
    val name = layoutName(layout)
    val list = rememberLazyGridState()
    val haptic = LocalHapticFeedback.current
    var moving by remember { mutableStateOf<Int?>(null) }
    var finger by remember { mutableFloatStateOf(0f) }
    var dragged by remember { mutableStateOf(false) }
    var grab by remember { mutableFloatStateOf(0f) }
    val latest by rememberUpdatedState(blocks)
    var original by remember { mutableStateOf(emptyList<DashboardBlock>()) }
    fun change(next: List<DashboardBlock>, before: List<DashboardBlock> = latest) {
        if (next == latest) return
        undo = before.joinToString("\n") { it.encode() }
        save(next)
    }
    fun start(id: Int, y: Float) {
        val item = list.layoutInfo.visibleItemsInfo.find { it.key == id } ?: return
        dragged = false
        original = latest
        grab = y
        finger = item.offset.y + y
        moving = id
        editing = true
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }
    fun drag(delta: Float) {
        if (delta == 0f) return
        dragged = true
        finger += delta
    }
    fun stop() {
        moving = null
    }
    val edge = with(LocalDensity.current) { 56.dp.toPx() }
    LaunchedEffect(moving) {
        val id = moving ?: return@LaunchedEffect
        while (isActive) {
            withFrameNanos { }
            if (!dragged) continue
            val info = list.layoutInfo
            val current = info.visibleItemsInfo.find { it.key == id } ?: run { stop(); return@LaunchedEffect }
            val from = latest.indexOfFirst { it.id == id }
            val target = info.visibleItemsInfo.firstOrNull {
                val center = it.offset.y + it.size.height / 2
                it.key is Int && if (it.index < current.index) finger < center
                    else it.index > current.index && finger > center
            }
            if (target != null && from >= 0 && current.index == from + 1) {
                val to = latest.indexOfFirst { it.id == target.key }
                if (to >= 0 && to != from) {
                    // Keep the viewport anchored when the first visible block moves.
                    if (minOf(from, to) + 1 == list.firstVisibleItemIndex) {
                        list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
                    }
                    change(latest.move(from, to), original)
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
            }
            val delta = when {
                finger < info.viewportStartOffset + edge -> -edge / 8
                finger > info.viewportEndOffset - edge -> edge / 8
                else -> 0f
            }
            if (delta != 0f) list.scrollBy(delta)
        }
    }
    val shake = remember { Animatable(0f) }
    LaunchedEffect(editing) {
        if (editing) shake.animateTo(0f, keyframes {
            durationMillis = 240
            -0.7f at 60
            0.7f at 120
            -0.4f at 180
        })
    }
    val finish = { stop(); editing = false; compact = false; undo = null }
    BackHandler(enabled = editing, onBack = finish)
    fun add(at: Int) {
        selected = at
        action = EditorAction.ADD
    }
    val density = LocalDensity.current
    val columns = if (LocalWindowInfo.current.containerSize.width >= with(density) { 360.dp.roundToPx() } &&
        density.fontScale <= 1.15f) 2 else 1
    Column(Modifier.fillMaxSize()) {
        LazyVerticalGrid(GridCells.Fixed(columns), Modifier.weight(1f).fillMaxWidth(), state = list,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                if (!editing) Column { header { editing = true } }
                else Text(stringResource(R.string.dashboard_layout, name), style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(vertical = 12.dp))
            }
            var folded = false
            blocks.forEachIndexed { index, item ->
                if (!editing && item.heading.isNotEmpty()) {
                    folded = item.collapsed
                    item(key = "section-${item.id}", span = { GridItemSpan(maxLineSpan) }) {
                        Row(Modifier.fillMaxWidth().clickable {
                            save(blocks.toMutableList().apply { set(index, item.copy(collapsed = !item.collapsed)) })
                        }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(item.heading, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                            Icon(painterResource(R.drawable.ic_chevron_right),
                                stringResource(if (item.collapsed) R.string.dashboard_expand else R.string.dashboard_fold, item.heading),
                                Modifier.rotate(if (item.collapsed) 0f else 90f))
                        }
                    }
                }
                if (!editing && (folded || item.hidden || skipRegular && item.family.section == null)) return@forEachIndexed
                val narrow = !editing && item.supportsHalf && item.half
                item(key = item.id, span = { GridItemSpan(if (narrow) 1 else maxLineSpan) }) {
                    val active = moving == item.id
                    val scale by animateFloatAsState(if (active) 1.03f else 1f, label = "lift")
                    val shape = MaterialTheme.shapes.medium
                    val color = MaterialTheme.colorScheme
                    val label = item.title.ifBlank { stringResource(item.family.label) }
                    val configure = { selected = index; action = EditorAction.CONFIGURE }

                    Box(Modifier.fillMaxWidth()
                        .pointerInput(item.id) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { start(item.id, it.y) }, onDragEnd = ::stop, onDragCancel = ::stop,
                            ) { event, amount -> event.consume(); drag(amount.y) }
                        }
                        .then(if (active) Modifier else Modifier.animateItem())
                        .zIndex(if (active) 1f else 0f)
                        .then(if (active) Modifier.background(color.secondaryContainer, shape) else Modifier)
                        .graphicsLayer {
                            if (active) {
                                val offset = list.layoutInfo.visibleItemsInfo.find { it.key == item.id }?.offset?.y
                                if (offset != null) translationY = finger - grab - offset
                                shadowElevation = 8.dp.toPx()
                            }
                            scaleX = scale
                            scaleY = scale
                            rotationZ = shake.value
                            this.shape = shape
                        }) {
                        Column(if (editing) Modifier.fillMaxWidth().background(color.surface, shape)
                            .border(1.dp, if (active) color.primary else color.outlineVariant, shape) else Modifier) {
                            if (editing) {
                                if (item.heading.isNotEmpty()) Text(item.heading, Modifier.padding(8.dp),
                                    style = MaterialTheme.typography.titleMedium)
                                var menu by remember { mutableStateOf(false) }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = { menu = true }, modifier = Modifier.draggable(
                                        rememberDraggableState { drag(it) }, Orientation.Vertical,
                                        onDragStarted = { start(item.id, it.y) }, onDragStopped = { stop() })) {
                                        Icon(painterResource(R.drawable.ic_drag), stringResource(R.string.dashboard_move, label))
                                    }
                                    Column(Modifier.weight(1f).then(if (item.family.section == null)
                                        Modifier.clickable(onClick = configure) else Modifier)) {
                                        Text(if (compact || item.hidden || item.family.section != null) label
                                            else stringResource(R.string.dashboard_customize), color = color.primary)
                                        if (item.half && item.supportsHalf) Text(stringResource(R.string.dashboard_half),
                                            style = MaterialTheme.typography.labelSmall)
                                        if (item.hidden) Text(stringResource(R.string.dashboard_hidden))
                                        if (compact || item.hidden) BlockCaption(item)
                                    }
                                    if (compact) Miniature(item)
                                    else if (item.family.section == null) IconButton(onClick = configure) {
                                        Icon(painterResource(R.drawable.ic_edit), stringResource(R.string.dashboard_modify, label))
                                    }
                                    Box {
                                        IconButton(onClick = { menu = true }) {
                                            Icon(painterResource(R.drawable.ic_more), stringResource(R.string.dashboard_more) + " · " + label)
                                        }
                                        DropdownMenu(menu, { menu = false }) {
                                            @Composable fun entry(title: String, run: () -> Unit) {
                                                DropdownMenuItem(text = { Text(title) }, onClick = { menu = false; run() })
                                            }
                                            if (item.family.section == null) entry(stringResource(R.string.dashboard_customize), configure)
                                            entry(stringResource(R.string.dashboard_rename)) { selected = index; action = EditorAction.RENAME }
                                            entry(stringResource(if (item.heading.isEmpty()) R.string.dashboard_section else R.string.dashboard_edit_section)) {
                                                selected = index
                                                action = EditorAction.SECTION
                                            }
                                            if (item.supportsHalf) entry(stringResource(if (item.half) R.string.dashboard_wide else R.string.dashboard_half)) {
                                                change(blocks.toMutableList().apply { set(index, item.copy(half = !item.half)) })
                                            }
                                            entry(stringResource(R.string.dashboard_duplicate, label)) { change(blocks.insert(item.family, index)) }
                                            entry(stringResource(if (item.hidden) R.string.dashboard_restore else R.string.dashboard_hide)) {
                                                change(blocks.toMutableList().apply { set(index, item.copy(hidden = !item.hidden)) })
                                            }
                                            if (index > 0) entry(stringResource(R.string.profile_move_up, label)) { change(blocks.move(index, index - 1)) }
                                            if (index < blocks.lastIndex) entry(stringResource(R.string.profile_move_down, label)) { change(blocks.move(index, index + 1)) }
                                            entry(stringResource(R.string.dashboard_after)) { add(index + 1) }
                                            entry(stringResource(R.string.dashboard_remove, label)) { selected = index; action = EditorAction.DELETE }
                                        }
                                    }
                                }
                            }
                            if (!editing) render(item)
                            else if (!compact && !item.hidden) ReadOnlyBlock(item,
                                if (item.family.section == null) configure else null
                            ) { render(item) }
                        }
                    }
                }
            }
            if (editing) item(span = { GridItemSpan(maxLineSpan) }) {
                PrimaryButton(onClick = { add(blocks.size) }, Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.dashboard_add))
                }
            }
        }
        if (editing) Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(enabled = undo != null, onClick = { save(restoreDashboard(undo)); undo = null }) {
                Icon(painterResource(R.drawable.ic_undo), stringResource(R.string.dashboard_undo))
            }
            IconButton(onClick = { add(blocks.size) }) {
                Icon(painterResource(R.drawable.ic_add), stringResource(R.string.dashboard_add))
            }
            Box {
                IconButton(onClick = { options = true }) {
                    Icon(painterResource(R.drawable.ic_more), stringResource(R.string.dashboard_more))
                }
                DropdownMenu(options, { options = false }) {
                    DropdownMenuItem(text = { Text(stringResource(if (compact) R.string.dashboard_full else R.string.dashboard_compact)) },
                        onClick = { options = false; compact = !compact })
                    DropdownMenuItem(text = { Text(stringResource(R.string.dashboard_templates)) },
                        onClick = { options = false; action = EditorAction.TEMPLATES })
                    DropdownMenuItem(text = { Text(stringResource(R.string.dashboard_copy)) },
                        onClick = { options = false; action = EditorAction.COPY })
                    DropdownMenuItem(text = { Text(stringResource(R.string.dashboard_reset)) },
                        onClick = { options = false; action = EditorAction.RESET })
                }
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = finish) { Text(stringResource(R.string.dashboard_done)) }
        }
    }
    when (action) {
        EditorAction.RENAME, EditorAction.SECTION -> if (block != null) {
            val section = action == EditorAction.SECTION
            var text by rememberSaveable(block.id, section) { mutableStateOf(if (section) block.heading else block.title) }
            AlertDialog(onDismissRequest = cancel,
                title = { Text(stringResource(if (section) R.string.dashboard_edit_section else R.string.dashboard_rename)) },
                text = {
                    OutlinedTextField(text, { text = it }, singleLine = true,
                        placeholder = { Text(stringResource(block.family.label)) },
                        supportingText = { Text(stringResource(if (section) R.string.dashboard_hint_section else R.string.dashboard_hint_title)) })
                }, confirmButton = {
                    TextButton(onClick = {
                        val value = text.trim()
                        val updated = if (section) block.copy(heading = value, collapsed = value.isNotEmpty() && block.collapsed)
                            else block.copy(title = value)
                        change(blocks.toMutableList().apply { set(selected, updated) })
                        cancel()
                    }) { Text(stringResource(R.string.dashboard_done)) }
                }, dismissButton = { Cancel(cancel) })
        }
        EditorAction.TEMPLATES -> Choices(stringResource(R.string.dashboard_templates), cancel) {
            for (option in DashboardTemplate.entries) TextButton(onClick = {
                template = option
                action = EditorAction.APPLY_TEMPLATE
            }, Modifier.fillMaxWidth()) { Text(stringResource(option.label)) }
        }
        EditorAction.ADD -> Choices(stringResource(R.string.dashboard_add), cancel) {
            Text(stringResource(R.string.dashboard_sample), style = MaterialTheme.typography.labelMedium)
            for (family in BlockFamily.entries) TextButton(onClick = {
                val next = blocks.insert(family).move(blocks.size, selected)
                change(next)
                action = if (family.section == null) EditorAction.CONFIGURE else null
            }, Modifier.fillMaxWidth()) {
                Miniature(defaultDashboard.find { it.family == family } ?: DashboardBlock(0, family))
                Text(stringResource(family.label), Modifier.weight(1f).padding(start = 12.dp))
            }
        }
        EditorAction.COPY -> Choices(stringResource(R.string.dashboard_copy_from), cancel) {
            for (sport in listOf(null) + Sport.entries) if (sport != layout) TextButton(onClick = {
                source = sport
                action = EditorAction.REPLACE
            }, Modifier.fillMaxWidth()) { SportLabel(sport) { Text(layoutName(sport)) } }
        }
        EditorAction.REPLACE, EditorAction.RESET, EditorAction.APPLY_TEMPLATE -> {
            val reset = action == EditorAction.RESET
            val preset = action == EditorAction.APPLY_TEMPLATE
            val next = remember(source, action, template) {
                when {
                    reset -> defaultDashboard
                    preset -> template.blocks()
                    else -> loadLayout(source)
                }
            }
            androidx.compose.runtime.DisposableEffect(next) {
                preview(next)
                onDispose { preview(emptyList()) }
            }
            AlertDialog(onDismissRequest = cancel, title = { Text(stringResource(R.string.dashboard_replace, name)) },
                text = {
                    LazyColumn {
                        item {
                            Text(if (reset) stringResource(R.string.dashboard_replace_default)
                                else stringResource(R.string.dashboard_replace_copy, if (preset) stringResource(template.label) else layoutName(source)))
                            Text(stringResource(R.string.dashboard_preview_filters), style = MaterialTheme.typography.labelMedium)
                            if (next.isEmpty()) Text(stringResource(R.string.dashboard_empty_layout))
                        }
                        itemsIndexed(next) { _, item ->
                            if (item.heading.isNotEmpty()) Text(item.heading, style = MaterialTheme.typography.titleLarge)
                            if (item.hidden) Text(item.title.ifBlank { stringResource(item.family.label) } + " · " + stringResource(R.string.dashboard_hidden))
                            else ReadOnlyBlock(item) { render(item) }
                        }
                    }
                }, confirmButton = {
                    TextButton(onClick = { change(next); cancel() }) { Text(stringResource(R.string.dashboard_replace_action)) }
                }, dismissButton = { Cancel(cancel) })
        }
        EditorAction.DELETE -> if (block != null) AlertDialog(onDismissRequest = cancel,
            title = { Text(stringResource(R.string.dashboard_confirm_remove, block.title.ifBlank { stringResource(block.family.label) })) },
            confirmButton = {
                TextButton(onClick = { change(blocks - block); cancel() }) { Text(stringResource(R.string.dashboard_delete)) }
            }, dismissButton = { Cancel(cancel) })
        EditorAction.CONFIGURE -> if (block != null) ConfigureBlock(block, cancel, { render(block) }) { updated ->
            change(blocks.toMutableList().apply { set(selected, updated) })
        }
        null -> Unit
    }
}

@Composable
private fun ReadOnlyBlock(block: DashboardBlock, configure: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        val title = block.title.ifBlank { stringResource(block.family.label) }
        Column(Modifier.clearAndSetSemantics { contentDescription = title }) { content() }
        // Keep chart gestures and analysis links out of the editor.
        Box(Modifier.matchParentSize().then(if (configure == null) Modifier.pointerInput(Unit) {}
            else Modifier.clickable(role = Role.Button, onClickLabel = stringResource(R.string.dashboard_customize),
                onClick = configure)))
    }
}

@Composable
private fun BlockCaption(item: DashboardBlock) {
    Text(when (item.family.section) {
        ProfileSection.RECORDS -> stringResource(R.string.dashboard_all_time)
        ProfileSection.GOALS -> stringResource(R.string.dashboard_month)
        else -> stringResource(R.string.dashboard_series, stringResource(item.chart.label), periodLabel(item.period))
    }, style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun Miniature(block: DashboardBlock) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.size(60.dp, 40.dp).background(colors.secondaryContainer, MaterialTheme.shapes.small),
        contentAlignment = Alignment.Center) {
        if (block.chart == DashboardChart.NONE) {
            val icon = when (block.family) {
                BlockFamily.DURATION -> R.drawable.ic_clock
                BlockFamily.DISTANCE -> R.drawable.ic_track
                BlockFamily.ACTIVITIES -> R.drawable.ic_workouts
                BlockFamily.ELEVATION, BlockFamily.ALTITUDE -> R.drawable.ic_gain
                BlockFamily.DISTRIBUTION -> R.drawable.ic_statistics
                BlockFamily.PERFORMANCE -> R.drawable.ic_speed
                BlockFamily.TERRAIN -> R.drawable.ic_terrain
                BlockFamily.STREAKS -> R.drawable.ic_timer
                BlockFamily.RECORDS -> R.drawable.ic_records
                BlockFamily.GOALS -> R.drawable.ic_goals
            }
            Icon(painterResource(icon), null, tint = colors.onSecondaryContainer)
        } else Canvas(Modifier.size(40.dp, 24.dp)) {
            val ink = colors.onSecondaryContainer
            val step = size.width / 5
            val heights = listOf(.3f, .7f, .45f, 1f, .65f)
            when (block.chart) {
                DashboardChart.PIE -> {
                    drawCircle(ink)
                    drawArc(colors.secondaryContainer, -90f, 85f, true, Offset(center.x - center.y, 0f),
                        Size(size.height, size.height))
                }
                DashboardChart.HEATMAP -> repeat(15) { i ->
                    drawRect(ink.copy(alpha = heights[i * 3 % 5]), Offset(i % 5 * step, i / 5 * step), Size(step * .8f, step * .8f))
                }
                DashboardChart.LINE -> {
                    fun point(i: Int) = Offset((i + .5f) * step, size.height * (1 - heights[i]))
                    for (i in 1..4) drawLine(ink, point(i - 1), point(i), 2.dp.toPx())
                }
                else -> heights.forEachIndexed { i, h ->
                    drawRect(ink, Offset(i * step, size.height * (1 - h)), Size(step * .7f, size.height * h))
                }
            }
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
private fun ConfigureBlock(block: DashboardBlock, dismiss: () -> Unit, render: @Composable () -> Unit, save: (DashboardBlock) -> Unit) {
    var dates by rememberSaveable { mutableStateOf(false) }
    if (dates) PeriodSelection(block.period, true, { dates = false }) {
        save(block.copy(period = it))
        dates = false
    }
    val chart = block.chart != DashboardChart.NONE
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.padding(16.dp)) {
                TextButton(onClick = dismiss, modifier = Modifier.align(Alignment.End)) {
                    Text(stringResource(R.string.dashboard_done))
                }
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    ReadOnlyBlock(block, content = render)
                }
                HorizontalDivider()
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
            }
        }
    }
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
    DashboardEditor(null, listOf(Samples.block, Samples.calendar), { defaultDashboard }, {}, {},
        skipRegular = false, header = {}, initiallyEditing = true) {
        DashboardSection(it, Samples.stats) {}
    }
}
