package org.ssmap.design.screens.profile

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import org.ssmap.design.theme.mapPreviewFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.ssmap.*
import org.ssmap.design.preview.ComponentPreview
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.Samples

@Composable
internal fun RouteTrace(trace: PreviewTrace?, bitmap: Bitmap?, failed: Boolean, unavailable: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    if (unavailable) {
        Text(stringResource(R.string.live_map_track_unavailable), Modifier.padding(start = 14.dp, bottom = 12.dp),
            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        return
    }
    Box(Modifier.fillMaxWidth().aspectRatio(PREVIEW_WIDTH.toFloat() / PREVIEW_HEIGHT).background(colors.surfaceContainerHighest),
        contentAlignment = Alignment.Center) {
        if (trace == null) {
            Text(stringResource(R.string.loading))
        } else {
            bitmap?.let { Image(it.asImageBitmap(), null, Modifier.matchParentSize(), colorFilter = mapPreviewFilter()) }
            val path = remember(trace) {
                Path().apply {
                    for (line in trace.lines) {
                        moveTo(line[0], line[1])
                        for (i in 2 until line.size step 2) lineTo(line[i], line[i + 1])
                    }
                }
            }
            val ink = colorResource(R.color.prussian_blue)
            val gold = colorResource(R.color.sunflower_gold)
            val outdoor = AppearanceSettings.map.outdoor
            Canvas(Modifier.matchParentSize()) {
                scale(size.width / PREVIEW_WIDTH, pivot = Offset.Zero) {
                    drawPath(path, ink, style = Stroke(if (outdoor) 10f else 7f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    drawPath(path, gold, style = Stroke(if (outdoor) 6f else 4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }
    }
    if (trace != null) {
        Text(stringResource(when {
            bitmap != null -> R.string.library_attribution
            failed -> R.string.live_map_no_basemap
            else -> R.string.loading
        }), Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
    }
}

@ComponentPreview
@Composable
private fun RouteTracePreview() = DesignPreview {
    androidx.compose.foundation.layout.Column { RouteTrace(Samples.replay.preview(true).trace, null, true) }
}
