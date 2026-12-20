package org.ssmap

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaceSearchTest {
    @Test
    fun requiresThreeCharactersAfterTrimmingForPlaceSearch() {
        assertEquals(null, placeSearchTerm("   "))
        assertEquals(null, placeSearchTerm(" La "))
        assertEquals("Lau", placeSearchTerm(" Lau "))
        assertEquals("Rue de Bourg", placeSearchTerm("Rue de Bourg"))
    }

    @Test
    fun distinguishesPlacesAndAddressesAndRejectsInvalidPoints() {
        val results = parsePlaces("""{
          "type":"FeatureCollection","features":[
            {"type":"Feature","geometry":{"type":"Point","coordinates":[6.63,46.52]},
             "properties":{"name":"Lausanne","city":"Lausanne","country":"Suisse","type":"city"}},
            {"type":"Feature","geometry":{"type":"Point","coordinates":[6.64,46.53]},
             "properties":{"housenumber":"10","street":"Rue de Bourg","city":"Lausanne","type":"house"}},
            {"type":"Feature","geometry":{"type":"Point","coordinates":[6.64,146.53]},
             "properties":{"name":"Invalid"}}
          ]
        }""".trimIndent())
        assertEquals(listOf("Lausanne, Suisse", "10 Rue de Bourg, Lausanne"), results.map { it.label })
        assertEquals(listOf(12.0, 16.0), results.map { it.zoom })
    }
}
