package org.ssmap

import android.annotation.SuppressLint
import android.animation.ValueAnimator
import android.os.Bundle
import android.os.SystemClock
import android.text.format.DateUtils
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.catch
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.maplibre.geojson.MultiLineString
import java.io.File
import kotlin.math.roundToLong

class ReplayActivity : ComponentActivity() {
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
                val view = createReplayView(render.route, render) { event ->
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawableResource(
            if (effectiveDarkAppearance(this)) R.color.prussian_blue else R.color.platinum)
        pendingVideo = savedInstanceState?.getString("pendingVideo")?.takeIf { File(cacheDir, it).exists() }
        previewRadius = savedInstanceState?.getInt("previewRadius") ?: 0
        sharedVideo = savedInstanceState?.getBoolean("sharedVideo") == true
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
                        if (workout == null || replay.track.segments.isEmpty()) {
                            ReplayLoad.Unavailable
                        } else {
                            val geometry = MultiLineString.fromLngLats(replay.track.segments).toJson()
                            val speeds = replay.colorBands(ReplayMetric.SPEED)
                            val grades = replay.colorBands(ReplayMetric.GRADE)
                            val route = """{"geometry":$geometry,"SPEED":"$speeds","GRADE":"$grades"}"""
                            ReplayLoad.Ready(workout, points, replay, route.encodeToByteArray())
                        }
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (_: RuntimeException) {
                    ReplayLoad.Unavailable
                }
            }
            TrackingTheme {
                when (val loaded = state) {
                    is ReplayLoad.Ready -> ReplayPlayer(loaded)
                    else -> Surface(Modifier.fillMaxSize()) {
                        Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(Spacing.panel),
                            verticalArrangement = Arrangement.spacedBy(Spacing.panel)) {
                            TextButton(onClick = ::finish) { Text(stringResource(R.string.replay_back)) }
                            Text(stringResource(if (loaded == ReplayLoad.Loading) R.string.replay_loading
                                else R.string.replay_not_enough_points))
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
        var seek by remember { mutableIntStateOf(0) }
        var playing by rememberSaveable { mutableStateOf(false) }
        var reload by remember { mutableIntStateOf(0) }
        var webView by remember { mutableStateOf<WebView?>(null) }
        var pageLoaded by remember { mutableStateOf(false) }
        val darkAppearance = useDarkAppearance()
        LaunchedEffect(pageLoaded, webView, darkAppearance) {
            if (pageLoaded) webView?.evaluateJavascript("window.setReplayAppearance($darkAppearance)", null)
        }
        var mapReady by remember { mutableStateOf(false) }
        var camera by rememberSaveable { mutableStateOf(ReplayCamera.CINEMATIC) }
        var controlsVisible by remember { mutableStateOf(true) }
        BackHandler(!controlsVisible) { controlsVisible = true }
        LaunchedEffect(pageLoaded, webView, camera) {
            if (pageLoaded) webView?.evaluateJavascript("window.setReplayCamera('${camera.name}')", null)
        }
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        var activeMemory by remember { mutableStateOf<TimedMemory?>(null) }
        val frame = activeMemory?.frame ?: replay.at(time)
        val duration = replay.durationMillis.coerceAtLeast(1L)
        var pace by rememberSaveable { mutableStateOf(ReplayPace.AUTO) }
        val playbackTimes = remember(replay, loaded.workout.sport) {
            ReplayPace.entries.associateWith {
                it.playbackMillis(replay.at(duration).distanceMeters, duration.takeUnless { replay.constantSpeed },
                    loaded.workout.sport)
            }
        }
        val rate by rememberUpdatedState(duration.toDouble() / playbackTimes.getValue(pace))
        val sliderInteractions = remember { MutableInteractionSource() }
        val dragging by sliderInteractions.collectIsDraggedAsState()
        val showElevation = replay.at(duration).elevationGainMeters != null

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
        val direct = intent.getBooleanExtra(OPEN_VIDEO, false)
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
                getPreferences(MODE_PRIVATE).edit { putBoolean("highlights", it) }
            }, onHighlight = {
                playing = false
                time = it.time
                selectedHighlight = it
                if (camera == ReplayCamera.FREE) camera = ReplayCamera.CINEMATIC
                optionsOpen = false
            }, onCamera = { camera = it }, onMetrics = { selection ->
                metrics = selection
                getPreferences(MODE_PRIVATE).edit { putStringSet("metrics", selection.map { it.name }.toSet()) }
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
                            activeMemory = memory
                            delay(3000)
                            activeMemory = null
                            next++
                            last = SystemClock.elapsedRealtime()
                            continue
                        }
                        delay(45)
                        val now = SystemClock.elapsedRealtime()
                        val advance = (now - last) * rate + remainder
                        val wholeMillis = advance.toLong()
                        remainder = advance - wholeMillis
                        time = (time + wholeMillis).coerceAtMost(memory?.time ?: duration)
                        last = now
                    }
                    playing = false
                } finally {
                    activeMemory = null
                }
            }
        }
        LaunchedEffect(pageLoaded, time, webView, rate, overview, activeMemory) {
            if (!pageLoaded) return@LaunchedEffect
            // Sample in playback milliseconds so the camera anticipates turns at any replay rate.
            fun nearby(offset: Int): ReplayFrame {
                val sample = replay.at(time + (offset * rate).roundToLong())
                return if (sample.section == frame.section) sample else frame
            }
            val behind = nearby(-250)
            val ahead = nearby(550)
            webView?.evaluateJavascript(
                "window.updateReplayPosition?.([${frame.longitude},${frame.latitude}]," +
                    "[${behind.longitude},${behind.latitude}],[${ahead.longitude},${ahead.latitude}]," +
                    "${frame.section},${time / rate},${frame.routeProgress},$overview)", null,
            )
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
                            }
                        }.also { webView = it }
                    },
                    modifier = Modifier.matchParentSize(),
                    onRelease = { it.destroy() },
                    update = {},
                )
            }
            if (!editor && controlsVisible && videoJob == null) Box(Modifier.matchParentSize().padding(insets).padding(Spacing.panel)) {
                val edge = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                val iconEdge = Modifier.border(edge, CircleShape)
                ReplayHeader(Modifier.align(Alignment.TopCenter), loaded.workout.sport, replay, finished, edge,
                    iconEdge, { headerHeight = it }, ::finish, { optionsOpen = true }, { playing = false; editor = true })
                val panelBottom = with(LocalDensity.current) { panelHeight.toDp() }
                MapIconButton(R.drawable.ic_locate, R.string.live_map_recenter, {
                    if (camera == ReplayCamera.FREE) camera = ReplayCamera.CINEMATIC
                    else webView?.evaluateJavascript("window.recenterReplayMap?.()", null)
                }, Modifier.align(Alignment.BottomEnd).padding(bottom = panelBottom + 8.dp).then(iconEdge),
                    enabled = mapReady)
                val memory = activeMemory?.memory
                if (memory != null) {
                    Surface(Modifier.align(Alignment.Center).widthIn(max = 360.dp).padding(20.dp),
                        shape = MaterialTheme.shapes.large, shadowElevation = 4.dp) {
                        Column(Modifier.padding(Spacing.panel), horizontalAlignment = Alignment.CenterHorizontally) {
                            if (memory.hasPhoto) MemoryPhoto(memory.id, Modifier.fillMaxWidth().heightIn(max = 160.dp))
                            if (memory.text.isNotBlank()) Text(memory.text, maxLines = 4,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                    }
                } else if (highlight != null) {
                    Surface(Modifier.align(Alignment.BottomCenter)
                        .padding(bottom = panelBottom + 64.dp),
                        color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.large) {
                        Text(stringResource(R.string.replay_summary, stringResource(highlight.label), highlightValue(highlight)),
                            Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.labelLarge)
                    }
                }
                ReplayPanel(Modifier.align(Alignment.BottomCenter), panelLimit, edge, { panelHeight = it }, details = {
                    ReplayMetrics(replay, frame, time, metrics, finished) { optionsOpen = true }
                    ReplayTimeline(replay, time, frame, profile, dragging, sliderInteractions) {
                        selectedHighlight = null
                        time = it
                        seek++
                    }
                }) {
                    if (finished) {
                        val scope = rememberCoroutineScope()
                        var sharing by remember { mutableStateOf(false) }
                        val details = listOfNotNull(
                            stringResource(loaded.workout.sport.label), distance(frame.distanceMeters),
                            if (!replay.constantSpeed) duration(duration) else null,
                            if (!replay.constantSpeed) speed(frame.distanceMeters * 1000 / duration) else null,
                            if (showElevation) getString(R.string.replay_share_gain, elevation(frame)) else null,
                        )
                        TextButton(
                            onClick = {
                                val view = webView ?: return@TextButton
                                sharing = true
                                scope.launch {
                                    try {
                                        shareReplay(view, details)
                                    } finally {
                                        sharing = false
                                    }
                                }
                            },
                            enabled = mapReady && !sharing,
                            modifier = Modifier.align(Alignment.CenterStart),
                        ) {
                            if (compactShare) {
                                Icon(painterResource(R.drawable.ic_share), stringResource(R.string.replay_share))
                            } else ActionLabel(R.drawable.ic_share, R.string.replay_share)
                        }
                    } else IconButton(onClick = { selectedHighlight = null; time = 0; seek++ }, enabled = time > 0,
                        modifier = Modifier.align(Alignment.CenterStart)) {
                        Icon(painterResource(R.drawable.ic_replay_restart), stringResource(R.string.replay_reset))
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
                Surface(Modifier.matchParentSize()) {
                    Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(28.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.video_progress, videoProgress, video.frames),
                            style = MaterialTheme.typography.titleLarge)
                        LinearProgressIndicator(progress = { videoProgress.toFloat() / video.frames },
                            modifier = Modifier.fillMaxWidth())
                        remainingSeconds?.let {
                            Text(stringResource(R.string.video_remaining, DateUtils.formatElapsedTime(it)))
                        }
                        Text(stringResource(R.string.video_keep_open))
                        TextButton(onClick = { videoJob?.cancel() }) { Text(stringResource(R.string.cancel)) }
                    }
                }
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
    private fun createReplayView(route: ByteArray, render: VideoRender? = null, onEvent: (String) -> Unit) = WebView(this).apply {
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
        val dark = render?.timeline?.settings?.dark ?: false
        val uiDark = render?.timeline?.settings?.dark ?: effectiveDarkAppearance(this@ReplayActivity)
        val url = REPLAY_URL.toUri().buildUpon()
            .appendQueryParameter("motion", if (render == null && ValueAnimator.areAnimatorsEnabled()) "1" else "0")
            .appendQueryParameter("dark", if (dark) "1" else "0")
            .appendQueryParameter("ui-dark", if (uiDark) "1" else "0")
            .appendQueryParameter("export", (render != null).toString())
        for (id in listOf(R.color.prussian_blue, R.color.platinum, R.color.sunflower_gold,
            R.color.wisteria_blue, R.color.strawberry_red)) {
            url.appendQueryParameter(resources.getResourceEntryName(id).replace('_', '-'), context.rgbHex(id))
        }
        loadUrl(url.build().toString())
    }

    companion object {
        internal const val OPEN_VIDEO = "openVideo"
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
    data class Ready(val workout: Workout, val points: List<TrackPoint>, val replay: WorkoutReplay, val route: ByteArray) : ReplayLoad
}

@Composable
private fun ReplayHeader(modifier: Modifier, sport: Sport, replay: WorkoutReplay, finished: Boolean,
    edge: BorderStroke, iconEdge: Modifier, onHeight: (Int) -> Unit, back: () -> Unit,
    options: () -> Unit, edit: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(modifier.widthIn(max = 500.dp).fillMaxWidth()
        .onSizeChanged { onHeight(it.height) }, horizontalArrangement = Arrangement.spacedBy(Spacing.gap),
        verticalAlignment = Alignment.CenterVertically) {
        MapIconButton(R.drawable.ic_arrow_back, R.string.replay_back, back, iconEdge)
        Surface(modifier = Modifier.weight(1f), shape = MaterialTheme.shapes.large, border = edge, shadowElevation = 3.dp) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text(stringResource(R.string.replay_summary, stringResource(if (finished) R.string.replay_finished else sport.label),
                    distance(replay.at(replay.durationMillis).distanceMeters)),
                    style = MaterialTheme.typography.titleMedium)
                Text(stringResource(if (replay.constantSpeed) R.string.replay_speed_constant else R.string.replay_speed_recorded),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
        Box {
            MapIconButton(R.drawable.ic_map_tools, R.string.replay_actions, { menu = true }, iconEdge)
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text(stringResource(R.string.replay_options)) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_settings), null) },
                    onClick = { menu = false; options() })
                DropdownMenuItem(text = { Text(stringResource(R.string.video_edit)) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_video), null) },
                    onClick = { menu = false; edit() })
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.PlaybackButtons(
    playing: Boolean, finished: Boolean, atEnd: Boolean, mapReady: Boolean, pace: ReplayPace,
    playbackTimes: Map<ReplayPace, Long>, memories: Int, select: (ReplayPace) -> Unit, toggle: () -> Unit,
) {
    FilledIconButton(
        onClick = toggle,
        enabled = mapReady,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        modifier = Modifier.size(56.dp),
    ) {
        val icon = when {
            finished -> R.drawable.ic_replay_restart
            playing -> R.drawable.ic_replay_pause
            else -> R.drawable.ic_replay_play
        }
        val label = when {
            playing -> R.string.replay_pause
            atEnd -> R.string.replay_restart
            else -> R.string.replay_play
        }
        Icon(painterResource(icon), stringResource(label), Modifier.size(28.dp))
    }
    Box(Modifier.align(Alignment.CenterEnd).fillMaxWidth(0.36f), contentAlignment = Alignment.CenterEnd) {
        PaceButton(pace, playbackTimes, memories, select)
    }
}

@Composable
private fun PaceButton(pace: ReplayPace, times: Map<ReplayPace, Long>, memories: Int, select: (ReplayPace) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Box(Modifier.widthIn(min = 56.dp).heightIn(min = 48.dp).clip(MaterialTheme.shapes.medium)
            .combinedClickable(
                role = Role.Button,
                onClickLabel = stringResource(R.string.replay_next_pace),
                onLongClickLabel = stringResource(R.string.replay_choose_pace),
                onLongClick = { expanded = true },
                onClick = { select(pace.next()) },
            ), contentAlignment = Alignment.Center) {
            Text(stringResource(pace.label), style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.primary)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            val seconds = java.text.NumberFormat.getNumberInstance(java.util.Locale.FRENCH)
            ReplayPace.entries.forEach { option ->
                val millis = times.getValue(option) + memories * 3000L
                val estimate = if (millis >= 60000) duration(millis)
                    else stringResource(R.string.replay_estimate_seconds, seconds.format(millis / 1000.0))
                DropdownMenuItem(
                    modifier = Modifier.semantics { selected = option == pace },
                    text = { Text(stringResource(option.label)) },
                    leadingIcon = { if (option == pace) Icon(painterResource(R.drawable.ic_check), null) },
                    trailingIcon = { Text(estimate) },
                    onClick = { select(option); expanded = false },
                )
            }
        }
    }
}

