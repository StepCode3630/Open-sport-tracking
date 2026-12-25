package org.ssmap.design.screens.memories

import android.net.Uri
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.ssmap.design.components.PrimaryButton
import org.ssmap.*
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.Samples
import org.ssmap.design.preview.ScreenPreview
import org.ssmap.design.theme.Spacing

@Composable
internal fun MemoryEditorContent(
    workout: Workout, points: List<TrackPoint>, editing: Boolean, busy: Boolean, hasPhoto: Boolean, failed: Boolean,
    photo: ImageBitmap?, takenAt: Long?, manual: Boolean, pointIndex: Int?, text: String, category: String,
    ready: Boolean, onText: (String) -> Unit, onCategory: (String) -> Unit, onPoint: (Int) -> Unit,
    onRemovePhoto: () -> Unit, onPick: () -> Unit, onSave: () -> Unit, onDelete: () -> Unit,
    suggestions: @Composable () -> Unit,
) {
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.gap)) {
        if (hasPhoto) {
            when {
                failed -> Text(stringResource(R.string.memory_photo_error), color = MaterialTheme.colorScheme.error)
                photo == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                else -> photo.let {
                    Image(it, stringResource(R.string.memory_photo), Modifier.fillMaxWidth().height(180.dp))
                    if (takenAt != null) Text(stringResource(R.string.memory_suggestion, memoryTime(takenAt)))
                }
            }
            TextButton(onClick = onRemovePhoto) { Text(stringResource(R.string.memory_photo_remove)) }
        }
        OutlinedButton(onClick = onPick,
            modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.memory_photo_pick))
        }
        Text(stringResource(R.string.memory_private), style = MaterialTheme.typography.bodySmall)
        suggestions()
        OutlinedTextField(text, onText, Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.memory_text)) }, maxLines = 4)
        OutlinedTextField(category, onCategory, Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.memory_category)) }, singleLine = true)
        Text(stringResource(R.string.memory_track), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(when {
            workout.usesConstantSpeedReplay -> R.string.memory_untimed
            photo == null || manual -> R.string.memory_manual
            pointIndex == null -> R.string.memory_no_match
            else -> R.string.memory_check
        }), style = MaterialTheme.typography.bodySmall)
        MemoryTrack(workout, points, pointIndex, onPoint)
        PrimaryButton(onClick = onSave, enabled = ready && pointIndex != null && (hasPhoto || text.isNotBlank()),
            modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.memory_confirm))
        }
        if (editing) {
            TextButton(onClick = onDelete, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.memory_remove), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
internal fun PhotoSuggestionsContent(searching: Boolean, photos: List<SuggestedPhoto>, message: Int,
    onChoose: (Uri, Long) -> Unit, requestAccess: () -> Unit, thumbnail: @Composable (SuggestedPhoto) -> ImageBitmap?) {
    OutlinedButton(onClick = requestAccess, enabled = !searching, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.memory_suggest))
    }
    when {
        searching -> LinearProgressIndicator(Modifier.fillMaxWidth())
        photos.isEmpty() -> Text(stringResource(message), style = MaterialTheme.typography.bodySmall)
        else -> LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.gap)) {
            items(photos, key = { it.uri }) { item ->
                val label = stringResource(R.string.memory_suggestion, memoryTime(item.takenAt))
                val modifier = Modifier.size(104.dp).clickable(role = Role.Button) { onChoose(item.uri, item.takenAt) }
                val image = thumbnail(item)
                if (image != null) Image(image, label, modifier) else Text(label, modifier)
            }
        }
    }
}

@ScreenPreview
@Composable
private fun MemoryEditorPreview() = DesignPreview {
    MemoryEditorContent(Samples.workout, Samples.points, true, false, false, false, null, null, true, 0,
        Samples.memory.text, "", true, {}, {}, {}, {}, {}, {}, {}) {}
}
