package org.ssmap.design.preview

import android.content.res.Configuration
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.tooling.preview.Preview
import java.time.LocalDate
import java.time.ZoneOffset
import org.ssmap.*
import org.ssmap.design.theme.AppTheme

@Preview(name = "Light", widthDp = 390, locale = "fr")
@Preview(name = "Dark", widthDp = 390, locale = "fr", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Compact · large text", widthDp = 320, fontScale = 1.5f, locale = "fr")
internal annotation class ComponentPreview

@Preview(name = "Light", widthDp = 390, heightDp = 844, locale = "fr")
@Preview(name = "Dark", widthDp = 390, heightDp = 844, locale = "fr", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Compact · large text", widthDp = 320, heightDp = 640, fontScale = 1.5f, locale = "fr")
internal annotation class ScreenPreview

@Composable
internal fun DesignPreview(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalInspectionMode provides true) {
        AppTheme(isSystemInDarkTheme()) { Surface(content = content) }
    }
}

@Composable
internal fun PreviewBackdrop(label: String = "Carte") {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

internal object Samples {
    val area by lazy { OfflineArea(org.maplibre.android.geometry.LatLngBounds.from(46.54, 6.69, 46.48, 6.57),
        "Lausanne", bytes = 12340000, distance = 5400.0) }
    val identity = ProfileIdentity("Camille", "Martin", "Cam", "À vélo entre lac et montagnes", null, null, null, Sport.CYCLING)
    val day = LocalDate.of(2026, 6, 18)
    private val start = day.atTime(9, 30).toInstant(ZoneOffset.UTC).toEpochMilli()
    val workout = Workout(1, Sport.CYCLING, start, start + 900000, WorkoutStatus.FINISHED,
        activeMillis = 900000, distanceMeters = 5400.0, name = "Tour du lac", favorite = true)
    val points by lazy {
        List(181) { i ->
            val time = i * 5000L
            TrackPoint(i + 1L, workout.id, 0, start + time, time, 46.5 + i * 0.00027, 6.6,
                420 + 18 * kotlin.math.sin(i / 18.0), 4f, 6 + kotlin.math.sin(i / 9.0))
        }
    }
    val replay by lazy { WorkoutReplay(points) }
    val insights by lazy { WorkoutInsights(workout, replay) }
    val metrics = listOf(ReplayMetric.DISTANCE, ReplayMetric.SPEED, ReplayMetric.GAIN)
    val memory = WorkoutMemory(1, workout.id, 1, 46.5, 6.6, "Vue sur le lac", "", false)
    val block = DashboardBlock(1, BlockFamily.DISTANCE, chart = DashboardChart.BARS)
    val calendar = DashboardBlock(2, BlockFamily.STREAKS, chart = DashboardChart.HEATMAP)
    val stats by lazy {
        val track = TrackStatistics(65.0, 55.0, 402.0, 438.0, 7.0, emptyMap())
        var total = ActivityTotals()
        val activities = listOf(6, 4, 1, 0).mapIndexed { i, days ->
            val ride = workout.copy(id = i + 1L, startedAt = start - days * 86400000L,
                finishedAt = start - days * 86400000L + 900000, distanceMeters = 5400.0 + i * 1200)
            total = total.add(ride, track)
            ActivityStatistics(ride, day.minusDays(days.toLong()).atTime(9, 30), track, total)
        }
        PeriodStatistics(activities, emptyList(), day.minusDays(6), day, day)
    }
}
