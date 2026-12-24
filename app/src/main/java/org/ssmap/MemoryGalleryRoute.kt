package org.ssmap

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import org.ssmap.design.screens.memories.PhotoViewer
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.ssmap.design.preview.PreviewBackdrop
import org.ssmap.design.screens.memories.GalleryDialog

@Composable
internal fun MemoryPhoto(id: Long, modifier: Modifier, maxEdge: Int = 640, onRatio: ((Float) -> Unit)? = null) {
    if (LocalInspectionMode.current) {
        Box(modifier) { PreviewBackdrop(stringResource(R.string.memory_photo)) }
        return
    }
    val dao = (LocalContext.current.applicationContext as TrackingApp).database.memories()
    BoxWithConstraints(modifier) {
        val edge = maxOf(constraints.maxWidth, constraints.maxHeight).coerceIn(1, maxEdge)
        key(id, edge) {
            val photo by remember(dao) {
                dao.observePhoto(id).map { bytes ->
                    if (bytes == null) return@map null
                    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                    val ratio = maxOf(options.outWidth, options.outHeight) / edge
                    options.inSampleSize = Integer.highestOneBit(ratio.coerceAtLeast(1))
                    options.inJustDecodeBounds = false
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
                }.flowOn(Dispatchers.Default).catch { emit(null) }
            }.collectAsStateWithLifecycle(initialValue = null)
            photo?.let {
                androidx.compose.runtime.SideEffect { onRatio?.invoke(it.width.toFloat() / it.height) }
                Image(it, stringResource(R.string.memory_photo), Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
internal fun MemoryPhotoDialog(id: Long, dismiss: () -> Unit) {
    Dialog(onDismissRequest = dismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val view = LocalView.current
        LaunchedEffect(view) {
            val window = (view.parent as DialogWindowProvider).window
            WindowCompat.getInsetsController(window, view).hide(WindowInsetsCompat.Type.systemBars())
        }
        PhotoViewer(id, dismiss)
    }
}

@Composable
internal fun MemoryGallery(workout: Workout, points: List<TrackPoint>, onDismiss: () -> Unit) {
    val dao = (LocalContext.current.applicationContext as TrackingApp).database.memories()
    var failed by remember { mutableStateOf(false) }
    val memories by remember(dao, workout.id) {
        dao.observe(workout.id).catch { failed = true }
    }.collectAsStateWithLifecycle(initialValue = null)
    var editing by rememberSaveable(workout.id) { mutableStateOf<Long?>(null) }
    var deleting by rememberSaveable(workout.id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var viewing by remember { mutableStateOf<Long?>(null) }
    var changed by remember(editing) { mutableStateOf(false) }
    var discarding by remember(editing) { mutableStateOf(false) }
    viewing?.let { MemoryPhotoDialog(it) { viewing = null } }
    fun back() {
        if (busy) return
        if (editing == null) onDismiss()
        else if (changed) discarding = true
        else editing = null
        failed = false
    }
    fun submit(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        failed = false
        scope.launch {
            try {
                action()
                editing = null
            } catch (error: CancellationException) {
                throw error
            } catch (_: RuntimeException) {
                failed = true
            } finally {
                busy = false
            }
        }
    }
    GalleryDialog(memories, points.isNotEmpty(), editing, busy, failed, deleting, ::back,
        onView = { viewing = it }, discarding = discarding,
        onDiscard = { if (it) editing = null else discarding = false },
        onEdit = { editing = it }, dismissDelete = { deleting = false },
        delete = { id -> deleting = false; submit { dao.delete(id) } }) { existing ->
        MemoryEditor(workout, points, existing, dao::photo, busy,
            onChanged = { changed = it },
            onSave = { memory, photo -> submit { dao.save(memory, photo) } },
            onDelete = { deleting = true })
    }
}
