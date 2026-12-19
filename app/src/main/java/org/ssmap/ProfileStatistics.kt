package org.ssmap

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal sealed interface StatisticsPeriod {
    data object ThisWeek : StatisticsPeriod
    data object ThisMonth : StatisticsPeriod
    data object ThisYear : StatisticsPeriod
    data object Last7Days : StatisticsPeriod
    data object Last30Days : StatisticsPeriod
    data object AllTime : StatisticsPeriod
    data class Custom(val from: LocalDate, val through: LocalDate) : StatisticsPeriod {
        init {
            require(from <= through)
        }
    }

    fun dates(today: LocalDate): ClosedRange<LocalDate> = when (this) {
        ThisWeek -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))..today
        ThisMonth -> today.withDayOfMonth(1)..today
        ThisYear -> today.withDayOfYear(1)..today
        Last7Days -> today.minusDays(6)..today
        Last30Days -> today.minusDays(29)..today
        AllTime -> LocalDate.MIN..today
        is Custom -> from..minOf(through, today)
    }
}

internal data class TrackStatistics(
    val gainMeters: Double?,
    val lossMeters: Double?,
    val minimumAltitudeMeters: Double?,
    val maximumAltitudeMeters: Double?,
    val peakMetersPerSecond: Double?,
    val terrainMeters: Map<TrackBand, Double>,
)

private fun Workout.measureTrack(replay: WorkoutReplay): TrackStatistics {
    val insights = WorkoutInsights(this, replay)
    return TrackStatistics(
        replay.samples.lastOrNull()?.frame?.elevationGainMeters, replay.elevationLossMeters,
        insights.minimumAltitudeMeters, insights.maximumAltitudeMeters, replay.fastest?.medianSpeed,
        if (TrackMode.GRADE in insights.modes) insights.terrain else insights.terrain.filterValues { it > 0 },
    )
}

internal fun WorkoutDao.observeStatistics() = observeHistory().distinctUntilChanged()
    .runningFold(StatisticsHistory(emptyList(), ::finishedTrackPoints), StatisticsHistory::updated)
    .drop(1).flowOn(Dispatchers.Default)

internal class StatisticsHistory(history: List<Workout>, private val readPoints: suspend (Long) -> List<TrackPoint>) {
    private val finished = history.filter { it.status == WorkoutStatus.FINISHED }
        .sortedWith(compareBy({ it.startedAt }, { it.id }))
    private val tracks = mutableMapOf<Long, TrackStatistics>()
    private val scores = mutableMapOf<Long, Map<RecordEvent, Long?>>()
    private val reading = Mutex()

    // Finished tracks are immutable. Metadata and sport edits only affect grouping and presentation.
    suspend fun updated(history: List<Workout>): StatisticsHistory {
        val next = StatisticsHistory(history, readPoints)
        reading.withLock {
            for (workout in next.finished) {
                tracks[workout.id]?.let { next.tracks[workout.id] = it }
                scores[workout.id]?.let { next.scores[workout.id] = it }
            }
        }
        return next
    }

    // Keep all candidates, including runners-up, so removing a winner can restore earlier improvements.
    suspend fun records(
        sport: Sport,
        events: Set<RecordEvent> = defaultRecordEvents(sport),
    ): Map<RecordEvent, List<PersonalRecord>> = withContext(Dispatchers.Default) {
        val progression = mutableMapOf<RecordEvent, MutableList<PersonalRecord>>()
        for (workout in finished) {
            ensureActive()
            if (workout.imported || workout.sport != sport) continue
            val values = reading.withLock { recordScores(workout, events) }
            for (event in events) {
                val score = values[event] ?: continue
                val history = progression.getOrPut(event) { mutableListOf() }
                if (event.improves(score, history.lastOrNull()?.value)) {
                    history.add(PersonalRecord(event, sport, score, workout.startedAt, workout.id))
                }
            }
        }
        progression
    }

    private suspend fun recordScores(workout: Workout, events: Set<RecordEvent>): Map<RecordEvent, Long?> {
        val id = workout.id
        val cached = scores[id].orEmpty()
        if (cached.keys.containsAll(events)) return cached
        val needsTrack = events.any { event ->
            event !in cached && when (event) {
                RecordEvent.LongestDistance, RecordEvent.LongestActiveTime -> false
                RecordEvent.GreatestAscent -> id !in tracks
                is RecordEvent.Fastest, is RecordEvent.Farthest -> true
            }
        }
        val replay = if (needsTrack) WorkoutReplay(readPoints(id)) else null
        if (replay != null) tracks.getOrPut(id) { workout.measureTrack(replay) }
        // Cache missing results too, but do not accumulate every past custom target.
        return events.associateWith { event ->
            if (event in cached) cached[event] else event.score(workout, tracks[id], replay)
        }.also { scores[id] = it }
    }

