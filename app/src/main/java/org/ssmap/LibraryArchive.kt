package org.ssmap

import androidx.room.withTransaction
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.Base64
import java.util.zip.CRC32
import java.util.zip.CheckedInputStream
import java.util.zip.CheckedOutputStream
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

private const val FORMAT = "OpenSportTracking/1"
private const val MAX_BYTES = 512L * 1024 * 1024
private const val MAX_ITEMS = 100_000
private const val MAX_POINTS = 300_000
private const val MAX_GEOMETRY = 8 * 1024 * 1024

// Each track is nested under its workout. Local database IDs never cross devices.
internal suspend fun writeArchive(
    output: OutputStream, workouts: List<Long>, routes: List<Long>,
    workout: suspend (Long) -> GpxWorkout, route: suspend (Long) -> SavedItinerary,
) {
    val crc = CRC32()
    val out = DataOutputStream(CheckedOutputStream(output, crc))
    out.writeUTF(FORMAT)
    out.writeInt(workouts.size)
    for (id in workouts) {
        val (w, points) = workout(id)
        require(w.status == WorkoutStatus.FINISHED)
        with(out) {
            writeUTF(w.sport.name)
            writeLong(w.startedAt)
            writeBoolean(w.finishedAt != null)
            w.finishedAt?.let(::writeLong)
            writeInt(w.segment)
            writeLong(w.activeMillis)
            writeDouble(w.distanceMeters)
            writeBoolean(w.imported)
            writeUTF(w.name)
            writeUTF(w.description)
            writeBoolean(w.favorite)
            writeInt(points.size)
            for (p in points) {
                writeInt(p.segment)
                writeLong(p.recordedAt)
                writeLong(p.activeMillis)
                writeDouble(p.latitude)
                writeDouble(p.longitude)
                writeBoolean(p.altitudeMeters != null)
                p.altitudeMeters?.let(::writeDouble)
                writeFloat(p.accuracyMeters)
                writeBoolean(p.speedMetersPerSecond != null)
                p.speedMetersPerSecond?.let(::writeDouble)
            }
        }
    }
    out.writeInt(routes.size)
    for (id in routes) {
        val r = route(id)
        with(out) {
            writeUTF(r.departure)
            writeUTF(r.arrival)
            writeUTF(r.profile.name)
            writeDouble(r.distanceMeters)
            val geometry = r.geometry.encodeToByteArray()
            writeInt(geometry.size)
            write(geometry)
            writeUTF(r.name)
            writeUTF(r.description)
            writeBoolean(r.favorite)
        }
    }
    out.writeLong(crc.value)
    out.flush()
}

private fun DataInputStream.timestamp() = readLong().also {
    require(it in -62135596800000L..253402300799999L) // Years 1–9999, as for GPX imports.
}

private fun DataInputStream.flag() = readUnsignedByte().also { require(it <= 1) } == 1
private fun DataInputStream.count(limit: Int) = readInt().also { require(it in 0..limit) }
private fun DataInputStream.number() = readDouble().also { require(it.isFinite()) }
private fun DataInputStream.positiveOrZero() = number().also { require(it >= 0) }

internal data class ArchivePlan(val workouts: List<Boolean>, val routes: List<Boolean>) {
    val newWorkouts = workouts.count { it }
    val newRoutes = routes.count { it }
    val total = newWorkouts + newRoutes
}

