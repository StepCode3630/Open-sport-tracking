package org.ssmap

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.TypeConverter
import androidx.room.Update
import androidx.room.withTransaction
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZonedDateTime
import java.util.UUID

internal class GoalDates {
    @TypeConverter fun encodeMonth(month: YearMonth): String = month.toString()
    @TypeConverter fun decodeMonth(value: String): YearMonth = YearMonth.parse(value)
    @TypeConverter fun encodeDay(day: LocalDate): Long = day.toEpochDay()
    @TypeConverter fun decodeDay(value: Long): LocalDate = LocalDate.ofEpochDay(value)
}

@Dao
internal interface GoalDao {
    @Query("SELECT * FROM MonthlyGoal WHERE result IS NULL")
    suspend fun unfinished(): List<MonthlyGoal>

    @Query("SELECT * FROM MonthlyGoal ORDER BY month DESC, seriesId")
    suspend fun all(): List<MonthlyGoal>

    @Insert suspend fun insert(goal: MonthlyGoal)
    @Update suspend fun update(goal: MonthlyGoal)
    @Delete suspend fun delete(goal: MonthlyGoal)
    @Insert suspend fun insert(contribution: GoalContribution)

    @Query("SELECT * FROM GoalContribution WHERE day BETWEEN :from AND :through")
    suspend fun contributions(from: LocalDate, through: LocalDate): List<GoalContribution>

    @Query("UPDATE GoalContribution SET workoutId = NULL WHERE day BETWEEN :from AND :through")
    suspend fun detach(from: LocalDate, through: LocalDate)

    @Query("UPDATE GoalContribution SET workoutId = NULL WHERE workoutId = :id")
    suspend fun retainContribution(id: Long): Int

    @Query("DELETE FROM GoalContribution WHERE day BETWEEN :from AND :through")
    suspend fun clear(from: LocalDate, through: LocalDate)

    @Query("UPDATE GoalContribution SET sport = :sport WHERE workoutId = :id")
    suspend fun changeSport(id: Long, sport: Sport)
}

internal data class WorkoutDeletion(
    val workout: Workout,
    val records: List<RetainedRecord>,
    val goalIds: Set<String>,
    val earlierIds: List<Long>,
)

