package org.ssmap

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import org.ssmap.design.screens.map.memoryBubbleArea
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.maplibre.geojson.Point
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class MapMemoriesTest {
    private val zone = ZoneId.of("Europe/Zurich")
    private val day = LocalDate.of(2026, 3, 29)
    private val ride = Workout(1, Sport.CYCLING, Instant.parse("2026-03-28T23:00:00Z").toEpochMilli(),
        status = WorkoutStatus.FINISHED)
    private val run = ride.copy(id = 2, sport = Sport.RUNNING, startedAt = Instant.parse("2026-03-29T21:59:59Z").toEpochMilli())
    private val walk = ride.copy(id = 3, sport = Sport.WALKING, startedAt = Instant.parse("2026-03-29T22:00:00Z").toEpochMilli())
    private val workouts = listOf(ride, run, walk).associateBy { it.id }
    private val photo = WorkoutMemory(10, ride.id, 5, 46.0, 6.0, "Private caption", "Lac", true)
    private val note = photo.copy(id = 11, hasPhoto = false, category = "")
    private val memories = listOf(photo, note, photo.copy(id = 12, workoutId = run.id), note.copy(id = 13, workoutId = walk.id))

    private fun ids(filter: MapMemoryFilter) = filter.select(memories, workouts, zone).map { it.id }

    @Test
    fun combinesFiltersAndKeepsUncategorizedNotesDistinctFromCaptionedPhotos() {
        val filter = MapMemoryFilter(ride.id, Sport.CYCLING, day, day, "Lac", true)
        assertEquals(listOf(10L), ids(filter))
        assertTrue(ids(filter.copy(sport = Sport.RUNNING)).isEmpty())
        assertTrue(ids(filter.copy(workoutId = run.id)).isEmpty())
        assertTrue(ids(filter.copy(category = "")).isEmpty())
        assertTrue(ids(filter.copy(hasPhoto = false)).isEmpty())
        assertEquals(listOf(11L, 13L), ids(MapMemoryFilter(category = "", hasPhoto = false)))
        assertEquals(listOf(10L, 11L, 12L, 13L), ids(MapMemoryFilter()))
        assertTrue(MapMemoryFilter().select(memories, emptyMap(), zone).isEmpty())
    }

    @Test
    fun includesBothLocalDateBoundariesOnTheDayClocksAdvance() {
        assertEquals(listOf(10L, 11L, 12L), ids(MapMemoryFilter(from = day, until = day)))
        assertEquals(listOf(13L), ids(MapMemoryFilter(from = day.plusDays(1))))
        assertTrue(ids(MapMemoryFilter(until = day.minusDays(1))).isEmpty())
        assertTrue(ids(MapMemoryFilter(from = day.plusDays(1), until = day)).isEmpty())
    }

    @Test
    fun usesLocalDepartureDayAcrossMidnightAndIncludesUndatedMemoriesOnlyWithoutBounds() {
        val nextDay = day.plusDays(1)
        val history = listOf(
            ride.copy(imported = true, finishedAt = null),
            run.copy(finishedAt = walk.startedAt + 60_000L),
            walk.copy(imported = true, finishedAt = walk.startedAt),
        ).associateBy { it.id }
        fun selected(filter: MapMemoryFilter) = filter.select(memories, history, zone).map { it.id }
        assertEquals(listOf(10L, 11L, 12L, 13L), selected(MapMemoryFilter()))
        assertEquals(listOf(12L), selected(MapMemoryFilter(from = day, until = day)))
        assertEquals(listOf(12L), selected(MapMemoryFilter(until = day)))
        assertEquals(listOf(12L, 13L), selected(MapMemoryFilter(from = day)))
        assertEquals(listOf(13L), selected(MapMemoryFilter(from = nextDay, until = nextDay)))
    }

    @Test
    fun pinsAtTheSameLocationCarrySeparateIdsWithoutPrivateText() {
        val pins = memoryPins(listOf(photo, note)).features()!!
        assertEquals(listOf("10", "11"), pins.map { it.getStringProperty("id") })
        pins.forEach {
            assertEquals(setOf("id"), it.properties()!!.keySet())
            assertEquals(Point.fromLngLat(6.0, 46.0), it.geometry())
        }
        assertTrue(memoryPins(emptyList()).features()!!.isEmpty())
    }

    @Test
    fun tappedPinsTakePriorityAndKeepVisibleOrderWithoutGps() {
        val selected = setOf(note.id, photo.id, 999L)
        assertEquals(listOf(photo, note), previewMemories(memories, selected, null))
        val automatic = NearbyMemory(note, 50.0)
        assertEquals(listOf(photo), previewMemories(listOf(photo), selected, automatic))
        assertEquals(listOf(note), previewMemories(memories, emptySet(), automatic))
        assertTrue(previewMemories(emptyList(), selected, null).isEmpty())
    }

    @Test
    fun bubbleFollowsThePinAndLeavesRoomForGpsAndControls() {
        val bounds = IntRect(10, 90, 310, 690)
        val pin = IntOffset(160, 390)
        fun area(at: IntOffset, gps: IntOffset) = memoryBubbleArea(at, gps, bounds, 200, 24, 236)

        assertEquals(IntRect(60, 90, 260, 366), area(pin, pin))
        assertEquals(IntRect(60, 414, 260, 690), area(pin, IntOffset(160, 320)))
        assertEquals(IntRect(10, 134, 210, 690), area(IntOffset(15, 110), IntOffset(280, 400)))
        assertEquals(IntRect(110, 90, 310, 636), area(IntOffset(350, 660), pin.copy(x = 30)))
        assertEquals(IntRect(60, 90, 260, 176), area(IntOffset(160, 200), IntOffset(160, 275)))
    }

    @Test
    fun nearbyUsesTheClosestMatchThenKeepsItUntilTheExitDistance() {
        val second = note.copy(latitude = 46.001)
        fun visit(latitude: Double, current: Long? = null, radius: Int = 100) =
            nearbyMemory(Point.fromLngLat(6.0, latitude), listOf(second, photo), radius, current)?.memory?.id

        assertEquals(null, visit(45.999))
        assertEquals(photo.id, visit(45.9992))
        assertEquals(null, visit(45.9992, radius = 50))
        assertEquals(photo.id, visit(46.001, photo.id))
        assertEquals(second.id, visit(46.0014, photo.id))
        assertEquals(null, visit(46.0024, second.id))
        assertEquals(second.id, visit(46.001))
    }

    @Test
    fun onlyPhotosWithOrWithoutCaptionsCanOpenFromTheMap() {
        val photoOnly = photo.copy(id = 12, text = "")
        val ids = listOf(note, photo, photoOnly).mapPhotoIds()
        assertEquals(setOf(photo.id, photoOnly.id), ids)
        val caption = MapMemorySettings(photos = false).preview(photo)!!
        assertTrue(caption.id in ids)
    }

    @Test
    fun previewRespectsMediaChoicesWithoutChangingTheOriginal() {
        val settings = MapMemorySettings()
        assertTrue(!settings.nearby && !settings.pins)
        assertEquals(photo, settings.preview(photo))
        assertEquals(photo.copy(text = ""), settings.copy(notes = false).preview(photo))
        assertEquals(null, settings.copy(notes = false).preview(note))
        assertEquals(photo.copy(hasPhoto = false), settings.copy(photos = false).preview(photo))
        assertEquals(null, settings.copy(photos = false).preview(photo.copy(text = "")))
    }
}
