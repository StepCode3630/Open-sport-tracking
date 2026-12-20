package org.ssmap

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.ssmap.design.screens.profile.CropControls
import org.ssmap.design.screens.profile.PhotoViewer
import org.ssmap.design.screens.profile.RemovePhotoDialog

@Composable
internal fun ProfilePhotoViewer(photo: ProfilePhoto?, close: () -> Unit, onChange: (ProfilePhoto?) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var editing by rememberSaveable { mutableStateOf(false) }
    var confirmRemove by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<Int?>(null) }

    fun run(errorMessage: Int, work: () -> Unit, done: () -> Unit) {
        if (busy) return
        message = null
        busy = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { work() }
                done()
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                message = errorMessage
            } finally {
                busy = false
            }
        }
    }

    fun save(next: ProfilePhoto?) = run(R.string.profile_photo_save_error, { context.storeProfilePhoto(next) }) {
        onChange(next)
        editing = false
    }

    val back = { if (editing) { editing = false; message = null } else close() }
    PhotoViewer(photo, editing, busy, message, back, onEdit = { editing = true; message = null },
        onExport = {
            if (photo != null) run(R.string.profile_photo_export_error, { context.exportProfilePhoto(photo) }) {
                message = R.string.profile_photo_exported
            }
        }) {
        ProfilePhotoEditor(photo, busy, ::save, { confirmRemove = true })
    }
    if (confirmRemove) RemovePhotoDialog({ confirmRemove = false }) {
        confirmRemove = false
        save(null)
    }
}

@Composable
private fun ProfilePhotoEditor(photo: ProfilePhoto?, busy: Boolean,
    save: (ProfilePhoto) -> Unit, remove: () -> Unit) {
    val resolver = LocalContext.current.contentResolver
    var uri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var turns by rememberSaveable { mutableIntStateOf(photo?.crop?.turns ?: 0) }
    var zoom by rememberSaveable { mutableFloatStateOf(photo?.crop?.zoom ?: 1f) }
    var x by rememberSaveable { mutableFloatStateOf(photo?.crop?.x ?: .5f) }
    var y by rememberSaveable { mutableFloatStateOf(photo?.crop?.y ?: .5f) }
    var selected by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(uri) { mutableStateOf(false) }

    fun update(crop: ProfileCrop) {
        turns = crop.turns
        zoom = crop.zoom
        x = crop.x
        y = crop.y
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { chosen ->
        if (chosen != null) {
            uri = chosen
            update(ProfileCrop())
        }
    }
    LaunchedEffect(uri) {
        val chosen = uri ?: return@LaunchedEffect
        try {
            selected = withContext(Dispatchers.IO) { resolver.decodeLocalPhoto(chosen) }
        } catch (failure: CancellationException) {
            throw failure
        } catch (_: Exception) {
            failed = true
        }
    }

    val source = if (uri == null) photo?.source else selected
    CropControls(source, photo != null, uri != null, failed, busy, { ProfileCrop(turns, zoom, x, y) },
        ::update, save, remove) {
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
}
