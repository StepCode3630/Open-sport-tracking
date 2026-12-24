package org.ssmap.design.screens.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.ssmap.*
import org.ssmap.design.components.Heading
import org.ssmap.design.components.SportLabel
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.Samples
import org.ssmap.design.preview.ScreenPreview
import org.ssmap.design.theme.Spacing

@Composable
internal fun WorkoutDetailContent(
    workout: Workout, track: WorkoutTrack, readFailed: Boolean, overlay: WorkoutOverlay?,
    onBack: () -> Unit, onOpenReplay: () -> Unit, onExport: () -> Unit, busy: Boolean,
    onEdit: () -> Unit, onDelete: () -> Unit, onGallery: () -> Unit, onVideo: () -> Unit,
) {
    var menu by remember(workout.id) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.panel)) {
        WorkoutMap(workout.id, track, readFailed, overlay = overlay, onOpenReplay = onOpenReplay,
            constantSpeedReplay = workout.usesConstantSpeedReplay, header = { canExport ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.back))
                    }
                    Column(Modifier.weight(1f).padding(horizontal = 8.dp, vertical = 12.dp)) {
                        if (workout.name.isBlank()) {
                            SportLabel(workout.sport) { Heading(stringResource(workout.sport.label)) }
                        } else {
                            Heading(workout.name)
                            SportLabel(workout.sport) { Text(stringResource(workout.sport.label)) }
                        }
                        Text(workoutDateLabel(workout), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Box {
                        IconButton(onClick = { menu = true }) {
                            Icon(painterResource(R.drawable.ic_map_tools), stringResource(R.string.workout_actions))
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            @Composable
                            fun Action(icon: Int, label: Int, enabled: Boolean = true, click: () -> Unit) {
                                val colors = if (label == R.string.delete_workout) {
                                    MenuDefaults.itemColors(
                                        textColor = MaterialTheme.colorScheme.error,
                                        leadingIconColor = MaterialTheme.colorScheme.error)
                                } else MenuDefaults.itemColors()
                                DropdownMenuItem(text = { Text(stringResource(label)) }, colors = colors,
                                    leadingIcon = { Icon(painterResource(icon), null) },
                                    enabled = enabled, onClick = { menu = false; click() })
                            }
                            Action(R.drawable.ic_video, R.string.video_edit, track.segments.isNotEmpty() && !readFailed, onVideo)
                            Action(R.drawable.ic_memory, R.string.memory_gallery, click = onGallery)
                            Action(R.drawable.ic_download, R.string.gpx_export, canExport, onExport)
                            Action(R.drawable.ic_edit, R.string.edit_workout_sport, !busy, onEdit)
                            HorizontalDivider()
                            Action(R.drawable.ic_delete, R.string.delete_workout, !busy, onDelete)
                        }
                    }
                }
            })
        if (workout.description.isNotBlank()) Text(workout.description)
        WorkoutStatistics(workout, overlay)
    }
}

@ScreenPreview
@Composable
private fun WorkoutDetailsPreview() = DesignPreview {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(Spacing.page)) {
        WorkoutDetailContent(Samples.workout, Samples.replay.track, false, rememberWorkoutOverlay(1, Samples.insights),
            {}, {}, {}, false, {}, {}, {}, {})
    }
}
