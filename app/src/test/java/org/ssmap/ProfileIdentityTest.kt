package org.ssmap

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class ProfileIdentityTest {
    @Test
    fun derivesAgeAtBirthdayAndRejectsFutureDate() {
        val birth = LocalDate.of(2000, 12, 17)
        assertEquals(25, profileAge(birth, LocalDate.of(2026, 12, 16)))
        assertEquals(26, profileAge(birth, LocalDate.of(2026, 12, 17)))
        assertNull(profileAge(birth, birth.minusDays(1)))
    }

    @Test
    fun acceptsOptionalDecimalMeasurements() {
        assertEquals(68.5, profileMeasurement("68,5"))
        assertEquals(176.2, profileMeasurement("176.2"))
        listOf("", "0", "-1", "Infinity", "NaN", "abc").forEach { assertNull(profileMeasurement(it)) }
    }

    @Test
    fun panningKeepsCropInsideImage() {
        val crop = ProfileCrop(zoom = 2f).pan(900, 600, Offset(10f, -10f))
        assertEquals(0f, crop.x)
        assertEquals(1f, crop.y)
    }
}
