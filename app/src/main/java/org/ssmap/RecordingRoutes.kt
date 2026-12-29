package org.ssmap

import org.maplibre.geojson.Point

internal data class RouteStart(val id: Long, val latitude: Double, val longitude: Double) {
    fun distanceFrom(gps: RecordingGps.Ready) = routeDistance(gps.latitude, gps.longitude, latitude, longitude)
}

// Both GeoJSON formats start their coordinate arrays with longitude and latitude.
private val firstCoordinate = Regex(""""coordinates"\s*:\s*(?:\[\s*){2,3}\s*([-\d.eE+]+)\s*,\s*([-\d.eE+]+)\s*[,\]]""")

internal data class RoutePrefix(val id: Long, val prefix: String) {
    fun start(): RouteStart? {
        val match = firstCoordinate.find(prefix) ?: return null
        val longitude = match.groupValues[1].toDoubleOrNull() ?: return null
        val latitude = match.groupValues[2].toDoubleOrNull() ?: return null
        return RouteStart(id, latitude, longitude)
    }
}

internal suspend fun WorkoutDatabase.routeStarts() = buildMap {
    workouts().routeStarts(MAX_GPS_GAP_MILLIS).forEach { put("workout-${it.id}", it) }
    itineraries().routePrefixes().forEach { route ->
        route.start()?.let { put("route-${it.id}", it) }
    }
}

internal fun suggestions(items: List<LibraryItem>, sport: Sport, distances: Map<String, Double>): List<LibraryItem> {
    val radius = when (sport) {
        Sport.WALKING -> 2000
        Sport.RUNNING -> 5000
        Sport.CYCLING -> 15000
    }
    fun nearby(item: LibraryItem) = (distances[item.key] ?: Double.MAX_VALUE) <= radius
    return items.filter { item ->
        when (item) {
            is Workout -> item.sport == sport
            is ItinerarySummary -> when (item.profile) {
                ItineraryProfile.GPX -> true
                ItineraryProfile.BIKE -> sport == Sport.CYCLING
                ItineraryProfile.WALK -> sport != Sport.CYCLING
            }
        }
    }.distinctBy { it.key }.sortedWith(compareByDescending<LibraryItem> { nearby(it) }
        .thenByDescending { it.favorite }
        .thenBy { if (nearby(it)) distances[it.key] else null })
        .take(10)
}

internal data class RecordingRoute(val item: LibraryItem, val segments: List<List<Point>>, val preview: LibraryPreview,
                                   val replay: WorkoutReplay)

internal suspend fun WorkoutDatabase.recordingRoute(key: String): RecordingRoute {
    val id = key.substringAfter('-').toLong()
    if (key.startsWith("workout-")) {
        val workout = checkNotNull(workouts().finishedWorkout(id))
        val replay = WorkoutReplay(workouts().finishedTrackPoints(id), workout.imported, workout.usesConstantSpeedReplay)
        return RecordingRoute(workout, replay.track.segments, replay.preview(false), replay)
    }
    val route = checkNotNull(itineraries().find(id))
    val item = ItinerarySummary(id, route.departure, route.arrival, route.profile, route.distanceMeters,
        route.name, route.description, route.favorite)
    val prepared = PreparedGpx.fromSaved(route)
    val preview = if (route.profile == ItineraryProfile.GPX) prepared.replay.preview(false) else LibraryPreview()
    return RecordingRoute(item, prepared.segments, preview, prepared.replay)
}
