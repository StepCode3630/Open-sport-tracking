package org.ssmap

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.maplibre.geojson.Point

class ItineraryTest {
    @Test
    fun selectsTheDedicatedServerAndKeepsWaypointOrder() {
        val departure = Point.fromLngLat(6.63, 46.52)
        val arrival = Point.fromLngLat(6.64, 46.53)
        val bike = itineraryUrl(ItineraryProfile.BIKE, departure, arrival)
        val walk = itineraryUrl(ItineraryProfile.WALK, arrival, departure)

        assertEquals("/routed-bike/route/v1/driving/6.63,46.52;6.64,46.53", bike.encodedPath)
        assertEquals("/routed-foot/route/v1/driving/6.64,46.53;6.63,46.52", walk.encodedPath)
        assertEquals("geojson", bike.queryParameter("geometries"))
    }

    @Test
    fun readsRoutedDistanceAndGeometryAndRejectsUnusableResponses() {
        val response = """{"code":"Ok","routes":[{"distance":1520.5,"geometry":{"type":"LineString",
            "coordinates":[[6.63,46.52],[6.64,46.53]]}}]}"""
        val path = parseItinerary(response)
        assertEquals(1520.5, path.distanceMeters, 0.0)
        assertEquals(Point.fromLngLat(6.64, 46.53), path.line.coordinates().last())
        assertThrows(IOException::class.java) { parseItinerary(response.replace("46.53", "146.53")) }
        assertThrows(NoItineraryException::class.java) { parseItinerary("""{"code":"NoRoute"}""") }
    }
}
