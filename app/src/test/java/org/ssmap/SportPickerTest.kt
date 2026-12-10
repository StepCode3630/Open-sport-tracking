package org.ssmap

import org.junit.Assert.assertEquals
import org.junit.Test

class SportPickerTest {
    @Test
    fun searchIgnoresCaseAndAccents() {
        assertEquals(normalizeSportSearch("Vélo"), normalizeSportSearch("VELO"))
    }
}
