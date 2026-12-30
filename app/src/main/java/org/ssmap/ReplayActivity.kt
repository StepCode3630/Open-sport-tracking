package org.ssmap

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.os.Bundle
import android.os.SystemClock
import android.util.Xml
import android.webkit.WebMessage
import android.webkit.WebMessagePort
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import java.io.File
import java.io.IOException
import kotlin.math.roundToLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.maplibre.geojson.MultiLineString
import org.ssmap.design.components.CompassButton
import org.ssmap.design.components.MapSystemBarBackgrounds
import org.ssmap.design.components.compassPosition
import org.ssmap.design.screens.replay.PlaybackButtons
import org.ssmap.design.screens.replay.ReplayCamera
import org.ssmap.design.screens.replay.ReplayControls
import org.ssmap.design.screens.replay.ReplayMetrics
import org.ssmap.design.screens.replay.ReplayOptions
import org.ssmap.design.screens.replay.ReplayStatus
import org.ssmap.design.screens.replay.ReplayTimeline
import org.ssmap.design.screens.replay.ReplayPanelButtons
import org.ssmap.design.screens.replay.ShareButton
import org.ssmap.design.screens.video.RenderProgress
import org.xmlpull.v1.XmlPullParserException

class ReplayActivity : ComponentActivity() {
    override fun attachBaseContext(base: android.content.Context) = super.attachBaseContext(base.localized())

    private var videoJob by mutableStateOf<Job?>(null)
    private var videoProgress by mutableIntStateOf(0)
    private var remainingSeconds by mutableStateOf<Long?>(null)
    private var pendingVideo by mutableStateOf<String?>(null)
    private var sharedVideo = false
    private var previewRadius = 0
    private var saving by mutableStateOf(false)
    private var rendering by mutableStateOf<VideoTimeline?>(null)
    private var renderView by mutableStateOf<WebView?>(null)
    private val memoryDao get() = (application as TrackingApp).database.memories()
    private val createVideo = registerForActivityResult(ActivityResultContracts.CreateDocument("video/mp4")) { uri ->
        val file = pendingVideo?.let { File(cacheDir, it) } ?: return@registerForActivityResult
        saving = true
        lifecycleScope.launch {
            try {
                if (uri == null) return@launch
                withContext(Dispatchers.IO) {
                    file.inputStream().use { input ->
                        checkNotNull(contentResolver.openOutputStream(uri, "wt")).use { input.copyTo(it) }
                    }
                }
                Toast.makeText(this@ReplayActivity, R.string.video_saved, Toast.LENGTH_LONG).show()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                Toast.makeText(this@ReplayActivity, R.string.video_save_failed, Toast.LENGTH_LONG).show()
            } finally {
                saving = false
            }
        }
    }

    private fun exportVideo(workout: Workout, timeline: VideoTimeline) {
        if (videoJob != null || pendingVideo != null) return
        val video = timeline.video
        videoProgress = 0
        remainingSeconds = null
        rendering = timeline
        videoJob = lifecycleScope.launch {
            var file: File? = null
            try {
                val render = withContext(Dispatchers.IO) {
                    val directory = File(cacheDir, "replays").apply { mkdirs() }
                    val expiry = System.currentTimeMillis() - 86_400_000
                    for (folder in listOf(cacheDir, directory)) {
                        folder.listFiles()?.filter {
                            it.name.startsWith("flyover-") && it.extension == "mp4" && it.lastModified() < expiry
                        }?.forEach { it.delete() }
                    }
                    file = File.createTempFile("flyover-", ".mp4", directory)
                    val photos = timeline.selected.filter { it.memory.hasPhoto }.associate {
                        it.memory.id to (memoryDao.photo(it.memory.id) ?: throw VideoAssetUnavailable())
                    }
                    VideoRender(this@ReplayActivity, workout, timeline, photos)
                }
                val ready = CompletableDeferred<Unit>()
                val view = createReplayView(lazyOf(render.route), render) { event ->
                    if (event == "ready") ready.complete(Unit)
                }
                view.keepScreenOn = true
                renderView = view
                withTimeoutOrNull(20_000) { ready.await() } ?: throw VideoMapUnavailable()
                val output = checkNotNull(file)
                var firstFrameAt = 0L
                exportReplayVideo(view, render, output) { completed ->
                    val now = SystemClock.elapsedRealtime()
                    if (completed == 1) firstFrameAt = now
                    videoProgress = completed
                    remainingSeconds = video.remainingSeconds(completed, now - firstFrameAt)
                }
                sharedVideo = false
                previewRadius = timeline.settings.radius
                pendingVideo = output.relativeTo(cacheDir).path
                file = null
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                val message = when (error) {
                    is VideoMapUnavailable -> R.string.video_map_failed
                    is VideoAssetUnavailable -> R.string.video_asset_error
                    else -> R.string.video_failed
                }
                Toast.makeText(this@ReplayActivity, message, Toast.LENGTH_LONG).show()
            } finally {
                file?.delete()
                renderView?.keepScreenOn = false
                renderView = null
                rendering = null
                videoJob = null
            }
        }
    }

