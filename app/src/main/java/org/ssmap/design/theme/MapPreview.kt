package org.ssmap.design.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import org.ssmap.AppearanceSettings
import org.ssmap.useDarkAppearance

// Cached map snapshots are daylight bitmaps. Tone only the background, before drawing overlays.
@Composable
internal fun mapPreviewFilter(): ColorFilter? {
    val appearance = AppearanceSettings.map
    val dark = appearance.isDark(useDarkAppearance())
    return remember(dark, appearance.enhanced) {
        val gain = if (appearance.enhanced) 1.45f else 1.1f
        when {
            dark -> ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
                0f, 0f, -gain, 0f, 25 + 245 * gain,
                0f, -gain, 0f, 0f, 29 + 245 * gain,
                -gain, 0f, 0f, 0f, 50 + 245 * gain,
                0f, 0f, 0f, 1f, 0f,
            )))
            appearance.enhanced -> ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
                gain, 0f, 0f, 0f, -100f,
                0f, gain, 0f, 0f, -100f,
                0f, 0f, gain, 0f, -100f,
                0f, 0f, 0f, 1f, 0f,
            )))
            else -> null
        }
    }
}
