package org.ssmap

import android.animation.ValueAnimator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.maps.MapLibreMap

internal data class MapZoom(val level: Double, val min: Double, val max: Double, val metresPerDp: Double)

internal fun scaleMetres(metresPerDp: Double): Double {
    val limit = 96 * metresPerDp
    val unit = 10.0.pow(floor(log10(limit)))
    val factor = when {
        limit >= 5 * unit -> 5
        limit >= 2 * unit -> 2
        else -> 1
    }
    return factor * unit
}

@Composable
internal fun rememberMapZoom(map: MapLibreMap?): State<MapZoom?> {
    val zoom = remember(map) { mutableStateOf<MapZoom?>(null) }
    if (map != null) DisposableEffect(map) {
        fun update() {
            val camera = map.cameraPosition
            val latitude = camera.target?.latitude ?: return
            val resolution = map.projection.getMetersPerPixelAtLatitude(latitude)
            if (resolution > 0) zoom.value = MapZoom(camera.zoom, map.minZoomLevel, map.maxZoomLevel, resolution)
        }
        val move = MapLibreMap.OnCameraMoveListener { update() }
        val idle = MapLibreMap.OnCameraIdleListener { update() }
        map.addOnCameraMoveListener(move)
        map.addOnCameraIdleListener(idle)
        update()
        onDispose {
            map.removeOnCameraMoveListener(move)
            map.removeOnCameraIdleListener(idle)
        }
    }
    return zoom
}

internal fun MapLibreMap.stepZoom(delta: Double) {
    val target = (cameraPosition.zoom + delta).coerceIn(minZoomLevel, maxZoomLevel)
    val update = CameraUpdateFactory.zoomTo(target)
    if (abs(delta) == 1.0 && ValueAnimator.areAnimatorsEnabled()) easeCamera(update, 220)
    else moveCamera(update)
}
