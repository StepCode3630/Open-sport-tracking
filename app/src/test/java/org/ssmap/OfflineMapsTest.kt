package org.ssmap

import org.junit.Assert.assertEquals
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.geojson.Point
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class OfflineMapsTest {
    private fun strip(west: Double, east: Double) = LatLngBounds.from(47.0, east, 46.0, west)

    @Test
    fun adjacentRegionsCoverAnAreaAndContinuousRouteButGapsDoNot() {
        val west = strip(5.0, 6.0)
        val east = strip(6.0, 7.0)
        val gap = listOf(west, strip(6.1, 7.0))
        val line = listOf(Point.fromLngLat(5.2, 46.3), Point.fromLngLat(6.8, 46.7))
        val whole = strip(5.0, 7.0)
        assertTrue(whole.coveredBy(listOf(west, east)))
        assertFalse(whole.coveredBy(gap))
        assertTrue(coversRoute(listOf(west, east), listOf(line.reversed())))
        assertFalse(coversRoute(gap, listOf(line)))
        assertTrue(coversRoute(gap, line.map { listOf(it) }))
    }

    @Test
    fun areaMetadataPreservesThumbnailAndAcceptsLegacyRegions() {
        val old = OfflineArea(strip(5.0, 6.0), "Zone 2")
        val saved = old.copy(name = "Léman", distance = 5200.0, date = 42,
            lines = listOf(floatArrayOf(0f, 2f, 32f, 60f)))
        assertEquals(old, old.restore(byteArrayOf()))
        assertEquals(old, old.restore(saved.metadata().dropLast(1).toByteArray()))
        val restored = old.restore(saved.metadata())
        assertEquals(saved.name, restored.name)
        assertEquals(saved.distance, restored.distance)
        assertTrue(saved.lines.single().contentEquals(restored.lines.single()))
    }

    @Test
    fun smallViewportFitsButWorldDoesNot() {
        assertTrue(fitsDownload(46.19, 46.21, 6.12, 6.16))
        assertFalse(fitsDownload(-85.0, 85.0, -180.0, 180.0))
        assertFalse(fitsDownload(88.0, 89.0, 6.12, 6.16))
    }

    @Test
    fun downloadStopsAtTheTileOrByteBudget() {
        val tiles = DownloadBudget()
        repeat(3_000) { tiles.takeTile() }
        assertThrows(IOException::class.java, tiles::takeTile)
        assertTrue(tiles.exceeded)

        val bytes = DownloadBudget()
        bytes.takeBytes(45_000_000)
        assertThrows(IOException::class.java) { bytes.takeBytes(1) }
        assertTrue(bytes.exceeded)
    }
}
