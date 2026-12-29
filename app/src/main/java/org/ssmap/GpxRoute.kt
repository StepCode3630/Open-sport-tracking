package org.ssmap

import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException

internal data class RoutePoint(
    val latitude: Double,
    val longitude: Double,
    val altitudeMeters: Double? = null,
    val recordedAt: Long? = null,
)

internal fun readGpxBytes(input: InputStream): ByteArray {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val size = input.read(buffer)
        if (size < 0) return output.toByteArray()
        require(output.size() + size <= 8 * 1024 * 1024) { "GPX file is too large" }
        output.write(buffer, 0, size)
    }
}

internal fun parseGpx(input: InputStream, parser: XmlPullParser): List<List<RoutePoint>> {
    parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
    if (parser.getFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL)) {
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
    }
    parser.setInput(input, null)
    val segments = mutableListOf<List<RoutePoint>>()
    val parents = mutableListOf<String>()
    var segment: MutableList<RoutePoint>? = null
    var point: RoutePoint? = null
    var pointCount = 0
    var event = parser.nextToken()
    while (event != XmlPullParser.END_DOCUMENT) {
        require(event != XmlPullParser.DOCDECL && parser.depth <= 64) { "Unsupported GPX XML" }
        when (event) {
            XmlPullParser.START_TAG -> {
                parents += parser.name
                when (parents) {
                    listOf("gpx", "rte"), listOf("gpx", "trk", "trkseg") -> segment = mutableListOf()
                    listOf("gpx", "rte", "rtept"), listOf("gpx", "trk", "trkseg", "trkpt") -> {
                        val latitude = parser.getAttributeValue(null, "lat")?.toDoubleOrNull()
                        val longitude = parser.getAttributeValue(null, "lon")?.toDoubleOrNull()
                        require(latitude != null && latitude in -90.0..90.0 &&
                            longitude != null && longitude in -180.0..180.0) { "Invalid GPX coordinates" }
                        require(++pointCount <= 100_000) { "GPX has too many points" }
                        point = RoutePoint(latitude, longitude)
                    }
                    listOf("gpx", "rte", "rtept", "ele"), listOf("gpx", "trk", "trkseg", "trkpt", "ele") -> {
                        val altitude = parser.nextText().trim().toDoubleOrNull()?.takeIf { it.isFinite() }
                        point = point?.copy(altitudeMeters = altitude)
                        parents.removeAt(parents.lastIndex)
                    }
                    listOf("gpx", "rte", "rtept", "time"), listOf("gpx", "trk", "trkseg", "trkpt", "time") -> {
                        val time = parser.nextText().trim()
                        point = point?.copy(recordedAt = gpxTime(time))
                        parents.removeAt(parents.lastIndex)
                    }
                }
            }
            XmlPullParser.END_TAG -> {
                when (parents) {
                    listOf("gpx", "rte", "rtept"), listOf("gpx", "trk", "trkseg", "trkpt") -> {
                        point?.let { segment?.add(it) }
                        point = null
                    }
                    listOf("gpx", "rte"), listOf("gpx", "trk", "trkseg") -> {
                        segment?.takeIf { it.size >= 2 }?.let(segments::add)
                        segment = null
                    }
                }
                parents.removeAt(parents.lastIndex)
            }
        }
        event = parser.nextToken()
    }
    require(segments.isNotEmpty()) { "GPX contains no route or track" }
    return segments
}

internal fun gpxTime(value: String): Long? = try {
    OffsetDateTime.parse(value).takeIf { it.year in 1..9999 }?.toInstant()?.toEpochMilli()
} catch (_: DateTimeParseException) {
    null
}
