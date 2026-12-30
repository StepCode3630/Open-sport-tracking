package org.ssmap

import com.garmin.fit.DateTime
import com.garmin.fit.FileEncoder
import com.garmin.fit.RecordMesg
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test
import org.kxml2.io.KXmlParser

class FitTrackTest {
    @Test
    fun readsFitRecords() {
        val file = File.createTempFile("strava", ".fit")
        try {
            val encoder = FileEncoder(file, com.garmin.fit.Fit.ProtocolVersion.V2_0)
            repeat(2) { i ->
                encoder.write(RecordMesg().apply {
                    positionLat = 536870912 + i
                    positionLong = 0
                    timestamp = DateTime(1000000000L + i)
                })
            }
            encoder.close()
            val fit = stravaTrack(file.readBytes(), "fit", ::KXmlParser).single()
            assertEquals(45.0, fit.first().latitude, 0.0001)
            assertEquals(1000L, fit.last().recordedAt!! - fit.first().recordedAt!!)
        } finally {
            file.delete()
        }
    }
}
