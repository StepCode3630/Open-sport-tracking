package org.ssmap

internal data class GpxWorkout(val workout: Workout, val points: List<TrackPoint>)

internal fun gpxWorkout(segments: List<List<RoutePoint>>, sport: Sport, importedAt: Long): GpxWorkout {
    val hasTiming = segments.all { segment ->
        segment.all { it.recordedAt != null } &&
            segment.zipWithNext().all { (from, to) -> checkNotNull(from.recordedAt) <= checkNotNull(to.recordedAt) }
    }
    var firstTime: Long? = null
    var lastTime: Long? = null
    var activeMillis = 0L
    var distanceMeters = 0.0
    val points = buildList {
        segments.forEachIndexed { index, segment ->
            var previous: RoutePoint? = null
            for (point in segment) {
                val time = point.recordedAt
                if (time != null) {
                    firstTime = minOf(firstTime ?: time, time)
                    lastTime = maxOf(lastTime ?: time, time)
                }
                val last = previous
                var speed: Double? = null
                if (last != null) {
                    val step = routeDistance(last.latitude, last.longitude, point.latitude, point.longitude)
                    distanceMeters += step
                    if (hasTiming) {
                        val elapsed = checkNotNull(time) - checkNotNull(last.recordedAt)
                        activeMillis += elapsed
                        if (elapsed > 0) speed = step / (elapsed / 1000.0)
                    }
                }
                add(TrackPoint(
                    workoutId = 0,
                    segment = index,
                    recordedAt = time ?: importedAt,
                    activeMillis = activeMillis,
                    latitude = point.latitude,
                    longitude = point.longitude,
                    altitudeMeters = point.altitudeMeters,
                    accuracyMeters = 0f,
                    speedMetersPerSecond = speed,
                ))
                previous = point
            }
        }
    }
    return GpxWorkout(Workout(
        sport = sport,
        startedAt = firstTime ?: importedAt,
        finishedAt = lastTime,
        status = WorkoutStatus.FINISHED,
        segment = segments.lastIndex,
        activeMillis = activeMillis,
        distanceMeters = distanceMeters,
        imported = true,
    ), points)
}
