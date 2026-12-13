package org.ssmap

import org.junit.Assert.*
import org.junit.Test

class VideoTimelineTest {
    private val points = List(11) { i ->
        TrackPoint(i + 1L, 1, 0, i * 1000L, i * 1000L, 46.0, 6.0 + i * .001, null, 0f, null)
    }
    private val replay = WorkoutReplay(points)
    private val memory = WorkoutMemory(1, 1, 6, 46.0, 6.005, "Note", "", false)

    @Test
    fun keepsBothEndpointsAndThreeSecondsPerMemoryInEveryMode() {
        for (mode in VideoQuality.entries) for (scenes in listOf(true, false)) {
            val video = VideoExport(mode, 10_000.0)
            val settings = VideoSettings(quality = mode, scenes = scenes)
            val selected = timedMemories(points, replay, listOf(memory, memory.copy(id = 2)))
            val timeline = VideoTimeline(video, replay, settings, selected)
            val frames = List(video.frames, timeline::at)
            assertEquals(scenes, frames.first().intro)
            assertEquals(scenes, frames.last().outro)
            assertEquals(0L, frames.first().time)
            assertEquals(10_000L, frames.last().time)
            assertTrue(frames.zipWithNext().all { (a, b) -> a.time <= b.time })
            for (id in 1L..2L) {
                val shown = frames.filter { it.memory?.id == id }
                assertEquals(mode.fps * 3, shown.size)
                assertTrue(shown.all { it.time == 5000L && !it.intro && !it.outro })
            }
        }
    }

    @Test
    fun reusesOnlyIdenticalStillsAndCapturesEveryTransitionAndMovingFrame() {
        val video = VideoExport(VideoQuality.FAST, 10_000.0)
        val selected = timedMemories(points, replay, listOf(memory, memory.copy(id = 2)))
        for (smooth in listOf(true, false)) {
            val timeline = VideoTimeline(video, replay, VideoSettings(quality = video.quality, smooth = smooth), selected)
            var index = 0
            val held = mutableListOf<Long>()
            while (index < video.frames) {
                val moment = timeline.at(index)
                val next = timeline.nextCapture(index)
                assertTrue(next in index + 1..video.frames)
                for (i in index until next) assertEquals(moment, timeline.at(i))
                if (moment.memory != null) {
                    held.add(moment.memory.id)
                    assertEquals(video.quality.fps * 3, next - index)
                } else if (moment.overview < 1.0) assertEquals(index + 1, next)
                else assertTrue(next > index + 1)
                index = next
            }
            assertEquals(listOf(1L, 2L), held)
        }
    }

    @Test
    fun resumesAfterAnOffGridMemoryWithoutMovingBackwards() {
        val video = VideoExport(VideoQuality.BALANCED, 10_000.0)
        val selected = timedMemories(points, replay, listOf(memory.copy(pointId = 7, longitude = 6.006)))
        val timeline = VideoTimeline(video, replay, VideoSettings(), selected)
        val frames = List(video.frames, timeline::at)
        val last = frames.indexOfLast { it.memory != null }
        assertEquals(6000L, frames[last].time)
        assertTrue(frames[last + 1].time >= frames[last].time)
    }

    @Test
    fun preservesTheSelectedSideOfAnUntimedTrackBreak() {
        val split = points.mapIndexed { index, point ->
            point.copy(activeMillis = 0, segment = if (index <= 5) 0 else 1)
        }
        val flyover = WorkoutReplay(split, imported = true, constantSpeed = true)
        val selected = timedMemories(split, flyover, listOf(memory, memory.copy(id = 2, pointId = 7, longitude = 6.006)))
        assertEquals(selected.first().time, selected.last().time)
        val video = VideoExport(VideoQuality.BALANCED, 10_000.0)
        val timeline = VideoTimeline(video, flyover, VideoSettings(), selected)
        val frames = List(video.frames, timeline::at)
        assertSame(flyover.samples[5].frame, frames.first { it.memory?.id == 1L }.frame)
        assertSame(flyover.samples[6].frame, frames.first { it.memory?.id == 2L }.frame)
        assertTrue(frames.zipWithNext().all { (a, b) -> a.time <= b.time })
    }

    @Test
    fun rejectsTooManyMemoriesAndAnyMemoryInPrivateMode() {
        val video = VideoExport(VideoQuality.BALANCED, 1000.0)
        val selected = timedMemories(points, replay, listOf(memory)).single()
        assertThrows(IllegalArgumentException::class.java) {
            VideoTimeline(video, replay, VideoSettings(), List(video.memoryLimit(true) + 1) { selected })
        }
        assertThrows(IllegalArgumentException::class.java) {
            VideoTimeline(video, replay, VideoSettings(radius = 200), listOf(selected))
        }
    }
}