@Composable
private fun ReplayPanel(modifier: Modifier, panelLimit: androidx.compose.ui.unit.Dp, edge: BorderStroke,
    onHeight: (Int) -> Unit, details: @Composable () -> Unit,
    buttons: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) {
    Surface(modifier = modifier.widthIn(max = 500.dp).fillMaxWidth()
        .onSizeChanged { onHeight(it.height) }, shape = MaterialTheme.shapes.extraLarge, border = edge, shadowElevation = 4.dp) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Column(Modifier.heightIn(max = (panelLimit - 56.dp).coerceAtLeast(64.dp)).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                details()
            }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                buttons()
            }
        }
    }
}

@ScreenPreview
@Composable
private fun ReplayPlayerPreview() = DesignPreview {
    val replay = Samples.replay
    val time = 300000L
    val edge = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    PreviewBackdrop("Survol 3D")
    BoxWithConstraints(Modifier.fillMaxSize().padding(Spacing.panel)) {
        ReplayHeader(Modifier.align(Alignment.TopCenter), Sport.CYCLING, replay, false, edge,
            Modifier.border(edge, CircleShape), {}, {}, {}, {})
        Column(Modifier.align(Alignment.BottomCenter), horizontalAlignment = Alignment.End) {
            MapIconButton(R.drawable.ic_locate, R.string.live_map_recenter, {}, floating = true)
            ReplayPanel(Modifier, this@BoxWithConstraints.maxHeight * 0.45f, edge, {}, details = {
                ReplayMetrics(replay, replay.at(time), time, Samples.metrics, false) {}
                ReplayTimeline(replay, time, replay.at(time), ReplayMetric.ALTITUDE, false,
                    remember { MutableInteractionSource() }) {}
            }) {
                IconButton(onClick = {}, modifier = Modifier.align(Alignment.CenterStart)) {
                    Icon(painterResource(R.drawable.ic_replay_restart), stringResource(R.string.replay_reset))
                }
                PlaybackButtons(false, false, false, true, ReplayPace.AUTO,
                    ReplayPace.entries.associateWith { 30000L }, 0, {}) {}
            }
        }
    }
}
