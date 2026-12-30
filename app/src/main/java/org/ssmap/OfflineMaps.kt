package org.ssmap

import android.content.Context
import androidx.annotation.StringRes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.maplibre.android.MapLibre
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
    val areas: List<OfflineArea> = emptyList(),
    val active: OfflineArea? = null,
    val ready: OfflineArea? = null,
    val progress: Int? = null,
    @param:StringRes @get:StringRes val message: Int? = null,
) {
    val downloading get() = active != null
}

internal class OfflineMaps(private val context: Context) {
    val thumbnails = OfflineThumbnails(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var cancelDownload: (() -> Unit)? = null
    private val regions = mutableMapOf<Long, OfflineRegion>()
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
                            if (status?.isReady() == true) {
                                val bounds = region.definition.bounds ?: return
                                val area = OfflineArea(bounds, context.localized().getString(R.string.offline_map_name, region.id),
                                    region.id, status.completedResourceSize).restore(region.metadata)
                                add(region, area)
                            } else if (status != null) delete(region)
                            else warn(R.string.offline_map_error)
                        }

                        override fun onError(error: String?) = warn(R.string.offline_map_error)
                    })
                }
            }

            override fun onError(error: String) = warn(R.string.offline_map_error)
        })
    }

    fun cancel() {
        cancelDownload?.invoke()
    }

    fun download(area: OfflineArea) {
        if (state.value.downloading) return
        if (area.bounds.coveredBy(state.value.areas.map { it.bounds })) return warn(R.string.area_duplicate)
        if (!area.fits) return warn(R.string.offline_map_zoom_in)
        val draft = area.copy(date = System.currentTimeMillis())
        mutableState.update { it.copy(active = draft, ready = null, progress = null, message = null) }
        val definition = OfflineTilePyramidRegionDefinition(
            MAP_STYLE_URL, area.bounds, 0.0, MAX_ZOOM.toDouble(), context.resources.displayMetrics.density,
        )
        cancelDownload = { finish(null) }
        manager.createOfflineRegion(definition, draft.metadata(), object : OfflineManager.CreateOfflineRegionCallback {
            override fun onCreate(offlineRegion: OfflineRegion) {
                if (state.value.active !== draft) return delete(offlineRegion)
                val created = draft.copy(id = offlineRegion.id)
                mutableState.update { it.copy(active = created) }
                start(offlineRegion, created, refreshing = false)
            }

            override fun onError(error: String) {
                if (state.value.active === draft) finish(R.string.offline_map_error)
            }
        })
    }

    fun refresh(area: OfflineArea) {
        if (state.value.downloading) return
        val region = regions[area.id] ?: return
        val pending = area.copy()
        mutableState.update { it.copy(active = pending, ready = null, progress = null, message = null) }
        cancelDownload = { finish(null) }
        region.invalidate(object : OfflineRegion.OfflineRegionInvalidateCallback {
            override fun onInvalidate() {
                if (state.value.active === pending) start(region, area, refreshing = true)
            }
            override fun onError(error: String) {
                if (state.value.active === pending) finish(R.string.offline_map_error)
            }
        })
    }

    fun rename(area: OfflineArea, name: String) {
        if (name.isBlank()) return
        val region = regions[area.id] ?: return
        val renamed = area.copy(name = name.trim())
        region.updateMetadata(renamed.metadata(), object : OfflineRegion.OfflineRegionUpdateMetadataCallback {
            override fun onUpdate(metadata: ByteArray) {
                mutableState.update { state ->
                    state.copy(areas = state.areas.map { if (it.id == area.id) it.copy(name = renamed.name) else it },
                        ready = state.ready?.takeUnless { it.id == area.id })
                }
            }
            override fun onError(error: String) = warn(R.string.offline_map_error)
        })
    }

    fun remove(area: OfflineArea) {
        regions[area.id]?.let(::delete)
    }

    fun dismiss() = mutableState.update { it.copy(message = null, ready = null) }

    private fun delete(region: OfflineRegion) {
        region.delete(object : OfflineRegion.OfflineRegionDeleteCallback {
            override fun onDelete() {
                regions.remove(region.id)
                scope.launch { thumbnails.delete(region.id) }
                mutableState.update { state ->
                    state.copy(areas = state.areas.filterNot { it.id == region.id },
                        ready = state.ready?.takeUnless { it.id == region.id })
                }
            }

            override fun onError(error: String) = warn(R.string.offline_map_error)
        })
    }

    private fun start(region: OfflineRegion, area: OfflineArea, refreshing: Boolean) {
        val budget = DownloadBudget()
        OfflineMapNetwork.download = budget
        fun stop() {
            region.setDownloadState(OfflineRegion.STATE_INACTIVE)
            region.setObserver(null)
            OfflineMapNetwork.download = null
        }
        cancelDownload = {
            stop()
            if (!refreshing) delete(region)
            finish(null)
        }
        region.setObserver(object : OfflineRegion.OfflineRegionObserver {
            private fun fail(@StringRes message: Int) {
                if (OfflineMapNetwork.download !== budget) return
                stop()
                if (!refreshing) delete(region)
                finish(message)
            }

            override fun onStatusChanged(status: OfflineRegionStatus) {
                if (OfflineMapNetwork.download !== budget) return
                if (status.isReady()) {
                    stop()
                    val saved = area.copy(bytes = status.completedResourceSize)
                    add(region, saved)
                    scope.launch {
                        if (refreshing) thumbnails.delete(saved.id)
                        thumbnails.load(saved)
                    }
                    finish(null, saved)
                } else {
                    val progress = if (status.isRequiredResourceCountPrecise && status.requiredResourceCount > 0) {
                        (status.completedResourceCount * 100 / status.requiredResourceCount).toInt().coerceIn(0, 99)
                    } else null
                    mutableState.update { it.copy(progress = progress, active = area.copy(bytes = status.completedResourceSize)) }
                }
            }

            override fun onError(error: OfflineRegionError) =
                fail(if (budget.exceeded) R.string.offline_map_zoom_in else R.string.offline_map_error)

            override fun mapboxTileCountLimitExceeded(limit: Long) = fail(R.string.offline_map_zoom_in)
        })
        region.setDownloadState(OfflineRegion.STATE_ACTIVE)
    }

    private fun add(region: OfflineRegion, area: OfflineArea) {
        regions[region.id] = region
        mutableState.update { state ->
            state.copy(areas = (listOf(area) + state.areas).distinctBy { it.id }.sortedByDescending { it.id })
        }
    }

    private fun finish(@StringRes message: Int?, ready: OfflineArea? = null) {
        cancelDownload = null
        mutableState.update { it.copy(active = null, ready = ready, progress = null, message = message) }
    }

    private fun warn(@StringRes message: Int) {
        mutableState.update { it.copy(message = message) }
    }
}

private const val MAX_ZOOM = 15

private fun OfflineRegionStatus.isReady() = isRequiredResourceCountPrecise && requiredResourceCount > 0 && isComplete

internal fun fitsDownload(south: Double, north: Double, west: Double, east: Double): Boolean {
    if (south >= north || west >= east || west < -180 || east > 180 || south < -85.051129 || north > 85.051129) return false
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
