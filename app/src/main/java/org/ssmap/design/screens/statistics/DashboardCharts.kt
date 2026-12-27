package org.ssmap.design.screens.statistics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToLong
import org.ssmap.*
import org.ssmap.DashboardValue.*
import org.ssmap.design.components.Metric
import org.ssmap.design.components.SportIcon
import org.ssmap.design.components.SportLabel
import org.ssmap.design.preview.ComponentPreview
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.Samples
import org.ssmap.design.theme.Spacing

@Composable
internal fun DashboardValue.format(number: Double?, family: BlockFamily, sport: Sport? = null): String {
    if (number == null) return stringResource(R.string.no_speed)
    return when (this) {
        TIME -> duration(number.roundToLong())
        DISTANCE, UPHILL, DOWNHILL, FLAT -> distance(number)
        AVERAGE, LONGEST, PEAK -> when (family) {
            BlockFamily.DURATION -> duration(number.roundToLong())
            BlockFamily.DISTANCE -> distance(number)
            else -> performance(number, sport == Sport.RUNNING)
        }
        DAYS, COUNT -> number.toInt().toString()
        FREQUENCY -> decimal(number, 1)
        CURRENT, BEST -> pluralStringResource(R.plurals.dashboard_n_days, number.toInt(), number.toInt())
        else -> elevation(number)
    }
}

internal fun DashboardValue.caption(sport: Sport?) = when {
    sport == Sport.RUNNING && this == AVERAGE -> R.string.average_pace
    sport == Sport.RUNNING && this == PEAK -> R.string.fastest_pace
    sport != null && this == AVERAGE -> R.string.average_speed
    sport != null && this == PEAK -> R.string.maximum_speed
    else -> label
}

@Composable
internal fun DashboardSection(block: DashboardBlock, stats: PeriodStatistics, open: (DashboardFocus) -> Unit) {
    val family = block.family
    val single = block.figures.singleOrNull()
    val title = block.title.ifBlank { stringResource(family.label) }
    val inline = single != null && (single.label == family.label ||
        block.supportsHalf && title == stringResource(single.label))
    val noData = stats.activities.isEmpty() && (stats.undatedDistances.isEmpty() || family != BlockFamily.DISTANCE)
    HorizontalDivider()
    Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val header = if (inline && !noData) Modifier.clickable(role = Role.Button,
            onClickLabel = stringResource(R.string.dashboard_open)) { open(DashboardFocus(block.id, single)) }
            .heightIn(min = 48.dp) else Modifier
        FlowRow(header.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.semantics { heading() }.padding(end = 8.dp),
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (inline && !noData) {
                Text(single.format(stats.figure(single, family), family), style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold)
            }
        }
        if (block.period != null && (noData || block.chart == DashboardChart.NONE || block.distribution ||
                family == BlockFamily.PERFORMANCE)) Caption(periodLabel(block.period))
        when {
            noData -> Caption(stringResource(R.string.dashboard_empty))
            block.distribution -> Distribution(block, stats, null, open)
            family == BlockFamily.PERFORMANCE -> for (sport in Sport.entries) {
                if (sport !in stats.bySport) continue
                SportLabel(sport) { Text(stringResource(sport.label), style = MaterialTheme.typography.titleMedium) }
                Figures(block, stats, sport, open)
                Timeline(block, stats, sport, null, open)
            }
            else -> {
                if (!inline) Figures(block, stats, null, open)
                Timeline(block, stats, null, null, open)
                if (family == BlockFamily.DISTANCE && stats.undatedDistances.isNotEmpty()) {
                    Caption(if (DISTANCE in block.figures) stringResource(R.string.dashboard_undated,
                        distance(stats.undatedDistances.values.sum())) else stringResource(R.string.dashboard_dated_only))
                }
            }
        }
    }
}

