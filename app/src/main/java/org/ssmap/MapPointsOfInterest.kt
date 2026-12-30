package org.ssmap

import android.content.Context
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.expressions.Expression.all
import org.maplibre.android.style.expressions.Expression.any
import org.maplibre.android.style.expressions.Expression.coalesce
import org.maplibre.android.style.expressions.Expression.eq
import org.maplibre.android.style.expressions.Expression.get
import org.maplibre.android.style.expressions.Expression.literal
import org.maplibre.android.style.expressions.Expression.lte
import org.maplibre.android.style.expressions.Expression.match
import org.maplibre.android.style.expressions.Expression.not
import org.maplibre.android.style.expressions.Expression.stop
import org.maplibre.android.style.expressions.Expression.step
import org.maplibre.android.style.expressions.Expression.zoom
import org.maplibre.android.style.layers.Property.NONE
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.iconOptional
import org.maplibre.android.style.layers.PropertyFactory.symbolSortKey
import org.maplibre.android.style.layers.PropertyFactory.textAnchor
import org.maplibre.android.style.layers.PropertyFactory.textColor
import org.maplibre.android.style.layers.PropertyFactory.textField
import org.maplibre.android.style.layers.PropertyFactory.textFont
import org.maplibre.android.style.layers.PropertyFactory.textHaloColor
import org.maplibre.android.style.layers.PropertyFactory.textHaloWidth
import org.maplibre.android.style.layers.PropertyFactory.textOffset
import org.maplibre.android.style.layers.PropertyFactory.textOptional
import org.maplibre.android.style.layers.PropertyFactory.textSize
import org.maplibre.android.style.layers.PropertyFactory.visibility
import org.maplibre.android.style.layers.SymbolLayer

internal const val MAP_POI_ESSENTIAL = "sport-poi-essential"
internal const val MAP_POI_OUTDOOR = "sport-poi-outdoor"
internal const val MAP_POI_PEAKS = "sport-poi-peaks"
internal const val MAP_POI_BICYCLE = "sport-poi-bicycle"

private fun matches(field: String, vararg values: String) =
    any(*values.map { eq(get(field), literal(it)) }.toTypedArray())

internal fun Style.addSportPointsOfInterest(context: Context, dark: Boolean) {
    val basePoi = getLayerAs<SymbolLayer>("poi_r1") ?: return
    val source = basePoi.sourceId
    val essential = any(matches("class", "drinking_water", "toilets", "bicycle_repair_station"),
        matches("subclass", "drinking_water", "toilets", "bicycle_repair_station"))
    val outdoor = any(matches("class", "pharmacy", "shelter", "picnic_site", "viewpoint"),
        matches("subclass", "alpine_hut", "wilderness_hut", "shelter", "picnic_site", "viewpoint", "pharmacy"))
    for ((id, minZoom) in listOf("poi_r1" to 16f, "poi_r7" to 17f, "poi_r20" to 18f)) {
        getLayerAs<SymbolLayer>(id)?.apply {
            filter?.let { setFilter(all(it, not(any(essential, outdoor)))) }
            this.minZoom = minZoom
        }
    }
    getLayer("poi_transit")?.minZoom = 13f
    getLayer("highway-name-minor")?.minZoom = 16f
    getLayer("highway-name-path")?.minZoom = 16.5f
    getLayer("label_other")?.minZoom = 11f

    fun layer(id: String, sourceLayer: String, sprite: Expression, atZoom: Float, filter: Expression) =
        SymbolLayer(id, source).apply {
            this.sourceLayer = sourceLayer
            minZoom = atZoom
            setFilter(filter)
            setProperties(
                iconImage(if (dark) nightPoiIcon(sprite) else sprite),
                textField(coalesce(get("name:${appLocale.language}"), get("name:latin"), get("name"), literal(""))),
                textFont(arrayOf("Noto Sans Regular")), textSize(11f), textAnchor("top"),
                textOffset(arrayOf(0f, 0.75f)), textOptional(true), iconOptional(false),
                symbolSortKey(coalesce(get("rank"), literal(1))),
                textColor(context.getColor(if (dark) R.color.platinum else R.color.prussian_blue)),
                textHaloColor(context.getColor(if (dark) R.color.prussian_blue else R.color.platinum)),
                textHaloWidth(1.2f),
            )
        }

    addLayer(layer(MAP_POI_PEAKS, "mountain_peak",
        match(get("class"), literal("saddle"), literal("triangle_stroked"), literal("mountain")),
        10f, all(matches("class", "peak", "volcano", "saddle"),
            lte(get("rank"), step(zoom(), literal(2), stop(12, 5), stop(14, 100))))))
    addLayer(layer(MAP_POI_OUTDOOR, "poi",
        match(get("subclass"),
            literal("alpine_hut"), literal("shelter"),
            literal("wilderness_hut"), literal("shelter"),
            literal("shelter"), literal("shelter"),
            literal("viewpoint"), literal("mountain"),
            literal("picnic_site"), literal("picnic_site"),
            literal("pharmacy"), literal("pharmacy"),
            match(get("class"), literal("viewpoint"), literal("mountain"), get("class"))),
        15f, all(outdoor, not(essential))))
    addLayer(layer(MAP_POI_BICYCLE, "poi",
        match(get("subclass"), literal("bicycle_rental"), literal("bicycle_rental"), literal("bicycle")),
        15f, any(matches("class", "bicycle", "bicycle_rental"),
            matches("subclass", "bicycle", "bicycle_rental"))).apply {
        setProperties(visibility(NONE))
    })
    addLayer(layer(MAP_POI_ESSENTIAL, "poi",
        match(get("subclass"), literal("bicycle_repair_station"), literal("bicycle"),
            literal("drinking_water"), literal("drinking_water"), literal("toilets"), literal("toilets"),
            match(get("class"), literal("bicycle_repair_station"), literal("bicycle"), get("class"))),
        14f, essential))
}
