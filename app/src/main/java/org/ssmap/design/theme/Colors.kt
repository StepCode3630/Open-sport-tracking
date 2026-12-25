package org.ssmap.design.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.colorResource
import org.ssmap.R
import org.ssmap.design.preview.ComponentPreview

@Composable
internal fun appColors(dark: Boolean): ColorScheme {
    val enhanced = org.ssmap.AppearanceSettings.map.enhanced
    val navy = colorResource(R.color.prussian_blue)
    val gold = colorResource(R.color.sunflower_gold)
    val background = if (dark) navy else colorResource(R.color.app_day)
    val surface = colorResource(if (dark) R.color.surface_night else R.color.surface_day)
    val raised = colorResource(if (dark) R.color.raised_night else R.color.raised_day)
    val ink = colorResource(if (dark) R.color.ink_night else R.color.ink_day)
    val muted = colorResource(if (dark) R.color.muted_night else R.color.muted_day)
    val edge = colorResource(if (dark) R.color.border_night else R.color.border_day)
    val info = colorResource(if (dark) R.color.recording_map_route_night else R.color.info_day)
    val success = colorResource(if (dark) R.color.success_night else R.color.success_day)
    val error = colorResource(if (dark) R.color.error_night else R.color.error_day)
    val primary = if (dark) gold else navy
    val scheme = if (dark) darkColorScheme() else lightColorScheme()
    fun Color.tint() = copy(alpha = if (enhanced) 0.25f else 0.16f).compositeOver(surface)
    return scheme.copy(
        primary = primary, onPrimary = if (dark) navy else Color.White,
        primaryContainer = gold, onPrimaryContainer = navy, inversePrimary = if (dark) navy else gold,
        secondary = info, onSecondary = if (dark) navy else Color.White,
        secondaryContainer = gold.tint(), onSecondaryContainer = ink,
        tertiary = success, onTertiary = if (dark) navy else Color.White,
        tertiaryContainer = success.tint(), onTertiaryContainer = ink,
        background = background, onBackground = ink,
        surface = surface, onSurface = ink, surfaceTint = surface,
        surfaceVariant = raised, onSurfaceVariant = if (enhanced) ink else muted,
        inverseSurface = ink, inverseOnSurface = surface,
        surfaceDim = background, surfaceBright = if (dark) raised else surface,
        surfaceContainerLowest = background, surfaceContainerLow = surface,
        surfaceContainer = raised, surfaceContainerHigh = raised, surfaceContainerHighest = raised,
        outline = if (enhanced) ink else muted, outlineVariant = if (enhanced) muted else edge,
        error = error, onError = if (dark) navy else Color.White,
        errorContainer = error.tint(), onErrorContainer = ink, scrim = navy,
    )
}

@ComponentPreview
@Composable
private fun ColorsPreview() = ThemePreview()
