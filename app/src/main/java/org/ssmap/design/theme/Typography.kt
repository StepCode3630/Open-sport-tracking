package org.ssmap.design.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import org.ssmap.design.preview.ComponentPreview

private fun typography(outdoor: Boolean): Typography {
    val defaults = Typography()
    val extra = if (outdoor) 2 else 0
    fun size(value: Int) = (value + extra).sp
    return defaults.copy(
        headlineLarge = defaults.headlineLarge.copy(fontSize = size(28), lineHeight = size(36)),
        headlineSmall = defaults.headlineSmall.copy(fontSize = size(24), fontWeight = FontWeight.SemiBold),
        titleLarge = defaults.titleLarge.copy(fontSize = size(20), fontWeight = FontWeight.SemiBold),
        titleMedium = defaults.titleMedium.copy(fontSize = size(18), lineHeight = size(24)),
        bodyLarge = defaults.bodyLarge.copy(fontSize = size(16), lineHeight = size(24)),
        bodyMedium = defaults.bodyMedium.copy(fontSize = size(15), lineHeight = size(21)),
        bodySmall = defaults.bodySmall.copy(fontSize = size(14), lineHeight = size(20)),
        labelLarge = defaults.labelLarge.copy(fontSize = size(14), lineHeight = size(20), fontWeight = FontWeight.SemiBold),
        labelMedium = defaults.labelMedium.copy(fontSize = size(13), lineHeight = size(18)),
    )
}

internal val appTypography = typography(false)
internal val outdoorTypography = typography(true)

@ComponentPreview
@Composable
private fun TypographyPreview() = ThemePreview()