    private fun closePreview() {
        if (!sharedVideo) pendingVideo?.let { File(cacheDir, it).delete() }
        pendingVideo = null
    }

    override fun onDestroy() {
        if (isFinishing && !saving) closePreview()
        super.onDestroy()
    }

    override fun onStop() {
        videoJob?.cancel()
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("pendingVideo", pendingVideo)
        outState.putBoolean("sharedVideo", sharedVideo)
        outState.putInt("previewRadius", previewRadius)
        super.onSaveInstanceState(outState)
    }

    private val demo get() = intent.getBooleanExtra(DEMO, false)
    private val previewing get() = demo || intent.hasExtra(GPX_ID)

    private suspend fun previewGpx(): GpxWorkout = withContext(Dispatchers.IO) {
        val id = intent.getLongExtra(GPX_ID, 0L)
        val track = if (demo) {
            resources.openRawResource(R.raw.onboarding_demo).use { parseGpx(it, Xml.newPullParser()) }
        } else if (id == 0L) {
            preparedRouteFile().openRead().use { parseGpx(it, Xml.newPullParser()) }
        } else {
            val route = (application as TrackingApp).database.itineraries().find(id) ?: throw IOException()
            MultiLineString.fromJson(route.geometry).coordinates().routePoints()
        }
        val reversed = intent.getBooleanExtra(GPX_REVERSED, false)
        val segments = if (reversed) track.asReversed().map { it.asReversed() } else track
        gpxWorkout(segments, Sport.CYCLING, 0L)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawableResource(
            if (effectiveDarkAppearance(this)) R.color.prussian_blue else R.color.app_day)
        pendingVideo = savedInstanceState?.getString("pendingVideo")?.takeIf { File(cacheDir, it).exists() }
        previewRadius = savedInstanceState?.getInt("previewRadius") ?: 0
        sharedVideo = savedInstanceState?.getBoolean("sharedVideo") == true
        enableEdgeToEdge()
        val workoutId = intent.getLongExtra(WORKOUT_ID, -1)
        setContent {
            val state by produceState<ReplayLoad>(ReplayLoad.Loading, workoutId) {
                value = try {
                    val dao = (application as TrackingApp).database.workouts()
                    val preview = if (previewing) previewGpx() else null
                    val workout = preview?.workout ?: dao.finishedWorkout(workoutId)
                    val points = preview?.points ?: dao.finishedTrackPoints(workoutId)
                    withContext(Dispatchers.Default) {
                        val replay = WorkoutReplay(points, imported = workout?.imported == true,
                            constantSpeed = preview != null || workout?.usesConstantSpeedReplay == true)
                        if (workout == null || replay.track.segments.isEmpty()) {
                            ReplayLoad.Unavailable
                        } else {
                            ReplayLoad.Ready(workout, points, replay)
                        }
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (_: IOException) {
                    ReplayLoad.Unavailable
                } catch (_: XmlPullParserException) {
                    ReplayLoad.Unavailable
                } catch (_: RuntimeException) {
                    ReplayLoad.Unavailable
                }
            }
            TrackingTheme {
                when (val loaded = state) {
                    is ReplayLoad.Ready -> ReplayPlayer(loaded)
                    else -> ReplayStatus(loaded == ReplayLoad.Loading, ::finish)
                }
            }
        }
    }

    @Composable
    private fun ReplayPlayer(loaded: ReplayLoad.Ready) {
        val replay = loaded.replay
        var time by rememberSaveable { mutableLongStateOf(0L) }
        var seek by remember { mutableIntStateOf(0) }
        var playing by rememberSaveable { mutableStateOf(false) }
        var reload by remember { mutableIntStateOf(0) }
        var webView by remember { mutableStateOf<WebView?>(null) }
        var pageLoaded by remember { mutableStateOf(false) }
        val darkAppearance = useDarkAppearance()
        LaunchedEffect(pageLoaded, webView, darkAppearance) {
            if (pageLoaded) webView?.evaluateJavascript("window.setReplayAppearance($darkAppearance)", null)
        }
        val bearing = remember(reload) { mutableFloatStateOf(0f) }
        var mapReady by remember { mutableStateOf(false) }
        var camera by rememberSaveable { mutableStateOf(ReplayCamera.CINEMATIC) }
        var collapsed by rememberSaveable { mutableStateOf(false) }
        var controlsVisible by remember { mutableStateOf(true) }
        BackHandler(!controlsVisible) { controlsVisible = true }
        LaunchedEffect(pageLoaded, webView, camera) {
            if (pageLoaded) webView?.evaluateJavascript("window.setReplayCamera('${camera.name}')", null)
        }
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        var activeMemory by remember { mutableStateOf<TimedMemory?>(null) }
        var playUntil by remember { mutableLongStateOf(0L) }
        val frame = remember(activeMemory, replay, time) { activeMemory?.frame ?: replay.at(time) }
        val duration = replay.durationMillis.coerceAtLeast(1L)
        var pace by rememberSaveable { mutableStateOf(ReplayPace.AUTO) }
        val playbackTimes = remember(replay, loaded.workout.sport) {
            ReplayPace.entries.associateWith {
                if (demo && it == ReplayPace.AUTO) 25_000L
                else it.playbackMillis(replay.at(duration).distanceMeters, duration.takeUnless { replay.constantSpeed },
                    loaded.workout.sport)
            }
        }
        val rate by rememberUpdatedState(duration.toDouble() / playbackTimes.getValue(pace))
        val sliderInteractions = remember { MutableInteractionSource() }
        val dragging by sliderInteractions.collectIsDraggedAsState()
        val showElevation = replay.samples.last().frame.elevationGainMeters != null

        var showHighlights by rememberSaveable { mutableStateOf(getPreferences(MODE_PRIVATE).getBoolean("highlights", true)) }
        var selectedHighlight by remember { mutableStateOf<ReplayHighlight?>(null) }
        val focused = selectedHighlight?.takeIf { it.time == time && !playing && showHighlights }
        val finished = time >= duration && !dragging && focused == null && activeMemory == null
        val highlight = if (showHighlights && !dragging && !finished) {
            focused ?: replay.highlights.lastOrNull {
                time > 0 && time >= it.time && time - it.time < 1800 * rate
            }
        } else null
        var coloring by rememberSaveable { mutableStateOf<ReplayMetric?>(null) }
        LaunchedEffect(pageLoaded, webView, coloring) {
            if (pageLoaded) webView?.evaluateJavascript("window.setReplayColor('${coloring?.name.orEmpty()}')", null)
        }
        var profile by rememberSaveable { mutableStateOf(replay.profiles.firstOrNull()) }
        val memories by remember(loaded.workout.id) {
            memoryDao.observe(loaded.workout.id).catch {
                Toast.makeText(this@ReplayActivity, R.string.video_asset_error, Toast.LENGTH_LONG).show()
            }
        }.collectAsStateWithLifecycle(initialValue = null)
        val timed = remember(memories, replay) { timedMemories(loaded.points, replay, memories.orEmpty()) }
        var selected by rememberSaveable { mutableStateOf(longArrayOf()) }
        val direct = !demo && intent.getBooleanExtra(OPEN_VIDEO, false)
        var editor by rememberSaveable { mutableStateOf(direct) }
        val editorState = rememberSaveableStateHolder()
        var optionsOpen by rememberSaveable { mutableStateOf(false) }
        var metrics by remember(replay) {
            val saved = getPreferences(MODE_PRIVATE).getStringSet("metrics", null)
            mutableStateOf(replay.availableMetrics.filter { saved?.contains(it.name) == true }.ifEmpty { replay.defaultMetrics })
        }
        val overview = finished || (time == 0L && !playing && !dragging && focused == null)
        LaunchedEffect(finished) { if (finished) controlsVisible = true }
        if (optionsOpen) {
            ReplayOptions(replay, metrics, camera, profile, onProfile = { profile = it },
                memories = memories.orEmpty(), selectedMemories = selected.toSet(), onMemories = { selected = it.toLongArray() },
                coloring = coloring, onColor = { coloring = it },
                showHighlights = showHighlights, onShowHighlights = {
                showHighlights = it
                if (!demo) getPreferences(MODE_PRIVATE).edit { putBoolean("highlights", it) }
            }, onHighlight = {
                playing = false
                time = it.time
                selectedHighlight = it
                if (camera == ReplayCamera.FREE) camera = ReplayCamera.CINEMATIC
                optionsOpen = false
            }, onCamera = { camera = it }, onMetrics = { selection ->
                metrics = selection
                if (!demo) getPreferences(MODE_PRIVATE).edit { putStringSet("metrics", selection.map { it.name }.toSet()) }
            }, onDismiss = { optionsOpen = false })
        }
        val playbackMemories = remember(timed, selected) { timed.filter { it.memory.id in selected } }
        LaunchedEffect(playing, dragging, lifecycle, replay, mapReady, optionsOpen, playbackMemories, seek) {
            if (playing && !dragging && mapReady && !optionsOpen) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                if (time == 0L && ValueAnimator.areAnimatorsEnabled()) delay(900)
                var remainder = 0.0
                var last = SystemClock.elapsedRealtime()
                var next = playbackMemories.indexOfFirst { it.time > time || time == 0L }
                try {
                    while (time < duration || next in playbackMemories.indices) {
                        val memory = playbackMemories.getOrNull(next)
                        if (memory != null && memory.time <= time) {
                            playUntil = 0L
                            activeMemory = memory
                            delay(3000)
                            activeMemory = null
                            next++
                            last = SystemClock.elapsedRealtime()
                            continue
                        }
                        playUntil = memory?.time ?: duration
                        delay(100)
                        val now = SystemClock.elapsedRealtime()
                        val advance = (now - last) * rate + remainder
                        val wholeMillis = advance.toLong()
                        remainder = advance - wholeMillis
                        time = (time + wholeMillis).coerceAtMost(memory?.time ?: duration)
                        last = now
                    }
                    playing = false
                } finally {
                    playUntil = 0L
                    activeMemory = null
                }
            }
        }
        // Re-anchor the WebView periodically. Send stops, scrubs and pace changes immediately.
        val until = if (playing && !dragging && !optionsOpen) playUntil else 0L
        val syncTime = if (until > time && ValueAnimator.areAnimatorsEnabled()) {
            (time / rate / 300).toLong()
        } else time
        LaunchedEffect(mapReady, webView, syncTime, until, seek, rate, overview, activeMemory) {
            if (!mapReady) return@LaunchedEffect
            val memory = activeMemory?.let {
                "[[${frame.longitude},${frame.latitude}],$time,${frame.section},${frame.routeProgress}]"
            }
            webView?.evaluateJavascript("window.syncReplay($time,$rate,$until,$overview,$memory,$seek)", null)
        }

        val insets = WindowInsets.safeDrawing.asPaddingValues()
        val direction = LocalLayoutDirection.current
        var headerHeight by remember { mutableIntStateOf(0) }
        var panelHeight by remember { mutableIntStateOf(0) }
        val mapTop = insets.calculateTopPadding().value + with(LocalDensity.current) { if (controlsVisible) headerHeight.toDp().value else 0f } + 12f
        val mapBottom = insets.calculateBottomPadding().value + with(LocalDensity.current) { if (controlsVisible) panelHeight.toDp().value else 0f } + 12f
        val mapLeft = insets.calculateLeftPadding(direction).value
        val mapRight = insets.calculateRightPadding(direction).value
        LaunchedEffect(webView, pageLoaded, mapTop, mapBottom, mapLeft, mapRight) {
            if (pageLoaded) webView?.evaluateJavascript(
                "window.setReplayInsets?.($mapTop,$mapBottom,$mapLeft,$mapRight)", null,
            )
        }

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val panelLimit = maxHeight * 0.45f
            val compactShare = maxWidth < 360.dp || LocalDensity.current.fontScale > 1.2f
            if (!direct) key(reload) {
                // Prepare the payload while the WebView starts. Retries share the same bytes.
                LaunchedEffect(loaded) { withContext(Dispatchers.Default) { loaded.route.value } }
                AndroidView(
                    factory = {
                        createReplayView(loaded.route) { event ->
                            when (event) {
                                "loaded" -> pageLoaded = true
                                "ready" -> mapReady = true
                                "retry" -> {
                                    mapReady = false
                                    pageLoaded = false
                                    reload++
                                }
                                "free" -> camera = ReplayCamera.FREE
                                "toggle" -> controlsVisible = !controlsVisible
                                else -> if (event.startsWith("bearing:")) {
                                    event.substringAfter(':').toFloatOrNull()?.takeIf { it.isFinite() }?.let {
                                        bearing.floatValue = it
                                    }
                                }
                            }
                        }.also { webView = it }
                    },
                    modifier = Modifier.matchParentSize(),
                    onRelease = { it.destroy() },
                    update = {},
                )
            }
            if (!direct && !editor && videoJob == null && mapReady) {
                Box(Modifier.matchParentSize().padding(
                    start = mapLeft.dp, top = mapTop.dp, end = mapRight.dp, bottom = mapBottom.dp,
                )) {
                    CompassButton(bearing.floatValue, true, compassPosition()) {
                        webView?.evaluateJavascript("window.resetReplayNorth?.()", null)
                    }
                }
            }
            if (!editor && controlsVisible && videoJob == null) {
                ReplayControls(Modifier.matchParentSize().padding(insets), loaded.workout.sport.takeUnless { previewing }, replay, finished,
                    panelLimit, panelHeight, { headerHeight = it }, { panelHeight = it }, ::finish,
                    { optionsOpen = true }, { playing = false; editor = true }, mapReady,
                    recenter = {
                        if (camera == ReplayCamera.FREE) camera = ReplayCamera.CINEMATIC
                        else webView?.evaluateJavascript("window.recenterReplayMap?.()", null)
                    }, camera = camera, onCamera = { camera = it },
                    memory = activeMemory?.memory, highlight = highlight, details = {
                        if (collapsed && !finished) return@ReplayControls
                        ReplayMetrics(replay, frame, time, metrics, finished) { optionsOpen = true }
                        ReplayTimeline(replay, time, frame, profile, dragging, sliderInteractions) {
                            selectedHighlight = null
                            time = it
                            seek++
                        }
                    }) {
                        if (finished && !demo) {
                            val scope = rememberCoroutineScope()
                            var sharing by remember { mutableStateOf(false) }
                            val details = listOfNotNull(
                                stringResource(if (previewing) R.string.gpx_route else loaded.workout.sport.label), distance(frame.distanceMeters),
                                if (!replay.constantSpeed) duration(duration) else null,
                                if (!replay.constantSpeed) speed(frame.distanceMeters * 1000 / duration) else null,
                                if (showElevation) getString(R.string.replay_share_gain, elevation(frame)) else null,
                            )
                            ShareButton(compactShare, mapReady && !sharing) {
                                val view = webView ?: return@ShareButton
                                sharing = true
                                scope.launch {
                                    try {
                                        shareReplay(view, details)
                                    } finally {
                                        sharing = false
                                    }
                                }
                            }
                        } else ReplayPanelButtons(time > 0, collapsed, { collapsed = !collapsed }) {
                            selectedHighlight = null
                            time = 0
                            seek++
                        }
                        PlaybackButtons(playing, finished, time >= duration, mapReady, pace, playbackTimes,
                            playbackMemories.size, { pace = it }) {
                            selectedHighlight = null
                            if (!playing && time >= duration) time = 0
                            playing = !playing
                        }
                    }
            }
            if (editor && rendering == null && pendingVideo == null) {
                val close = { if (direct) finish() else editor = false }
                BackHandler(onBack = close)
                Surface(Modifier.matchParentSize()) {
                    editorState.SaveableStateProvider("video") {
                        VideoEditor(loaded.workout, loaded.points, replay, timed, memories != null,
                            onRender = { exportVideo(loaded.workout, it) }, onBack = close)
                    }
                }
            }
            renderView?.let { view ->
                AndroidView(factory = { view }, modifier = Modifier.matchParentSize(),
                    onRelease = { it.destroy() }, update = {})
            }
            rendering?.let { timeline ->
                val video = timeline.video
                BackHandler { videoJob?.cancel() }
                RenderProgress(Modifier.matchParentSize(), videoProgress, video.frames, remainingSeconds) { videoJob?.cancel() }
            }
            pendingVideo?.let { name ->
                val file = File(cacheDir, name)
                VideoPreview(file, previewRadius, saving, onSave = {
                    try {
                        createVideo.launch("survol.mp4")
                    } catch (_: android.content.ActivityNotFoundException) {
                        Toast.makeText(this@ReplayActivity, R.string.video_save_failed, Toast.LENGTH_LONG).show()
                    }
                }, onShare = {
                    try {
                        shareVideo(file)
                        sharedVideo = true
                    } catch (_: RuntimeException) {
                        Toast.makeText(this@ReplayActivity, R.string.video_share_error, Toast.LENGTH_LONG).show()
                    }
                }, close = ::closePreview)
            }
            MapSystemBarBackgrounds()
        }
    }

