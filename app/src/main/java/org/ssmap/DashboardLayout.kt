package org.ssmap

import android.content.SharedPreferences
import androidx.core.content.edit
import java.time.LocalDate
import java.util.Base64
import org.ssmap.DashboardValue.*

internal enum class DashboardValue(val label: Int) {
    TIME(R.string.active_time), DISTANCE(R.string.distance), COUNT(R.string.history),
    AVERAGE(R.string.library_average), LONGEST(R.string.dashboard_longest),
    DAYS(R.string.dashboard_days), FREQUENCY(R.string.dashboard_frequency),
    PEAK(R.string.dashboard_peak), GAIN(R.string.replay_elevation_gain), LOSS(R.string.elevation_loss),
    GAIN_AVERAGE(R.string.dashboard_gain_average), GAIN_MAX(R.string.dashboard_gain_max),
    LOW(R.string.minimum_height), HIGH(R.string.dashboard_high),
    UPHILL(R.string.terrain_up), DOWNHILL(R.string.terrain_down), FLAT(R.string.terrain_flat),
    CURRENT(R.string.dashboard_current), BEST(R.string.dashboard_best),
}

internal enum class BlockFamily(val label: Int, val figures: List<DashboardValue>, val series: List<DashboardValue> = figures,
    val section: ProfileSection? = null) {
    DURATION(R.string.active_time, listOf(TIME, AVERAGE, LONGEST), listOf(TIME)),
    DISTANCE(R.string.distance, listOf(DashboardValue.DISTANCE, AVERAGE, LONGEST), listOf(DashboardValue.DISTANCE)),
    ACTIVITIES(R.string.dashboard_activities, listOf(COUNT, DAYS, FREQUENCY), listOf(COUNT)),
    ELEVATION(R.string.dashboard_elevation, listOf(GAIN, LOSS, GAIN_AVERAGE, GAIN_MAX), listOf(GAIN, LOSS)),
    DISTRIBUTION(R.string.dashboard_distribution, listOf(TIME, DashboardValue.DISTANCE, COUNT, GAIN)),
    PERFORMANCE(R.string.dashboard_performance, listOf(AVERAGE, PEAK)),
    ALTITUDE(R.string.replay_height, listOf(LOW, HIGH)),
    TERRAIN(R.string.terrain_summary, listOf(UPHILL, DOWNHILL, FLAT)),
    STREAKS(R.string.dashboard_streaks, listOf(CURRENT, BEST), listOf(TIME, DashboardValue.DISTANCE, COUNT)),
    RECORDS(R.string.records, emptyList(), section = ProfileSection.RECORDS),
    GOALS(R.string.goals, emptyList(), section = ProfileSection.GOALS),
}

internal enum class DashboardChart(val label: Int) {
    NONE(R.string.dashboard_numbers), BARS(R.string.dashboard_bars),
    LINE(R.string.dashboard_line), PIE(R.string.dashboard_pie), HEATMAP(R.string.dashboard_heatmap)
}

internal enum class DistributionGroup(val label: Int) {
    SPORT(R.string.dashboard_sport), WEEKDAY(R.string.dashboard_weekday), HOUR(R.string.dashboard_hour)
}

internal val relativePeriods = linkedMapOf<StatisticsPeriod, Int>(
    StatisticsPeriod.ThisWeek to R.string.dashboard_week,
    StatisticsPeriod.ThisMonth to R.string.dashboard_month,
    StatisticsPeriod.ThisYear to R.string.dashboard_year,
    StatisticsPeriod.Last7Days to R.string.dashboard_seven,
    StatisticsPeriod.Last30Days to R.string.dashboard_thirty,
    StatisticsPeriod.AllTime to R.string.dashboard_all_time,
)

internal fun StatisticsPeriod?.encodePeriod(): String = when (this) {
    null -> ""
    is StatisticsPeriod.Custom -> "$from/$through"
    else -> toString()
}

internal fun decodePeriod(raw: String?): StatisticsPeriod? {
    relativePeriods.keys.find { it.encodePeriod() == raw }?.let { return it }
    if (raw == null || '/' !in raw) return null
    return runCatching {
        StatisticsPeriod.Custom(LocalDate.parse(raw.substringBefore('/')), LocalDate.parse(raw.substringAfter('/')))
    }.getOrNull()
}

