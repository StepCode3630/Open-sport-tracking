package org.ssmap

import android.annotation.SuppressLint
import android.os.Bundle
import android.os.SystemClock
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.maplibre.geojson.MultiLineString
import kotlin.math.roundToLong

class ReplayActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val workoutId = intent.getLongExtra(WORKOUT_ID, -1)
        setContent {
            val state by produceState<ReplayLoad>(ReplayLoad.Loading, workoutId) {
                value = try {
                    val dao = (application as TrackingApp).database.workouts()
                    val workout = dao.finishedWorkout(workoutId)
                    val points = dao.finishedTrackPoints(workoutId)
                    withContext(Dispatchers.Default) {
                        val replay = WorkoutReplay(points, imported = workout?.imported == true,
                            constantSpeed = workout?.usesConstantSpeedReplay == true)
                        if (replay.track.segments.isEmpty()) {
                            ReplayLoad.Unavailable
                        } else {
                            ReplayLoad.Ready(replay, MultiLineString.fromLngLats(replay.track.segments).toJson().encodeToByteArray())
                        }
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (_: RuntimeException) {
                    ReplayLoad.Unavailable
                }
            }
            TrackingTheme {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing).verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = ::finish) { Text(stringResource(R.string.replay_back)) }
                        when (val loaded = state) {
                            ReplayLoad.Loading -> Text(stringResource(R.string.replay_loading))
                            ReplayLoad.Unavailable -> Text(stringResource(R.string.replay_not_enough_points))
                            is ReplayLoad.Ready -> ReplayPlayer(loaded)
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun ReplayPlayer(loaded: ReplayLoad.Ready) {
        val replay = loaded.replay
        var time by rememberSaveable { mutableLongStateOf(0L) }
        var playing by rememberSaveable { mutableStateOf(false) }
        var webView by remember { mutableStateOf<WebView?>(null) }
        var pageLoaded by remember { mutableStateOf(false) }
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        val frame = replay.at(time)
        val duration = replay.durationMillis.coerceAtLeast(1L)
        val showElevation = !replay.constantSpeed || replay.at(duration).elevationGainMeters != null

        LaunchedEffect(playing, lifecycle, replay) {
            if (playing) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                val rate = (duration / 45_000.0).coerceAtLeast(1.0)
                var last = SystemClock.elapsedRealtime()
                while (time < duration) {
                    delay(45)
                    val now = SystemClock.elapsedRealtime()
                    time = (time + ((now - last) * rate).roundToLong()).coerceAtMost(duration)
                    last = now
                }
                playing = false
            }
        }
        LaunchedEffect(pageLoaded, frame.latitude, frame.longitude, webView) {
            if (pageLoaded) webView?.evaluateJavascript(
                "window.updateReplayPosition?.(${frame.longitude},${frame.latitude})", null,
            )
        }

        Text(stringResource(if (replay.constantSpeed) R.string.flyover_title else R.string.replay_title),
            style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(if (replay.constantSpeed) R.string.replay_speed_constant else R.string.replay_speed_recorded),
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        AndroidView(
            factory = { createReplayView(loaded.route) { pageLoaded = true }.also { webView = it } },
            modifier = Modifier.fillMaxWidth().height(380.dp),
            onRelease = { it.destroy() },
            update = {},
        )
        Slider(value = time.toFloat() / duration, onValueChange = { time = (it * duration).roundToLong() },
            modifier = Modifier.fillMaxWidth())
        if (!replay.constantSpeed) {
            Text(stringResource(R.string.replay_time, duration(time), duration(replay.durationMillis)),
                style = MaterialTheme.typography.bodyMedium)
        }
        if (LocalDensity.current.fontScale < 1.4f) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Metric(R.string.distance, distance(frame.distanceMeters), Modifier.weight(1f))
                if (!replay.constantSpeed) Metric(R.string.current_speed, speed(frame.speedMetersPerSecond), Modifier.weight(1f))
                if (showElevation) Metric(R.string.replay_elevation_gain, elevation(frame), Modifier.weight(1f))
            }
        } else {
            Metric(R.string.distance, distance(frame.distanceMeters))
            if (!replay.constantSpeed) Metric(R.string.current_speed, speed(frame.speedMetersPerSecond))
            if (showElevation) Metric(R.string.replay_elevation_gain, elevation(frame))
        }
        Button(onClick = {
            if (!playing && time >= duration) time = 0
            playing = !playing
        }, enabled = pageLoaded, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(when {
                playing -> R.string.replay_pause
                time >= duration -> R.string.replay_restart
                else -> R.string.replay_play
            }))
        }
    }

    @Composable
    private fun elevation(frame: ReplayFrame): String = frame.elevationGainMeters?.let {
        stringResource(R.string.replay_elevation_value, it.roundToLong())
    } ?: stringResource(R.string.no_speed)

    @SuppressLint("SetJavaScriptEnabled")
    private fun createReplayView(route: ByteArray, onLoaded: () -> Unit) = WebView(this).apply {
        settings.javaScriptEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true

            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                val url = request.url
                if (url.scheme == "https" && request.method == "GET") {
                    if (!request.isForMainFrame && url.host in MAP_HOSTS) return null
                    if (url.host == "appassets.androidplatform.net") {
                        val path = url.path?.removePrefix("/replay/")
                        if (path == "route.json") return WebResourceResponse("application/json", "UTF-8", route.inputStream())
                        val type = REPLAY_ASSETS[path]
                        if (type != null) return WebResourceResponse(type, "UTF-8", assets.open("replay/$path"))
                    }
                }
                return WebResourceResponse("text/plain", "UTF-8", 403, "Forbidden", emptyMap(), "".byteInputStream())
            }

            override fun onPageFinished(view: WebView, url: String) {
                if (url == REPLAY_URL) onLoaded()
            }
        }
        loadUrl(REPLAY_URL)
    }

    companion object {
        internal const val WORKOUT_ID = "workoutId"
        private const val REPLAY_URL = "https://appassets.androidplatform.net/replay/index.html"
        private val MAP_HOSTS = setOf("tiles.openfreemap.org", "tiles.mapterhorn.com")
        private val REPLAY_ASSETS = mapOf(
            "index.html" to "text/html", "replay.css" to "text/css", "replay.js" to "text/javascript",
            "vendor/maplibre-gl.css" to "text/css", "vendor/maplibre-gl.js" to "text/javascript",
        )
    }
}

private sealed interface ReplayLoad {
    data object Loading : ReplayLoad
    data object Unavailable : ReplayLoad
    data class Ready(val replay: WorkoutReplay, val route: ByteArray) : ReplayLoad
}
