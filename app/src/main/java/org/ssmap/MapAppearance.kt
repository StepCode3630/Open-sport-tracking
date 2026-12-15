package org.ssmap

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.BackgroundLayer
import org.maplibre.android.style.layers.FillExtrusionLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.RasterLayer
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.layers.PropertyFactory.backgroundColor
import org.maplibre.android.style.layers.PropertyFactory.fillColor
import org.maplibre.android.style.layers.PropertyFactory.fillExtrusionColor
import org.maplibre.android.style.layers.PropertyFactory.fillOutlineColor
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.iconTextFit
import org.maplibre.android.style.layers.PropertyFactory.iconTextFitPadding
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
    // Liberty's road shields have a baked-in white background.
    val shield = createBitmap(48, 32)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    Canvas(shield).apply {
        paint.color = lavender
        drawRoundRect(0f, 0f, 48f, 32f, 6f, 6f, paint)
        paint.color = base
        drawRoundRect(2f, 2f, 46f, 30f, 4f, 4f, paint)
    }
    addImage("night-shield", shield)
    for (layer in layers) {
        val name = layer.id.lowercase()
        when (layer) {
            is RasterLayer -> layer.setProperties(rasterOpacity(0f))
            is BackgroundLayer -> layer.setProperties(backgroundColor(base))
            is FillExtrusionLayer -> layer.setProperties(fillExtrusionColor(blend(light, 31)))
            is FillLayer -> if (layer.sourceLayer == "building") {
                layer.setProperties(fillColor(blend(light, 31)), fillOutlineColor(blend(light, 46)))
            } else {
                val color = blend(if ("water" in name) lavender else light,
                    if ("water" in name) 40 else 24)
                layer.setProperties(fillColor(color), fillOutlineColor(color))
            }
            is LineLayer -> layer.setProperties(lineColor(blend(lavender,
                if ("road" in name || "transport" in name) 145 else 85)))
            is SymbolLayer -> {
                layer.setProperties(textColor(light), textHaloColor(base))
                if ("shield" in name) layer.setProperties(iconImage("night-shield"),
                    iconTextFit("both"), iconTextFitPadding(arrayOf(3f, 5f, 3f, 5f)))
            }
        }
    }
}
