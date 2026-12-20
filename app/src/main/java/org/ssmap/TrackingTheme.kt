package org.ssmap

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.annotation.ColorRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

internal val appTypography = Typography()
internal val appShapes = Shapes()

internal object Spacing {
    val small = 4.dp
    val gap = 8.dp
    val panel = 12.dp
    val page = 16.dp
}

internal fun Context.rgbHex(@ColorRes id: Int) = "%06x".format(getColor(id) and 0xffffff)

@Composable
internal fun TrackingTheme(content: @Composable () -> Unit) {
    val dark = useDarkAppearance()
    val view = LocalView.current
    if (!androidx.compose.ui.platform.LocalInspectionMode.current) SideEffect {
        var context = view.context
        while (context is ContextWrapper && context !is Activity) context = context.baseContext
        (context as? Activity)?.window?.let { window ->
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    val prussianBlue = colorResource(R.color.prussian_blue)
    val platinum = colorResource(R.color.platinum)
    val sunflowerGold = colorResource(R.color.sunflower_gold)
    val wisteriaBlue = colorResource(R.color.wisteria_blue)
    val strawberryRed = colorResource(R.color.strawberry_red)

    val colors = remember(dark, prussianBlue, platinum, sunflowerGold, wisteriaBlue, strawberryRed) {
        val surface = if (dark) prussianBlue else platinum
        val ink = if (dark) platinum else prussianBlue
        val primary = if (dark) sunflowerGold else prussianBlue
        fun Color.overSurface(alpha: Float) = copy(alpha = alpha).compositeOver(surface)
        fun panel(alpha: Float) = if (dark) platinum.overSurface(alpha) else wisteriaBlue.overSurface(alpha * 2)
        val selection = sunflowerGold.overSurface(if (dark) 0.20f else 0.25f)
        // Keep small error labels legible on both surfaces.
        val error = strawberryRed.copy(alpha = 0.55f).compositeOver(ink)
        val scheme = if (dark) darkColorScheme() else lightColorScheme()
        scheme.copy(
            primary = primary, onPrimary = if (dark) prussianBlue else platinum,
            primaryContainer = sunflowerGold, onPrimaryContainer = prussianBlue,
            inversePrimary = if (dark) prussianBlue else sunflowerGold,
            secondary = if (dark) wisteriaBlue else prussianBlue, onSecondary = surface,
            secondaryContainer = selection, onSecondaryContainer = ink,
            tertiary = primary, onTertiary = if (dark) prussianBlue else platinum,
            tertiaryContainer = wisteriaBlue, onTertiaryContainer = prussianBlue,
            background = surface, onBackground = ink,
            surface = surface, onSurface = ink, surfaceTint = surface,
            surfaceVariant = panel(0.10f), onSurfaceVariant = ink.overSurface(0.78f),
            inverseSurface = ink, inverseOnSurface = surface,
            surfaceDim = if (dark) surface else panel(0.15f),
            surfaceBright = if (dark) panel(0.15f) else surface,
            surfaceContainerLowest = surface, surfaceContainerLow = panel(0.05f),
            surfaceContainer = wisteriaBlue.overSurface(if (dark) 0.12f else 0.15f),
            surfaceContainerHigh = panel(0.10f), surfaceContainerHighest = panel(0.13f),
            outline = ink.overSurface(0.62f), outlineVariant = ink.overSurface(0.18f),
            error = error, onError = surface,
            errorContainer = strawberryRed.overSurface(if (dark) 0.15f else 0.10f),
            onErrorContainer = ink, scrim = prussianBlue,
        )
    }
    MaterialTheme(colorScheme = colors, typography = appTypography, shapes = appShapes, content = content)
}

@ComponentPreview
@Composable
private fun ThemePreview() = DesignPreview {
    androidx.compose.foundation.layout.Column { DashboardSection(Samples.block, Samples.stats) {} }
}