internal data class DashboardBlock(
    val id: Int,
    val family: BlockFamily,
    val figures: Set<DashboardValue> = family.figures.toSet(),
    val chart: DashboardChart = DashboardChart.NONE,
    val series: DashboardValue = family.series.firstOrNull() ?: TIME,
    val cumulative: Boolean = false,
    val group: DistributionGroup = DistributionGroup.SPORT,
    val period: StatisticsPeriod? = null,
    val hidden: Boolean = false,
    val title: String = "",
    val heading: String = "",
    val collapsed: Boolean = false,
    val half: Boolean = false,
) {
    val supportsHalf get() = family.section == null && chart == DashboardChart.NONE &&
        family != BlockFamily.PERFORMANCE && !distribution
    val distribution get() = family == BlockFamily.DISTRIBUTION
    val canAccumulate get() = family in listOf(BlockFamily.DURATION, BlockFamily.DISTANCE,
        BlockFamily.ACTIVITIES, BlockFamily.ELEVATION, BlockFamily.TERRAIN)
    val charts get() = when {
        family.section != null -> listOf(DashboardChart.NONE)
        family == BlockFamily.STREAKS -> listOf(DashboardChart.NONE, DashboardChart.HEATMAP)
        distribution -> DashboardChart.entries - DashboardChart.HEATMAP
        else -> listOf(DashboardChart.NONE, DashboardChart.BARS, DashboardChart.LINE)
    }

    fun display(mode: DashboardChart) = copy(chart = mode,
        figures = if (mode == DashboardChart.NONE && figures.isEmpty()) family.figures.toSet() else figures)

    fun encode(): String {
        fun text(value: String) = Base64.getEncoder().encodeToString(value.toByteArray())
        val visibility = if (hidden) "hidden:" else ""
        val prefix = if (title.isEmpty() && heading.isEmpty() && !half && !collapsed) visibility
            else "${visibility}v2:${text(title)}:${text(heading)}:$collapsed:$half:"
        if (family.section != null) return "$prefix$id|$family"
        return prefix + listOf(id, family.name, figures.joinToString(","), chart.name, series.name,
            cumulative, group.name, period.encodePeriod()).joinToString("|")
    }

    companion object {
        fun decode(row: String): DashboardBlock? = runCatching {
            val raw = row.removePrefix("hidden:")
            val parts = raw.split(':', limit = 6)
            val base = decodeBlock(parts.last())
            if (parts.size == 1) return@runCatching base.copy(hidden = raw != row)
            require(parts.size == 6 && parts.first() == "v2")
            fun text(value: String) = Base64.getDecoder().decode(value).decodeToString()
            base.copy(hidden = raw != row, title = text(parts[1]), heading = text(parts[2]),
                collapsed = parts[3].toBooleanStrict(), half = parts[4].toBooleanStrict())
        }.getOrNull()

        private fun decodeBlock(raw: String): DashboardBlock {
            val fields = raw.split('|')
            val family = BlockFamily.valueOf(fields[1])
            if (family.section != null) {
                require(fields.size == 2 && fields[0].toInt() >= 0)
                return DashboardBlock(fields[0].toInt(), family)
            }
            require(fields.size == 8)
            val figures = fields[2].split(',').filter(String::isNotEmpty).map(DashboardValue::valueOf).toSet()
            val block = DashboardBlock(fields[0].toInt(), family, figures, DashboardChart.valueOf(fields[3]),
                // P07 stored a blank measure for figure-only streaks.
                if (family == BlockFamily.STREAKS && fields[4].isEmpty()) TIME else DashboardValue.valueOf(fields[4]),
                fields[5].toBooleanStrict(),
                DistributionGroup.valueOf(fields[6]), decodePeriod(fields[7]))
            require(block.id >= 0 && block.chart in block.charts && family.figures.containsAll(figures))
            require(figures.isNotEmpty() || block.chart != DashboardChart.NONE)
            require(block.series in family.series)
            require(!block.cumulative || block.canAccumulate)
            require(fields[7].isEmpty() || block.period != null)
            return block
        }
    }
}

internal val defaultDashboard = listOf(
    DashboardBlock(0, BlockFamily.DURATION, setOf(TIME), DashboardChart.BARS),
    DashboardBlock(1, BlockFamily.DISTANCE, setOf(DISTANCE), DashboardChart.LINE),
    DashboardBlock(2, BlockFamily.ACTIVITIES),
    DashboardBlock(3, BlockFamily.ELEVATION, setOf(GAIN, LOSS)),
    DashboardBlock(4, BlockFamily.DISTRIBUTION, setOf(TIME), DashboardChart.PIE),
)

internal fun List<DashboardBlock>.move(from: Int, to: Int) = toMutableList().apply { add(to, removeAt(from)) }

internal fun List<DashboardBlock>.insert(family: BlockFamily, duplicate: Int? = null): List<DashboardBlock> {
    val id = (maxOfOrNull { it.id } ?: -1) + 1
    if (duplicate == null) return this + DashboardBlock(id, family)
    return toMutableList().apply { add(duplicate + 1, get(duplicate).copy(id = id, heading = "", collapsed = false)) }
}

internal fun restoreDashboard(raw: String?): List<DashboardBlock> {
    if (raw == null) return defaultDashboard
    if (raw.isEmpty()) return emptyList()
    return raw.lines().mapNotNull(DashboardBlock::decode).distinctBy { it.id }.ifEmpty { defaultDashboard }
}

internal fun dashboardKey(sport: Sport?) = "dashboard-${sport?.name ?: "general"}"

internal fun SharedPreferences.dashboard(sport: Sport?) = restoreDashboard(getString(dashboardKey(sport), null))

internal fun SharedPreferences.saveDashboard(sport: Sport?, blocks: List<DashboardBlock>) {
    edit { putString(dashboardKey(sport), blocks.joinToString("\n") { it.encode() }) }
}

internal enum class DashboardTemplate(val label: Int) {
    ESSENTIAL(R.string.dashboard_essential), PERFORMANCE(R.string.dashboard_performance_template),
    REGULARITY(R.string.dashboard_regularity), MULTISPORT(R.string.dashboard_multisport);

    fun blocks(): List<DashboardBlock> = when (this) {
        ESSENTIAL -> defaultDashboard.take(4)
        PERFORMANCE -> listOf(
            DashboardBlock(0, BlockFamily.PERFORMANCE, chart = DashboardChart.LINE),
            DashboardBlock(1, BlockFamily.RECORDS),
            DashboardBlock(2, BlockFamily.DISTANCE, setOf(DISTANCE), DashboardChart.LINE, cumulative = true))
        REGULARITY -> listOf(
            DashboardBlock(0, BlockFamily.STREAKS, chart = DashboardChart.HEATMAP),
            DashboardBlock(1, BlockFamily.ACTIVITIES, setOf(DAYS, FREQUENCY)),
            DashboardBlock(2, BlockFamily.GOALS))
        MULTISPORT -> listOf(TIME, DISTANCE, COUNT).mapIndexed { id, metric ->
            DashboardBlock(id, BlockFamily.DISTRIBUTION, setOf(metric), DashboardChart.PIE, metric)
        }
    }
}
