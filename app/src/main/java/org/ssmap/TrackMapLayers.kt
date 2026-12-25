package org.ssmap

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.graphics.createBitmap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconAnchor
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineDasharray
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.MultiLineString
import org.maplibre.geojson.Point

internal fun trackMapView(context: Context) = MapView(context, MapLibreMapOptions.createFromAttributes(context)
    .textureMode(true).tiltGesturesEnabled(false).rotateGesturesEnabled(true).compassEnabled(false))

internal fun Style.addTrackLayers(context: Context, outdoor: Boolean) {
    addSource(GeoJsonSource("route"))
    addSource(GeoJsonSource("gps-position"))
    val outline = context.getColor(R.color.prussian_blue)
    val gold = context.getColor(R.color.sunflower_gold)
    addLayer(LineLayer("route-outline", "route").withProperties(
        lineColor(outline), lineWidth(if (outdoor) 12f else 9f),
        lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND),
    ))
    addLayer(LineLayer("route-line", "route").withProperties(
        lineColor(gold), lineWidth(if (outdoor) 8f else 5f),
        lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND),
    ))
    addLayer(CircleLayer("current-position-outline", "gps-position").withProperties(
        circleColor(outline), circleRadius(if (outdoor) 16f else 12f),
    ))
    addLayer(CircleLayer("current-position", "gps-position").withProperties(
        circleColor(context.getColor(R.color.recording_map_position)),
        circleRadius(if (outdoor) 10f else 7f), circleStrokeColor(context.getColor(R.color.platinum)),
        circleStrokeWidth(if (outdoor) 4f else 3f),
    ))
}

internal fun Style.drawTrack(segments: List<List<Point>>) {
    drawLines("route", segments)
}

internal fun Style.addPlannedRouteLayer(context: Context, dark: Boolean, outdoor: Boolean) {
    addSource(GeoJsonSource("planned-route"))
    // Dash lengths are in line-width units, so both layers use the same cadence in pixels.
    addLayer(LineLayer("planned-route-outline", "planned-route").withProperties(
        lineColor(context.getColor(R.color.prussian_blue)), lineWidth(if (outdoor) 12f else 8f),
        lineDasharray(arrayOf(1.5f, 0.875f)), lineJoin(Property.LINE_JOIN_ROUND),
    ))
    addLayer(LineLayer("planned-route-line", "planned-route").withProperties(
        lineColor(context.getColor(if (dark) R.color.recording_map_route_night else R.color.wisteria_blue)),
        lineWidth(if (outdoor) 6f else 4f), lineDasharray(arrayOf(3f, 1.75f)), lineJoin(Property.LINE_JOIN_ROUND),
    ))
}

internal fun Style.drawPlannedRoute(segments: List<List<Point>>) = drawLines("planned-route", segments)

private fun Style.drawLines(id: String, segments: List<List<Point>>) {
    val source = getSourceAs<GeoJsonSource>(id) ?: return
    if (segments.isEmpty()) source.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
    else source.setGeoJson(MultiLineString.fromLngLats(segments))
}

internal fun Style.drawPosition(position: Point?, provisional: Boolean = false) {
    for (id in listOf("current-position", "current-position-outline")) {
        getLayerAs<CircleLayer>(id)?.setProperties(org.maplibre.android.style.layers.PropertyFactory.circleOpacity(
            if (provisional) 0.5f else 1f))
    }
    val source = getSourceAs<GeoJsonSource>("gps-position") ?: return
    if (position == null) source.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
    else source.setGeoJson(position)
}

private fun Style.addGpxFlag(context: Context, id: String, departure: Boolean) {
    val density = context.resources.displayMetrics.density
    val bitmap = createBitmap((28 * density).toInt(), (38 * density).toInt())
    bitmap.density = context.resources.displayMetrics.densityDpi
    val canvas = Canvas(bitmap)
    canvas.scale(density, density)
    val y = if (departure) 14f else 24f
    val navy = context.getColor(R.color.prussian_blue)
    val gold = context.getColor(R.color.sunflower_gold)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = navy
        strokeWidth = 3f
    }
    canvas.drawLine(14f, y, 14f, if (departure) 38f else 0f, paint)
    paint.color = if (departure) gold else navy
    canvas.drawCircle(14f, y, 13f, paint)
    paint.color = if (departure) navy else gold
    canvas.drawCircle(14f, y, 11f, paint)
    paint.color = if (departure) gold else navy
    paint.textAlign = Paint.Align.CENTER
    paint.typeface = Typeface.DEFAULT_BOLD
    paint.textSize = 14f
    canvas.drawText(if (departure) "D" else "A", 14f, y + 5f, paint)
    addImage(id, bitmap)
    addSource(GeoJsonSource(id))
    addLayerBelow(SymbolLayer(id, id).withProperties(
        iconImage(id), iconAllowOverlap(true), iconIgnorePlacement(true),
        iconAnchor(if (departure) Property.ICON_ANCHOR_BOTTOM else Property.ICON_ANCHOR_TOP),
    ), "current-position")
}

internal fun Style.addItineraryPins(context: Context) {
    addGpxFlag(context, "gpx-start", true)
    addGpxFlag(context, "gpx-end", false)
    listOf("itinerary-departure" to R.color.prussian_blue, "itinerary-arrival" to R.color.sunflower_gold,
        "gpx-inspection" to R.color.strawberry_red)
        .forEach { (id, color) ->
            addSource(GeoJsonSource(id))
            addLayerBelow(CircleLayer(id, id).withProperties(
                circleColor(context.getColor(color)), circleRadius(8f),
                circleStrokeColor(context.getColor(R.color.platinum)), circleStrokeWidth(2f),
            ), "current-position")
        }
}

internal fun Style.drawInspection(point: Point?) {
    val source = getSourceAs<GeoJsonSource>("gpx-inspection") ?: return
    if (point == null) source.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
    else source.setGeoJson(point)
}

internal fun Style.drawItineraryPins(departure: Point?, arrival: Point?, gpx: Boolean) {
    val empty = FeatureCollection.fromFeatures(emptyArray())
    listOf("itinerary-departure" to departure.takeUnless { gpx }, "itinerary-arrival" to arrival.takeUnless { gpx },
        "gpx-start" to departure.takeIf { gpx }, "gpx-end" to arrival.takeIf { gpx }).forEach { (id, point) ->
        val source = getSourceAs<GeoJsonSource>(id)
        if (point == null) source?.setGeoJson(empty) else source?.setGeoJson(point)
    }
}
