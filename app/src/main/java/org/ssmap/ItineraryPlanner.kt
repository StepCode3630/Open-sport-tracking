package org.ssmap

import android.location.Location
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.gson.JsonParseException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.maplibre.geojson.Point
import java.io.IOException

internal enum class ItineraryEnd { DEPARTURE, ARRIVAL }
internal enum class EndpointPicker { SEARCH, MAP }

internal data class ItineraryDraft(
    // A null endpoint represents the current GPS position.
    val departure: MapPlace?,
    val arrival: MapPlace?,
    val profile: ItineraryProfile = ItineraryProfile.BIKE,
) {
    fun place(end: ItineraryEnd) = if (end == ItineraryEnd.DEPARTURE) departure else arrival

    fun withPlace(end: ItineraryEnd, place: MapPlace?) =
        if (end == ItineraryEnd.DEPARTURE) copy(departure = place) else copy(arrival = place)
}

internal class ItineraryPlanner(
    private val dao: ItineraryDao,
    private val scope: CoroutineScope,
    private val gpsLabel: String,
    private val onUseGps: () -> Unit,
    private val onFollow: () -> Unit,
    private val onStopFollow: () -> Unit,
    private val onMapChanged: () -> Unit,
    private val onFrame: () -> Unit,
) {
    var selected by mutableStateOf<MapPlace?>(null)
        private set
    var draft by mutableStateOf<ItineraryDraft?>(null)
        private set
    var preview by mutableStateOf<SavedItinerary?>(null)
        private set
    var picker by mutableStateOf<Pair<ItineraryEnd, EndpointPicker>?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var saving by mutableStateOf(false)
        private set
    var following by mutableStateOf(false)
        private set
    var message by mutableStateOf<Int?>(null)
        private set
    var position by mutableStateOf<Point?>(null)
    var segments = emptyList<List<Point>>()
        private set
    var gpx by mutableStateOf<PreparedGpx?>(null)
        private set
    var originalGpx by mutableStateOf<PreparedGpx?>(null)
        private set
    private var originalPreview: SavedItinerary? = null
    private var request: Job? = null

    val isOpen get() = selected != null || draft != null || preview != null || loading || message != null
    val departurePin get() = draft?.departure?.point ?: segments.firstOrNull()?.firstOrNull()
    val arrivalPin get() = draft?.arrival?.point ?: segments.lastOrNull()?.lastOrNull() ?: selected?.takeIf { draft == null }?.point

    fun select(place: MapPlace) {
        val endpoint = picker?.first
        if (endpoint == null) {
            close()
            selected = place
            onMapChanged()
        } else {
            changeEndpoint(endpoint, place)
        }
    }

    fun start() {
        val place = selected ?: return
        draft = ItineraryDraft(departure = null, arrival = place)
        if (position == null) onUseGps()
    }

    fun pick(end: ItineraryEnd, method: EndpointPicker) {
        picker = end to method
    }

    fun cancelPicking() {
        picker = null
    }

    fun changeEndpoint(end: ItineraryEnd, place: MapPlace?) {
        val current = draft ?: return
        val otherEnd = if (end == ItineraryEnd.DEPARTURE) ItineraryEnd.ARRIVAL else ItineraryEnd.DEPARTURE
        if (place == null && current.place(otherEnd) == null) {
            // Preserve the fixed point when switching which end uses GPS.
            replaceDraft(current.withPlace(otherEnd, current.place(end)).withPlace(end, null))
        } else {
            replaceDraft(current.withPlace(end, place))
        }
        if (place == null && position == null) onUseGps()
    }

    fun swap() {
        val current = draft ?: return
        val recalculate = preview != null || loading
        replaceDraft(current.copy(departure = current.arrival, arrival = current.departure))
        if (recalculate) calculate()
    }

    fun edit() {
        draft?.let(::replaceDraft)
    }

    fun selectProfile(profile: ItineraryProfile) {
        val current = draft ?: return
        if (profile != current.profile) replaceDraft(current.copy(profile = profile))
    }

    private fun replaceDraft(value: ItineraryDraft) {
        request?.cancel()
        loading = false
        message = null
        preview = null
        segments = emptyList()
        picker = null
        stopFollowing()
        draft = value
        onMapChanged()
    }

    fun distanceToPlace(): Double? {
        val current = draft
        val from = current?.departure?.point ?: position
        val to = if (current == null) selected?.point else current.arrival?.point ?: position
        if (from == null || to == null) return null
        val result = FloatArray(1)
        Location.distanceBetween(from.latitude(), from.longitude(), to.latitude(), to.longitude(), result)
        return result[0].toDouble()
    }

    fun calculate() {
        val current = draft ?: return
        if (loading || saving) return
        val from = current.departure?.point ?: position
        val to = current.arrival?.point ?: position
        if (from == null || to == null) {
            message = R.string.itinerary_gps_needed
            onUseGps()
            return
        }
        if (from == to) {
            message = R.string.itinerary_same_point
            return
        }
        loading = true
        message = null
        request = scope.launch {
            try {
                val path = OnlineItineraries.calculate(current.profile, from, to)
                preview = SavedItinerary(
                    departure = current.departure?.label ?: gpsLabel,
                    arrival = current.arrival?.label ?: gpsLabel,
                    profile = current.profile,
                    distanceMeters = path.distanceMeters,
                    geometry = path.line.toJson(),
                )
                segments = listOf(path.line.coordinates())
                onMapChanged()
                onFrame()
            } catch (_: NoItineraryException) {
                message = R.string.itinerary_no_path
            } catch (_: IOException) {
                message = R.string.itinerary_network_error
            } finally {
                if (currentCoroutineContext().isActive) loading = false
            }
        }
    }

    fun save(onSaved: ((Long) -> Unit)? = null) {
        val route = preview?.takeIf { it.id == 0L } ?: return
        if (saving) return
        saving = true
        message = null
        scope.launch {
            try {
                val id = dao.insert(route)
                if (preview === route) {
                    preview = route.copy(id = id)
                    onSaved?.invoke(id)
                }
            } catch (_: android.database.SQLException) {
                if (preview === route) message = R.string.itinerary_save_error
            } finally {
                saving = false
            }
        }
    }

    fun open(id: Long) {
        close()
        loading = true
        request = scope.launch {
            try {
                val route = dao.find(id) ?: throw IOException("Missing saved itinerary")
                if (route.profile == ItineraryProfile.GPX) {
                    showGpx(withContext(Dispatchers.Default) { PreparedGpx.fromSaved(route) })
                    return@launch
                }
                segments = route.routeSegments()
                preview = route
                onMapChanged()
                onFrame()
            } catch (_: IOException) {
                message = R.string.itinerary_open_error
            } catch (_: android.database.SQLException) {
                message = R.string.itinerary_open_error
            } catch (_: JsonParseException) {
                message = R.string.itinerary_open_error
            } finally {
                if (currentCoroutineContext().isActive) loading = false
            }
        }
    }

    fun openGpx(route: PreparedGpx) {
        close()
        showGpx(route)
    }

    fun gpxRestorer(): () -> Unit {
        val shown = checkNotNull(gpx)
        val saved = preview
        val original = originalGpx
        val savedOriginal = originalPreview
        return {
            openGpx(shown)
            preview = saved
            originalGpx = original
            originalPreview = savedOriginal
        }
    }

    fun reverseGpx() {
        val current = gpx ?: return
        if (loading || saving) return
        loading = true
        request = scope.launch {
            try {
                val original = originalGpx
                val next = original ?: withContext(Dispatchers.Default) { current.reversed() }
                val restored = originalPreview
                originalGpx = if (original == null) current else null
                originalPreview = if (original == null) preview else null
                gpx = next
                preview = restored ?: next.itinerary
                segments = next.segments
                message = null
                onMapChanged()
            } finally {
                if (currentCoroutineContext().isActive) loading = false
            }
        }
    }

    private fun showGpx(route: PreparedGpx) {
        gpx = route
        segments = route.segments
        preview = route.itinerary
        onMapChanged()
        onFrame()
    }

    fun suspendFollow() {
        following = false
    }

    fun stopFollowing() {
        if (following) onStopFollow()
    }

    fun follow() {
        if (preview == null) return
        following = true
        onFollow()
    }

    fun close() {
        request?.cancel()
        selected = null
        draft = null
        preview = null
        picker = null
        segments = emptyList()
        gpx = null
        originalGpx = null
        originalPreview = null
        stopFollowing()
        loading = false
        message = null
        onMapChanged()
    }
}
