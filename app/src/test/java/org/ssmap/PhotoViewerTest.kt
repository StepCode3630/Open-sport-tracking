package org.ssmap

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Test
import org.ssmap.design.screens.memories.boundedPan

class PhotoViewerTest {
    @Test
    fun panStopsAtImageEdgesAndCentersShortDimensions() {
        val size = IntSize(400, 800)
        val pan = Offset(600f, -600f)
        assertEquals(Offset.Zero, boundedPan(size, 2f, 1f, pan))
        assertEquals(Offset(200f, 0f), boundedPan(size, 2f, 2f, pan))
        assertEquals(Offset(0f, -400f), boundedPan(size, .25f, 2f, pan))
    }
}
