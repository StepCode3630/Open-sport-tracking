package org.ssmap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CachedMapPositionTest {
    @Test fun provisionalMarkerExpiresAfterFifteenMinutes() {
        assertNull(cachedMapMinutes(-1))
        assertEquals(0, cachedMapMinutes(0))
        assertEquals(14, cachedMapMinutes(899_999))
        assertNull(cachedMapMinutes(900_000))
    }
}
