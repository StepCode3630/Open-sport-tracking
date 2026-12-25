package org.ssmap.design.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.ui.unit.dp
import org.ssmap.AppearanceSettings
import org.ssmap.design.preview.ComponentPreview
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.Samples
import org.ssmap.design.screens.statistics.DashboardSection

@Composable
internal fun AppTheme(dark: Boolean, content: @Composable () -> Unit) {
    val outdoor = AppearanceSettings.map.outdoor
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides if (outdoor) 56.dp else 48.dp) {
        MaterialTheme(colorScheme = appColors(dark), typography = if (outdoor) outdoorTypography else appTypography,
            shapes = appShapes, content = content)
    }
}

@ComponentPreview
@Composable
internal fun ThemePreview() = DesignPreview {
    androidx.compose.foundation.layout.Column { DashboardSection(Samples.block, Samples.stats) {} }
}
