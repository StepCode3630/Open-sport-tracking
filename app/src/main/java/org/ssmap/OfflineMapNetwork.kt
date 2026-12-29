package org.ssmap

import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import okio.Buffer
import okio.ForwardingSource
import okio.buffer
import org.maplibre.android.module.http.HttpRequestUtil
import java.io.IOException

internal const val MAP_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"

internal object OfflineMapNetwork {
    @Volatile
    var download: DownloadBudget? = null

    fun configure() {
        HttpRequestUtil.setOkHttpClient(
            OkHttpClient.Builder().connectionSpecs(listOf(okhttp3.ConnectionSpec.MODERN_TLS))
                .dispatcher(Dispatcher().apply {
                    maxRequests = 4
                    maxRequestsPerHost = 4
                })
                .addNetworkInterceptor { chain ->
                    val request = chain.request().newBuilder().header("User-Agent", "OpenSportTracking (org.ssmap)").build()
                    val budget = download
                    if (request.url.encodedPath.endsWith(".pbf") && request.url.pathSegments.firstOrNull() == "planet") {
                        budget?.takeTile()
                    }
                    val response = chain.proceed(request)
                    val body = response.body
                    if (budget == null || body == null) response else response.newBuilder().body(
                        object : ResponseBody() {
                            private val counted = object : ForwardingSource(body.source()) {
                                override fun read(sink: Buffer, byteCount: Long): Long {
                                    val bytes = super.read(sink, byteCount)
                                    if (bytes > 0) budget.takeBytes(bytes)
                                    return bytes
                                }
                            }.buffer()

                            override fun source() = counted
                            override fun contentLength() = body.contentLength()
                            override fun contentType() = body.contentType()
                        },
                    ).build()
                }.build(),
        )
    }
}

internal class DownloadBudget {
    private var tiles = 0
    private var bytes = 0L

    @Volatile
    var exceeded = false
        private set

    @Synchronized
    fun takeTile() {
        checkLimit(++tiles <= 3_000)
    }

    @Synchronized
    fun takeBytes(count: Long) {
        bytes += count
        // Leave headroom for response headers and reads already in flight.
        checkLimit(bytes <= 45_000_000)
    }

    private fun checkLimit(inBudget: Boolean) {
        if (inBudget && !exceeded) return
        exceeded = true
        throw IOException("Offline map download limit reached")
    }
}
