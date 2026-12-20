package org.ssmap

import android.Manifest
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private class EditorPhoto(val jpeg: ByteArray, val image: ImageBitmap, val takenAt: Long?)

@Composable
internal fun MemoryEditor(
    workout: Workout,
    points: List<TrackPoint>,
    existing: WorkoutMemory?,
    loadPhoto: suspend (Long) -> ByteArray?,
    busy: Boolean,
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
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.gap)) {
        if (hasPhoto) {
            when {
                failed -> Text(stringResource(R.string.memory_photo_error), color = MaterialTheme.colorScheme.error)
                photo == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                else -> photo?.let {
                    Image(it.image, stringResource(R.string.memory_photo), Modifier.fillMaxWidth().height(180.dp))
                    if (it.takenAt != null) Text(stringResource(R.string.memory_suggestion, memoryTime(it.takenAt)))
                }
            }
            TextButton(onClick = { choose(null, null) }) { Text(stringResource(R.string.memory_photo_remove)) }
        }
        OutlinedButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.memory_photo_pick))
        }
        Text(stringResource(R.string.memory_private), style = MaterialTheme.typography.bodySmall)
        if (!hasPhoto && !workout.usesConstantSpeedReplay && workout.finishedAt != null) {
            PhotoSuggestions(workout, ::choose)
        }
        OutlinedTextField(text, { if (it.length <= 1000) text = it }, Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.memory_text)) }, maxLines = 4)
        OutlinedTextField(category, { if (it.length <= 60) category = it }, Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.memory_category)) }, singleLine = true)
        Text(stringResource(R.string.memory_track), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(when {
            workout.usesConstantSpeedReplay -> R.string.memory_untimed
            photo == null || manual -> R.string.memory_manual
            pointIndex == null -> R.string.memory_no_match
            else -> R.string.memory_check
        }), style = MaterialTheme.typography.bodySmall)
        MemoryTrack(workout, points, pointIndex) {
            pointIndex = it
            manual = true
        }
        Button(onClick = {
            val point = points[checkNotNull(pointIndex)]
            onSave(WorkoutMemory(existing?.id ?: 0, workout.id, point.id, point.latitude, point.longitude,
                text.trim(), category.trim(), hasPhoto), photo?.jpeg)
        }, enabled = ready && pointIndex != null && (hasPhoto || text.isNotBlank()), modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.memory_confirm))
        }
        if (existing != null) {
            TextButton(onClick = onDelete, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.memory_remove), color = MaterialTheme.colorScheme.error)
            }
        }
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
    OutlinedButton(onClick = {
        photos = emptyList()
        request.launch(when {
            Build.VERSION.SDK_INT >= 34 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
            Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        })
    }, enabled = !searching, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.memory_suggest))
    }
    when {
        searching -> LinearProgressIndicator(Modifier.fillMaxWidth())
        photos.isEmpty() -> Text(stringResource(message), style = MaterialTheme.typography.bodySmall)
        else -> LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.gap)) {
            items(photos, key = { it.uri }) { item ->
                val bitmap by produceState<ImageBitmap?>(null, item.uri) {
                    value = withContext(Dispatchers.IO) {
                        runCatching { resolver.loadThumbnail(item.uri, Size(256, 256), null).asImageBitmap() }.getOrNull()
                    }
                }
                val label = stringResource(R.string.memory_suggestion, memoryTime(item.takenAt))
                val modifier = Modifier.size(104.dp).clickable(role = Role.Button) { onChoose(item.uri, item.takenAt) }
                val image = bitmap
                if (image != null) Image(image, label, modifier) else Text(label, modifier)
            }
        }
    }
}

@ScreenPreview
@Composable
private fun MemoryEditorPreview() = DesignPreview {
    MemoryEditor(Samples.workout, Samples.points, Samples.memory, { null }, false, { _, _ -> }, {})
}
