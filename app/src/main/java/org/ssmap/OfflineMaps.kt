package org.ssmap

import android.content.Context
import androidx.annotation.StringRes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.maplibre.android.MapLibre
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.offline.OfflineRegionError
import org.maplibre.android.offline.OfflineRegionStatus
import org.maplibre.android.offline.OfflineTilePyramidRegionDefinition
import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.floor
import kotlin.math.tan

internal data class OfflineMapsState(
    val regions: List<OfflineRegion> = emptyList(),
    val downloading: Boolean = false,
    val progress: Int? = null,
    @param:StringRes @get:StringRes val message: Int? = null,
)

internal class OfflineMaps(context: Context) {
    private val manager: OfflineManager
    private val mutableState = MutableStateFlow(OfflineMapsState())
    val state = mutableState.asStateFlow()

    init {
        MapLibre.getInstance(context)
        OfflineMapNetwork.configure()
        manager = OfflineManager.getInstance(context)
        manager.listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
            override fun onList(offlineRegions: Array<OfflineRegion>?) {
                offlineRegions.orEmpty().forEach { region ->
                    region.getStatus(object : OfflineRegion.OfflineRegionStatusCallback {
                        override fun onStatus(status: OfflineRegionStatus?) {
                            if (status?.isReady() == true) add(region)
                            else if (status != null) delete(region)
                            else warn(R.string.offline_map_error)
                        }

                        override fun onError(error: String?) = warn(R.string.offline_map_error)
                    })
                }
            }

            override fun onError(error: String) = warn(R.string.offline_map_error)
        })
    }

    fun download(bounds: LatLngBounds, pixelRatio: Float) {
        if (state.value.downloading) return
        if (!fitsDownload(bounds.latitudeSouth, bounds.latitudeNorth, bounds.longitudeWest, bounds.longitudeEast)) {
            warn(R.string.offline_map_zoom_in)
            return
        }
        mutableState.update { it.copy(downloading = true, progress = null, message = null) }
        val definition = OfflineTilePyramidRegionDefinition(
            MAP_STYLE_URL, bounds, 0.0, MAX_ZOOM.toDouble(), pixelRatio,
        )
        manager.createOfflineRegion(definition, ByteArray(0), object : OfflineManager.CreateOfflineRegionCallback {
            override fun onCreate(offlineRegion: OfflineRegion) = start(offlineRegion)

            override fun onError(error: String) = finish(R.string.offline_map_error)
        })
    }

    fun delete(region: OfflineRegion) {
        region.delete(object : OfflineRegion.OfflineRegionDeleteCallback {
            override fun onDelete() {
                mutableState.update { state -> state.copy(regions = state.regions.filterNot { it.id == region.id }) }
            }

            override fun onError(error: String) = warn(R.string.offline_map_error)
        })
    }

    private fun start(region: OfflineRegion) {
        val budget = DownloadBudget()
        OfflineMapNetwork.download = budget
        region.setObserver(object : OfflineRegion.OfflineRegionObserver {
            private fun stop() {
                region.setDownloadState(OfflineRegion.STATE_INACTIVE)
                region.setObserver(null)
                OfflineMapNetwork.download = null
            }

            private fun fail(@StringRes message: Int) {
                stop()
                delete(region)
                finish(message)
            }

            override fun onStatusChanged(status: OfflineRegionStatus) {
                if (status.isReady()) {
                    stop()
                    add(region)
                    finish(R.string.offline_map_ready)
                } else if (status.requiredResourceCount > 0 && status.isRequiredResourceCountPrecise) {
                    val progress = (status.completedResourceCount * 100 / status.requiredResourceCount).toInt()
                    mutableState.update { it.copy(progress = progress.coerceIn(0, 99)) }
                }
            }

            override fun onError(error: OfflineRegionError) =
                fail(if (budget.exceeded) R.string.offline_map_zoom_in else R.string.offline_map_error)

            override fun mapboxTileCountLimitExceeded(limit: Long) = fail(R.string.offline_map_zoom_in)
        })
        region.setDownloadState(OfflineRegion.STATE_ACTIVE)
    }

    private fun add(region: OfflineRegion) {
        mutableState.update { state ->
            state.copy(regions = (state.regions + region).distinctBy { it.id }.sortedBy { it.id })
        }
    }

    private fun finish(@StringRes message: Int) {
        mutableState.update { it.copy(downloading = false, progress = null, message = message) }
    }

    private fun warn(@StringRes message: Int) {
        mutableState.update { it.copy(message = message) }
    }
}

private const val MAX_ZOOM = 15

private fun OfflineRegionStatus.isReady() = isRequiredResourceCountPrecise && requiredResourceCount > 0 && isComplete

internal fun fitsDownload(south: Double, north: Double, west: Double, east: Double): Boolean {
    if (south >= north || west >= east || west < -180 || east > 180) return false
    var tiles = 0L
    for (zoom in 0..MAX_ZOOM) {
        val side = 1 shl zoom
        fun x(longitude: Double) = floor((longitude + 180) / 360 * side).toLong().coerceIn(0, side.toLong() - 1)
        fun y(latitude: Double): Long {
            val radians = latitude.coerceIn(-85.051129, 85.051129) * PI / 180
            return floor((1 - asinh(tan(radians)) / PI) * side / 2).toLong().coerceIn(0, side.toLong() - 1)
        }
        tiles += (x(east) - x(west) + 1) * (y(south) - y(north) + 1)
        if (tiles > 3_000) return false
    }
    return true
}