    suspend fun calculate(
        period: StatisticsPeriod,
        sports: Set<Sport> = Sport.entries.toSet(),
        zone: ZoneId = ZoneId.systemDefault(),
        today: LocalDate = LocalDate.now(zone),
    ): PeriodStatistics = withContext(Dispatchers.Default) {
        val dates = period.dates(today)
        val activities = mutableListOf<ActivityStatistics>()
        val undated = mutableListOf<Workout>()
        var cumulative = ActivityTotals()
        for (workout in finished) {
            ensureActive()
            if (workout.sport !in sports) continue
            val time = workout.activityTimeMillis
            if (time == null) {
                if (period == StatisticsPeriod.AllTime) undated.add(workout)
                continue
            }
            val departure = Instant.ofEpochMilli(time).atZone(zone).toLocalDateTime()
            if (departure.toLocalDate() !in dates) continue
            // Share only the derived numbers across blocks. Read at most one full track at a time.
            val track = reading.withLock {
                tracks.getOrPut(workout.id) {
                    workout.measureTrack(WorkoutReplay(readPoints(workout.id), workout.imported, workout.usesConstantSpeedReplay))
                }
            }
            cumulative = cumulative.add(workout, track)
            activities.add(ActivityStatistics(workout, departure, track, cumulative))
        }
        val from = if (period == StatisticsPeriod.AllTime) activities.firstOrNull()?.departure?.toLocalDate() else dates.start
        PeriodStatistics(activities, undated, from, dates.endInclusive, today)
    }
}

internal data class ActivityStatistics(
    val workout: Workout,
    val departure: LocalDateTime,
    val track: TrackStatistics,
    val cumulative: ActivityTotals,
)

internal data class ActivityTotals(
    val count: Int = 0,
    val distanceMeters: Double = 0.0,
    val activeMillis: Long? = null,
    val gainMeters: Double? = null,
    val lossMeters: Double? = null,
) {
    fun add(workout: Workout, track: TrackStatistics) = ActivityTotals(
        count + 1, distanceMeters + workout.distanceMeters,
        workout.measuredActiveMillis?.plus(activeMillis ?: 0L) ?: activeMillis,
        track.gainMeters?.plus(gainMeters ?: 0.0) ?: gainMeters,
        track.lossMeters?.plus(lossMeters ?: 0.0) ?: lossMeters,
    )
}

internal class SportPerformance(activities: List<ActivityStatistics>) {
    private val timed = activities.filter { (it.workout.measuredActiveMillis ?: 0L) > 0 }
    val averageMetersPerSecond = timed.sumOf { it.workout.activeMillis }.takeIf { it > 0 }?.let { millis ->
        timed.sumOf { it.workout.distanceMeters } * 1000 / millis
    }
    val peakMetersPerSecond = timed.mapNotNull { it.track.peakMetersPerSecond }.maxOrNull()
    val averageSecondsPerKm = averageMetersPerSecond?.takeIf { it > 0 }?.let { 1000 / it }
    val bestSecondsPerKm = peakMetersPerSecond?.takeIf { it > 0 }?.let { 1000 / it }
}

internal class PeriodStatistics(
    val activities: List<ActivityStatistics>,
    val undated: List<Workout>,
    val from: LocalDate?,
    val through: LocalDate,
    today: LocalDate,
) {
    val undatedDistances = undated.associate { it.id to it.distanceMeters }
    val dated = activities.lastOrNull()?.cumulative ?: ActivityTotals()
    val totals = dated.copy(distanceMeters = dated.distanceMeters + undatedDistances.values.sum())
    val averageDistanceMeters = dated.count.takeIf { it > 0 }?.let { dated.distanceMeters / it }
    val longestDistanceMeters = activities.maxOfOrNull { it.workout.distanceMeters }
    val averageActiveMillis = dated.activeMillis?.toDouble()?.div(activities.count { it.workout.measuredActiveMillis != null })
    val longestActiveMillis = activities.mapNotNull { it.workout.measuredActiveMillis }.maxOrNull()
    val averageGainMeters = dated.gainMeters?.div(activities.count { it.track.gainMeters != null })
    val maximumGainMeters = activities.mapNotNull { it.track.gainMeters }.maxOrNull()
    val minimumAltitudeMeters = activities.mapNotNull { it.track.minimumAltitudeMeters }.minOrNull()
    val maximumAltitudeMeters = activities.mapNotNull { it.track.maximumAltitudeMeters }.maxOrNull()
    val terrainMeters = TrackBand.entries.mapNotNull { band ->
        val meters = activities.mapNotNull { it.track.terrainMeters[band] }
        if (meters.isEmpty()) null else band to meters.sum()
    }.toMap()
    val performance = activities.groupBy { it.workout.sport }.mapValues { SportPerformance(it.value) }

    private fun <K> totalsBy(key: (ActivityStatistics) -> K) =
        activities.groupingBy(key).fold(ActivityTotals()) { sum, item -> sum.add(item.workout, item.track) }

    val bySport = totalsBy { it.workout.sport }
    val byWeekday = totalsBy { it.departure.dayOfWeek }.let { days ->
        DayOfWeek.values().associateWith { days[it] ?: ActivityTotals() }
    }
    val byHour = totalsBy { it.departure.hour }.let { hours ->
        (0..23).associateWith { hours[it] ?: ActivityTotals() }
    }
    val byDay = totalsBy { it.departure.toLocalDate() }
    val activeDays = byDay.size
    val workoutsPerWeek = from?.takeIf { it <= through }?.let {
        dated.count * 7.0 / (ChronoUnit.DAYS.between(it, through) + 1)
    }
    val currentStreak: Int
    val longestStreak: Int

    init {
        var previous: LocalDate? = null
        var streak = 0
        var longest = 0
        for (day in byDay.keys) {
            streak = if (previous?.plusDays(1) == day) streak + 1 else 1
            longest = maxOf(longest, streak)
            previous = day
        }
        longestStreak = longest
        currentStreak = if (previous == through || through == today && previous == today.minusDays(1)) streak else 0
    }
}
