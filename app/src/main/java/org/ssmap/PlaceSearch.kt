package org.ssmap

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point
import java.io.IOException
import java.util.concurrent.TimeUnit

internal data class MapPlace(val label: String, val latitude: Double, val longitude: Double, val zoom: Double)

private val searchClient = OkHttpClient.Builder().callTimeout(12, TimeUnit.SECONDS).build()

private suspend fun searchPlaces(query: String): List<MapPlace> = withContext(Dispatchers.IO) {
    val url = "https://photon.komoot.io/api/".toHttpUrl().newBuilder()
        .addQueryParameter("q", query).addQueryParameter("limit", "6").addQueryParameter("lang", "fr").build()
    val request = Request.Builder().url(url).header("User-Agent", "OpenSportTracking (org.ssmap)").build()
    searchClient.newCall(request).execute().use { response ->
        if (!response.isSuccessful) throw IOException("Place search failed")
        parsePlaces(response.peekBody(256 * 1024).string())
    }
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
    MapPlace(label, point.latitude(), point.longitude(), zoom)
}.distinct()

@Composable
internal fun PlaceSearchDialog(onDismiss: () -> Unit, onSelect: (MapPlace) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<MapPlace>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    fun submit() {
        if (busy || query.trim().length < 2) return
        keyboard?.hide()
        busy = true
        failed = false
        results = null
        scope.launch {
            try {
                results = searchPlaces(query.trim())
            } catch (error: CancellationException) {
                throw error
            } catch (_: IOException) {
                failed = true
            } catch (_: RuntimeException) {
                failed = true
            } finally {
                busy = false
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.search_place)) },
        text = {
            Column {
                OutlinedTextField(value = query, onValueChange = { query = it.take(150); results = null; failed = false },
                    enabled = !busy, singleLine = true, label = { Text(stringResource(R.string.place_query)) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { submit() }))
                when {
                    busy -> Text(stringResource(R.string.place_search_loading), Modifier.padding(top = 12.dp))
                    failed -> Text(stringResource(R.string.place_search_error), Modifier.padding(top = 12.dp))
                    results?.isEmpty() == true -> Text(stringResource(R.string.place_search_empty), Modifier.padding(top = 12.dp))
                }
                LazyColumn(Modifier.heightIn(max = 260.dp)) {
                    items(results.orEmpty()) { place ->
                        Text(place.label, Modifier.fillMaxWidth().clickable { onSelect(place) }.padding(vertical = 12.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { submit() }, enabled = !busy && query.trim().length >= 2) {
            Text(stringResource(R.string.place_search_submit))
        } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.dismiss)) } },
    )
}