    @Composable
    private fun elevation(frame: ReplayFrame): String = frame.elevationGainMeters?.let {
        stringResource(R.string.replay_elevation_value, it.roundToLong())
    } ?: stringResource(R.string.no_speed)

    @SuppressLint("SetJavaScriptEnabled")
    private fun createReplayView(route: Lazy<ByteArray>, render: VideoRender? = null, onEvent: (String) -> Unit) = WebView(this).apply {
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
                        if (path == "route.json") return WebResourceResponse("application/json", "UTF-8", route.value.inputStream())
                        if (render != null && path != null) {
                            val bytes = when {
                                path == "logo.png" -> render.logo
                                path.startsWith("photo/") && path.endsWith(".jpg") ->
                                    path.removePrefix("photo/").removeSuffix(".jpg").toLongOrNull()?.let { render.photos[it] }
                                else -> null
                            }
                            if (bytes != null) return WebResourceResponse(
                                if (path == "logo.png") "image/png" else "image/jpeg", null, bytes.inputStream())
                        }
                        val type = REPLAY_ASSETS[path]
                        if (type != null) return WebResourceResponse(type, "UTF-8", assets.open("replay/$path"))
                    }
                }
                return WebResourceResponse("text/plain", "UTF-8", 403, "Forbidden", emptyMap(), "".byteInputStream())
            }

            override fun onPageFinished(view: WebView, url: String) {
                if (!url.startsWith("$REPLAY_URL?")) return
                val ports = view.createWebMessageChannel()
                ports[0].setWebMessageCallback(object : WebMessagePort.WebMessageCallback() {
                    override fun onMessage(port: WebMessagePort, message: WebMessage) {
                        message.data?.let(onEvent)
                    }
                })
                view.postWebMessage(WebMessage("replay", arrayOf(ports[1])), "https://appassets.androidplatform.net".toUri())
                onEvent("loaded")
            }
        }
        val appearance = AppearanceSettings.map
        val dark = render?.timeline?.settings?.dark ?: appearance.isDark(effectiveDarkAppearance(this@ReplayActivity))
        val uiDark = render?.timeline?.settings?.dark ?: effectiveDarkAppearance(this@ReplayActivity)
        val url = REPLAY_URL.toUri().buildUpon()
            .appendQueryParameter("motion", if (render == null && ValueAnimator.areAnimatorsEnabled()) "1" else "0")
            .appendQueryParameter("dark", if (dark) "1" else "0")
            .appendQueryParameter("contrast", if (render == null && appearance.enhanced) "1" else "0")
            .appendQueryParameter("outdoor", if (render == null && appearance.outdoor) "1" else "0")
            .appendQueryParameter("lang", appLocale.language)
            .appendQueryParameter("ui-dark", if (uiDark) "1" else "0")
            .appendQueryParameter("export", (render != null).toString())
        for (id in listOf(R.color.prussian_blue, R.color.platinum, R.color.sunflower_gold,
            R.color.wisteria_blue, R.color.strawberry_red, R.color.recording_map_night,
            R.color.recording_map_night_contrast, R.color.recording_map_water, R.color.recording_map_park,
            R.color.recording_map_building, R.color.recording_map_major_road, R.color.recording_map_label)) {
            url.appendQueryParameter(resources.getResourceEntryName(id).replace('_', '-'), context.rgbHex(id))
        }
        loadUrl(url.build().toString())
    }

    companion object {
        internal const val OPEN_VIDEO = "openVideo"
        internal const val DEMO = "onboardingDemo"
        internal const val GPX_ID = "gpxId"
        internal const val GPX_REVERSED = "gpxReversed"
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
    class Ready(val workout: Workout, val points: List<TrackPoint>, val replay: WorkoutReplay) : ReplayLoad {
        val route = lazy { replay.interactiveRoute() }
    }
}
