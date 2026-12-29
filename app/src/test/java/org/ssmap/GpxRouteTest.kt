package org.ssmap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.maplibre.geojson.Point
import org.kxml2.io.KXmlParser

class GpxRouteTest {
    @Test
    fun readsTrackSegmentsAndRouteWithoutJoiningThem() {
        val segments = parse(
            """<gpx xmlns="http://www.topografix.com/GPX/1/1">
                <trk><trkseg><trkpt lat="46" lon="6"/><trkpt lat="47" lon="7"/></trkseg>
                <trkseg><trkpt lat="48" lon="8"/><trkpt lat="49" lon="9"/></trkseg></trk>
                <rte><rtept lat="50" lon="10"/><rtept lat="51" lon="11"/></rte>
            </gpx>""".trimIndent(),
        )
        assertEquals(listOf(2, 2, 2), segments.map { it.size })
        assertEquals(RoutePoint(48.0, 8.0), segments[1].first())
    }

    @Test
    fun rejectsDoctypeAndInvalidCoordinates() {
        assertThrows(IllegalArgumentException::class.java) {
            parse("<!DOCTYPE gpx><gpx/>")
        }
        assertThrows(IllegalArgumentException::class.java) {
            parse("""<gpx><rte><rtept lat="NaN" lon="7"/></rte></gpx>""")
        }
    }

    @Test
    fun savedGpxPreservesSegmentBreaksAndAvailableElevation() {
        val track = listOf(
            listOf(RoutePoint(46.0, 6.0, 100.0), RoutePoint(46.001, 6.0, 120.0)),
            listOf(RoutePoint(47.0, 7.0, 250.0), RoutePoint(47.001, 7.0)),
        )
        val opened = PreparedGpx.fromTrack("Tour.gpx", track)
        val saved = PreparedGpx.fromSaved(opened.itinerary.copy(id = 1))

        assertEquals(ItineraryProfile.GPX, saved.itinerary.profile)
        assertEquals("Tour.gpx", saved.itinerary.departure)
        assertEquals(listOf(2, 2), saved.segments.map { it.size })
        assertEquals(222.39, saved.itinerary.distanceMeters, 0.1)
        assertEquals(20.0, saved.replay.samples.last().frame.elevationGainMeters!!, 0.0)
        assertEquals(null, saved.replay.samples.last().frame.altitudeMeters)
        assertEquals(listOf(false, true, false, true), saved.replay.samples.map { it.connected })
    }

    @Test
    fun reverseAndProgressRespectGapsAndLoops() {
        val start = RoutePoint(46.0, 7.0, 500.0)
        val turn = RoutePoint(46.01, 7.0, 600.0)
        val route = PreparedGpx.fromTrack("Loop", listOf(
            listOf(start, turn, start), listOf(start.copy(latitude = 47.0), turn.copy(latitude = 47.01)),
        ))
        val reversed = route.reversed()
        assertEquals(47.01, reversed.segments.first().first().latitude(), 0.0)
        assertEquals(route.segments, reversed.reversed().segments)
        assertEquals(100.0, reversed.replay.elevationLossMeters!!, 0.01)
        val fix = Point.fromLngLat(7.0, 46.005)
        assertEquals(556.0, route.replay.progressAt(fix, null)!!, 1.0)
        assertEquals(1668.0, route.replay.progressAt(fix, 1650.0)!!, 1.0)
        val progress = route.replay.routeProgress(fix, 1650.0)
        assertEquals(route.itinerary.distanceMeters - 1668.0, progress.remaining!!, 1.0)
        assertEquals(null, route.replay.routeProgress(Point.fromLngLat(7.0, 46.5), progress.meters).remaining)
        val afterTurn = Point.fromLngLat(7.0, 46.0099)
        assertEquals(1123.0, route.replay.progressAt(afterTurn, 1110.0)!!, 1.0)
        assertEquals(null, route.replay.progressAt(Point.fromLngLat(7.0, 46.5), null))
    }

    private fun parse(xml: String) = parseGpx(xml.byteInputStream(), KXmlParser())
}
