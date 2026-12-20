package org.ssmap.design.screens.statistics

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import org.ssmap.*
import org.ssmap.design.preview.ComponentPreview
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.Samples

private val monthTitle = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.FRENCH)
private val dayTitle = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.FRENCH)

@Composable
internal fun ActivityCalendar(block: DashboardBlock, stats: PeriodStatistics, focus: DashboardFocus?,
    open: (DashboardFocus) -> Unit) {
    val from = stats.from ?: return
    val through = stats.through
    if (through < from) return
    val metric = block.series
    val selectedDay = focus?.key?.let(LocalDate::ofEpochDay)
    var page by rememberSaveable(from, through) { mutableStateOf(YearMonth.from(selectedDay ?: through)) }
    val month = page.coerceIn(YearMonth.from(from), YearMonth.from(through))
    fun turn(delta: Long) {
        page = month.plusMonths(delta)
        if (focus?.key != null) open(focus.copy(key = null))
    }
    val maximum = remember(stats, metric) { stats.byDay.values.mapNotNull { it.measure(metric) }.maxOrNull() }
    val first = maxOf(from, month.atDay(1))
    val last = minOf(through, month.atEndOfMonth())
    val offset = first.dayOfWeek.ordinal
    val weeks = (last.dayOfMonth - first.dayOfMonth + offset) / 7 + 1
    val colors = MaterialTheme.colorScheme
    val blue = colorResource(R.color.wisteria_blue)
    fun pick(day: LocalDate) = open((focus ?: DashboardFocus(block.id, metric)).copy(key = day.toEpochDay()))
    @Composable fun amount(day: LocalDate): String {
        val total = stats.byDay[day] ?: return stringResource(R.string.dashboard_rest)
        return total.measure(metric)?.let { metric.format(it, block.family) } ?: stringResource(R.string.dashboard_missing)
    }
    val title = listOfNotNull(if (focus == null) block.period?.let { periodLabel(it) } else null,
        stringResource(metric.label), maximum?.let { stringResource(R.string.dashboard_calendar_scale,
            metric.format(it, block.family)) } ?: stringResource(R.string.dashboard_missing))
    Caption(title.joinToString(" · "))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        StepButton(true, first > from, month = true) { turn(-1) }
        Text(month.format(monthTitle), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center)
        StepButton(false, month.atEndOfMonth() < through, month = true) { turn(1) }
    }
    Row {
        for (day in DayOfWeek.values()) Text(day.getDisplayName(TextStyle.NARROW, Locale.FRENCH),
            Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
    }
    val onDay by rememberUpdatedState(::pick)
    val drag = if (focus == null) Modifier else Modifier.pointerInput(month, from, through) {
        detectDragGestures { change, _ ->
            val column = (change.position.x / size.width * 7).toInt().coerceIn(0, 6)
            val row = (change.position.y / size.height * weeks).toInt().coerceIn(0, weeks - 1)
            val date = first.plusDays((row * 7 + column - offset).toLong())
            if (date in first..last) onDay(date)
        }
    }
    Column(drag) {
        repeat(weeks) { week ->
            Row {
                repeat(7) { column ->
                    val day = first.plusDays((week * 7 + column - offset).toLong())
                    val cell = Modifier.weight(1f).height(if (focus == null) 40.dp else 48.dp)
                    if (day !in first..last) {
                        Box(cell)
                    } else {
                        val totals = stats.byDay[day]
                        val value = totals?.measure(metric)
                        val intensity = if (maximum != null && maximum > 0 && value != null) (value / maximum).toFloat() else 0f
                        val shape = RoundedCornerShape(6.dp)
                        val active = day == selectedDay
                        val border = when {
                            active -> Modifier.border(2.dp, colors.onSurface, shape)
                            totals != null && value == null -> Modifier.border(1.dp, colors.outline, shape)
                            else -> Modifier
                        }
                        val label = stringResource(R.string.dashboard_series, day.format(dayTitle), amount(day))
                        val fill = if (value == null) colors.onSurface.copy(alpha = .05f)
                            else blue.copy(alpha = .33f + .67f * intensity)
                        Box(cell.clickable(role = Role.Button) { pick(day) }
                            .semantics { contentDescription = label; selected = active }
                            .padding(2.dp).background(fill, shape).then(border), contentAlignment = Alignment.Center) {
                            Text(day.dayOfMonth.toString(), style = MaterialTheme.typography.labelMedium,
                                color = if (fill.compositeOver(colors.surface).luminance() > .179f) Color.Black else Color.White)
                        }
                    }
                }
            }
        }
    }
    if (selectedDay != null) Text(stringResource(R.string.dashboard_series, selectedDay.format(dayTitle),
        amount(selectedDay)), style = MaterialTheme.typography.titleMedium)
}

@ComponentPreview
@Composable
private fun ActivityCalendarPreview() = DesignPreview {
    ActivityCalendar(Samples.calendar, Samples.stats, null) {}
}
