package org.ssmap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MapZoomTest {
    @Test
    fun scaleFitsTheBarFromWorldToStreetAndSubmetreViews() {
        assertEquals(2_000_000.0, scaleMetres(39_000.0), 0.001)
        assertEquals(100.0, scaleMetres(1.1), 0.001)
        assertEquals(50.0, scaleMetres(1.0), 0.001)
        assertEquals(0.1, scaleMetres(0.002), 0.001)
        for (resolution in listOf(0.002, 0.25, 0.75, 1.1, 23.0, 39_000.0)) {
            assertTrue(scaleMetres(resolution) / resolution in 38.0..96.0)
        }
    }
}
