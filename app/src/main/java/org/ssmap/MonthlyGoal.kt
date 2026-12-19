package org.ssmap

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.time.LocalDate
import java.time.YearMonth
import java.util.Base64

internal enum class GoalMetric { DISTANCE, ACTIVE_TIME, WORKOUTS, ACTIVE_DAYS, ASCENT }

// Metres for distance and ascent, milliseconds for active time. A null sport combines all sports.
internal data class GoalTarget(val metric: GoalMetric, val amount: Double, val sport: Sport? = null) {
    init {
        require(amount.isFinite() && amount > 0)
        if (metric == GoalMetric.WORKOUTS || metric == GoalMetric.ACTIVE_DAYS || metric == GoalMetric.ACTIVE_TIME) {
            require(amount % 1.0 == 0.0)
        }
    }

    fun validFor(month: YearMonth, recurring: Boolean) =
        metric != GoalMetric.ACTIVE_DAYS || amount <= maxActiveDays(month, recurring)

    fun includes(row: GoalContribution) = (sport == null || sport == row.sport) && when (metric) {
        GoalMetric.DISTANCE -> row.distanceMeters > 0
        GoalMetric.ACTIVE_TIME -> row.activeMillis > 0
        GoalMetric.ASCENT -> (row.ascentMeters ?: 0.0) > 0
        GoalMetric.WORKOUTS, GoalMetric.ACTIVE_DAYS -> true
    }
}

internal fun maxActiveDays(month: YearMonth, recurring: Boolean) = if (recurring) 31 else month.lengthOfMonth()

@Entity(primaryKeys = ["seriesId", "month"])
internal data class MonthlyGoal(
    val seriesId: String,
    val month: YearMonth,
    @Embedded val target: GoalTarget,
    val recurring: Boolean,
    val started: Boolean = false,
    val pendingDay: LocalDate? = null,
    val result: Double? = null,
) {
    fun editable(current: YearMonth) = !started && month > current

    fun removable(current: YearMonth) = editable(current) ||
        (!recurring && month == current && pendingDay == null && result == null)

    // Each recurrence keeps exactly one scheduled successor. Removing it stops future months.
    fun startThrough(current: YearMonth): List<MonthlyGoal> {
        if (started || month > current) return listOf(this)
        if (!recurring) return listOf(copy(started = true))
        return buildList {
            var next = month
            while (next <= current) {
                add(copy(month = next, started = true))
                next = next.plusMonths(1)
            }
            add(copy(month = next))
        }
    }
}

internal data class GoalProgress(val goal: MonthlyGoal, val value: Double, val contributions: List<GoalContribution> = emptyList()) {
    val reached get() = value >= goal.target.amount
    fun visibleIn(month: YearMonth, sports: Set<Sport>) = goal.month == month &&
        (goal.target.sport == null || goal.target.sport in sports)
}

// Keep only the inputs needed until a month closes. Detach an outstanding month's rows before deletion or edits.
@Entity(
    foreignKeys = [ForeignKey(
        entity = Workout::class,
        parentColumns = ["id"],
        childColumns = ["workoutId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("workoutId", unique = true)],
)
internal data class GoalContribution(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutId: Long?,
    val day: LocalDate,
    val sport: Sport,
    val imported: Boolean,
    val trace: String?,
    val distanceMeters: Double,
    val activeMillis: Long,
    val ascentMeters: Double?,
)

internal fun Workout.goalContribution(
    day: LocalDate,
    points: List<TrackPoint>,
    now: Long,
    measureAscent: Boolean,
): GoalContribution? {
    if (status != WorkoutStatus.FINISHED || !distanceMeters.isFinite() || distanceMeters < 0) return null
    if (distanceMeters == 0.0 && activeMillis <= 0) return null
    if (imported) {
        // Partial and untimed imports have zero measured duration. Check chronology across segments too.
        if (distanceMeters == 0.0 || activeMillis <= 0 || finishedAt == null || finishedAt > now ||
            points.size < 2 || points.first().recordedAt != startedAt || points.last().recordedAt != finishedAt ||
            (1 until points.size).any { points[it].recordedAt < points[it - 1].recordedAt }) return null
    }
    val gain = if (measureAscent && distanceMeters > 0) {
        WorkoutReplay(points, imported).samples.lastOrNull()?.frame?.elevationGainMeters?.takeIf { it.isFinite() }
    } else null
    return GoalContribution(
        workoutId = id, day = day, sport = sport, imported = imported,
        trace = points.takeIf { it.isNotEmpty() }?.traceKey(),
        distanceMeters = distanceMeters, activeMillis = activeMillis.coerceAtLeast(0), ascentMeters = gain,
    )
}

// GPX export normalizes signed zeros and 180° longitude and can split segments at a GPS gap.
private fun List<TrackPoint>.traceKey(): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteBuffer.allocate(24)
    for (point in this) {
        buffer.clear()
        buffer.putLong(point.recordedAt)
        buffer.putDouble(point.latitude + 0.0)
        buffer.putDouble(if (point.longitude == 180.0) -180.0 else point.longitude + 0.0)
        digest.update(buffer.array())
    }
    return Base64.getEncoder().encodeToString(digest.digest())
}

// Apply priority before sport filtering so relabeling an import cannot count the same track twice.
internal fun List<GoalContribution>.uniqueTraces(): List<GoalContribution> {
    val seen = mutableSetOf<String>()
    return sortedWith(compareBy({ it.imported }, { it.id })).filter { it.trace == null || seen.add(it.trace) }
}

internal fun GoalTarget.progress(contributions: List<GoalContribution>): Double {
    val matching = contributions.filter(::includes)
    return when (metric) {
        GoalMetric.DISTANCE -> matching.sumOf { it.distanceMeters }
        GoalMetric.ACTIVE_TIME -> matching.sumOf { it.activeMillis.toDouble() }
        GoalMetric.WORKOUTS -> matching.size.toDouble()
        GoalMetric.ACTIVE_DAYS -> matching.distinctBy { it.day }.size.toDouble()
        GoalMetric.ASCENT -> matching.sumOf { it.ascentMeters ?: 0.0 }
    }
}
