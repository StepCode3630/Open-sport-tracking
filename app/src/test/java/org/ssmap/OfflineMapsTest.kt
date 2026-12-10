package org.ssmap

import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class OfflineMapsTest {
    @Test
    fun smallViewportFitsButWorldDoesNot() {
        assertTrue(fitsDownload(46.19, 46.21, 6.12, 6.16))
        assertFalse(fitsDownload(-85.0, 85.0, -180.0, 180.0))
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
