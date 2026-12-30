package org.ssmap

import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.maplibre.geojson.LineString
import org.maplibre.geojson.MultiLineString
import org.maplibre.geojson.Point

enum class ItineraryProfile(@get:StringRes val label: Int, internal val serverPath: String? = null) {
    BIKE(R.string.sport_cycling, "routed-bike"),
    WALK(R.string.itinerary_walk, "routed-foot"),
    GPX(R.string.gpx_route),
}

@Entity
data class SavedItinerary(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val departure: String,
    val arrival: String,
    val profile: ItineraryProfile,
    val distanceMeters: Double,
    val geometry: String,
    @ColumnInfo(defaultValue = "''") val name: String = "",
    @ColumnInfo(defaultValue = "''") val description: String = "",
    @ColumnInfo(defaultValue = "0") val favorite: Boolean = false,
)

internal data class ItinerarySummary(
    override val id: Long,
    val departure: String,
    val arrival: String,
    val profile: ItineraryProfile,
    override val distanceMeters: Double,
    override val name: String,
    override val description: String,
    override val favorite: Boolean,
) : LibraryItem

internal fun SavedItinerary.routeSegments(): List<List<Point>> =
    if (profile == ItineraryProfile.GPX) MultiLineString.fromJson(geometry).coordinates()
    else listOf(LineString.fromJson(geometry).coordinates())

@Dao
internal interface ItineraryDao {
    @Query("SELECT id, departure, arrival, profile, distanceMeters, name, description, favorite FROM SavedItinerary ORDER BY id DESC")
    fun observeList(): Flow<List<ItinerarySummary>>

    @Query("SELECT id, substr(geometry, 1, 512) AS prefix FROM SavedItinerary")
    suspend fun routePrefixes(): List<RoutePrefix>

    @Query("SELECT id FROM SavedItinerary ORDER BY id")
    suspend fun savedIds(): List<Long>

    @Query("SELECT EXISTS(SELECT 1 FROM SavedItinerary WHERE geometry = :geometry AND profile = :profile " +
        "AND departure = :departure AND arrival = :arrival AND distanceMeters = :distance " +
        "AND name = :name AND description = :description AND favorite = :favorite)")
    suspend fun contains(geometry: String, profile: ItineraryProfile, departure: String, arrival: String,
                         distance: Double, name: String, description: String, favorite: Boolean): Boolean

    @Query("SELECT * FROM SavedItinerary WHERE id = :id")
    suspend fun find(id: Long): SavedItinerary?

    @Query("UPDATE SavedItinerary SET name = :name, description = :description WHERE id = :id")
    suspend fun editDetails(id: Long, name: String, description: String): Int

    @Query("UPDATE SavedItinerary SET favorite = NOT favorite WHERE id = :id")
    suspend fun toggleFavorite(id: Long): Int

    @Insert
    suspend fun insert(itinerary: SavedItinerary): Long
}

internal class NoItineraryException : IOException()

internal data class ItineraryPath(val distanceMeters: Double, val line: LineString)

internal fun parseItinerary(json: String): ItineraryPath {
    try {
        val response = JsonParser.parseString(json).asJsonObject
        when (response.get("code")?.asString) {
            "NoRoute", "NoSegment" -> throw NoItineraryException()
            "Ok" -> Unit
            else -> throw IOException("Unexpected routing response")
        }
        val route = response.getAsJsonArray("routes")?.firstOrNull()?.asJsonObject
            ?: throw IOException("Missing route")
        val distance = route.get("distance")?.asDouble ?: throw IOException("Missing route distance")
        val geometry = route.getAsJsonObject("geometry") ?: throw IOException("Missing route geometry")
        if (geometry.get("type")?.asString != "LineString") throw IOException("Unexpected geometry type")
        val coordinates = geometry.getAsJsonArray("coordinates") ?: throw IOException("Missing coordinates")
        if (!distance.isFinite() || distance <= 0 || coordinates.size() < 2) throw IOException("Invalid route")
        val points = coordinates.map { coordinate ->
            val pair = coordinate.asJsonArray
            if (pair.size() < 2) throw IOException("Invalid coordinate")
            val longitude = pair[0].asDouble
            val latitude = pair[1].asDouble
            if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) throw IOException("Invalid coordinate")
            Point.fromLngLat(longitude, latitude)
        }
        return ItineraryPath(distance, LineString.fromLngLats(points))
    } catch (error: JsonParseException) {
        throw IOException("Invalid routing response", error)
    } catch (error: IllegalArgumentException) {
        throw IOException("Invalid routing response", error)
    } catch (error: IllegalStateException) {
        throw IOException("Invalid routing response", error)
    }
}

internal fun itineraryUrl(profile: ItineraryProfile, departure: Point, arrival: Point) =
    "https://routing.openstreetmap.de/".toHttpUrl().newBuilder()
        .addPathSegments("${requireNotNull(profile.serverPath)}/route/v1/driving")
        .addPathSegment("${departure.longitude()},${departure.latitude()};${arrival.longitude()},${arrival.latitude()}")
        .addQueryParameter("geometries", "geojson")
        .addQueryParameter("overview", "full")
        .addQueryParameter("generate_hints", "false")
        .build()

private const val MAX_RESPONSE_BYTES = 1024L * 1024

internal object OnlineItineraries {
    private val client = OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false).build()
    private val requests = Mutex()
    private var nextRequestAt = 0L

    suspend fun calculate(profile: ItineraryProfile, departure: Point, arrival: Point): ItineraryPath =
        requests.withLock {
            delay((nextRequestAt - SystemClock.elapsedRealtime()).coerceAtLeast(0))
            withContext(Dispatchers.IO) {
                nextRequestAt = SystemClock.elapsedRealtime() + 1_000
                val request = Request.Builder().url(itineraryUrl(profile, departure, arrival))
                    .header("User-Agent", "OpenSportTracking (io.github.stepcode3630.opensporttracking)").build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful && response.code != 400) throw IOException("Routing request failed")
                    val body = response.peekBody(MAX_RESPONSE_BYTES + 1)
                    if (body.contentLength() > MAX_RESPONSE_BYTES) throw IOException("Routing response too large")
                    parseItinerary(body.string())
                }
            }
        }
}
