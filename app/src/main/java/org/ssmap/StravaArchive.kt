package org.ssmap

import androidx.room.withTransaction
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.TreeMap
import java.util.zip.CRC32
import java.util.zip.GZIPInputStream
import java.util.zip.ZipFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.apache.commons.csv.CSVFormat
import org.xmlpull.v1.XmlPullParser

internal fun stravaSport(type: String): Sport? = when (type.lowercase().filter { it.isLetter() }) {
    "ride", "roadride", "roadbike", "cycling", "mountainbikeride", "mountainbike", "gravelride",
    "gravelbike", "gravel", "roadcycling", "mountainbiking", "mtb", "ebikeride", "emountainbikeride", "virtualride", "handcycle", "velomobile",
    "indoorcycling", "indoorride", "bikecommute" -> Sport.CYCLING
    "run", "trailrun", "virtualrun", "running", "treadmillrun" -> Sport.RUNNING
    "walk", "walking", "hike", "hiking" -> Sport.WALKING
    else -> null
}

internal data class StravaStart(
    val id: Long, val sport: Sport, val startedAt: Long, val name: String, val distanceMeters: Double,
)
internal data class StravaRow(
    val title: String, val type: String, val date: String, val workout: Workout? = null,
    val match: StravaStart? = null, val gps: Boolean = false, val unreadable: String? = null,
) {
    val selectedByDefault get() = workout != null && match == null
}

private val dates = listOf("MMM d, uuuu, h:mm:ss a", "MMM d, uuuu h:mm:ss a", "uuuu-MM-dd HH:mm:ss")
    .map { DateTimeFormatter.ofPattern(it, Locale.ENGLISH).withResolverStyle(java.time.format.ResolverStyle.STRICT) }

private fun stravaDate(date: String): Long {
    val normalized = date.replace('\u202f', ' ').replace('\u00a0', ' ')
    return dates.firstNotNullOfOrNull {
        try { LocalDateTime.parse(normalized, it).toInstant(ZoneOffset.UTC).toEpochMilli() }
        catch (_: java.time.DateTimeException) { null }
    } ?: throw IllegalArgumentException("Invalid date")
}

private fun ZipFile.bytes(path: String): ByteArray {
    require(path.split('/').none { it == ".." || it.isEmpty() } && '\\' !in path)
    val entry = checkNotNull(getEntry(path))
    require(entry.size in 1..8L * 1024 * 1024)
    val bytes = getInputStream(entry).use(::readGpxBytes)
    require(bytes.size.toLong() == entry.size && CRC32().apply { update(bytes) }.value == entry.crc)
    return if (path.endsWith(".gz", true)) GZIPInputStream(bytes.inputStream()).use(::readGpxBytes) else bytes
}