@Composable
private fun Figures(block: DashboardBlock, stats: PeriodStatistics, sport: Sport?, open: (DashboardFocus) -> Unit) {
    if (block.figures.isEmpty()) return
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (value in block.family.figures) if (value in block.figures) {
            Metric(value.caption(sport), value.format(stats.figure(value, block.family, sport), block.family, sport),
                Modifier.widthIn(min = 94.dp).clickable(role = Role.Button,
                    onClickLabel = stringResource(R.string.dashboard_open)) { open(DashboardFocus(block.id, value, sport)) })
        }
    }
}

@Composable
internal fun Caption(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun Timeline(block: DashboardBlock, stats: PeriodStatistics, sport: Sport?, focus: DashboardFocus?,
    open: (DashboardFocus) -> Unit) {
    if (block.chart == DashboardChart.NONE) return
    val value = block.series
    if (block.chart == DashboardChart.HEATMAP) {
        ActivityCalendar(block, stats, focus, open)
        return
    }
    val points = remember(stats, block, sport) { stats.timeline(block, sport) }
    val mode = when {
        block.cumulative -> R.string.dashboard_cumulative
        value == COUNT -> R.string.dashboard_daily
        else -> R.string.dashboard_individual
    }
    val caption = buildList {
        if (block.period != null && sport == null && focus == null) add(periodLabel(block.period))
        if (value.label != block.family.label) add(stringResource(value.caption(sport)))
        add(stringResource(mode))
    }
    Caption(caption.joinToString(" · "))
    val date = DateTimeFormatter.ofPattern(if (stats.from?.year == stats.through.year) "d MMM" else "dd/MM/yy", Locale.FRENCH)
    val values = remember(points) { points.map { it.value } }
    val index = points.indexOfFirst { it.key == focus?.key }
    fun select(i: Int) = open((focus ?: DashboardFocus(block.id, value, sport)).copy(key = points[i].key))
    val format: @Composable (Double) -> String = {
        if (sport == Sport.RUNNING) stringResource(R.string.pace_value, paceTime(it))
        else value.format(it, block.family, sport)
    }
    Plot(block.chart, values, { points[it].day.format(date) }, focus != null, index, ::select, format)
    if (focus != null && values.any { it != null }) PointControls(index, values, ::select) { i ->
        val point = points[i]
        val time = if (value == COUNT) point.day.format(date)
            else stats.activities.first { it.workout.id == point.key }.departure.format(
                DateTimeFormatter.ofPattern("d MMM yy · HH:mm", Locale.FRENCH))
        stringResource(R.string.dashboard_series, time, point.value?.let { format(it) } ?: stringResource(R.string.no_speed))
    }
}

@Composable
internal fun Plot(chart: DashboardChart, values: List<Double?>, label: (Int) -> String,
    detail: Boolean, index: Int, select: (Int) -> Unit, format: @Composable (Double) -> String) {
    val measured = remember(values) { values.filterNotNull() }
    val high = measured.maxOrNull()
    if (high == null) {
        Caption(stringResource(R.string.dashboard_missing))
        return
    }
    val bars = chart == DashboardChart.BARS
    val minimum = measured.min()
    val fit = !bars && high > minimum
    val low = if (fit) minimum else minOf(0.0, minimum)
    val top = if (fit) high else maxOf(high, 0.0)
    val description = if (minimum == high) stringResource(R.string.dashboard_series, stringResource(chart.label), format(high))
        else stringResource(R.string.dashboard_chart_range, stringResource(chart.label), format(minimum), format(high))
    val height = if (detail) 176.dp else 104.dp
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val narrow = maxWidth.value / LocalDensity.current.fontScale < 320
        Column {
            if (narrow) Caption(description)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!narrow) Column(Modifier.height(height).weight(1f), verticalArrangement = Arrangement.SpaceBetween) {
                    Text(format(top), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (low != top) Text(format(low), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(Modifier.weight(3f)) {
                    val modifier = Modifier.semantics { contentDescription = description }
                    PlotCanvas(modifier.fillMaxWidth().height(height).padding(vertical = 8.dp, horizontal = 4.dp)
                        .chartInput(detail, true, { select(values.indexOfFirst { it != null }) }) { point, size ->
                            val i = plotIndex(point.x / size.width, values.size, bars)
                            if (values[i] != null) select(i)
                        }, values, bars, low, top, index)
                    val ticks = if (narrow || values.size < 3 || values.size == 4) 2 else 3
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        (0 until ticks).map { label(it * values.lastIndex / (ticks - 1)) }.distinct().forEach {
                            Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlotCanvas(modifier: Modifier, values: List<Double?>, bars: Boolean, low: Double,
    top: Double, selected: Int) {
    val spread = (top - low).takeIf { it > 0 } ?: 1.0
    val ink = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val blue = MaterialTheme.colorScheme.secondary
    val gold = colorResource(if (org.ssmap.useDarkAppearance()) R.color.sunflower_gold else R.color.chart_amber)
    Canvas(modifier) {
        fun y(v: Double) = (size.height * ((top - v) / spread)).toFloat()
        val baseline = y(0.0)
        val step = size.width / values.size
        val width = minOf(step * .68f, 36.dp.toPx())
        for (i in 0..2) {
            val row = size.height * i / 2
            drawLine(grid, Offset(0f, row), Offset(size.width, row), 1.dp.toPx())
        }
        var previous: Offset? = null
        values.forEachIndexed { index, amount ->
            if (amount == null) {
                previous = null
                return@forEachIndexed
            }
            val x = if (bars || values.size == 1) (index + .5f) * step else size.width * index / values.lastIndex
            val point = Offset(x, y(amount))
            if (index == selected) drawLine(ink, Offset(x, 0f), Offset(x, size.height), 1.5.dp.toPx())
            if (bars) {
                if (amount == 0.0) drawCircle(ink, minOf(width / 2, 2.dp.toPx()), point)
                else drawRoundRect(if (amount == top) gold else blue, Offset(x - width / 2, minOf(point.y, baseline)),
                    Size(width, kotlin.math.abs(baseline - point.y)), CornerRadius(3.dp.toPx()))
            } else {
                previous?.let { drawLine(ink, it, point, 2.5.dp.toPx(), StrokeCap.Round) }
                if (values.size <= 40 || previous == null) drawCircle(ink, 3.5.dp.toPx(), point)
                previous = point
            }
            if (index == selected) {
                drawCircle(ink, 7.dp.toPx(), point)
                drawCircle(if (ink == gold) blue else gold, 4.dp.toPx(), point)
            }
        }
    }
}

@Composable
internal fun Distribution(block: DashboardBlock, stats: PeriodStatistics, focus: DashboardFocus?,
    open: (DashboardFocus) -> Unit) {
    val metric = block.series
    val groups = stats.groups(block.group)
    val keys = groups.keys.toList()
    val labels = keys.map {
        when (block.group) {
            DistributionGroup.SPORT -> stringResource(Sport.entries[it].label)
            DistributionGroup.WEEKDAY -> java.time.DayOfWeek.of(it + 1).getDisplayName(TextStyle.SHORT, Locale.FRENCH)
            DistributionGroup.HOUR -> stringResource(R.string.dashboard_hour_label, it)
        }
    }
    val selected = keys.indexOfFirst { it.toLong() == focus?.key }
    fun choose(index: Int, value: DashboardValue = metric) =
        open(DashboardFocus(block.id, value, key = keys[index].toLong()))
    val select: (Int) -> Unit = { choose(it) }
    val grouped = stringResource(block.group.label)
    val figures = block.family.figures.filter { it in block.figures }
    val buckets = groups.values.toList()
    val amounts = buckets.map { it.measure(metric) }
    val showChart = block.chart != DashboardChart.NONE
    val single = figures.singleOrNull()
    val caption = if (showChart) metric else single
    Caption(if (caption == null) grouped else stringResource(R.string.dashboard_series, stringResource(caption.label), grouped))
    if (block.chart == DashboardChart.BARS || block.chart == DashboardChart.LINE) {
        Plot(block.chart, amounts, labels::get, focus != null, selected, select) { metric.format(it, block.family) }
    }
    val sum = amounts.filterNotNull().sum()
    val pie = block.chart == DashboardChart.PIE && sum > 0
    if (block.chart == DashboardChart.PIE && !pie) {
        Caption(stringResource(if (amounts.any { it != null }) R.string.dashboard_zero else R.string.dashboard_missing))
    }
    @Composable fun controls() {
        if (focus != null && amounts.any { it != null }) PointControls(selected, amounts, select) {
            val amount = amounts[it]
            val label = stringResource(R.string.dashboard_series, labels[it], metric.format(amount, block.family))
            if (pie && amount != null) stringResource(R.string.dashboard_series, label,
                stringResource(R.string.track_share, decimal(100 * amount / sum, 1))) else label
        }
    }
    if (!pie && (figures.isEmpty() || focus != null)) {
        controls()
        return
    }
    val indices = amounts.indices.filter { !pie || buckets[it].count > 0 }
    val palette = listOf(colorResource(if (org.ssmap.useDarkAppearance()) R.color.sunflower_gold else R.color.chart_amber), MaterialTheme.colorScheme.secondary,
        MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.onSurface)
    fun color(index: Int) = palette.getOrNull(index) ?: Color.hsv((index * 137.5f) % 360, .55f, .76f)
    val compact = figures.size <= 1 && (single == null || single == caption)
    val inline = compact && LocalDensity.current.fontScale <= 1.25f
    FlowRow(Modifier.fillMaxWidth(),
        horizontalArrangement = if (focus != null) Arrangement.Center else Arrangement.spacedBy(18.dp),
        maxItemsInEachRow = if (inline) 2 else 1, verticalArrangement = Arrangement.spacedBy(Spacing.panel),
        itemVerticalAlignment = Alignment.CenterVertically) {
        val pieLabel = stringResource(R.string.dashboard_series, stringResource(R.string.dashboard_pie), grouped)
        if (pie) Canvas(Modifier.size(if (focus == null) 112.dp else 168.dp)
            .semantics { contentDescription = pieLabel }
            .chartInput(focus != null, false, { select(amounts.indexOfFirst { (it ?: 0.0) > 0 }) }) { point, size ->
                pieIndex(point.x / size.width, point.y / size.height, amounts)?.let(select)
            }) {
            var start = -90f
            indices.forEachIndexed { position, index ->
                val sweep = (360 * (amounts[index] ?: 0.0) / sum).toFloat()
                drawArc(color(position).copy(alpha = if (selected < 0 || selected == index) 1f else .4f),
                    start, sweep, useCenter = true)
                start += sweep
            }
        }
        if (focus != null) return@FlowRow
        Column(Modifier.weight(1f).widthIn(min = 174.dp), verticalArrangement = Arrangement.spacedBy(Spacing.gap)) {
            indices.forEachIndexed { position, index ->
                Row(Modifier.clickable(role = Role.Button) { choose(index, caption ?: figures.first()) }
                    .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                    if (pie) {
                        val tint = if ((amounts[index] ?: 0.0) > 0) color(position) else MaterialTheme.colorScheme.outlineVariant
                        Box(Modifier.size(12.dp).background(tint, CircleShape))
                    }
                    if (block.group == DistributionGroup.SPORT) SportIcon(Sport.entries[keys[index]])
                    Text(labels[index], Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    if (compact) {
                        val text = if (single != null) single.format(buckets[index].measure(single), block.family)
                            else amounts[index]?.let { stringResource(R.string.track_share, decimal(100 * it / sum, 1)) }
                                ?: stringResource(R.string.no_speed)
                        Text(text, style = MaterialTheme.typography.titleSmall)
                    }
                }
                if (!compact) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.panel)) {
                        for (value in figures) Text(stringResource(R.string.dashboard_series, stringResource(value.label),
                            value.format(buckets[index].measure(value), block.family)),
                            Modifier.clickable(role = Role.Button) { choose(index, value) }.padding(vertical = 12.dp),
                            style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
    controls()
}

@ComponentPreview
@Composable
private fun DashboardChartsPreview() = DesignPreview {
    Column { DashboardSection(Samples.block, Samples.stats) {} }
}
