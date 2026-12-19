package org.ssmap

import androidx.room.Entity
import androidx.room.TypeConverter
import kotlin.math.roundToLong

internal sealed interface RecordEvent {
    data object LongestDistance : RecordEvent
    data object LongestActiveTime : RecordEvent
    data object GreatestAscent : RecordEvent

    data class Fastest(val meters: Double) : RecordEvent {
        init { require(meters.isFinite() && meters > 0) }
    }

    data class Farthest(val millis: Long) : RecordEvent {
        init { require(millis > 0) }
    }
}

internal fun defaultRecordEvents(sport: Sport): Set<RecordEvent> = buildSet {
    add(RecordEvent.LongestDistance)
    add(RecordEvent.LongestActiveTime)
    add(RecordEvent.GreatestAscent)
    for (meters in listOf(1_000.0, 5_000.0, 10_000.0, 21_097.5, 42_195.0)) add(RecordEvent.Fastest(meters))
    if (sport == Sport.CYCLING) {
        for (meters in listOf(20_000.0, 50_000.0, 100_000.0)) add(RecordEvent.Fastest(meters))
    }
    for (minutes in listOf(15, 30, 60)) add(RecordEvent.Farthest(minutes * 60_000L))
}

// Whole seconds for durations and fastest efforts, whole metres for distances and ascent.
internal data class PersonalRecord(
    val event: RecordEvent,
    val sport: Sport,
    val value: Long,
    val startedAt: Long,
    val workoutId: Long?,
)

@Entity(primaryKeys = ["sport", "startedAt", "event", "value"])
internal data class RetainedRecord(
    val event: RecordEvent,
    val sport: Sport,
    val value: Long,
    val startedAt: Long,
)

internal class RecordEvents {
    @TypeConverter
    fun encode(event: RecordEvent): String = when (event) {
        RecordEvent.LongestDistance -> "distance"
        RecordEvent.LongestActiveTime -> "time"
        RecordEvent.GreatestAscent -> "ascent"
        is RecordEvent.Fastest -> "fastest:${event.meters}"
        is RecordEvent.Farthest -> "farthest:${event.millis}"
    }

    @TypeConverter
    fun decode(key: String): RecordEvent = when {
        key == "distance" -> RecordEvent.LongestDistance
        key == "time" -> RecordEvent.LongestActiveTime
        key == "ascent" -> RecordEvent.GreatestAscent
        key.startsWith("fastest:") -> RecordEvent.Fastest(key.substringAfter(':').toDouble())
        key.startsWith("farthest:") -> RecordEvent.Farthest(key.substringAfter(':').toLong())
        else -> error("Unknown record event")
    }
}

internal fun RecordEvent.score(workout: Workout, track: TrackStatistics?, replay: WorkoutReplay?): Long? {
    val amount = when (this) {
        RecordEvent.LongestDistance -> workout.distanceMeters
        RecordEvent.LongestActiveTime -> if (workout.distanceMeters.isFinite() && workout.distanceMeters > 0)
            workout.activeMillis / 1000.0 else null
        RecordEvent.GreatestAscent -> track?.gainMeters
        is RecordEvent.Fastest -> replay?.fastestMillis(meters)?.div(1000.0)
        is RecordEvent.Farthest -> replay?.farthestMeters(millis)
    }
    return amount?.takeIf { it.isFinite() }?.roundToLong()?.takeIf { it > 0 }
}

internal fun RecordEvent.improves(value: Long, previous: Long?): Boolean = when {
    previous == null -> true
    this is RecordEvent.Fastest -> value < previous
    else -> value > previous
}
