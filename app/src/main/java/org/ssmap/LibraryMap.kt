package org.ssmap

import android.content.Context
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.util.LruCache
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.Style
import org.maplibre.android.snapshotter.MapSnapshotter

internal class LibraryMaps {
    private val renderer = Mutex()
    val images = LruCache<PreviewCamera, Bitmap>(8)

    suspend fun load(context: Context, camera: PreviewCamera): Bitmap? {
        delay(180) // Skip rows swept past in a fling.
        return renderer.withLock {
            images.get(camera)?.let { return it }
            val position = CameraPosition.Builder().target(LatLng(camera.latitude, camera.longitude))
                .zoom(camera.zoom).bearing(0.0).tilt(0.0).build()
            val options = MapSnapshotter.Options(PREVIEW_WIDTH, PREVIEW_HEIGHT).withPixelRatio(2f)
                .withStyleBuilder(Style.Builder().fromUri(MAP_STYLE_URL)).withCameraPosition(position)
                .withAttribution(false).withLogo(false)
            val snapshotter = MapSnapshotter(context, options)
            val result = CompletableDeferred<Bitmap?>()
            try {
                snapshotter.start({ result.complete(it.bitmap) }, { result.complete(null) })
                withTimeoutOrNull(6_000) { result.await() }?.also { images.put(camera, it) }
            } finally {
                if (!result.isCompleted) snapshotter.cancel()
            }
        }
    }
}

@Composable
internal fun LibraryMap(preview: LibraryPreview?, maps: LibraryMaps) {
    val trace = preview?.trace
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    if (preview != null && trace == null) {
        Text(stringResource(R.string.live_map_track_unavailable), Modifier.padding(start = 14.dp, bottom = 12.dp),
            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        return
    }
    val camera = trace?.camera?.takeUnless { androidx.compose.ui.platform.LocalInspectionMode.current }
    var bitmap by remember(camera) { mutableStateOf(camera?.let { maps.images.get(it) }) }
    var failed by remember(camera) { mutableStateOf(camera == null) }
    if (camera != null && bitmap == null) {
        val offline by (context.applicationContext as TrackingApp).offlineMaps.state.collectAsStateWithLifecycle()
        val online = mapNetworkAvailable(context.getSystemService(ConnectivityManager::class.java))
        LaunchedEffect(camera, online, offline.regions, offline.downloading) {
            val covered = offline.regions.any { it.definition.bounds?.contains(LatLng(camera.latitude, camera.longitude)) == true }
            failed = offline.downloading || (!online && !covered)
            if (!failed) {
                bitmap = try {
                    maps.load(context, camera)
                } catch (error: CancellationException) {
                    throw error
                } catch (_: RuntimeException) {
                    null
                }
                failed = bitmap == null
            }
        }
    }
    Box(Modifier.fillMaxWidth().aspectRatio(PREVIEW_WIDTH.toFloat() / PREVIEW_HEIGHT).background(colors.surfaceContainerHighest),
        contentAlignment = Alignment.Center) {
        if (trace == null) {
            Text(stringResource(R.string.loading))
        } else {
            bitmap?.let { Image(it.asImageBitmap(), null, Modifier.matchParentSize()) }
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
            Canvas(Modifier.matchParentSize()) {
                scale(size.width / PREVIEW_WIDTH, pivot = Offset.Zero) {
                    drawPath(path, ink, style = Stroke(6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    drawPath(path, gold, style = Stroke(3.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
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
    androidx.compose.foundation.layout.Column { LibraryMap(Samples.replay.preview(true), LibraryMaps()) }
}
