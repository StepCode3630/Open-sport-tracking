package org.ssmap

import kotlin.math.ceil

internal data class VideoMoment(
    val time: Long, val overview: Double = 0.0, val intro: Boolean = false,
    val outro: Boolean = false, val memory: WorkoutMemory? = null, val frame: ReplayFrame? = null,
)

// Reserve three seconds per photo or note and at least half the middle for motion.
internal class VideoTimeline(
    val video: VideoExport,
    val replay: WorkoutReplay,
    val settings: VideoSettings,
    val selected: List<TimedMemory>,
) {
    private val fps = settings.quality.fps
    private val bookend = if (settings.scenes) minOf(4 * fps, video.frames / 7) else 0
    private val hold = 3 * fps
    private val middle = video.frames - 2 * bookend
    val moving = middle - selected.size * hold
    private val duration = replay.durationMillis
    init {
        require(duration > 0 && moving >= middle / 2)
        require(settings.radius == 0 || selected.isEmpty())
    }

    private val stops = selected.mapIndexed { i, item ->
        // Resume at the first moving frame whose rounded timestamp reaches the memory.
        val position = ceil((item.time - 0.5) * (moving - 1) / duration).toInt().coerceAtLeast(0)
        position + i * hold to item
    }

    fun nextCapture(index: Int): Int {
        val moment = at(index)
        var next = index + 1
        if (moment.overview == 1.0 || moment.memory != null) {
            while (next < video.frames && at(next) == moment) next++
        }
        return next
    }

    fun at(index: Int): VideoMoment {
        val fromEnd = video.frames - 1 - index
        val edge = minOf(index, fromEnd)
        if (edge < bookend) {
            val t = if (settings.smooth) (2.0 * edge / bookend - 1).coerceIn(0.0, 1.0) else 0.0
            val intro = index < bookend
            return VideoMoment(if (intro) 0L else duration, 1 - t * t * (3 - 2 * t), intro, !intro)
        }
        val offset = index - bookend
        var position = offset
        for ((start, item) in stops) {
            if (offset < start) break
            if (offset < start + hold) return VideoMoment(item.time, memory = item.memory, frame = item.frame)
            position -= hold
        }
        return VideoMoment(video.videoTime(position, duration, moving))
    }
}

internal fun VideoExport.memoryLimit(scenes: Boolean): Int {
    val edge = if (scenes) minOf(4 * quality.fps, frames / 7) else 0
    return (frames - 2 * edge) / (6 * quality.fps)
}
