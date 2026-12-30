package org.ssmap

import com.garmin.fit.Decode
import com.garmin.fit.MesgBroadcaster
import com.garmin.fit.RecordMesgListener

internal fun fitTrack(bytes: ByteArray): List<List<RoutePoint>> {
    require(Decode().checkFileIntegrity(bytes.inputStream()))
    val decoder = Decode()
    val messages = MesgBroadcaster(decoder)
    val lines = mutableListOf<List<RoutePoint>>()
    var line = mutableListOf<RoutePoint>()
    var count = 0
    messages.addListener(RecordMesgListener { record ->
        val lat = record.positionLat
        val lon = record.positionLong
        if (lat == null || lon == null) {
            if (line.size >= 2) lines.add(line)
            line = mutableListOf()
        } else {
            require(++count <= 100_000)
            val degrees = 180.0 / 2147483648.0
            require(lat * degrees in -90.0..90.0)
            val altitude = (record.enhancedAltitude ?: record.altitude)?.toDouble()
            line.add(RoutePoint(lat * degrees, lon * degrees, altitude?.takeIf { it.isFinite() },
                record.timestamp?.date?.time))
        }
    })
    require(decoder.read(bytes.inputStream(), messages, messages))
    if (line.size >= 2) lines.add(line)
    return lines
}
