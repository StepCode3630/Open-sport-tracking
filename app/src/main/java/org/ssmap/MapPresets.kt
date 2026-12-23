package org.ssmap

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.expressions.Expression.all
import org.maplibre.android.style.expressions.Expression.any
import org.maplibre.android.style.expressions.Expression.get
import org.maplibre.android.style.expressions.Expression.interpolate
import org.maplibre.android.style.expressions.Expression.linear
import org.maplibre.android.style.expressions.Expression.literal
import org.maplibre.android.style.expressions.Expression.not
import org.maplibre.android.style.expressions.Expression.stop
import org.maplibre.android.style.expressions.Expression.zoom
import org.maplibre.android.style.layers.HillshadeLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property.NONE
import org.maplibre.android.style.layers.Property.VISIBLE
import org.maplibre.android.style.layers.PropertyFactory.hillshadeAccentColor
import org.maplibre.android.style.layers.PropertyFactory.hillshadeExaggeration
import org.maplibre.android.style.layers.PropertyFactory.hillshadeHighlightColor
import org.maplibre.android.style.layers.PropertyFactory.hillshadeShadowColor
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineDasharray
import org.maplibre.android.style.layers.PropertyFactory.lineOpacity
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.layers.PropertyFactory.visibility
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.RasterDemSource
import org.maplibre.android.style.sources.TileSet

internal enum class MapPreset(
    @param:StringRes val label: Int,
    @param:StringRes val description: Int,
    @param:DrawableRes val preview: Int,
    @param:DrawableRes val darkPreview: Int,
) {
    STANDARD(R.string.map_style_standard, R.string.map_style_standard_description,
        R.drawable.map_standard, R.drawable.map_standard_dark),
    SPORT(R.string.map_style_sport, R.string.map_style_sport_description,
        R.drawable.map_sport, R.drawable.map_sport_dark),
    CYCLING(R.string.map_style_cycling, R.string.map_style_cycling_description,
        R.drawable.map_cycling, R.drawable.map_cycling_dark),
    HIKING(R.string.map_style_hiking, R.string.map_style_hiking_description,
        R.drawable.map_hiking, R.drawable.map_hiking_dark),
    MINIMAL(R.string.map_style_minimal, R.string.map_style_minimal_description,
        R.drawable.map_minimal, R.drawable.map_minimal_dark),
}

private const val CYCLEWAYS = "preset-cycleways"
private const val TRAILS = "preset-trails"
private const val HILLSHADE = "preset-hillshade"

internal class MapPresets(private val style: Style, private val context: Context, dark: Boolean) {
    // Capture the basemap before the GPX, position and itinerary layers are added.
    private val basemap = style.layers.filter { it.visibility.value != NONE }
    private val ink = context.getColor(R.color.prussian_blue)
    private val lavender = context.getColor(R.color.wisteria_blue)

    init {
        val roads = style.getLayerAs<LineLayer>("road_path_pedestrian")
        if (roads != null && style.getLayer("waterway_line_label") != null) {
            fun ways(id: String, filter: Expression) = LineLayer(id, roads.sourceId).apply {
                sourceLayer = roads.sourceLayer
                minZoom = 12f
                setFilter(all(
                    Expression.eq(Expression.geometryType(), literal("LineString")),
                    not(values("access", "private", "no")),
                    filter,
                ))
                setProperties(
                    lineColor(if (dark) lavender else ink),
                    lineWidth(interpolate(linear(), zoom(), stop(12, 1), stop(17, 3))),
                    lineOpacity(if (dark) 0.90f else 0.82f),
                    lineDasharray(if (id == CYCLEWAYS) arrayOf(2.5f, 1f) else arrayOf(1f, 1.4f)),
                    visibility(NONE),
                )
            }
            style.addLayerBelow(ways(CYCLEWAYS, any(
                values("subclass", "cycleway"), values("bicycle", "designated", "official"),
            )), "waterway_line_label")
            style.addLayerBelow(ways(TRAILS, all(
                any(values("class", "path", "track"), values("subclass", "footway", "path", "steps")),
                not(values("subclass", "cycleway")),
                not(values("foot", "no", "private")),
            )), "waterway_line_label")
        }
    }

    fun select(preset: MapPreset) {
        for (layer in basemap) {
            val id = layer.id
            val generalPoi = layer is SymbolLayer && layer.sourceLayer == "poi" &&
                id != MAP_POI_ESSENTIAL && id != MAP_POI_OUTDOOR
            val buildings = id == "building" || id == "building-3d"
            val minorLabels = id == "highway-name-minor" || id == "highway-name-path" || id == "label_other"
            val show = when (preset) {
                MapPreset.STANDARD -> true
                MapPreset.SPORT -> !buildings && !generalPoi && !minorLabels && id != MAP_POI_PEAKS
                MapPreset.CYCLING -> !buildings && (!generalPoi || id == "poi_transit") && id != MAP_POI_PEAKS
                MapPreset.HIKING -> !buildings && !generalPoi && id != "highway-name-minor"
                MapPreset.MINIMAL -> when (layer) {
                    is LineLayer -> layer.sourceLayer == "waterway" ||
                        listOf("motorway", "trunk_primary", "secondary_tertiary").any { it in id }
                    is SymbolLayer -> layer.sourceLayer == "place" && id != "label_other" ||
                        id == "highway-name-major" || "shield" in id
                    else -> id == "background" || id == "water"
                }
            }
            val value = if (show) VISIBLE else NONE
            if (layer.visibility.value != value) layer.setProperties(visibility(value))
        }
        style.getLayer(CYCLEWAYS)?.setProperties(visibility(if (preset == MapPreset.CYCLING) VISIBLE else NONE))
        style.getLayer(MAP_POI_BICYCLE)?.setProperties(visibility(if (preset == MapPreset.CYCLING) VISIBLE else NONE))
        style.getLayer(TRAILS)?.setProperties(visibility(if (preset == MapPreset.HIKING) VISIBLE else NONE))
        if (preset == MapPreset.HIKING && style.getLayer(HILLSHADE) == null && style.getLayer("waterway_tunnel") != null) {
            addHillshade()
        }
        style.getLayer(HILLSHADE)?.setProperties(visibility(if (preset == MapPreset.HIKING) VISIBLE else NONE))
    }

    private fun addHillshade() {
        // Use the same elevation provider and encoding as the 3D replay.
        val terrain = TileSet("3.0.0", "https://tiles.mapterhorn.com/{z}/{x}/{y}.webp").apply {
            encoding = "terrarium"
            maxZoom = 14f
            attribution = "<a href='https://mapterhorn.com/attribution'>© Mapterhorn</a>"
        }
        style.addSource(RasterDemSource(HILLSHADE, terrain, 512))
        style.addLayerBelow(HillshadeLayer(HILLSHADE, HILLSHADE).apply {
            minZoom = 7f
            val shadow = "#${context.rgbHex(R.color.prussian_blue)}"
            val highlight = "#${context.rgbHex(R.color.platinum)}"
            setProperties(hillshadeExaggeration(0.35f), hillshadeShadowColor(arrayOf(shadow)),
                hillshadeAccentColor(shadow), hillshadeHighlightColor(arrayOf(highlight)))
        }, "waterway_tunnel")
    }
}

private fun values(field: String, vararg values: String) =
    any(*values.map { Expression.eq(get(field), literal(it)) }.toTypedArray())
