package org.ssmap

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import kotlin.math.abs
import kotlin.math.asinh
import kotlin.math.atan
import kotlin.math.log2
import kotlin.math.sinh
import kotlin.math.tan

internal class LibraryPreview(
    val trace: PreviewTrace? = null,
    val gain: Double? = null,
    val loss: Double? = null,
    val peak: Double? = null,
)

internal fun WorkoutReplay.preview(withMap: Boolean) = LibraryPreview(
    trace = if (withMap) previewTrace(track.segments) else null,
    gain = samples.lastOrNull()?.frame?.elevationGainMeters,
    loss = elevationLossMeters,
    peak = fastest?.medianSpeed,
)

internal fun SavedItinerary.preview() = if (profile == ItineraryProfile.GPX) {
    PreparedGpx.fromSaved(this).replay.preview(withMap = true)
} else {
    LibraryPreview(previewTrace(listOf(LineString.fromJson(geometry).coordinates())))
}

// Only one full track and its replay need to be in memory at a time for the list.
private val readingPreview = Mutex()

internal suspend fun WorkoutDatabase.preview(item: LibraryItem, withMap: Boolean): LibraryPreview =
    readingPreview.withLock {
        try {
            withContext(Dispatchers.Default) {
                when (item) {
                    is Workout -> WorkoutReplay(workouts().finishedTrackPoints(item.id), item.imported,
                        item.usesConstantSpeedReplay).preview(withMap)
                    is ItinerarySummary -> itineraries().find(item.id)?.preview() ?: LibraryPreview()
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: RuntimeException) {
            LibraryPreview()
        }
    }

internal fun LibraryItem.summary(selected: List<SummaryMetric>, preview: LibraryPreview?, expanded: Boolean): List<SummaryMetric> {
    val workout = this as? Workout
    val available = SummaryMetric.entries.filter {
        when (it) {
            SummaryMetric.DISTANCE -> true
            SummaryMetric.TIME -> workout?.measuredActiveMillis != null
            SummaryMetric.AVERAGE -> workout?.averageSpeed?.let { speed -> speed > 0 || workout.sport != Sport.RUNNING } == true
            SummaryMetric.GAIN -> preview?.gain != null
            SummaryMetric.LOSS -> preview?.loss != null
            SummaryMetric.PEAK -> workout != null && workout.measuredActiveMillis != null &&
                preview?.peak?.let { speed -> speed > 0 || workout.sport != Sport.RUNNING } == true
        }
    }
    val primary = selected.filter { it in available }.ifEmpty { listOf(SummaryMetric.DISTANCE) }
    return if (expanded) primary + (available - primary) else primary
}

internal const val PREVIEW_WIDTH = 360
internal const val PREVIEW_HEIGHT = 168
internal data class PreviewCamera(val latitude: Double, val longitude: Double, val zoom: Double)
internal class PreviewTrace(val camera: PreviewCamera?, val lines: List<FloatArray>)

// Match the north-up MapLibre camera in Web Mercator so the trace stays put as tiles arrive.
internal fun previewTrace(segments: List<List<Point>>): PreviewTrace? {
    val lines = segments.filter { it.size >= 2 }
    val origin = lines.firstOrNull()?.first()?.longitude() ?: return null
    fun x(point: Point) = (point.longitude() - origin + 540) % 360 - 180
    fun y(point: Point) = -Math.toDegrees(asinh(tan(Math.toRadians(point.latitude().coerceIn(-89.99999, 89.99999)))))
    var left = 0.0
    var right = 0.0
    var top = Double.POSITIVE_INFINITY
    var bottom = Double.NEGATIVE_INFINITY
    for (line in lines) for (point in line) {
        val lon = x(point)
        val lat = y(point)
        left = minOf(left, lon)
        right = maxOf(right, lon)
        top = minOf(top, lat)
        bottom = maxOf(bottom, lat)
    }
    if (left == right && top == bottom) return null
    val cx = (left + right) / 2
    val cy = (top + bottom) / 2
    val scale = minOf((PREVIEW_WIDTH - 40) / (right - left), (PREVIEW_HEIGHT - 40) / (bottom - top))
    val zoom = log2(scale * 360 / 512)
    val camera = if (zoom in 0.0..22.0 && abs(cy) + PREVIEW_HEIGHT / 2 / scale <= 180) {
        PreviewCamera(Math.toDegrees(atan(sinh(Math.toRadians(-cy)))), (origin + cx + 540) % 360 - 180, zoom)
    } else null
    return PreviewTrace(camera, lines.map { line ->
        val coords = FloatArray(line.size * 2)
        var count = 0
        for (point in line) {
            val px = (PREVIEW_WIDTH / 2 + (x(point) - cx) * scale).toFloat()
            val py = (PREVIEW_HEIGHT / 2 + (y(point) - cy) * scale).toFloat()
            if (count > 0 && point !== line.last() && abs(coords[count - 2] - px) < .4f && abs(coords[count - 1] - py) < .4f) continue
            coords[count++] = px
            coords[count++] = py
        }
        coords.copyOf(count)
    })
}
