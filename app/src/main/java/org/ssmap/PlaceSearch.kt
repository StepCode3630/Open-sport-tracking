package org.ssmap

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point
import org.ssmap.design.screens.map.PlaceSearchContent

internal data class MapPlace(
    val label: String,
    val latitude: Double,
    val longitude: Double,
    val zoom: Double,
    val name: String = label,
    val address: String = "",
) {
    val point: Point get() = Point.fromLngLat(longitude, latitude)
}

private val searchClient = OkHttpClient.Builder().connectionSpecs(listOf(okhttp3.ConnectionSpec.MODERN_TLS)).callTimeout(12, TimeUnit.SECONDS).build()

internal fun placeSearchTerm(query: String): String? = query.trim().takeIf { it.length >= 3 }

private suspend fun searchPlaces(query: String): List<MapPlace> = suspendCancellableCoroutine { continuation ->
    val url = "https://photon.komoot.io/api/".toHttpUrl().newBuilder()
        .addQueryParameter("q", query).addQueryParameter("limit", "6").addQueryParameter("lang", "fr").build()
    val request = Request.Builder().url(url).header("User-Agent", "OpenSportTracking (org.ssmap)").build()
    val call = searchClient.newCall(request)
    continuation.invokeOnCancellation { call.cancel() }
    call.enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            continuation.resumeWith(Result.failure(e))
        }

        override fun onResponse(call: Call, response: Response) {
            continuation.resumeWith(runCatching {
                response.use {
                    if (!it.isSuccessful) throw IOException("Place search failed")
                    parsePlaces(it.peekBody(256 * 1024).string())
                }
            })
        }
    })
}

internal fun parsePlaces(json: String): List<MapPlace> = FeatureCollection.fromJson(json).features().orEmpty().mapNotNull { feature ->
    val point = feature.geometry() as? Point ?: return@mapNotNull null
    if (point.latitude() !in -90.0..90.0 || point.longitude() !in -180.0..180.0) return@mapNotNull null
    fun field(key: String) = feature.getProperty(key)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
    val address = listOf(field("housenumber"), field("street")).filter(String::isNotBlank).joinToString(" ")
    val name = field("name").ifBlank { address }
    val label = listOf(name, address.takeIf { field("housenumber").isNotBlank() }.orEmpty(), field("city"),
        field("state"), field("country")).filter(String::isNotBlank).distinct().joinToString(", ")
    if (label.isBlank()) return@mapNotNull null
    val zoom = when (field("type")) {
        "house", "street" -> 16.0
        "city", "town", "village" -> 12.0
        else -> 14.0
    }
    val details = listOf(address, listOf(field("postcode"), field("city")).filter(String::isNotBlank).joinToString(" "),
        field("state"), field("country")).filter { it.isNotBlank() && it != name }.distinct().joinToString(", ")
    MapPlace(label, point.latitude(), point.longitude(), zoom, name.ifBlank { label }, details)
}.distinct()

@Composable
internal fun PlaceSearchBar(
    onSelect: (MapPlace) -> Unit,
    onToolbarHeight: (Int) -> Unit,
    openForEndpoint: Boolean = false,
    onDismiss: () -> Unit = {},
    tools: @Composable () -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val term = placeSearchTerm(query)
    var results by remember(term) { mutableStateOf<List<MapPlace>?>(null) }
    var requestInFlight by remember(term) { mutableStateOf(false) }
    var failed by remember(term) { mutableStateOf(false) }
    var submissions by remember(term) { mutableIntStateOf(0) }
    val keyboard = LocalSoftwareKeyboardController.current

    fun close() {
        keyboard?.hide()
        expanded = false
        query = ""
        onDismiss()
    }

    LaunchedEffect(openForEndpoint) {
        if (openForEndpoint) expanded = true
    }

    fun submit() {
        keyboard?.hide()
        if (term != null && !requestInFlight) submissions++
    }

    LaunchedEffect(term, submissions) {
        if (term == null) return@LaunchedEffect
        if (submissions == 0) delay(350)
        requestInFlight = true
        failed = false
        try {
            results = searchPlaces(term)
        } catch (error: CancellationException) {
            throw error
        } catch (_: IOException) {
            failed = true
        } catch (_: RuntimeException) {
            failed = true
        }
        requestInFlight = false
    }
    BackHandler(enabled = expanded) { close() }
    val pending = requestInFlight || (term != null && results == null && !failed)
    PlaceSearchContent(query, expanded, pending, results, failed,
        { query = it.take(150) }, { expanded = true }, ::submit,
        ::close, onSelect, onToolbarHeight, tools)
}
