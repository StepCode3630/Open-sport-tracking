package org.ssmap.design.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import org.ssmap.design.preview.ComponentPreview
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.Samples
import org.ssmap.design.screens.statistics.DashboardSection

@Composable
internal fun AppTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = appColors(dark), typography = appTypography, shapes = appShapes, content = content)
}

@ComponentPreview
@Composable
internal fun ThemePreview() = DesignPreview {
    androidx.compose.foundation.layout.Column { DashboardSection(Samples.block, Samples.stats) {} }
}
