package org.ssmap

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.expressions.Expression.concat
import org.maplibre.android.style.expressions.Expression.color
import org.maplibre.android.style.expressions.Expression.get
import org.maplibre.android.style.expressions.Expression.literal
import org.maplibre.android.style.expressions.Expression.match
import org.maplibre.android.style.layers.BackgroundLayer
import org.maplibre.android.style.layers.FillExtrusionLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.RasterLayer
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.layers.PropertyFactory.backgroundColor
import org.maplibre.android.style.layers.PropertyFactory.fillColor
import org.maplibre.android.style.layers.PropertyFactory.fillExtrusionColor
import org.maplibre.android.style.layers.PropertyFactory.fillOpacity
import org.maplibre.android.style.layers.PropertyFactory.fillOutlineColor
import org.maplibre.android.style.layers.PropertyFactory.fillPattern
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.iconTextFit
import org.maplibre.android.style.layers.PropertyFactory.iconTextFitPadding
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineDasharray
import org.maplibre.android.style.layers.PropertyFactory.rasterOpacity
import org.maplibre.android.style.layers.PropertyFactory.textColor
import org.maplibre.android.style.layers.PropertyFactory.textHaloColor
import org.maplibre.android.style.layers.PropertyFactory.textHaloWidth

private const val NIGHT_POI = "night-poi-"

internal fun nightPoiIcon(sprite: Expression): Expression = concat(literal(NIGHT_POI), sprite)

// Convert Liberty's white-backed sprites only when requested, preserving the original icons for daylight.
internal fun MapView.enableNightIcons() {
    val paper = context.getColor(R.color.prussian_blue)
    val ink = context.getColor(R.color.platinum)
    fun channel(dark: Int, light: Int): FloatArray {
        val slope = (dark - light) / 160f
        return floatArrayOf(0.3f * slope, 0.6f * slope, 0.1f * slope, 0f, dark - 255f * slope)
    }
    val paint = Paint().apply {
        colorFilter = ColorMatrixColorFilter(
            channel(Color.red(paper), Color.red(ink)) + channel(Color.green(paper), Color.green(ink)) +
                channel(Color.blue(paper), Color.blue(ink)) + floatArrayOf(0f, 0f, 0f, 1f, 0f))
    }
    getMapAsync { map ->
        addOnStyleImageMissingListener { id ->
            if (!id.startsWith(NIGHT_POI)) return@addOnStyleImageMissingListener
            val style = map.style ?: return@addOnStyleImageMissingListener
            val original = style.getImage(id.removePrefix(NIGHT_POI)) ?: return@addOnStyleImageMissingListener
            val icon = createBitmap(original.width, original.height)
            icon.density = original.density
            Canvas(icon).drawBitmap(original, 0f, 0f, paint)
            style.addImage(id, icon)
        }
    }
}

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
    val forest = createBitmap(16, 16)
    Canvas(forest).apply {
        drawColor(blend(lavender, 26))
        paint.color = blend(lavender, 49)
        drawCircle(4f, 4f, 1.4f, paint)
        drawCircle(12f, 12f, 1.4f, paint)
    }
    addImage("night-forest", forest)
    for (layer in layers) {
        val name = layer.id.lowercase()
        when (layer) {
            is RasterLayer -> layer.setProperties(rasterOpacity(0f))
            is BackgroundLayer -> layer.setProperties(backgroundColor(base))
            is FillExtrusionLayer -> layer.setProperties(fillExtrusionColor(blend(light, 31)))
            is FillLayer -> if (layer.sourceLayer == "building") {
                layer.setProperties(fillColor(blend(light, 31)), fillOutlineColor(blend(light, 46)))
            } else {
                val fill = when (layer.sourceLayer) {
                    "water" -> blend(lavender, 77)
                    "park" -> blend(lavender, 38)
                    "landcover" -> blend(lavender, 26)
                    "landuse" -> blend(light, 13)
                    else -> blend(light, 24)
                }
                layer.setProperties(fillColor(fill), fillOutlineColor(fill))
                if (name == "landcover_wood") layer.setProperties(fillPattern("night-forest"), fillOpacity(1f))
            }
            // Keep Liberty's zoom-dependent widths and distinguish road classes across bridges and tunnels.
            is LineLayer -> when {
                layer.sourceLayer == "waterway" -> layer.setProperties(lineColor(blend(lavender, 95)))
                layer.sourceLayer == "boundary" -> layer.setProperties(lineColor(blend(light, 51)))
                layer.sourceLayer != "transportation" -> layer.setProperties(lineColor(blend(lavender, 85)))
                name.endsWith("_casing") -> layer.setProperties(lineColor(base))
                name.endsWith("_path_pedestrian") -> layer.setProperties(
                    lineColor(match(get("subclass"),
                        literal("cycleway"), color(blend(light, 166)),
                        literal("path"), color(blend(light, 77)),
                        color(blend(light, 115)))),
                    lineDasharray(arrayOf(1.4f, 1f)),
                )
                else -> {
                    val alpha = when {
                        "motorway" in name -> 191
                        "primary" in name -> 166
                        "secondary" in name || "link" in name -> 128
                        "minor" in name || "street" in name -> 89
                        else -> 72
                    }
                    layer.setProperties(lineColor(blend(lavender, alpha)))
                }
            }
            is SymbolLayer -> {
                val label = when {
                    "shield" in name -> light
                    layer.sourceLayer == "water_name" || layer.sourceLayer == "waterway" -> lavender
                    layer.sourceLayer == "poi" -> blend(light, 180)
                    layer.sourceLayer == "transportation_name" || name == "label_other" -> blend(light, 200)
                    else -> light
                }
                layer.setProperties(textColor(label), textHaloColor(base), textHaloWidth(1.2f))
                if (layer.sourceLayer == "poi") layer.iconImage.expression?.let { sprite ->
                    layer.setProperties(iconImage(nightPoiIcon(sprite)))
                }
                if ("shield" in name) layer.setProperties(iconImage("night-shield"),
                    iconTextFit("both"), iconTextFitPadding(arrayOf(3f, 5f, 3f, 5f)))
            }
        }
    }
}
