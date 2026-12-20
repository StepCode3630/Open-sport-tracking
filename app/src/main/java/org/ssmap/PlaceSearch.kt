package org.ssmap

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point
import java.io.IOException
import java.util.concurrent.TimeUnit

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
    var results by remember { mutableStateOf<List<MapPlace>?>(null) }
    var submitted by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    val canSubmit = submitted == null && query.trim().length >= 2

    fun close() {
        keyboard?.hide()
        expanded = false
        query = ""
        submitted = null
        results = null
        failed = false
        onDismiss()
    }

    LaunchedEffect(openForEndpoint) {
        if (openForEndpoint) expanded = true
    }

    fun submit() {
        if (!canSubmit) return
        keyboard?.hide()
        results = null
        failed = false
        submitted = query.trim()
    }

    LaunchedEffect(submitted) {
        val term = submitted ?: return@LaunchedEffect
        try {
            results = searchPlaces(term)
        } catch (error: CancellationException) {
            throw error
        } catch (_: IOException) {
            failed = true
        } catch (_: RuntimeException) {
            failed = true
        }
        submitted = null
    }
    BackHandler(enabled = expanded) { close() }

    Column(verticalArrangement = Arrangement.spacedBy(Spacing.gap)) {
        Row(Modifier.fillMaxWidth().onSizeChanged { onToolbarHeight(it.height) },
            horizontalArrangement = Arrangement.spacedBy(Spacing.gap), verticalAlignment = Alignment.CenterVertically) {
            BoxWithConstraints(Modifier.weight(1f)) {
                val fieldWidth = maxWidth
                val width by animateDpAsState(if (expanded) fieldWidth else 48.dp, label = "place search width")
                Box(Modifier.width(width).then(if (expanded) Modifier.clipToBounds() else Modifier)) {
                    if (expanded) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it.take(150); results = null; failed = false },
                            modifier = Modifier.wrapContentWidth(Alignment.Start, unbounded = true)
                                .requiredWidth(fieldWidth).focusRequester(focus),
                            readOnly = submitted != null,
                            singleLine = true,
                            placeholder = { Text(stringResource(R.string.place_query)) },
                            shape = CircleShape,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                            ),
                            leadingIcon = {
                                MapIconButton(R.drawable.ic_map_search, R.string.place_search_submit, ::submit, enabled = canSubmit)
                            },
                            trailingIcon = {
                                MapIconButton(R.drawable.ic_arrow_back, R.string.dismiss, ::close)
                            },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { submit() }),
                        )
                        LaunchedEffect(Unit) {
                            focus.requestFocus()
                            keyboard?.show()
                        }
                    } else {
                        MapIconButton(R.drawable.ic_map_search, R.string.search_place, { expanded = true }, floating = true)
                    }
                }
            }
            tools()
        }
        val status = when {
            submitted != null -> R.string.place_search_loading
            failed -> R.string.place_search_error
            results?.isEmpty() == true -> R.string.place_search_empty
            else -> null
        }
        if (expanded && (status != null || !results.isNullOrEmpty())) {
            Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, shadowElevation = 2.dp) {
                if (status != null) {
                    Text(stringResource(status), Modifier.padding(Spacing.page).semantics { liveRegion = LiveRegionMode.Polite })
                } else {
                    LazyColumn(Modifier.heightIn(max = 260.dp)) {
                        items(results.orEmpty()) { place ->
                            Text(place.label, Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable {
                                onSelect(place)
                                close()
                            }.padding(horizontal = 16.dp, vertical = 12.dp))
                        }
                    }
                }
            }
        }
    }
}

@ComponentPreview
@Composable
private fun PlaceSearchPreview() = DesignPreview {
    PlaceSearchBar({}, {}) { MapIconButton(R.drawable.ic_map_tools, R.string.map_tools, {}) }
}
