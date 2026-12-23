package org.ssmap

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.AtomicFile
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class OfflineThumbnails(private val context: Context) {
    private val renderer = LibraryMaps(timeoutMillis = 18_000)
    private val access = Mutex()
    private fun file(id: Long) = AtomicFile(File(context.noBackupFilesDir, "area-$id.jpg"))

    suspend fun delete(id: Long) = access.withLock {
        renderer.images.evictAll()
        withContext(Dispatchers.IO) { file(id).delete() }
    }

    suspend fun load(area: OfflineArea): Bitmap? = access.withLock {
        val cached = withContext(Dispatchers.IO) {
            try {
                file(area.id).openRead().use { BitmapFactory.decodeStream(it) }
            } catch (_: IOException) {
                null
            }
        }
        if (cached != null) return cached
        val camera = area.bounds.thumbnail()?.camera ?: return null
        val bitmap = try {
            renderer.load(context, camera)
        } catch (error: CancellationException) {
            throw error
        } catch (_: RuntimeException) {
            null
        } ?: return null
        if (area.id >= 0) withContext(Dispatchers.IO) {
            val target = file(area.id)
            try {
                val stream = target.startWrite()
                if (bitmap.compress(Bitmap.CompressFormat.JPEG, 88, stream)) target.finishWrite(stream)
                else target.failWrite(stream)
            } catch (_: IOException) {
                // A missing preview can be regenerated from the region.
            }
        }
        return bitmap
    }
}
