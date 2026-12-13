package org.ssmap

import android.content.Context
import android.graphics.Bitmap
import androidx.core.graphics.drawable.toBitmap
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.geojson.MultiLineString
import java.io.ByteArrayOutputStream
import java.util.Locale
import kotlin.math.roundToLong

internal class VideoRender(
    context: Context,
    workout: Workout,
    val timeline: VideoTimeline,
    val photos: Map<Long, ByteArray>,
) {
    private val replay = timeline.replay
    private val settings = timeline.settings
    private val total = replay.samples.last().frame
    private val metrics = settings.metrics.filter { it in replay.availableMetrics }
    private val highlights = if (settings.highlights) replay.highlights.map {
        val value = when (it.label) {
            R.string.replay_halfway -> km(it.value)
            R.string.replay_fastest -> speed(it.value)
            R.string.replay_steepest -> grade(it.value)
            else -> "${it.value.roundToLong()} m"
        }
        it.time to "${context.getString(it.label)} · $value"
    } else emptyList()
    private val title = context.getString(workout.sport.label)
    private val date = if (workout.imported && workout.finishedAt == null) "" else
        java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM)
            .withLocale(Locale.FRENCH).withZone(java.time.ZoneId.systemDefault()).format(java.time.Instant.ofEpochMilli(workout.startedAt))
    val logo = if (settings.logo) {
        val bitmap = checkNotNull(context.getDrawable(R.mipmap.ic_launcher)).toBitmap(144, 144)
        ByteArrayOutputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
            it.toByteArray()
        }
    } else null
    val route: ByteArray

    init {
        require(settings.radius == 0 || photos.isEmpty())
        val summary = listOfNotNull(km(total.distanceMeters),
            if (replay.constantSpeed) null else duration(replay.durationMillis),
            total.elevationGainMeters?.let { "D+ ${it.roundToLong()} m" })
        val config = JSONObject().put("title", title).put("date", date).put("distance", km(total.distanceMeters))
            .put("summary", JSONArray(summary)).put("color", settings.line.hex)
            .put("thickness", settings.thickness).put("overhead", settings.overhead).put("logo", settings.logo)
        val geometry = MultiLineString.fromLngLats(replay.track.segments).toJson()
        route = """{"geometry":$geometry,"video":$config}""".encodeToByteArray()
    }

    fun frameRequest(index: Int): String {
        val moment = timeline.at(index)
        val time = moment.time
        val frame = moment.frame ?: replay.at(time)
        val values = metrics.mapNotNull {
            when (it) {
                ReplayMetric.DISTANCE -> km(frame.distanceMeters)
                ReplayMetric.REMAINING -> "Reste " + km(total.distanceMeters - frame.distanceMeters)
                ReplayMetric.SPEED -> frame.speedMetersPerSecond?.let(::speed)
                ReplayMetric.AVERAGE -> if (time > 0) "Moy. " + speed(frame.distanceMeters * 1000 / time) else null
                ReplayMetric.ELAPSED -> duration(time)
                ReplayMetric.GRADE -> frame.grade?.let(::grade)
                ReplayMetric.GAIN -> frame.elevationGainMeters?.let { m -> "D+ ${m.roundToLong()} m" }
                ReplayMetric.ALTITUDE -> frame.altitudeMeters?.let { m -> "Alt. ${m.roundToLong()} m" }
            }
        }
        val highlight = highlights.lastOrNull { (at, _) ->
            time >= at && (time - at).toDouble() * timeline.moving / replay.durationMillis < timeline.video.quality.fps * 1.8
        }?.second
        val data = JSONObject().put("overview", moment.overview)
            .put("intro", moment.intro).put("outro", moment.outro)
            .put("metrics", JSONArray(values)).put("highlight", highlight.orEmpty())
        moment.memory?.let {
            data.put("memory", JSONObject().put("id", it.id).put("text", it.text).put("photo", it.hasPhoto))
        }
        return timeline.video.frameRequest(replay, time, data.toString(), timeline.moving, frame)
    }

    private fun km(meters: Double) = String.format(Locale.FRENCH, "%.2f km", meters / 1000)
    private fun speed(mps: Double) = String.format(Locale.FRENCH, "%.1f km/h", mps * 3.6)
    private fun grade(value: Double) = String.format(Locale.FRENCH, "%+.1f %%", value)
}
