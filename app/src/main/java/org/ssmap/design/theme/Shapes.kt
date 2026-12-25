package org.ssmap.design.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import org.ssmap.design.preview.ComponentPreview

internal val appShapes = Shapes(
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@ComponentPreview
@Composable
private fun ShapesPreview() = ThemePreview()
