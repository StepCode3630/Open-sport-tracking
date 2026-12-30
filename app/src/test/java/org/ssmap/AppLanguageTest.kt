package org.ssmap

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class AppLanguageTest {
    @Test fun switchingLanguagesUpdatesFormattingWithoutChangingInputParsing() {
        val previous = appLocale
        try {
            for ((locale, value) in listOf(Locale.FRENCH to "12,5", Locale.ENGLISH to "12.5")) {
                appLanguage.value = locale
                assertEquals(value, decimal(12.5, 1))
                assertEquals(12.5, profileMeasurement(value))
            }
        } finally {
            appLanguage.value = previous
        }
    }
}
