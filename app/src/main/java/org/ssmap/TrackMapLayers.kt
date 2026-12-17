package org.ssmap

import android.content.Context
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.MultiLineString
import org.maplibre.geojson.Point

internal fun trackMapView(context: Context) = MapView(context, MapLibreMapOptions.createFromAttributes(context)
    .textureMode(true).tiltGesturesEnabled(false).rotateGesturesEnabled(true).compassEnabled(false))

internal fun Style.addTrackLayers(context: Context) {
    addSource(GeoJsonSource("route"))
    addSource(GeoJsonSource("gps-position"))
    val outline = context.getColor(R.color.prussian_blue)
    val gold = context.getColor(R.color.sunflower_gold)
    addLayer(LineLayer("route-outline", "route").withProperties(
        lineColor(outline), lineWidth(7f), lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND),
    ))
    addLayer(LineLayer("route-line", "route").withProperties(
        lineColor(gold), lineWidth(4f), lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND),
    ))
    addLayer(CircleLayer("current-position", "gps-position").withProperties(
        circleColor(outline), circleRadius(7f), circleStrokeColor(context.getColor(R.color.platinum)), circleStrokeWidth(2f),
    ))
}

internal fun Style.drawTrack(segments: List<List<Point>>) {
    val source = getSourceAs<GeoJsonSource>("route") ?: return
    if (segments.isEmpty()) source.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
    else source.setGeoJson(MultiLineString.fromLngLats(segments))
}

internal fun Style.drawPosition(position: Point?) {
    val source = getSourceAs<GeoJsonSource>("gps-position") ?: return
    if (position == null) source.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
    else source.setGeoJson(position)
}

internal fun Style.addItineraryPins(context: Context) {
    listOf("itinerary-departure" to R.color.prussian_blue, "itinerary-arrival" to R.color.sunflower_gold)
        .forEach { (id, color) ->
            addSource(GeoJsonSource(id))
            addLayerBelow(CircleLayer(id, id).withProperties(
                circleColor(context.getColor(color)), circleRadius(8f),
                circleStrokeColor(context.getColor(R.color.platinum)), circleStrokeWidth(2f),
            ), "current-position")
        }
}

internal fun Style.drawItineraryPins(departure: Point?, arrival: Point?) {
    val empty = FeatureCollection.fromFeatures(emptyArray())
    listOf("itinerary-departure" to departure, "itinerary-arrival" to arrival).forEach { (id, point) ->
        val source = getSourceAs<GeoJsonSource>(id)
        if (point == null) source?.setGeoJson(empty) else source?.setGeoJson(point)
    }
}
