package org.ssmap

import android.animation.ValueAnimator
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.ssmap.design.components.CompassButton

@Composable
internal fun FrameMapViewport(
    view: MapView,
    insets: PaddingValues,
    topControls: Dp = 0.dp,
    bottomControls: Dp = 0.dp,
) {
    val direction = LocalLayoutDirection.current
    with(LocalDensity.current) {
        val left = insets.calculateLeftPadding(direction).roundToPx()
        val right = insets.calculateRightPadding(direction).roundToPx()
        val top = (insets.calculateTopPadding() + topControls).roundToPx()
        val bottom = (insets.calculateBottomPadding() + bottomControls).roundToPx()
        val margin = 8.dp.roundToPx()
        val attributionOffset = 90.dp.roundToPx()
        LaunchedEffect(view, left, top, right, bottom) {
            view.getMapAsync { map ->
                map.setPadding(left, top, right, bottom)
                map.uiSettings.setLogoMargins(left + margin, 0, right + margin, bottom + margin)
                map.uiSettings.setAttributionMargins(left + attributionOffset, 0, right + margin, bottom + margin)
            }
        }
    }
}

@Composable
internal fun MapCompass(map: MapLibreMap?, modifier: Modifier = Modifier) {
    var bearing by remember(map) { mutableFloatStateOf(map?.cameraPosition?.bearing?.toFloat() ?: 0f) }
    if (map != null) DisposableEffect(map) {
        val listener = MapLibreMap.OnCameraMoveListener { bearing = map.cameraPosition.bearing.toFloat() }
        map.addOnCameraMoveListener(listener)
        onDispose { map.removeOnCameraMoveListener(listener) }
    }
    CompassButton(bearing, map != null, modifier) {
        val north = CameraUpdateFactory.bearingTo(0.0)
        if (ValueAnimator.areAnimatorsEnabled()) map?.easeCamera(north, 500)
        else map?.moveCamera(north)
    }
}
