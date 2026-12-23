package org.ssmap

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.AtomicFile
import java.io.File
import org.maplibre.geojson.MultiLineString
import org.maplibre.geojson.Point

internal fun Context.preparedRouteFile() = AtomicFile(File(noBackupFilesDir, "prepared-route.gpx"))

internal class PreparedGpx private constructor(
    val itinerary: SavedItinerary,
    val segments: List<List<Point>>,
    val replay: WorkoutReplay,
) {
    fun reversed(): PreparedGpx {
        val reversed = segments.asReversed().map { it.asReversed() }
        val copy = itinerary.copy(id = 0, geometry = MultiLineString.fromLngLats(reversed).toJson())
        return PreparedGpx(copy, reversed, replay(reversed.routePoints()))
    }

    companion object {
        fun fromTrack(name: String, track: List<List<RoutePoint>>): PreparedGpx {
            val segments = track.map { segment ->
                segment.map { point ->
                    val altitude = point.altitudeMeters
                    if (altitude == null) Point.fromLngLat(point.longitude, point.latitude)
                    else Point.fromLngLat(point.longitude, point.latitude, altitude)
                }
            }
            val replay = replay(track)
            val itinerary = SavedItinerary(
                departure = name,
                arrival = "",
                profile = ItineraryProfile.GPX,
                distanceMeters = replay.samples.last().frame.distanceMeters,
                geometry = MultiLineString.fromLngLats(segments).toJson(),
            )
            return PreparedGpx(itinerary, segments, replay)
        }

        fun fromSaved(itinerary: SavedItinerary): PreparedGpx {
            val segments = MultiLineString.fromJson(itinerary.geometry).coordinates()
            return PreparedGpx(itinerary, segments, replay(segments.routePoints()))
        }

        private fun replay(track: List<List<RoutePoint>>) =
            WorkoutReplay(gpxWorkout(track, Sport.CYCLING, 0L).points, imported = true, constantSpeed = true)
    }
}

internal fun List<List<Point>>.routePoints() = map { segment ->
    segment.map { point ->
        RoutePoint(point.latitude(), point.longitude(), point.altitude().takeIf { it.isFinite() })
    }
}

internal fun Context.gpxName(uri: Uri): String {
    val name = try {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (column >= 0 && cursor.moveToFirst()) cursor.getString(column) else null
            }
    } catch (_: UnsupportedOperationException) {
        null
    } catch (_: SecurityException) {
        null
    }
    return name?.takeIf { it.isNotBlank() } ?: getString(R.string.gpx_route)
}
