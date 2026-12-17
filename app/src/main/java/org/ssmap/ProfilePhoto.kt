package org.ssmap

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.provider.MediaStore
import android.util.AtomicFile
import androidx.compose.ui.geometry.Offset
import androidx.core.graphics.createBitmap
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import kotlin.math.roundToInt

internal data class ProfileCrop(
    val turns: Int = 0,
    val zoom: Float = 1f,
    val x: Float = .5f,
    val y: Float = .5f,
) {
    fun frame(width: Int, height: Int): Rect {
        val side = (minOf(width, height) / zoom).roundToInt().coerceAtLeast(1)
        val left = ((width - side) * x).roundToInt()
        val top = ((height - side) * y).roundToInt()
        return Rect(left, top, left + side, top + side)
    }

    fun pan(width: Int, height: Int, delta: Offset): ProfileCrop {
        val side = minOf(width, height) / zoom
        return copy(
            x = (x - delta.x * side / (width - side).coerceAtLeast(1f)).coerceIn(0f, 1f),
            y = (y - delta.y * side / (height - side).coerceAtLeast(1f)).coerceIn(0f, 1f),
        )
    }
}

internal data class ProfilePhoto(val source: Bitmap, val crop: ProfileCrop = ProfileCrop())

internal fun Bitmap.profileRotation(turns: Int): Bitmap =
    if (turns == 0) this else Bitmap.createBitmap(this, 0, 0, width, height,
        Matrix().apply { postRotate(turns * 90f) }, true)

private fun Context.profilePhotoFile() = AtomicFile(File(filesDir, "profile-photo"))

internal fun Context.loadProfilePhoto(): ProfilePhoto? = try {
    DataInputStream(profilePhotoFile().openRead().buffered()).use { input ->
        // The versioned header precedes an orientation-corrected JPEG.
        if (input.readInt() != 1) throw IOException()
        val crop = ProfileCrop(input.readInt(), input.readFloat(), input.readFloat(), input.readFloat())
        if (crop.turns !in 0..3 || crop.zoom !in 1f..5f || crop.x !in 0f..1f || crop.y !in 0f..1f) throw IOException()
        ProfilePhoto(BitmapFactory.decodeStream(input) ?: throw IOException(), crop)
    }
} catch (_: FileNotFoundException) {
    null
}

internal fun Context.storeProfilePhoto(photo: ProfilePhoto?) {
    val file = profilePhotoFile()
    if (photo == null) {
        file.delete()
        if (file.baseFile.exists()) throw IOException()
        return
    }
    val output = file.startWrite()
    try {
        val header = DataOutputStream(output)
        header.writeInt(1)
        header.writeInt(photo.crop.turns)
        header.writeFloat(photo.crop.zoom)
        header.writeFloat(photo.crop.x)
        header.writeFloat(photo.crop.y)
        if (!photo.source.compress(Bitmap.CompressFormat.JPEG, 94, output)) throw IOException()
        file.finishWrite(output)
    } catch (failure: Exception) {
        file.failWrite(output)
        throw failure
    }
}

internal fun Context.exportProfilePhoto(photo: ProfilePhoto) {
    val rotated = photo.source.profileRotation(photo.crop.turns)
    val frame = photo.crop.frame(rotated.width, rotated.height)
    val rendered = createBitmap(frame.width(), frame.height())
    try {
        AndroidCanvas(rendered).drawBitmap(rotated, frame,
            RectF(0f, 0f, rendered.width.toFloat(), rendered.height.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
        val resolver = contentResolver
        val images = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val fields = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "profil-${System.currentTimeMillis()}.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(images, fields) ?: throw IOException()
        try {
            resolver.openOutputStream(uri)?.use { output ->
                if (!rendered.compress(Bitmap.CompressFormat.JPEG, 94, output)) throw IOException()
            } ?: throw IOException()
            fields.clear()
            fields.put(MediaStore.Images.Media.IS_PENDING, 0)
            if (resolver.update(uri, fields, null, null) != 1) throw IOException()
        } catch (failure: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw failure
        }
    } finally {
        rendered.recycle()
        if (rotated !== photo.source) rotated.recycle()
    }
}
