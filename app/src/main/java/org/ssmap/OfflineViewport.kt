package org.ssmap

import android.graphics.PointF
import android.graphics.RectF
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.ssmap.design.screens.map.OfflineOverlay

internal enum class AreaMode { SELECT, OVERVIEW, LIST, GPX }

@Composable
internal fun OfflineViewport(
    map: MapLibreMap, size: IntSize, insets: PaddingValues, selecting: Boolean, state: OfflineMapsState,
    place: MapPlace?, online: Boolean, cancel: () -> Unit, download: (OfflineArea) -> Unit,
    list: () -> Unit, focus: (LatLngBounds) -> Unit,
) {
    if (size.width == 0 || size.height == 0) return
    val frame = with(LocalDensity.current) {
        val top = insets.calculateTopPadding().toPx()
        val height = (size.height - top - insets.calculateBottomPadding().toPx()).coerceAtLeast(1f)
        if (selecting) Rect(size.width * .07f, top + height * .14f, size.width * .93f, top + height * .50f)
        else null
    }
    val shown = remember(state.areas, state.active?.id) {
        (state.areas + listOfNotNull(state.active)).distinctBy { it.id }
    }
    var bounds by remember { mutableStateOf<LatLngBounds?>(null) }
    var rectangles by remember { mutableStateOf<Map<Long, Rect>>(emptyMap()) }
    var label by remember { mutableStateOf<String?>(null) }
    DisposableEffect(map, selecting) {
        val ui = map.uiSettings
        val rotate = ui.isRotateGesturesEnabled
        val tilt = ui.isTiltGesturesEnabled
        ui.isRotateGesturesEnabled = false
        ui.isTiltGesturesEnabled = false
        map.moveCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder(map.cameraPosition)
            .tilt(0.0).bearing(0.0).build()))
        if (frame != null) {
            val target = map.cameraPosition.target
            if (target != null) {
                val center = map.projection.toScreenLocation(target)
                val offset = PointF(2 * center.x - frame.center.x, 2 * center.y - frame.center.y)
                map.moveCamera(CameraUpdateFactory.newLatLng(map.projection.fromScreenLocation(offset)))
            }
        } else if (shown.isNotEmpty()) {
            focus(shown.map { it.bounds }.reduce { a, b -> a.union(b) })
        }
        onDispose {
            ui.isRotateGesturesEnabled = rotate
            ui.isTiltGesturesEnabled = tilt
        }
    }
    DisposableEffect(map, frame, shown) {
        fun project() {
            val projection = map.projection
            if (frame != null) {
                val nw = projection.fromScreenLocation(PointF(frame.left, frame.top))
                val se = projection.fromScreenLocation(PointF(frame.right, frame.bottom))
                bounds = if (nw.longitude < se.longitude && nw.latitude > se.latitude)
                    LatLngBounds.from(nw.latitude, se.longitude, se.latitude, nw.longitude) else null
            }
            rectangles = shown.associate { area ->
                val nw = projection.toScreenLocation(area.bounds.northWest)
                val se = projection.toScreenLocation(area.bounds.southEast)
                area.id to Rect(nw.x, nw.y, se.x, se.y)
            }
        }
        val move = MapLibreMap.OnCameraMoveListener { label = null; project() }
        val idle = MapLibreMap.OnCameraIdleListener {
            project()
            if (frame != null) {
                val box = RectF(frame.left, frame.top, frame.right, frame.bottom)
                label = map.queryRenderedFeatures(box).firstOrNull { feature ->
                    feature.geometry() is org.maplibre.geojson.Point && feature.hasProperty("name") && feature.hasProperty("class") &&
                        feature.getStringProperty("class") in listOf("city", "town", "village", "suburb", "hamlet")
                }?.getStringProperty("name")
            }
        }
        idle.onCameraIdle()
        map.addOnCameraMoveListener(move)
        map.addOnCameraIdleListener(idle)
        onDispose {
            map.removeOnCameraMoveListener(move)
            map.removeOnCameraIdleListener(idle)
        }
    }
    val draft = bounds?.let { box ->
        val name = place?.takeIf { box.contains(org.maplibre.android.geometry.LatLng(it.latitude, it.longitude)) }?.name
            ?: label ?: stringResource(R.string.area_location, box.center.latitude, box.center.longitude)
        OfflineArea(box, name.take(100))
    }
    OfflineOverlay(frame, draft, if (selecting) state.areas else shown, state.active, rectangles, online, insets, cancel, download, list) { focus(it.bounds) }
}
