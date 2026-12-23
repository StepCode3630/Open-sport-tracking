package org.ssmap

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.geojson.Point

internal data class OfflineArea(
    val bounds: LatLngBounds,
    val name: String,
    val id: Long = -1,
    val bytes: Long = 0,
    val date: Long = 0,
    val distance: Double? = null,
    val lines: List<FloatArray> = emptyList(),
) {
    val fits get() = with(bounds) { fitsDownload(latitudeSouth, latitudeNorth, longitudeWest, longitudeEast) }

    // Keep only thumbnail coordinates, never a second copy of the source GPX.
    fun metadata(): ByteArray = ByteArrayOutputStream().apply {
        DataOutputStream(this).use { out ->
            out.writeUTF(name)
            out.writeLong(date)
            out.writeDouble(distance ?: -1.0)
            for (line in lines) {
                out.writeInt(line.size)
                line.forEach { out.writeShort((it * 16).toInt()) }
            }
        }
    }.toByteArray()

    fun restore(metadata: ByteArray): OfflineArea {
        if (metadata.isEmpty()) return this
        return try {
            DataInputStream(metadata.inputStream()).use { input ->
                val name = input.readUTF()
                val date = input.readLong()
                val distance = input.readDouble().takeIf { it >= 0 }
                val lines = buildList {
                    while (input.available() > 0) {
                        val count = input.readInt()
                        if (count !in 4..input.available() / 2 || count % 2 != 0) throw IOException()
                        add(FloatArray(count) { input.readShort() / 16f })
                    }
                }
                copy(name = name, date = date, distance = distance, lines = lines)
            }
        } catch (_: IOException) {
            this
        }
    }
}

internal fun LatLngBounds.thumbnail(segments: List<List<Point>> = emptyList()) = previewTrace(
    listOf(listOf(Point.fromLngLat(longitudeWest, latitudeNorth), Point.fromLngLat(longitudeEast, latitudeSouth))) + segments
)

// Clip each unbroken GPX leg against every rectangle, then merge the covered intervals.
internal fun coversRoute(areas: List<LatLngBounds>, segments: List<List<Point>>): Boolean {
    if (areas.isEmpty() || segments.isEmpty()) return false
    return segments.all { line ->
        line.isNotEmpty() && line.indices.all { i ->
            val a = line[maxOf(0, i - 1)]
            val b = line[i]
            val intervals = areas.mapNotNull { area ->
                var start = 0.0
                var end = 1.0
                fun clip(origin: Double, delta: Double, low: Double, high: Double): Boolean {
                    if (delta == 0.0) return origin in low..high
                    val left = (low - origin) / delta
                    val right = (high - origin) / delta
                    start = maxOf(start, minOf(left, right))
                    end = minOf(end, maxOf(left, right))
                    return start <= end
                }
                if (clip(a.longitude(), b.longitude() - a.longitude(), area.longitudeWest, area.longitudeEast) &&
                    clip(a.latitude(), b.latitude() - a.latitude(), area.latitudeSouth, area.latitudeNorth)
                ) start to end else null
            }.sortedBy { it.first }
            var covered = 0.0
            for ((start, end) in intervals) {
                if (start > covered) break
                covered = maxOf(covered, end)
            }
            covered >= 1.0
        }
    }
}

// Between consecutive vertical edges the same set of rectangles spans the strip.
internal fun LatLngBounds.coveredBy(areas: List<LatLngBounds>): Boolean {
    val edges = areas.flatMap { listOf(it.longitudeWest, it.longitudeEast) }
        .filter { it > longitudeWest && it < longitudeEast }
    val sorted = areas.sortedBy { it.latitudeSouth }
    return (edges + longitudeWest + longitudeEast).distinct().sorted().zipWithNext().all { (west, east) ->
        var north = latitudeSouth
        for (area in sorted) {
            if (area.latitudeSouth > north) break
            if (area.longitudeWest <= west && area.longitudeEast >= east) north = maxOf(north, area.latitudeNorth)
        }
        north >= latitudeNorth
    }
}
