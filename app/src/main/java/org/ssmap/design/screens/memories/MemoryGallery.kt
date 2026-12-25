package org.ssmap.design.screens.memories

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import org.ssmap.design.components.PrimaryButton
import org.ssmap.*
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.Samples
import org.ssmap.design.preview.ScreenPreview
import org.ssmap.design.theme.Spacing

@Composable
internal fun GalleryDialog(
    memories: List<WorkoutMemory>?, hasTrack: Boolean, editing: Long?, busy: Boolean, failed: Boolean,
    deleting: Boolean, back: () -> Unit, onEdit: (Long) -> Unit, dismissDelete: () -> Unit,
    delete: (Long) -> Unit, onView: (Long) -> Unit, discarding: Boolean, onDiscard: (Boolean) -> Unit,
    editor: @Composable (WorkoutMemory?) -> Unit,
) {
    Dialog(onDismissRequest = back) {
        Surface(shape = MaterialTheme.shapes.large) {
            Column(Modifier.fillMaxWidth().fillMaxHeight(0.92f).padding(Spacing.page),
                verticalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                val id = editing
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(when (id) {
                        null -> R.string.memory_gallery
                        0L -> R.string.memory_add
                        else -> R.string.memory_edit
                    }), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = back, enabled = !busy) {
                        Text(stringResource(if (id == null) R.string.dismiss else R.string.cancel))
                    }
                }
                if (failed) Text(stringResource(R.string.memory_error), color = MaterialTheme.colorScheme.error)
                if (busy || memories == null && !failed) LinearProgressIndicator(Modifier.fillMaxWidth())
                val entries = memories ?: return@Column
                if (!hasTrack) {
                    Text(stringResource(R.string.memory_no_track))
                } else if (id == null) {
                    MemoryList(entries, { onEdit(0L) }, onEdit, onView)
                } else {
                    val existing = entries.firstOrNull { it.id == id }
                    if (id != 0L && existing == null) return@Column
                    editor(existing)
                    if (discarding) {
                        AlertDialog(
                            onDismissRequest = { onDiscard(false) },
                            title = { Text(stringResource(R.string.memory_discard_question)) },
                            confirmButton = {
                                TextButton(onClick = { onDiscard(true) }) { Text(stringResource(R.string.memory_discard)) }
                            },
                            dismissButton = {
                                TextButton(onClick = { onDiscard(false) }) { Text(stringResource(R.string.memory_continue)) }
                            },
                        )
                    }
                    if (deleting) {
                        AlertDialog(
                            onDismissRequest = dismissDelete,
                            title = { Text(stringResource(R.string.memory_delete)) },
                            text = { Text(stringResource(R.string.memory_delete_warning)) },
                            confirmButton = {
                                TextButton(onClick = { delete(id) }) {
                                    Text(stringResource(R.string.memory_remove), color = MaterialTheme.colorScheme.error)
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = dismissDelete) { Text(stringResource(R.string.cancel)) }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MemoryList(entries: List<WorkoutMemory>, add: () -> Unit, edit: (Long) -> Unit, view: (Long) -> Unit) {
    PrimaryButton(onClick = add, Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.memory_add))
    }
    if (entries.isEmpty()) Text(stringResource(R.string.memory_empty))
    LazyColumn {
        items(entries, key = { it.id }) { memory ->
            ListItem(
                headlineContent = {
                    Text(memory.text.ifBlank { stringResource(R.string.memory_photo) },
                        maxLines = 3, overflow = TextOverflow.Ellipsis)
                },
                supportingContent = {
                    if (memory.category.isNotEmpty()) Text(memory.category, maxLines = 1)
                },
                leadingContent = {
                    if (memory.hasPhoto) MemoryPhoto(memory.id, Modifier.size(72.dp)
                        .clickable(role = Role.Button, onClickLabel = stringResource(R.string.memory_view)) { view(memory.id) })
                },
                modifier = Modifier.clickable(role = Role.Button,
                    onClickLabel = stringResource(R.string.memory_edit)) { edit(memory.id) },
            )
        }
    }
}

@ScreenPreview
@Composable
private fun MemoryGalleryPreview() = DesignPreview {
    GalleryDialog(listOf(Samples.memory.copy(hasPhoto = true)), true, null, false, false, false, {}, {}, {}, {}, {}, false, {}) {}
}
