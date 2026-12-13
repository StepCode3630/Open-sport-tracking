package org.ssmap

import org.json.JSONArray
import org.json.JSONObject

internal enum class VideoFormat(val label: Int) {
    PORTRAIT(R.string.video_portrait), LANDSCAPE(R.string.video_landscape), SQUARE(R.string.video_square)
}

internal enum class VideoLine(val label: Int, val hex: String) {
    GOLD(R.string.replay_gold, "#cca43b"), BLUE(R.string.video_blue, "#36b7ff"),
    CORAL(R.string.video_coral, "#ff7659"), GREEN(R.string.video_green, "#30cf86")
}

internal enum class VideoPreset(val label: Int) {
    CINEMATIC(R.string.replay_cinematic), PERFORMANCE(R.string.video_performance),
    MINIMAL(R.string.video_minimal), MEMORIES(R.string.video_memories);

    fun settings() = when (this) {
        CINEMATIC -> VideoSettings()
        PERFORMANCE -> VideoSettings(preset = this, dark = true, thickness = 6,
            metrics = listOf(ReplayMetric.DISTANCE, ReplayMetric.SPEED, ReplayMetric.GAIN))
        MINIMAL -> VideoSettings(preset = this, scenes = false, highlights = false, overhead = true, thickness = 2)
        MEMORIES -> VideoSettings(preset = this, highlights = false, metrics = emptyList(), line = VideoLine.CORAL)
    }
}

internal val privacyRadii = listOf(0, 200, 500, 1000)

internal data class VideoSettings(
    val preset: VideoPreset = VideoPreset.CINEMATIC,
    val quality: VideoQuality = VideoQuality.BALANCED,
    val format: VideoFormat = VideoFormat.PORTRAIT,
    val dark: Boolean = false,
    val line: VideoLine = VideoLine.GOLD,
    val thickness: Int = 4,
    val overhead: Boolean = false,
    val scenes: Boolean = true,
    val smooth: Boolean = true,
    val highlights: Boolean = true,
    val logo: Boolean = false,
    val metrics: List<ReplayMetric> = listOf(ReplayMetric.DISTANCE),
    val memoryIds: Set<Long> = emptySet(),
    val radius: Int = 0,
) {
    init {
        require(radius in privacyRadii && thickness in listOf(2, 4, 6) && metrics.size <= 3)
        require(radius == 0 || memoryIds.isEmpty())
    }

    // Changing the visual style must never reset privacy or silently select media.
    fun applyPreset(choice: VideoPreset) = choice.settings().copy(
        quality = quality, format = format, radius = radius, memoryIds = memoryIds,
    )

    fun encode(): String = JSONObject()
        .put("preset", preset.name).put("quality", quality.name).put("format", format.name)
        .put("dark", dark).put("line", line.name).put("thickness", thickness)
        .put("overhead", overhead).put("scenes", scenes).put("smooth", smooth)
        .put("highlights", highlights).put("logo", logo)
        .put("metrics", JSONArray(metrics.map { it.name })).put("memories", JSONArray(memoryIds))
        .put("radius", radius).toString()

    companion object {
        fun decode(json: String): VideoSettings = with(JSONObject(json)) {
            val metrics = getJSONArray("metrics")
            val memories = getJSONArray("memories")
            VideoSettings(
                preset = VideoPreset.valueOf(getString("preset")),
                quality = VideoQuality.valueOf(getString("quality")),
                format = VideoFormat.valueOf(getString("format")),
                dark = getBoolean("dark"), line = VideoLine.valueOf(getString("line")),
                thickness = getInt("thickness"), overhead = getBoolean("overhead"),
                scenes = getBoolean("scenes"), smooth = getBoolean("smooth"),
                highlights = getBoolean("highlights"), logo = getBoolean("logo"),
                metrics = List(metrics.length()) { ReplayMetric.valueOf(metrics.getString(it)) },
                memoryIds = List(memories.length()) { memories.getLong(it) }.toSet(),
                radius = getInt("radius"),
            )
        }
    }
}

internal data class TimedMemory(val time: Long, val memory: WorkoutMemory, val frame: ReplayFrame)

internal fun timedMemories(
    points: List<TrackPoint>, replay: WorkoutReplay, memories: List<WorkoutMemory>,
): List<TimedMemory> {
    if (memories.isEmpty()) return emptyList()
    val byPoint = memories.groupBy { it.pointId }
    return buildList {
        points.forEachIndexed { index, point ->
            byPoint[point.id]?.forEach { memory ->
                val sample = replay.samples[index]
                add(TimedMemory(sample.time, memory, sample.frame))
            }
        }
    }
}
