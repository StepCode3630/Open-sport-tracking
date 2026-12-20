package org.ssmap

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.roundToLong
import org.maplibre.geojson.Point

internal fun gradeNumber(grade: Double): String {
    val tenths = (grade * 10).roundToLong()
    return (if (tenths > 0) "+" else "") + decimal(tenths / 10.0, 1)
}

@Composable
internal fun WorkoutExplorer(
    overlay: WorkoutOverlay,
    selection: ChartSelection?,
    target: Double?,
    axes: @Composable () -> Unit,
    onBack: () -> Unit,
    charts: @Composable (Dp) -> Unit,
) {
    val replay = overlay.data.replay
    Dialog(onDismissRequest = onBack, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding()) {
                FlowRow(Modifier.fillMaxWidth().padding(end = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack) {
                            Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.back))
                        }
                        Text(stringResource(R.string.workout_analysis), style = MaterialTheme.typography.titleLarge)
                    }
                    axes()
                }
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val landscape = maxWidth > maxHeight
                    val panelHeight = if (landscape) maxHeight else maxHeight * 0.62f
                    val short = panelHeight < 340.dp
                    val map: @Composable () -> Unit = {
                        val marker = selection?.let { Point.fromLngLat(it.longitude, it.latitude) }
                        WorkoutMap(overlay.data.workout.id, replay.track.copy(position = marker), trackReadFailed = false,
                            freshFix = marker != null, analysis = true, overlay = overlay)
                    }
                    val panel: @Composable (Modifier) -> Unit = { modifier ->
                        Column(modifier.verticalScroll(rememberScrollState()).padding(if (short) 6.dp else 10.dp),
                            verticalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                            if (selection == null) {
                                Text(stringResource(R.string.analysis_gap, duration(target?.roundToLong() ?: 0L)))
                            } else {
                                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                    Text(distance(selection.distanceMeters))
                                    if (!replay.constantSpeed) {
                                        Text(duration(replay.firstFixMillis + selection.elapsedMillis.roundToLong()))
                                    }
                                    if (ReplayMetric.GRADE in replay.availableMetrics) {
                                        val grade = selection.grade?.let {
                                            stringResource(R.string.analysis_grade, gradeNumber(it))
                                        }
                                        Text(stringResource(R.string.replay_summary, stringResource(R.string.replay_grade),
                                            grade ?: stringResource(R.string.no_speed)))
                                    }
                                }
                            }
                            TrackLegend(overlay)
                            charts(when {
                                short -> 52.dp
                                overlay.mode != TrackMode.ROUTE -> 72.dp
                                else -> 88.dp
                            })
                        }
                    }
                    if (landscape) {
                        Row {
                            Box(Modifier.weight(1f)) { map() }
                            panel(Modifier.weight(1f))
                        }
                    } else {
                        Column {
                            Box(Modifier.weight(1f)) { map() }
                            panel(Modifier.heightIn(max = panelHeight))
                        }
                    }
                }
            }
        }
    }
}

@ScreenPreview
@Composable
private fun WorkoutExplorerPreview() = DesignPreview {
    val overlay = checkNotNull(rememberWorkoutOverlay(1, Samples.insights))
    val position = 300000.0
    val selection = Samples.replay.selectionAt(position, true)
    WorkoutExplorer(overlay, selection, position, {}, {}) { height ->
        for (altitude in listOf(true, false)) {
            WorkoutChart(Samples.replay, Samples.workout.activeMillis, altitude, null, false,
                position, selection, height, { _, _, _, _ -> }, {})
        }
    }
}
