package org.ssmap

import com.garmin.fit.DateTime
import com.garmin.fit.FileEncoder
import com.garmin.fit.RecordMesg
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.kxml2.io.KXmlParser

class StravaArchiveTest {
    private val header = "Activity ID,Activity Date,Activity Name,Activity Type,Activity Description,Elapsed Time,Distance,Filename,Moving Time,Distance"
    private fun archive(csv: String, tracks: Map<String, ByteArray> = emptyMap(), test: suspend (File) -> Unit) {
        val file = File.createTempFile("strava", ".zip")
        try {
            ZipOutputStream(file.outputStream()).use { zip ->
                for ((name, bytes) in tracks + ("activities.csv" to csv.toByteArray())) {
                    zip.putNextEntry(ZipEntry("export/$name"))
                    zip.write(bytes)
                    zip.closeEntry()
                }
            }
            runBlocking { test(file) }
        } finally {
            file.delete()
        }
    }

    @Test
    fun previewAndImportSeparateUnreadableFilesDuplicatesAndUnsupportedSports() {
        val csv = """$header
1,"Jun 1, 2024, 1:00:00 PM","A, B",Gravel Ride,"line
two",300,1.2,activities/a.gpx.gz,250,1234.5
2,"Jun 2, 2024, 1:00:00 PM",Indoor,Virtual Ride,,300,1.2,,,
3,"Jun 3, 2024, 1:00:00 PM",Broken,Trail Run,,60,0,activities/b.fit,,
4,"Jun 4, 2024, 1:00:00 PM",Lake,Swim,,60,0,,,
5,"Jun 2, 2024, 1:00:10 PM",Again,Mountain Bike Ride,,300,1.2,,,
6,wrong,Invalid,Walk,,60,0,,,
7,"Jun 7, 2024, 1:00:00 PM",Missing,Hike,,60,0,activities/not.tcx,,
1,"Jun 8, 2024, 1:00:00 PM",Repeated,Ride,,60,0,,,"""
        val compressed = ByteArrayOutputStream()
        GZIPOutputStream(compressed).use {
            it.write("""<gpx><trk><trkseg><trkpt lat="46" lon="7"/><trkpt lat="47" lon="7"/></trkseg></trk></gpx>""".toByteArray())
        }
        archive(csv, mapOf("activities/a.gpx.gz" to compressed.toByteArray(), "activities/b.fit" to byteArrayOf(0))) { file ->
            val preview = scanStrava(file, emptyList(), ::KXmlParser)
            assertEquals(4, preview.count { it.selectedByDefault })
            assertEquals(2, preview.count { it.match != null })
            assertEquals(3, preview.count { it.unreadable != null })
            assertNull(preview[3].workout)
            val saved = mutableListOf<GpxWorkout>()
            assertEquals(preview, scanStrava(file, emptyList(), ::KXmlParser, setOf(0, 1, 2, 6)) { saved.add(it) })
            assertEquals(2, saved.first().points.size)
            val w = saved.first().workout
            assertEquals("A, B", w.name)
            assertEquals("line\ntwo", w.description)
            assertEquals(1234.5, w.distanceMeters, 0.0)
            assertEquals(250000L, w.activeMillis)
            assertEquals(300000L, w.finishedAt!! - w.startedAt)
            assertEquals(1200.0, saved[1].workout.distanceMeters, 0.0)
            assertTrue(saved.drop(1).all { it.points.isEmpty() && it.workout.segment == 0 })
            assertEquals(listOf(Sport.CYCLING, Sport.CYCLING, Sport.RUNNING, Sport.WALKING), saved.map { it.workout.sport })
            assertEquals("Indoor", preview[4].match?.name)
            assertEquals("A, B", preview[7].match?.name)
            val existing = saved.map { with(it.workout) { StravaStart(42, sport, startedAt, name, distanceMeters) } }
            val again = scanStrava(file, existing, ::KXmlParser)
            assertFalse(again.any { it.selectedByDefault })
            assertEquals(42L, again[4].match?.id)
            val chosen = mutableListOf<String>()
            assertEquals(again, scanStrava(file, existing, ::KXmlParser, setOf(4, 7)) { chosen.add(it.workout.name) })
            assertEquals(listOf("Again", "Repeated"), chosen)
        }
    }

    @Test
    fun readsTcxSegmentsAndFitRecords() {
        val point = "<Trackpoint><Position><LatitudeDegrees>46</LatitudeDegrees><LongitudeDegrees>7</LongitudeDegrees></Position><AltitudeMeters>123</AltitudeMeters></Trackpoint>"
        val track = "<Track>$point$point</Track>"
        val xml = """<TrainingCenterDatabase xmlns="urn:test">$track$track</TrainingCenterDatabase>"""
        val tcx = stravaTrack(xml.toByteArray(), "tcx", ::KXmlParser)
        assertEquals(2, tcx.size)
        assertEquals(123.0, tcx.first().first().altitudeMeters!!, 0.0)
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

    @Test
    fun rejectsNonEnglishHeaders() {
        assertThrows(IllegalArgumentException::class.java) {
            archive("Identifiant,Date,Nom") { scanStrava(it, emptyList(), ::KXmlParser) }
        }
    }
}
