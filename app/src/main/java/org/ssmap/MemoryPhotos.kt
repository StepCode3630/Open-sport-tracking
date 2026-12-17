package org.ssmap

import android.content.ContentResolver
import android.content.ContentUris
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.MediaStore.Images.Media
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.DateTimeException
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Locale
import kotlin.math.roundToInt

internal data class SuggestedPhoto(val uri: Uri, val takenAt: Long)

internal fun ContentResolver.suggestPhotos(workout: Workout): List<SuggestedPhoto> {
    val end = workout.finishedAt ?: return emptyList()
    if (workout.usesConstantSpeedReplay) return emptyList()
    val images = Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
    val taken = MediaStore.MediaColumns.DATE_TAKEN
    val cursor = query(images, arrayOf(MediaStore.MediaColumns._ID, taken), "$taken BETWEEN ? AND ?",
        arrayOf(workout.startedAt.toString(), end.toString()), "$taken ASC") ?: throw IOException()
    return cursor.use {
        buildList {
            while (it.moveToNext()) add(SuggestedPhoto(ContentUris.withAppendedId(images, it.getLong(0)), it.getLong(1)))
        }
    }
}

private val exifDate = DateTimeFormatter.ofPattern("uuuu:MM:dd HH:mm:ss", Locale.ROOT)
    .withResolverStyle(ResolverStyle.STRICT)

internal fun photoInstant(date: String?, offset: String?): Long? {
    if (date == null || offset == null) return null
    return try {
        LocalDateTime.parse(date, exifDate).toInstant(ZoneOffset.of(offset)).toEpochMilli()
    } catch (_: DateTimeException) {
        null
    }
}

internal fun ContentResolver.photoTime(uri: Uri, indexed: Long?): Long? {
    // An unqualified wall time cannot identify the correct hour during a DST transition.
    if (Build.VERSION.SDK_INT >= 30) {
        val instant = try {
            openInputStream(uri)?.use {
                val exif = ExifInterface(it)
                photoInstant(exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL),
                    exif.getAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL))
            }
        } catch (_: IOException) {
            null
        } catch (_: RuntimeException) {
            null
        }
        if (instant != null) return instant
    }
    if (indexed != null) return indexed
    val column = MediaStore.MediaColumns.DATE_TAKEN
    return try {
        query(uri, arrayOf(column), null, null, null)?.use {
            val index = it.getColumnIndex(column)
            if (index >= 0 && it.moveToFirst() && !it.isNull(index)) it.getLong(index) else null
        }
    } catch (_: RuntimeException) {
        null
    }
}

internal fun memoryPoint(workout: Workout, points: List<TrackPoint>, takenAt: Long?): Int? {
    if (takenAt == null || workout.usesConstantSpeedReplay) return null
    // Imported segments may overlap in time. Keep ambiguous placements manual.
    if ((1..points.lastIndex).any { points[it].recordedAt <= points[it - 1].recordedAt }) return null
    val index = points.binarySearch { it.recordedAt.compareTo(takenAt) }
    if (index >= 0) return index
    val next = -index - 1
    if (next == 0 || next == points.size) return null
    val before = points[next - 1]
    val after = points[next]
    if (!before.connectsTo(after, workout.imported)) return null
    return if (takenAt - before.recordedAt <= after.recordedAt - takenAt) next - 1 else next
}

internal fun ContentResolver.decodeLocalPhoto(uri: Uri): Bitmap {
    require(uri.scheme == ContentResolver.SCHEME_CONTENT)
    // ImageDecoder applies EXIF orientation. Encoding the pixels discards source metadata.
    val source = ImageDecoder.createSource(this, uri)
    return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val (width, height) = info.size.run { width to height }
        val scale = 1280.0 / maxOf(width, height)
        if (scale < 1.0) decoder.setTargetSize((width * scale).roundToInt().coerceAtLeast(1),
            (height * scale).roundToInt().coerceAtLeast(1))
    }
}

internal fun ContentResolver.copyMemoryPhoto(uri: Uri): ByteArray {
    val bitmap = decodeLocalPhoto(uri)
    try {
        val output = ByteArrayOutputStream()
        for (quality in intArrayOf(88, 75, 60, 45, 30)) {
            output.reset()
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, quality, output)) throw IOException()
            if (output.size() in 1 until MEMORY_PHOTO_LIMIT) return output.toByteArray()
        }
        throw IOException()
    } finally {
        bitmap.recycle()
    }
}
