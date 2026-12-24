package org.ssmap

import android.Manifest
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.ssmap.design.screens.memories.MemoryEditorContent
import org.ssmap.design.screens.memories.PhotoSuggestionsContent

private class EditorPhoto(val jpeg: ByteArray, val image: ImageBitmap, val takenAt: Long?)

@Composable
internal fun MemoryEditor(
    workout: Workout,
    points: List<TrackPoint>,
    existing: WorkoutMemory?,
    loadPhoto: suspend (Long) -> ByteArray?,
    busy: Boolean,
    onChanged: (Boolean) -> Unit,
    onSave: (WorkoutMemory, ByteArray?) -> Unit,
    onDelete: () -> Unit,
) {
    val resolver = LocalContext.current.contentResolver
    var text by rememberSaveable { mutableStateOf(existing?.text.orEmpty()) }
    var category by rememberSaveable { mutableStateOf(existing?.category.orEmpty()) }
    var original by rememberSaveable { mutableStateOf(existing?.hasPhoto == true) }
    var selected by rememberSaveable { mutableStateOf<Uri?>(null) }
    var indexed by rememberSaveable { mutableStateOf<Long?>(null) }
    var pointIndex by rememberSaveable {
        mutableStateOf(points.indexOfFirst { it.id == existing?.pointId }.takeIf { it >= 0 })
    }
    var manual by rememberSaveable { mutableStateOf(existing != null) }
    var photo by remember(original, selected) { mutableStateOf<EditorPhoto?>(null) }
    var failed by remember(original, selected) { mutableStateOf(false) }
    val hasPhoto = original || selected != null

    val changed = text != existing?.text.orEmpty() || category != existing?.category.orEmpty() ||
        selected != null || original != (existing?.hasPhoto == true) ||
        pointIndex?.let { points.getOrNull(it)?.id } != existing?.pointId
    androidx.compose.runtime.SideEffect { onChanged(changed) }

    fun choose(uri: Uri?, takenAt: Long?) {
        if (uri != null && uri == selected) return
        selected = uri
        indexed = takenAt
        original = false
        if (!manual) pointIndex = null
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) {
        if (it != null) choose(it, null)
    }

    LaunchedEffect(original, selected) {
        val uri = selected
        if (!hasPhoto) return@LaunchedEffect
        try {
            val loaded = withContext(Dispatchers.IO) {
                val jpeg = if (uri != null) resolver.copyMemoryPhoto(uri) else checkNotNull(loadPhoto(checkNotNull(existing).id))
                val takenAt = uri?.let { resolver.photoTime(it, indexed) }
                val bitmap = checkNotNull(BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size))
                EditorPhoto(jpeg, bitmap.asImageBitmap(), takenAt)
            }
            if (!manual) pointIndex = memoryPoint(workout, points, loaded.takenAt)
            photo = loaded
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            failed = true
        }
    }
    val ready = !busy && (!hasPhoto || photo != null)
    MemoryEditorContent(workout, points, existing != null, busy, hasPhoto, failed, photo?.image,
        photo?.takenAt, manual, pointIndex, text, category, ready, onText = { if (it.length <= 1000) text = it },
        onCategory = { if (it.length <= 60) category = it }, onPoint = { pointIndex = it; manual = true },
        onRemovePhoto = { choose(null, null) },
        onPick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        onSave = {
            val point = points[checkNotNull(pointIndex)]
            onSave(WorkoutMemory(existing?.id ?: 0, workout.id, point.id, point.latitude, point.longitude,
                text.trim(), category.trim(), hasPhoto), photo?.jpeg)
        }, onDelete = onDelete) {
        if (!hasPhoto && !workout.usesConstantSpeedReplay && workout.finishedAt != null) PhotoSuggestions(workout, ::choose)
    }
}

@Composable
private fun PhotoSuggestions(workout: Workout, onChoose: (Uri, Long) -> Unit) {
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    var photos by remember { mutableStateOf(emptyList<SuggestedPhoto>()) }
    var message by remember { mutableIntStateOf(R.string.memory_suggest_access) }
    var searching by remember { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (grants.values.none { it }) message = R.string.memory_suggest_denied
        else scope.launch {
            searching = true
            try {
                photos = withContext(Dispatchers.IO) { resolver.suggestPhotos(workout) }
                if (photos.isEmpty()) message = R.string.memory_suggest_empty
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                message = R.string.memory_suggest_error
            } finally {
                searching = false
            }
        }
    }
    PhotoSuggestionsContent(searching, photos, message, onChoose, requestAccess = {
        photos = emptyList()
        request.launch(when {
            Build.VERSION.SDK_INT >= 34 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
            Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        })
    }) { item ->
        val bitmap by produceState<ImageBitmap?>(null, item.uri) {
            value = withContext(Dispatchers.IO) {
                runCatching { resolver.loadThumbnail(item.uri, Size(256, 256), null).asImageBitmap() }.getOrNull()
            }
        }
        bitmap
    }
}
