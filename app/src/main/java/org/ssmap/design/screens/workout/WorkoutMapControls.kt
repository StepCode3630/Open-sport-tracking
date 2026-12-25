package org.ssmap.design.screens.workout

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.ssmap.*
import org.ssmap.design.components.ActionLabel
import org.ssmap.design.components.MapIconButton
import org.ssmap.design.components.compassPosition
import org.ssmap.design.preview.ComponentPreview
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.Samples
import org.ssmap.design.theme.Spacing

@Composable
internal fun WorkoutMapContent(
    track: WorkoutTrack, trackReadFailed: Boolean, onOpenReplay: (() -> Unit)?,
    header: (@Composable (Boolean) -> Unit)?, constantSpeedReplay: Boolean,
    mapInsets: PaddingValues, bottomOverlay: Dp, analysis: Boolean, overlay: WorkoutOverlay?,
    compass: @Composable (Modifier) -> Unit, showBasemap: Boolean, follow: Boolean, onFollow: (Boolean) -> Unit,
    onMapSettings: (() -> Unit)? = null,
    background: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    val preview = onOpenReplay != null
    val live = !preview && !analysis
    Column(Modifier.fillMaxWidth()) {
        header?.invoke(track.position != null && !trackReadFailed)
        Box(if (preview) Modifier.fillMaxWidth().height(232.dp).clip(MaterialTheme.shapes.large) else Modifier.fillMaxSize()) {
            background()
            val warning = when {
                trackReadFailed -> R.string.live_map_track_unavailable
                preview && track.segments.isEmpty() -> R.string.replay_not_enough_points
                !showBasemap -> R.string.live_map_no_basemap
                else -> null
            }
            Box(Modifier.matchParentSize().padding(mapInsets).padding(bottom = bottomOverlay)) {
                compass(compassPosition())
                if (onMapSettings != null) {
                    MapIconButton(R.drawable.ic_layers, R.string.recording_map_appearance, onMapSettings,
                        Modifier.align(Alignment.TopEnd).padding(Spacing.gap), floating = true)
                }
                if (overlay != null && !trackReadFailed && track.segments.isNotEmpty()) {
                    TrackMenu(overlay, Modifier.align(Alignment.TopEnd).padding(6.dp))
                }
                if (warning != null) {
                    Surface(shape = MaterialTheme.shapes.small, modifier = Modifier.align(Alignment.TopStart)
                        .padding(Spacing.gap).then(when {
                            overlay != null -> Modifier.fillMaxWidth(.55f)
                            onMapSettings != null -> Modifier.fillMaxWidth(.65f)
                            else -> Modifier
                        })) {
                        Text(stringResource(warning), modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (onOpenReplay != null && track.segments.isNotEmpty() && !trackReadFailed) {
                    Surface(
                        onClick = onOpenReplay,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(Spacing.panel).size(48.dp),
                        shape = CircleShape, shadowElevation = 4.dp,
                        color = colorResource(R.color.sunflower_gold),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(painterResource(R.drawable.ic_replay_play),
                                stringResource(if (constantSpeedReplay) R.string.flyover_open else R.string.replay_open),
                                tint = colorResource(R.color.prussian_blue))
                        }
                    }
                }
                if (analysis) {
                    FilledTonalButton(
                        onClick = {
                            onFollow(!follow)
                        },
                        enabled = follow || track.position != null,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(Spacing.gap),
                    ) {
                        if (follow) ActionLabel(R.drawable.ic_tab_map, R.string.analysis_overview)
                        else ActionLabel(R.drawable.ic_locate, R.string.analysis_follow)
                    }
                }
                if (live && !follow && track.position != null) {
                    MapIconButton(R.drawable.ic_locate, R.string.live_map_recenter, { onFollow(true) },
                        Modifier.align(Alignment.BottomEnd).padding(Spacing.gap), floating = true)
                }
            }
        }
        if (overlay != null && preview) TrackLegend(overlay)
        if (preview && track.segments.isNotEmpty() && !trackReadFailed) {
            Text(stringResource(if (constantSpeedReplay) R.string.replay_speed_constant else R.string.replay_speed_recorded),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@ComponentPreview
@Composable
private fun WorkoutMapPreview() = DesignPreview {
    WorkoutMap(1, Samples.replay.track, false, onOpenReplay = {}, overlay = rememberWorkoutOverlay(1, Samples.insights))
}