internal class MonthlyGoalStore(
    private val database: WorkoutDatabase,
    private val now: () -> ZonedDateTime = { ZonedDateTime.now() },
) {
    private val goals = database.goals()
    private val workouts = database.workouts()

    suspend fun create(month: YearMonth, target: GoalTarget, recurring: Boolean): MonthlyGoal =
        database.withTransaction {
            val current = YearMonth.from(now())
            require(month > current && target.validFor(month, recurring))
            val goal = MonthlyGoal(UUID.randomUUID().toString(), month, target, recurring)
            goals.insert(goal)
            goal
        }

    suspend fun edit(goal: MonthlyGoal, target: GoalTarget): Boolean = database.withTransaction {
        val current = YearMonth.from(now())
        if (!goal.editable(current) || !target.validFor(goal.month, goal.recurring) || goal !in goals.unfinished()) {
            return@withTransaction false
        }
        goals.update(goal.copy(target = target))
        true
    }

    suspend fun remove(goal: MonthlyGoal): Boolean = database.withTransaction {
        val current = YearMonth.from(now())
        val unfinished = goals.unfinished()
        if (!goal.removable(current) || goal !in unfinished) return@withTransaction false
        goals.delete(goal)
        if (unfinished.none { it != goal && it.month == goal.month }) {
            goals.clear(goal.month.atDay(1), goal.month.atEndOfMonth())
        }
        true
    }

    fun observeProgress() = database.invalidationTracker.createFlow("MonthlyGoal", "GoalContribution").map { progress() }

    suspend fun progress(): List<GoalProgress> = database.withTransaction {
        advance(now())
        val months = mutableMapOf<YearMonth, List<GoalContribution>>()
        goals.all().map { goal ->
            val rows = if (goal.result == null && goal.started) {
                months.getOrPut(goal.month) { contributions(goal.month) }
            } else emptyList()
            GoalProgress(goal, goal.result ?: goal.target.progress(rows),
                if (goal.pendingDay == null) rows.filter(goal.target::includes) else emptyList())
        }
    }

    suspend fun importWorkout(gpx: GpxWorkout): Long = database.withTransaction {
        val time = now()
        val active = advance(time)
        val id = workouts.insert(gpx.workout)
        workouts.insert(gpx.points.map { it.copy(workoutId = id) })
        val day = gpx.workout.departure(time)
        if (YearMonth.from(day) == YearMonth.from(time)) {
            contribute(gpx.workout.copy(id = id), day, active, time, gpx.points)
        }
        id
    }

    suspend fun finish(workout: Workout) = database.withTransaction {
        require(!workout.imported && workout.status == WorkoutStatus.FINISHED)
        if (workouts.openWorkout()?.id != workout.id) return@withTransaction
        val time = now()
        val active = advance(time)
        val pending = active.firstOrNull { it.pendingDay != null }?.pendingDay
        workouts.update(workout)
        contribute(workout, pending ?: workout.departure(time), active, time)
        if (pending != null) close(YearMonth.from(pending), active)
    }

    suspend fun changeSport(id: Long, sport: Sport): Int = database.withTransaction {
        advance(now())
        val changed = workouts.updateFinishedSport(id, sport)
        if (changed == 1) goals.changeSport(id, sport)
        changed
    }

    private suspend fun earlierRecordings(workout: Workout) = if (workout.imported) emptyList()
        else workouts.earlierRecordings(workout.sport, workout.startedAt, workout.id)

    private suspend fun affectedGoals(id: Long, month: YearMonth): Set<String> {
        val active = goals.unfinished().filter { it.month == month && it.started && it.pendingDay == null }
        if (active.isEmpty()) return emptySet()
        val row = contributions(month).firstOrNull { it.workoutId == id } ?: return emptySet()
        return active.filter { it.target.includes(row) }.map { it.seriesId }.toSet()
    }

    suspend fun prepareDeletion(workout: Workout, customEvents: Set<RecordEvent> = emptySet()): WorkoutDeletion {
        val earlier = earlierRecordings(workout)
        val records = if (workout.imported) emptyList() else {
            val history = StatisticsHistory(earlier, workouts.retainedRecords(), workouts::finishedTrackPoints)
            history.recordsSetBy(workout, defaultRecordEvents(workout.sport) + customEvents)
        }
        val goalIds = affectedGoals(workout.id, YearMonth.from(now()))
        return WorkoutDeletion(workout, records, goalIds, earlier.map { it.id })
    }

    suspend fun deleteWorkout(
        deletion: WorkoutDeletion,
        keepRecords: Boolean,
        keepGoals: Boolean,
    ): Boolean = database.withTransaction {
        val workout = deletion.workout
        val time = now()
        // Finished tracks are immutable. Recheck the inputs after the user has reviewed the choices.
        if (workouts.finishedWorkout(workout.id) != workout ||
            earlierRecordings(workout).map { it.id } != deletion.earlierIds ||
            affectedGoals(workout.id, YearMonth.from(time)) != deletion.goalIds) return@withTransaction false
        advance(time)
        if (keepRecords && deletion.records.isNotEmpty()) workouts.retain(deletion.records)
        if (keepGoals && deletion.goalIds.isNotEmpty()) check(goals.retainContribution(workout.id) == 1)
        check(workouts.deleteFinishedWorkout(workout.id) == 1)
        true
    }

    private fun Workout.departure(time: ZonedDateTime) =
        Instant.ofEpochMilli(startedAt).atZone(time.zone).toLocalDate()

    private suspend fun contribute(
        workout: Workout,
        day: LocalDate,
        active: List<MonthlyGoal>,
        time: ZonedDateTime,
        points: List<TrackPoint>? = null,
    ) {
        val month = YearMonth.from(day)
        val targets = active.filter { it.month == month && (!workout.imported || it.pendingDay == null) }
        if (targets.isEmpty()) return
        val contribution = workout.goalContribution(
            day, points ?: workouts.finishedTrackPoints(workout.id), time.toInstant().toEpochMilli(),
            targets.any { it.target.metric == GoalMetric.ASCENT },
        )
        if (contribution != null) goals.insert(contribution)
    }

    // Run in the same transaction as each history change, including the first one after a missed month.
    private suspend fun advance(time: ZonedDateTime): List<MonthlyGoal> {
        val current = YearMonth.from(time)
        val active = mutableListOf<MonthlyGoal>()
        val past = mutableListOf<MonthlyGoal>()
        for (goal in goals.unfinished()) {
            for (item in goal.startThrough(current)) {
                if (item.month != goal.month) goals.insert(item)
                else if (item != goal) goals.update(item)
                if (!item.started) continue
                if (item.month < current && item.pendingDay == null) past.add(item)
                else active.add(item)
            }
        }
        if (past.isEmpty()) return active
        // A zone change must not move a recording whose departure was locked at rollover.
        val openDay = if (active.any { it.pendingDay != null }) null else workouts.openWorkout()?.departure(time)
        for ((month, rows) in past.groupBy { it.month }) {
            if (openDay != null && YearMonth.from(openDay) == month) {
                goals.detach(month.atDay(1), month.atEndOfMonth())
                for (goal in rows) {
                    val pending = goal.copy(pendingDay = openDay)
                    goals.update(pending)
                    active.add(pending)
                }
            } else close(month, rows)
        }
        return active
    }

    private suspend fun contributions(month: YearMonth) =
        goals.contributions(month.atDay(1), month.atEndOfMonth()).uniqueTraces()

    private suspend fun close(month: YearMonth, active: List<MonthlyGoal>) {
        val rows = contributions(month)
        for (goal in active.filter { it.month == month }) {
            goals.update(goal.copy(pendingDay = null, result = goal.target.progress(rows)))
        }
        goals.clear(month.atDay(1), month.atEndOfMonth())
    }
}
