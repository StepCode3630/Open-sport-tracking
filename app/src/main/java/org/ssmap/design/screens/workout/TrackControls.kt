package org.ssmap.design.screens.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.ssmap.*
import org.ssmap.design.preview.ComponentPreview
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.Samples
import org.ssmap.design.theme.Spacing

@Composable
internal fun Landmark.landmarkLabel(data: WorkoutInsights): String {
    val sample = data.landmarks.getValue(this)
    val running = data.workout.sport == Sport.RUNNING
    val title = stringResource(if (this == Landmark.FASTEST && running) R.string.fastest_pace else label)
    val value = when (this) {
        Landmark.START, Landmark.FINISH -> return title
        Landmark.SUMMIT -> elevation(sample.frame.altitudeMeters)
        Landmark.FASTEST -> performance(sample.medianSpeed, running)
        Landmark.STEEPEST -> stringResource(R.string.analysis_grade, gradeNumber(checkNotNull(sample.frame.grade)))
    }
    return stringResource(R.string.replay_summary, title, value)
}

@Composable
internal fun Badge(index: Int, modifier: Modifier = Modifier) {
    Box(modifier.size(22.dp).background(colorResource(R.color.prussian_blue), CircleShape)
        .border(2.dp, colorResource(R.color.platinum), CircleShape), contentAlignment = Alignment.Center) {
        Text(index.toString(), color = colorResource(R.color.platinum), style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
internal fun TrackMenu(overlay: WorkoutOverlay, modifier: Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Surface(onClick = { open = true }, shape = CircleShape, shadowElevation = 3.dp) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(painterResource(R.drawable.ic_layers), null, Modifier.size(18.dp))
                Text(stringResource(overlay.mode.label), style = MaterialTheme.typography.labelLarge)
            }
        }
        DropdownMenu(open, { open = false }) {
            for (mode in overlay.data.modes) {
                DropdownMenuItem(text = { Text(stringResource(mode.label)) }, trailingIcon = {
                    if (mode == overlay.mode) Icon(painterResource(R.drawable.ic_check), null)
                }, onClick = { overlay.mode = mode; open = false })
            }
            HorizontalDivider()
            DropdownMenuItem(text = { Text(stringResource(R.string.track_points)) },
                trailingIcon = { Checkbox(overlay.showPins, null) },
                onClick = { overlay.showPins = !overlay.showPins })
            if (overlay.showPins) {
                overlay.data.landmarks.keys.forEachIndexed { i, landmark ->
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                        Badge(i + 1)
                        Text(landmark.landmarkLabel(overlay.data), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
internal fun TrackBand.chartColor() = if (this == TrackBand.UNKNOWN) {
    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
} else colorResource(color)

@Composable
internal fun BandLabel(band: TrackBand, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.small)) {
        Box(Modifier.size(10.dp).background(band.chartColor(), CircleShape)
            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
internal fun TrackLegend(overlay: WorkoutOverlay) {
    val data = overlay.data
    val labels = when (overlay.mode) {
        TrackMode.ROUTE -> return
        TrackMode.SPEED -> listOf(R.string.track_speed_low, R.string.track_speed_mid, R.string.track_speed_high)
            .map { stringResource(it) }
        TrackMode.GRADE -> listOf(R.string.track_grade_low, R.string.track_grade_mid, R.string.track_grade_high)
            .map { stringResource(it) }
        TrackMode.ALTITUDE -> {
            val low = decimal(data.lowerAltitude, 1)
            val high = decimal(data.upperAltitude, 1)
            listOf(stringResource(R.string.track_height_low, low), stringResource(R.string.track_height_mid, low, high),
                stringResource(R.string.track_height_high, high))
        }
    }
    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            labels.forEachIndexed { i, label -> BandLabel(TrackBand.entries[i], label) }
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            if (overlay.mode == TrackMode.SPEED) {
                val average = performance(data.average, data.workout.sport == Sport.RUNNING)
                Text(stringResource(R.string.track_speed_ref, average), style = MaterialTheme.typography.labelMedium)
            }
            if (overlay.mode in data.incomplete) BandLabel(TrackBand.UNKNOWN, stringResource(R.string.track_unknown))
        }
    }
}

@ComponentPreview
@Composable
private fun WorkoutOverlayPreview() = DesignPreview {
    val overlay = remember { WorkoutOverlay(Samples.insights, mutableStateOf(TrackMode.SPEED), mutableStateOf(true)) }
    Column {
        TrackMenu(overlay, Modifier)
        TrackLegend(overlay)
    }
}
