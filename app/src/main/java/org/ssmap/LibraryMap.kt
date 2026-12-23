package org.ssmap

import android.content.Context
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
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
import org.ssmap.design.screens.profile.RouteTrace

internal class LibraryMaps(private val timeoutMillis: Long = 6_000) {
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
                withTimeoutOrNull(timeoutMillis) { result.await() }?.also { images.put(camera, it) }
            } finally {
                if (!result.isCompleted) snapshotter.cancel()
            }
        }
    }
}

@Composable
internal fun LibraryMap(preview: LibraryPreview?, maps: LibraryMaps) {
    val trace = preview?.trace
    val context = LocalContext.current
    val camera = trace?.camera?.takeUnless { androidx.compose.ui.platform.LocalInspectionMode.current }
    var bitmap by remember(camera) { mutableStateOf(camera?.let { maps.images.get(it) }) }
    var failed by remember(camera) { mutableStateOf(camera == null) }
    if (camera != null && bitmap == null) {
        val offline by (context.applicationContext as TrackingApp).offlineMaps.state.collectAsStateWithLifecycle()
        val online = mapNetworkAvailable(context.getSystemService(ConnectivityManager::class.java))
        LaunchedEffect(camera, online, offline.areas, offline.downloading) {
            val covered = offline.areas.any { it.bounds.contains(LatLng(camera.latitude, camera.longitude)) }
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
    RouteTrace(trace, bitmap, failed, unavailable = preview != null && trace == null)
}
