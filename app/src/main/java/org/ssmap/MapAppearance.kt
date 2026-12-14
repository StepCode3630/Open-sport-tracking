package org.ssmap

import android.content.Context
import androidx.core.graphics.ColorUtils
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.BackgroundLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.RasterLayer
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.layers.PropertyFactory.backgroundColor
import org.maplibre.android.style.layers.PropertyFactory.fillColor
import org.maplibre.android.style.layers.PropertyFactory.fillOutlineColor
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.rasterOpacity
import org.maplibre.android.style.layers.PropertyFactory.textColor
import org.maplibre.android.style.layers.PropertyFactory.textHaloColor

// Recolor the loaded style without changing its sources, preserving downloaded tiles.
internal fun Style.applyDarkMap(context: Context) {
    val base = context.getColor(R.color.prussian_blue)
    val light = context.getColor(R.color.platinum)
    val lavender = context.getColor(R.color.wisteria_blue)
    fun blend(color: Int, alpha: Int) = ColorUtils.compositeColors(ColorUtils.setAlphaComponent(color, alpha), base)
    for (layer in layers) {
        val name = layer.id.lowercase()
        when (layer) {
            is RasterLayer -> layer.setProperties(rasterOpacity(0f))
            is BackgroundLayer -> layer.setProperties(backgroundColor(base))
            is FillLayer -> {
                val color = blend(if ("water" in name) lavender else light,
                    if ("water" in name) 40 else if ("building" in name) 42 else 24)
                layer.setProperties(fillColor(color), fillOutlineColor(color))
            }
            is LineLayer -> layer.setProperties(lineColor(blend(lavender,
                if ("road" in name || "transport" in name) 145 else 85)))
            is SymbolLayer -> layer.setProperties(textColor(light), textHaloColor(base))
        }
    }
}
