package org.ssmap

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@Composable
internal fun MemoryPhoto(id: Long, modifier: Modifier) {
    val dao = (LocalContext.current.applicationContext as TrackingApp).database.memories()
    BoxWithConstraints(modifier) {
        val edge = maxOf(constraints.maxWidth, constraints.maxHeight).coerceIn(1, 640)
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
            photo?.let { Image(it, stringResource(R.string.memory_photo), Modifier.fillMaxSize()) }
        }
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
    fun back() {
        if (busy) return
        if (editing == null) onDismiss() else editing = null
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

    Dialog(onDismissRequest = ::back) {
        Surface(shape = MaterialTheme.shapes.large) {
            Column(Modifier.fillMaxWidth().fillMaxHeight(0.92f).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val id = editing
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(when (id) {
                        null -> R.string.memory_gallery
                        0L -> R.string.memory_add
                        else -> R.string.memory_edit
                    }), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = ::back, enabled = !busy) {
                        Text(stringResource(if (id == null) R.string.dismiss else R.string.cancel))
                    }
                }
                if (failed) Text(stringResource(R.string.memory_error), color = MaterialTheme.colorScheme.error)
                if (busy || memories == null && !failed) LinearProgressIndicator(Modifier.fillMaxWidth())
                val entries = memories ?: return@Column
                if (points.isEmpty()) {
                    Text(stringResource(R.string.memory_no_track))
                } else if (id == null) {
                    Button(onClick = { editing = 0L }, Modifier.fillMaxWidth()) {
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
                                    if (memory.hasPhoto) MemoryPhoto(memory.id, Modifier.size(72.dp))
                                },
                                modifier = Modifier.clickable(role = Role.Button,
                                    onClickLabel = stringResource(R.string.memory_edit)) { editing = memory.id },
                            )
                        }
                    }
                } else {
                    val existing = entries.firstOrNull { it.id == id }
                    if (id != 0L && existing == null) return@Column
                    MemoryEditor(workout, points, existing, dao, busy,
                        onSave = { memory, photo -> submit { dao.save(memory, photo) } },
                        onDelete = { deleting = true })
                    if (deleting) {
                        AlertDialog(
                            onDismissRequest = { deleting = false },
                            title = { Text(stringResource(R.string.memory_delete)) },
                            text = { Text(stringResource(R.string.memory_delete_warning)) },
                            confirmButton = {
                                TextButton(onClick = {
                                    deleting = false
                                    submit { dao.delete(id) }
                                }) {
                                    Text(stringResource(R.string.memory_remove), color = MaterialTheme.colorScheme.error)
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { deleting = false }) { Text(stringResource(R.string.cancel)) }
                            },
                        )
                    }
                }
            }
        }
    }
}
