package org.ssmap

import org.xmlpull.v1.XmlSerializer
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun Workout.gpxFileName(): String {
    val time = activityTimeMillis ?: return "$activityFilePrefix-$id.gpx"
    val date = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault())
    return "$activityFilePrefix-${date.format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm", Locale.ROOT))}-$id.gpx"
}

internal fun writeGpx(workout: Workout, points: List<TrackPoint>, output: OutputStream, xml: XmlSerializer) {
    require(workout.status == WorkoutStatus.FINISHED && points.isNotEmpty())
    val sport = when (workout.sport) {
        Sport.CYCLING -> "cycling"
        Sport.RUNNING -> "running"
        Sport.WALKING -> "walking"
    }
    fun element(name: String, value: String) {
        xml.startTag(null, name).text(value).endTag(null, name)
    }
    xml.setOutput(output, "UTF-8")
    xml.startDocument("UTF-8", null)
    xml.startTag(null, "gpx")
        .attribute(null, "xmlns", "http://www.topografix.com/GPX/1/1")
        .attribute(null, "version", "1.1")
        .attribute(null, "creator", "Open sport tracking")
    xml.startTag(null, "trk")
    element("name", workout.gpxFileName().removeSuffix(".gpx"))
    element("type", sport)
    // Untimed imports use the import date as a placeholder in Room.
    val exportTimes = workout.measuredActiveMillis != null && (!workout.imported || points.last().activeMillis > 0)
    var previous: TrackPoint? = null
    for (point in points) {
        if (previous == null || !previous.connectsTo(point, workout.imported)) {
            if (previous != null) xml.endTag(null, "trkseg")
            xml.startTag(null, "trkseg")
        }
        // GPX longitude is in [-180, 180).
        val longitude = if (point.longitude == 180.0) -180.0 else point.longitude
        xml.startTag(null, "trkpt")
            .attribute(null, "lat", point.latitude.toBigDecimal().toPlainString())
            .attribute(null, "lon", longitude.toBigDecimal().toPlainString())
        point.altitudeMeters?.takeIf { it.isFinite() }?.let { element("ele", it.toBigDecimal().toPlainString()) }
        if (exportTimes) element("time", Instant.ofEpochMilli(point.recordedAt).toString())
        xml.endTag(null, "trkpt")
        previous = point
    }
    xml.endTag(null, "trkseg")
    xml.endTag(null, "trk")
    xml.endTag(null, "gpx")
    xml.endDocument()
}
