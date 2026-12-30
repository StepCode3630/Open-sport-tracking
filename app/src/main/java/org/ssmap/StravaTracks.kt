package org.ssmap

import org.xmlpull.v1.XmlPullParser

internal fun stravaTrack(bytes: ByteArray, extension: String, parser: () -> XmlPullParser): List<List<RoutePoint>> =
    when (extension) {
        "gpx" -> parseGpx(bytes.inputStream(), parser())
        "tcx" -> tcxTrack(bytes, parser())
        "fit" -> fitTrack(bytes)
        else -> error("Unsupported track")
    }

private fun tcxTrack(bytes: ByteArray, parser: XmlPullParser): List<List<RoutePoint>> = with(parser) {
    setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
    if (getFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL)) setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
    setInput(bytes.inputStream(), null)
    val lines = mutableListOf<List<RoutePoint>>()
    var line: MutableList<RoutePoint>? = null
    var inside = false
    var lat: Double? = null
    var lon: Double? = null
    var altitude: Double? = null
    var time: Long? = null
    var count = 0
    var root = false
    while (true) {
        val token = nextToken()
        if (token == XmlPullParser.END_DOCUMENT) break
        require(depth <= 64 && token != XmlPullParser.DOCDECL)
        if (token == XmlPullParser.START_TAG) {
            if (depth == 1) root = name == "TrainingCenterDatabase"
            when {
                name == "Track" -> line = mutableListOf()
                name == "Trackpoint" && line != null -> {
                    require(++count <= 100_000)
                    inside = true
                    lat = null
                    lon = null
                    altitude = null
                    time = null
                }
                inside -> when (name) {
                    "LatitudeDegrees" -> lat = nextText().trim().toDouble()
                    "LongitudeDegrees" -> lon = nextText().trim().toDouble()
                    "AltitudeMeters" -> altitude = nextText().trim().toDouble().takeIf { it.isFinite() }
                    "Time" -> time = gpxTime(nextText().trim())
                }
            }
        } else if (token == XmlPullParser.END_TAG) {
            if (name == "Trackpoint" && inside) {
                inside = false
                if (lat != null || lon != null) {
                    require(lat != null && lat in -90.0..90.0 && lon != null && lon in -180.0..180.0)
                    line?.add(RoutePoint(lat, lon, altitude, time))
                }
            } else if (name == "Track") {
                line?.takeIf { it.size >= 2 }?.let(lines::add)
                line = null
            }
        }
    }
    require(root && count > 0)
    lines
}
