package org.ssmap

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView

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
internal fun BoxScope.MapSystemBarBackgrounds() {
    val color = MaterialTheme.colorScheme.surface
    Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).align(Alignment.TopCenter).background(color))
    Box(Modifier.fillMaxWidth().windowInsetsBottomHeight(WindowInsets.navigationBars).align(Alignment.BottomCenter).background(color))
}

@Composable
internal fun MapCompass(map: MapLibreMap?, modifier: Modifier = Modifier) {
    var bearing by remember(map) { mutableFloatStateOf(map?.cameraPosition?.bearing?.toFloat() ?: 0f) }
    if (map != null) DisposableEffect(map) {
        val listener = MapLibreMap.OnCameraMoveListener { bearing = map.cameraPosition.bearing.toFloat() }
        map.addOnCameraMoveListener(listener)
        onDispose { map.removeOnCameraMoveListener(listener) }
    }
    MapIconButton(R.drawable.ic_map_compass, R.string.map_reset_north, {
        map?.moveCamera(CameraUpdateFactory.bearingTo(0.0))
    }, modifier, enabled = map != null, floating = true, iconRotation = -bearing, iconSize = 36.dp)
}

@Composable
internal fun MapIconButton(
    icon: Int, label: Int, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    floating: Boolean = false, focus: MapFocus = MapFocus.FREE, searching: Boolean = false,
    iconRotation: Float = 0f, iconSize: Dp = 24.dp,
) {
    val colors = MaterialTheme.colorScheme
    val dark = useDarkAppearance()
    val edge = if (floating) Modifier.shadow(3.dp, CircleShape)
        .border(1.dp, colors.onSurface.copy(alpha = if (dark) 0.20f else 0.10f), CircleShape) else Modifier
    FilledTonalIconButton(onClick = onClick, enabled = enabled, modifier = modifier.size(48.dp).then(edge),
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = when {
                focus == MapFocus.FOLLOW -> colors.primaryContainer
                focus == MapFocus.LOCATE -> colorResource(R.color.prussian_blue)
                floating && dark -> colors.surfaceContainerHigh
                else -> colors.surface
            },
            contentColor = when (focus) {
                MapFocus.FOLLOW -> colors.onPrimaryContainer
                MapFocus.LOCATE -> colors.primaryContainer
                MapFocus.FREE -> colors.onSurface
            },
        )) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), stringResource(label), Modifier.size(iconSize).rotate(iconRotation))
            if (searching) CircularProgressIndicator(Modifier.size(34.dp), strokeWidth = 2.dp,
                color = androidx.compose.material3.LocalContentColor.current)
        }
    }
}

@Composable
internal fun GpsSignalBanner(found: Boolean) {
    val foreground = colorResource(if (found) R.color.prussian_blue else R.color.platinum)
    Row(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        AnimatedContent(targetState = found, transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(150)) },
            label = "gps signal") { signalFound ->
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.gap), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(if (signalFound) R.drawable.ic_check else R.drawable.ic_locate),
                    null, Modifier.size(18.dp), tint = foreground)
                Text(stringResource(if (signalFound) R.string.gps_signal_found else R.string.waiting_for_gps),
                    color = foreground, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@ComponentPreview
@Composable
private fun MapViewportPreview() = DesignPreview {
    Column {
        Row {
            MapCompass(null)
            MapIconButton(R.drawable.ic_locate, R.string.live_map_recenter, {}, floating = true)
        }
        GpsSignalBanner(true)
        GpsSignalBanner(false)
    }
}
