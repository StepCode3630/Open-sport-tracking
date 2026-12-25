package org.ssmap.design.components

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.ssmap.*
import org.ssmap.design.preview.ComponentPreview
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.theme.Spacing

@Composable
internal fun BoxScope.MapSystemBarBackgrounds() {
    val color = MaterialTheme.colorScheme.surface
    Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).align(Alignment.TopCenter).background(color))
    Box(Modifier.fillMaxWidth().windowInsetsBottomHeight(WindowInsets.navigationBars).align(Alignment.BottomCenter).background(color))
}

internal fun BoxScope.compassPosition() = Modifier.align(Alignment.CenterEnd).padding(end = Spacing.panel)

@Composable
internal fun CompassButton(bearing: Float, enabled: Boolean, modifier: Modifier, reset: () -> Unit) {
    MapIconButton(R.drawable.ic_map_compass, R.string.map_reset_north, reset, modifier,
        enabled = enabled, floating = true, iconRotation = -bearing, iconSize = 36.dp)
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
        .border(1.dp, colors.outlineVariant, CircleShape) else Modifier
    FilledTonalIconButton(onClick = onClick, enabled = enabled, modifier = modifier.size(if (AppearanceSettings.map.outdoor) 56.dp else 48.dp).then(edge),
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
internal fun GpsSignalBanner(found: Boolean, cachedMinutes: Int? = null) {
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
                Text(if (!signalFound && cachedMinutes != null) stringResource(
                    if (cachedMinutes == 0) R.string.map_last_position_now else R.string.map_last_position_minutes, cachedMinutes)
                    else stringResource(if (signalFound) R.string.gps_signal_found else R.string.waiting_for_gps),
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
            CompassButton(0f, false, Modifier) {}
            MapIconButton(R.drawable.ic_locate, R.string.live_map_recenter, {}, floating = true)
        }
        GpsSignalBanner(true)
        GpsSignalBanner(false)
    }
}