internal suspend fun readArchive(
    input: InputStream, workout: suspend (GpxWorkout) -> Boolean = { true },
    route: suspend (SavedItinerary) -> Boolean = { true },
): ArchivePlan {
    val crc = CRC32()
    // Detect repeated entries without keeping all GPS tracks in memory.
    val digest = MessageDigest.getInstance("SHA-256")
    val seen = mutableSetOf<String>()
    fun firstCopy() = seen.add(Base64.getEncoder().encodeToString(digest.digest()))
    with(DataInputStream(CheckedInputStream(DigestInputStream(input, digest), crc))) {
        require(readUTF() == FORMAT)
        val workouts = List(count(MAX_ITEMS)) {
            digest.reset()
            currentCoroutineContext().ensureActive()
            val w = Workout(sport = Sport.valueOf(readUTF()), startedAt = timestamp(),
                finishedAt = if (flag()) timestamp() else null, status = WorkoutStatus.FINISHED,
                segment = count(Int.MAX_VALUE), activeMillis = readLong(), distanceMeters = positiveOrZero(),
                imported = flag(), name = readUTF(), description = readUTF(), favorite = flag())
            require(w.activeMillis >= 0 && (w.imported || w.finishedAt != null))
            require(w.finishedAt == null || w.finishedAt >= w.startedAt)
            var segment = 0
            var active = 0L
            val points = List(count(MAX_POINTS)) {
                val p = TrackPoint(workoutId = 0, segment = readInt(), recordedAt = timestamp(),
                    activeMillis = readLong(), latitude = number(), longitude = number(),
                    altitudeMeters = if (flag()) number() else null, accuracyMeters = readFloat(),
                    speedMetersPerSecond = if (flag()) positiveOrZero() else null)
                require(p.segment in segment..w.segment && p.activeMillis in active..w.activeMillis)
                require(p.latitude in -90.0..90.0 && p.longitude in -180.0..180.0)
                require(p.accuracyMeters.isFinite() && p.accuracyMeters >= 0)
                segment = p.segment
                active = p.activeMillis
                p
            }
            firstCopy() && workout(GpxWorkout(w, points))
        }
        seen.clear()
        val routes = List(count(MAX_ITEMS)) {
            digest.reset()
            currentCoroutineContext().ensureActive()
            val r = SavedItinerary(departure = readUTF(), arrival = readUTF(), profile = ItineraryProfile.valueOf(readUTF()),
                distanceMeters = positiveOrZero(),
                geometry = ByteArray(count(MAX_GEOMETRY)).also(::readFully).decodeToString(throwOnInvalidSequence = true),
                name = readUTF(), description = readUTF(), favorite = flag())
            val segments = r.routeSegments()
            require(segments.isNotEmpty())
            var points = 0
            for (line in segments) {
                points += line.size
                require(line.size >= 2 && points <= MAX_POINTS)
                require(line.all { it.latitude() in -90.0..90.0 && it.longitude() in -180.0..180.0 &&
                    (!it.hasAltitude() || it.altitude().isFinite()) })
            }
            firstCopy() && route(r)
        }
        require(crc.value == readLong() && read() == -1)
        return ArchivePlan(workouts, routes)
    }
}

internal suspend fun WorkoutDatabase.exportArchive(file: File) {
    val history = workouts()
    val routes = itineraries()
    withTransaction {
        file.outputStream().buffered().use { output ->
            writeArchive(output, history.finishedIds(), routes.savedIds(),
                { id -> GpxWorkout(checkNotNull(history.finishedWorkout(id)), history.finishedTrackPoints(id)) },
                { id -> checkNotNull(routes.find(id)) })
        }
    }
    require(file.length() <= MAX_BYTES)
    file.inputStream().buffered().use { readArchive(it) }
}

internal suspend fun InputStream.copyArchiveTo(file: File) {
    file.outputStream().use { out ->
        val buffer = ByteArray(65536)
        var size = 0L
        while (true) {
            currentCoroutineContext().ensureActive()
            val n = read(buffer)
            if (n < 0) break
            size += n
            require(n > 0 && size <= MAX_BYTES)
            out.write(buffer, 0, n)
        }
    }
}

internal suspend fun TrackingApp.previewArchive(file: File) = processArchive(file, null)

internal suspend fun TrackingApp.restoreArchive(file: File, confirmed: ArchivePlan) =
    database.withTransaction {
        val actual = processArchive(file, confirmed)
        // Roll back if any entry changed duplicate status while the dialog was open.
        check(actual == confirmed)
        actual.total
    }

private suspend fun TrackingApp.processArchive(file: File, confirmed: ArchivePlan?): ArchivePlan {
    val history = database.workouts()
    val routes = database.itineraries()
    return file.inputStream().buffered().use { snapshot ->
        readArchive(snapshot, workout = { entry ->
            val w = entry.workout
            val duplicate = history.finishedAtStart(w.startedAt).any { saved ->
                saved.copy(id = 0) == w && history.finishedTrackPoints(saved.id)
                    .map { it.copy(id = 0, workoutId = 0) } == entry.points
            }
            if (!duplicate && confirmed != null) monthlyGoals.importWorkout(entry)
            !duplicate
        }, route = { r ->
            val duplicate = routes.contains(r.geometry, r.profile, r.departure, r.arrival, r.distanceMeters,
                r.name, r.description, r.favorite)
            if (!duplicate && confirmed != null) routes.insert(r)
            !duplicate
        })
    }
}
