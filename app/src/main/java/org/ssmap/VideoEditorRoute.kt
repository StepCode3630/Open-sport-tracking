package org.ssmap

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.ssmap.design.screens.video.VideoEditorContent

@Composable
internal fun VideoEditor(
    workout: Workout, points: List<TrackPoint>, replay: WorkoutReplay, memories: List<TimedMemory>,
    memoriesLoaded: Boolean, onRender: (VideoTimeline) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val dao = (context.applicationContext as TrackingApp).database.memories()
    val scope = rememberCoroutineScope()
    var id by rememberSaveable { mutableLongStateOf(0L) }
    var name by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    fun message(label: Int) = Toast.makeText(context, label, Toast.LENGTH_SHORT).show()
    val saved by remember(dao, workout.id) {
        dao.observePresentations(workout.id).catch { message(R.string.video_presentation_error) }
    }.collectAsStateWithLifecycle(emptyList())
    val (settings, onChange) = rememberSaveable(
        stateSaver = Saver<VideoSettings, String>(save = { it.encode() }, restore = { VideoSettings.decode(it) }),
    ) { mutableStateOf(VideoSettings()) }
    val selected = memories.filter { it.memory.id in settings.memoryIds }
    val selectedIds = selected.mapTo(mutableSetOf()) { it.memory.id }
    val resolved = selectedIds == settings.memoryIds
    fun store(delete: Boolean = false, duplicate: Boolean = false) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                if (delete) {
                    dao.deletePresentation(id)
                    id = 0
                    name = ""
                } else {
                    val title = if (duplicate) context.getString(R.string.video_copy, name.trim()) else name.trim()
                    val presentation = VideoPresentation(if (duplicate) 0 else id, workout.id, title,
                        settings.copy(memoryIds = selectedIds).encode())
                    id = dao.save(presentation)
                    name = title
                    message(R.string.video_presentation_saved)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                message(R.string.video_presentation_error)
            } finally {
                busy = false
            }
        }
    }
    // Key the result by radius to prevent a newly masked export from using the previous geometry.
    val visible = androidx.compose.runtime.key(settings.radius) {
        val candidate by produceState<WorkoutReplay?>(if (settings.radius == 0) replay else null) {
            if (settings.radius > 0) value = withContext(Dispatchers.Default) {
                WorkoutReplay(visibleVideoPoints(points, settings.radius, workout.imported),
                    workout.imported, replay.constantSpeed)
            }
        }
        candidate
    }
    val meters = visible?.samples?.lastOrNull()?.frame?.distanceMeters ?: 0.0
    val video = VideoExport(settings.quality, meters, settings.format)
    val limit = video.memoryLimit(settings.scenes)
    val valid = visible != null && visible.durationMillis > 0 && visible.track.segments.isNotEmpty() && meters > 0
    val canRender = valid && resolved && selected.size <= limit && !busy
    var gallery by rememberSaveable { mutableStateOf(false) }
    if (gallery) MemoryGallery(workout, points) { gallery = false }

    VideoEditorContent(settings, onChange, video, meters, valid, visible != null, visible?.availableMetrics.orEmpty(),
        memories.map { it.memory }, memoriesLoaded, selectedIds, resolved, limit, { gallery = true },
        saved, id, name, { name = it.take(80) }, busy, deleting, { deleting = it },
        onSelect = { next ->
            if (!busy) {
                val item = saved.find { it.id == next }
                try {
                    val value = if (item != null) VideoSettings.decode(item.settings) else VideoSettings()
                    onChange(value)
                    id = next
                    name = item?.name.orEmpty()
                } catch (_: Exception) {
                    message(R.string.video_presentation_error)
                }
            }
        },
        onSave = { store(duplicate = it) }, onDelete = { store(delete = true) },
        canRender = canRender, onRender = { onRender(VideoTimeline(video, checkNotNull(visible), settings, selected)) },
        onBack = onBack)
}