internal suspend fun scanStrava(
    file: File, existing: List<StravaStart>, parser: () -> XmlPullParser,
    selected: Set<Int> = emptySet(), save: suspend (GpxWorkout) -> Unit = {},
): List<StravaRow> = ZipFile(file).use { zip ->
    require(zip.size() <= 100_000)
    val paths = zip.entries().asSequence().map { it.name }.toSet()
    require(paths.size == zip.size())
    val csv = paths.single { it == "activities.csv" || it.endsWith("/activities.csv") }
    val prefix = csv.removeSuffix("activities.csv")
    val starts = Sport.entries.associateWith { TreeMap<Long, StravaStart>() }
    existing.forEach { starts.getValue(it.sport)[it.startedAt] = it }
    val ids = mutableMapOf<String, StravaStart>()
    val results = mutableListOf<StravaRow>()
    var totalBytes = 0L
    val text = zip.bytes(csv).decodeToString(throwOnInvalidSequence = true).removePrefix("\uFEFF")
    CSVFormat.RFC4180.parse(text.reader()).use { records ->
        val rows = records.iterator()
        val headers = rows.next().map { it.trim() }
        require(headers.containsAll(listOf("Activity ID", "Activity Date", "Activity Name", "Activity Type", "Filename")))
        while (rows.hasNext()) {
            currentCoroutineContext().ensureActive()
            require(results.size < 50_000)
            val row = rows.next()
            fun field(name: String, last: Boolean = false): String {
                val i = if (last) headers.lastIndexOf(name) else headers.indexOf(name)
                return if (i in 0 until row.size()) row[i].trim() else ""
            }
            val id = field("Activity ID")
            val type = field("Activity Type")
            val date = field("Activity Date")
            val name = field("Activity Name").ifBlank { "Strava #$id" }
            val base = StravaRow(name, type, date)
            val sport = stravaSport(type)
            if (sport == null && type.isNotBlank()) {
                results.add(base)
                continue
            }
            val path = field("Filename").ifBlank {
                listOf("fit", "tcx", "gpx").map { "activities/$id.$it" }
                    .firstOrNull { prefix + it in paths || "$prefix$it.gz" in paths }.orEmpty()
            }
            var failure: String? = null
            val data = try {
                require(sport != null && id.toLong() > 0 && row.size() == headers.size)
                val start = stravaDate(date)
                fun amount(value: String) = if (value.isBlank()) null else value.toDouble().also {
                    require(it.isFinite() && it in 0.0..1e9)
                }
                val elapsed = amount(field("Elapsed Time"))
                val moving = amount(field("Moving Time"))
                // Strava's display distance is in km; the second Distance is in metres.
                val meters = if (headers.count { it == "Distance" } > 1) amount(field("Distance", true)) else null
                val distance = meters ?: amount(field("Distance"))?.times(1000)
                val description = field("Activity Description").ifBlank { field("Description") }
                require(name.length <= 4096 && description.length <= 16000)
                val lines = if (path.isBlank()) emptyList() else try {
                    val fileName = prefix + path
                    val actual = when {
                        fileName in paths -> fileName
                        fileName.endsWith(".gz") -> fileName.removeSuffix(".gz")
                        else -> "$fileName.gz"
                    }
                    val bytes = zip.bytes(actual)
                    totalBytes += bytes.size
                    stravaTrack(bytes, actual.lowercase().removeSuffix(".gz").substringAfterLast('.'), parser)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    failure = path
                    emptyList()
                }
                val trace = gpxWorkout(lines, sport, start)
                val duration = (moving?.takeIf { it > 0 } ?: elapsed)?.times(1000)?.toLong() ?: trace.workout.activeMillis
                val finish = start + maxOf(duration, elapsed?.times(1000)?.toLong() ?: 0L)
                val raw = trace.workout.activeMillis
                val points = if (raw == duration || raw == 0L) trace.points else trace.points.map {
                    it.copy(activeMillis = (it.activeMillis.toDouble() / raw * duration).toLong())
                }
                GpxWorkout(trace.workout.copy(startedAt = start, finishedAt = finish, segment = maxOf(0, lines.lastIndex),
                    name = name, description = description, distanceMeters = distance ?: trace.workout.distanceMeters,
                    activeMillis = duration), points)
            } catch (e: CancellationException) {
                throw e
            } catch (_: IllegalArgumentException) {
                results.add(base.copy(unreadable = "activities.csv #${row.recordNumber}"))
                continue
            }
            require(totalBytes <= 1024L * 1024 * 1024)
            val w = data.workout
            val times = starts.getValue(w.sport)
            val start = w.startedAt
            val candidate = StravaStart(0, w.sport, start, w.name, w.distanceMeters)
            val nearby = times.subMap(start - 60_000, true, start + 60_000, true).values
            val match = nearby.minByOrNull { kotlin.math.abs(it.startedAt - start) } ?: ids[id]
            ids.putIfAbsent(id, candidate)
            // Keep matching independent of the user's choices during the second pass.
            if (match == null) times[start] = candidate
            if (results.size in selected) save(data)
            results.add(base.copy(workout = w, match = match, gps = data.points.isNotEmpty(), unreadable = failure))
        }
    }
    results
}

internal suspend fun TrackingApp.importStrava(file: File, preview: List<StravaRow>, selected: Set<Int>, parser: () -> XmlPullParser) =
    database.withTransaction {
        require(selected.isNotEmpty() && selected.all { preview.getOrNull(it)?.workout != null })
        val actual = scanStrava(file, database.workouts().stravaStarts(), parser, selected) {
            monthlyGoals.importWorkout(it)
        }
        check(actual == preview)
        selected.size
    }
