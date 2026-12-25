package org.ssmap.design.screens.profile

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.ssmap.design.components.PrimaryButton
import org.ssmap.*
import org.ssmap.design.components.Heading
import org.ssmap.design.preview.ComponentPreview
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.ScreenPreview
import org.ssmap.design.theme.Spacing

@Composable
internal fun ProfilePicture(photo: ProfilePhoto?, modifier: Modifier = Modifier) {
    if (photo == null) {
        Box(modifier.background(MaterialTheme.colorScheme.surfaceContainer, CircleShape),
            contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_tab_profile), null, Modifier.fillMaxSize(.52f),
                tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else {
        val bitmap = remember(photo.source, photo.crop.turns) { photo.source.profileRotation(photo.crop.turns) }
        ProfileCropPreview(bitmap, photo.crop, modifier)
    }
}

@Composable
private fun ProfileCropPreview(bitmap: Bitmap, crop: ProfileCrop, modifier: Modifier) {
    val paint = remember { Paint(Paint.FILTER_BITMAP_FLAG) }
    Canvas(modifier) {
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawBitmap(bitmap, crop.frame(bitmap.width, bitmap.height),
                RectF(0f, 0f, size.width, size.height), paint)
        }
    }
}

@Composable
internal fun PhotoViewer(photo: ProfilePhoto?, editing: Boolean, busy: Boolean, message: Int?,
    back: () -> Unit, onEdit: () -> Unit, onExport: () -> Unit, editor: @Composable () -> Unit) {
    Dialog(onDismissRequest = { if (!busy) back() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = !busy)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = back, enabled = !busy) {
                        Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.profile_back))
                    }
                    Heading(stringResource(if (editing) R.string.profile_photo_edit else R.string.profile_photo), compact = true)
                }
                if (editing) {
                    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                        editor()
                    }
                } else {
                    val label = stringResource(R.string.profile_photo)
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        ProfilePicture(photo, Modifier.widthIn(max = 560.dp).aspectRatio(1f)
                            .semantics { contentDescription = label })
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        IconButton(enabled = !busy && photo != null, onClick = onExport) {
                            Icon(painterResource(R.drawable.ic_download), stringResource(R.string.profile_photo_export))
                        }
                        IconButton(enabled = !busy, onClick = onEdit) {
                            Icon(painterResource(R.drawable.ic_edit), stringResource(R.string.profile_photo_edit))
                        }
                    }
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                message?.let {
                    Text(stringResource(it), Modifier.padding(Spacing.gap).semantics { liveRegion = LiveRegionMode.Polite },
                        color = if (it == R.string.profile_photo_exported) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
internal fun CropControls(
    source: Bitmap?, removable: Boolean, loading: Boolean, failed: Boolean, busy: Boolean, currentCrop: () -> ProfileCrop,
    update: (ProfileCrop) -> Unit, save: (ProfilePhoto) -> Unit, remove: () -> Unit, pick: () -> Unit,
) {
    val crop = currentCrop()
    val (turns, zoom, x, y) = crop
    if (source != null) {
        val bitmap = remember(source, turns) { source.profileRotation(turns) }
        fun pan(delta: Offset) {
            update(crop.pan(bitmap.width, bitmap.height, delta))
        }
        val directions = listOf(
            R.string.profile_crop_left to Offset(.15f, 0f),
            R.string.profile_crop_right to Offset(-.15f, 0f),
            R.string.profile_crop_up to Offset(0f, .15f),
            R.string.profile_crop_down to Offset(0f, -.15f),
        ).map { (label, delta) ->
            CustomAccessibilityAction(stringResource(label)) {
                if (!busy) pan(delta)
                !busy
            }
        }
        val label = stringResource(R.string.profile_crop)
        ProfileCropPreview(bitmap, ProfileCrop(turns, zoom, x, y),
            Modifier.widthIn(max = 400.dp).fillMaxWidth().aspectRatio(1f)
                .semantics { contentDescription = label; customActions = directions }
                .pointerInput(bitmap, busy) {
                    if (!busy) detectTransformGestures { _, delta, factor, _ ->
                        val current = currentCrop()
                        val scaled = current.copy(zoom = (current.zoom * factor).coerceIn(1f, 5f))
                        update(scaled.pan(bitmap.width, bitmap.height, delta / size.width.toFloat()))
                    }
                })
        val zoomLabel = stringResource(R.string.profile_zoom)
        Text(zoomLabel)
        Slider(value = zoom, onValueChange = { update(crop.copy(zoom = it)) }, valueRange = 1f..5f, enabled = !busy,
            modifier = Modifier.widthIn(max = 400.dp).fillMaxWidth()
                .semantics { contentDescription = zoomLabel })
    } else if (failed) {
        Text(stringResource(R.string.profile_photo_read_error), color = MaterialTheme.colorScheme.error)
    } else if (loading) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
    }
    Row(horizontalArrangement = Arrangement.Center) {
        IconButton(enabled = !busy, onClick = pick) {
            Icon(painterResource(R.drawable.ic_add), stringResource(R.string.profile_photo_pick))
        }
        if (source != null) {
            IconButton(enabled = !busy, onClick = { update(ProfileCrop((turns + 1) % 4, zoom, 1f - y, x)) }) {
                Icon(painterResource(R.drawable.ic_replay_restart), stringResource(R.string.profile_photo_rotate))
            }
        }
        if (removable) {
            IconButton(enabled = !busy, onClick = remove) {
                Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.profile_photo_remove))
            }
        }
    }
    if (source != null) PrimaryButton(enabled = !busy, onClick = { save(ProfilePhoto(source, ProfileCrop(turns, zoom, x, y))) }) {
        Text(stringResource(R.string.profile_save))
    }
}

@ScreenPreview
@Composable
private fun ProfilePhotoViewerPanelPreview() = DesignPreview {
    PhotoViewer(null, false, false, null, {}, {}, {}) {}
}

@ComponentPreview
@Composable
private fun AvatarPreview() = DesignPreview {
    ProfilePicture(null, Modifier.size(76.dp))
}

@Composable
internal fun RemovePhotoDialog(dismiss: () -> Unit, confirm: () -> Unit) {
    AlertDialog(onDismissRequest = dismiss, title = { Text(stringResource(R.string.profile_photo_remove)) },
        confirmButton = { TextButton(onClick = confirm) { Text(stringResource(R.string.profile_remove)) } },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) } })
}
