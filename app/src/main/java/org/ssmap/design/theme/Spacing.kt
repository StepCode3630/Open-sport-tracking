package org.ssmap.design.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import org.ssmap.design.preview.ComponentPreview

internal object Spacing {
    val small = 4.dp
    val gap = 8.dp
    val panel = 12.dp
    val page = 16.dp
}

@ComponentPreview
@Composable
private fun SpacingPreview() = ThemePreview()
