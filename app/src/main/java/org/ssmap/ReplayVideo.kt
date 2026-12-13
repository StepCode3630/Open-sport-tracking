package org.ssmap

import android.graphics.BitmapFactory
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.util.Base64
import android.util.Log
import android.webkit.WebMessage
import android.webkit.WebMessagePort
import android.webkit.WebView
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sqrt

internal enum class VideoQuality(
    val label: Int,
    val width: Int,
    val height: Int,
    val fps: Int,
    val bitRate: Int,
) {
    FAST(R.string.video_fast, 540, 960, 24, 2_000_000),
    BALANCED(R.string.video_balanced, 720, 1280, 30, 5_000_000),
    HIGH(R.string.video_high, 1080, 1920, 30, 10_000_000),
}

internal fun automaticReplaySeconds(distanceMeters: Double) =
    (30 * sqrt(distanceMeters / 10_000)).roundToInt().coerceIn(15, 120)

internal class VideoExport(val quality: VideoQuality, distanceMeters: Double, format: VideoFormat = VideoFormat.PORTRAIT) {
    val width = if (format == VideoFormat.LANDSCAPE) quality.height else quality.width
    val height = if (format == VideoFormat.PORTRAIT) quality.height else quality.width
    val seconds = automaticReplaySeconds(distanceMeters)
    val frames = seconds * quality.fps
    val estimatedMegabytes = seconds * quality.bitRate / 8_000_000.0

    fun remainingSeconds(completed: Int, millisSinceFirstFrame: Long): Long? {
        if (completed !in quality.fps until frames || millisSinceFirstFrame < 1000) return null
        val remainingMillis = millisSinceFirstFrame * (frames - completed) / (completed - 1)
        return (remainingMillis + 999) / 1000
    }

    fun videoTime(index: Int, duration: Long, count: Int = frames): Long =
        (duration.toDouble() * index / (count - 1)).roundToLong()

    fun timestampUs(index: Int): Long = index * 1_000_000L / quality.fps

    fun frameRequest(replay: WorkoutReplay, time: Long, overlays: String, motionFrames: Int, frame: ReplayFrame = replay.at(time)): String {
        // Keep the original 30 fps camera lookahead in playback time.
        fun position(offset: Int): String {
            val delta = (offset * quality.fps / 30.0).roundToInt() * replay.durationMillis.toDouble() / (motionFrames - 1)
            val at = (time + delta.roundToLong()).coerceIn(0L, replay.durationMillis)
            val sample = if (offset == 0) frame else replay.at(at).takeIf { it.section == frame.section } ?: frame
            return "[${sample.longitude},${sample.latitude}]"
        }
        return "[${position(0)},${position(-5)},${position(9)}," +
            "${frame.section},${frame.routeProgress},${frame.distanceMeters}," +
            "$width,$height,${quality.fps},$overlays]"
    }
}

internal class VideoAssetUnavailable : Exception()
internal class VideoMapUnavailable : Exception()

internal suspend fun exportReplayVideo(
    view: WebView,
    render: VideoRender,
    file: File,
    onProgress: (Int) -> Unit,
): Unit = withContext(Dispatchers.Main) {
    val video = render.timeline.video
    val start = System.nanoTime()
    // A separate port keeps late frames from a cancelled export out of the next one.
    val (port, remote) = view.createWebMessageChannel()
    val frames = Channel<String>(1)
    var captureNs = 0L
    var requestedAt = 0L
    fun request(index: Int) {
        requestedAt = System.nanoTime()
        port.postMessage(WebMessage(render.frameRequest(index)))
    }
    try {
        port.setWebMessageCallback(object : WebMessagePort.WebMessageCallback() {
            override fun onMessage(port: WebMessagePort, message: WebMessage) {
                captureNs += System.nanoTime() - requestedAt
                frames.trySend(message.data.orEmpty())
            }
        })
        view.postWebMessage(WebMessage("video", arrayOf(remote)), "https://appassets.androidplatform.net".toUri())
        request(0)
        val stats = video.encodeVideo(file, onProgress, start, render.timeline) { next ->
            val jpeg = withTimeoutOrNull(15_000) { frames.receive() } ?: throw VideoMapUnavailable()
            if (jpeg == "asset") throw VideoAssetUnavailable()
            if (!jpeg.startsWith("data:image/jpeg;base64,")) throw VideoMapUnavailable()
            // Render one frame ahead while the encoder processes this JPEG.
            if (next < video.frames) withContext(Dispatchers.Main) { request(next) }
            jpeg
        }
        val render = withTimeoutOrNull(500) { view.evaluate("window.videoStats()") }
        Log.i("ReplayVideo", "$stats captureMs=${captureNs / 1_000_000} mapAndJpegMs=$render")
    } finally {
        port.close()
    }
}

private suspend fun VideoExport.encodeVideo(
    file: File,
    onProgress: (Int) -> Unit,
    start: Long,
    timeline: VideoTimeline,
    nextFrame: suspend (Int) -> String,
) = withContext(Dispatchers.IO) {
    var waitNs = 0L
    var decodeNs = 0L
    var convertNs = 0L
    var codecNs = 0L
    val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
        setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
        setInteger(MediaFormat.KEY_BIT_RATE, quality.bitRate)
        setInteger(MediaFormat.KEY_FRAME_RATE, quality.fps)
        setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
    }
    val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
    try {
        encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        encoder.start()
        val muxer = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        try {
            val info = MediaCodec.BufferInfo()
            var track = -1
            var written = 0
            val pixels = IntArray(width * height)
            // Drain while waiting for input so a full encoder output queue cannot stall the export.
            suspend fun drain(waitUs: Long): Boolean {
                currentCoroutineContext().ensureActive()
                val output = encoder.dequeueOutputBuffer(info, waitUs)
                if (output == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    track = muxer.addTrack(encoder.outputFormat)
                    muxer.start()
                } else if (output >= 0) {
                    try {
                        if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                            muxer.writeSampleData(track, checkNotNull(encoder.getOutputBuffer(output)), info)
                            written++
                        }
                        return info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    } finally {
                        encoder.releaseOutputBuffer(output, false)
                    }
                }
                return false
            }
            var nextCapture = 0
            for (index in 0..frames) {
                val end = index == frames
                // Reuse the decoded pixels for stills, keeping every encoder timestamp.
                if (!end && index == nextCapture) {
                    val captureStart = System.nanoTime()
                    nextCapture = timeline.nextCapture(index)
                    val jpeg = nextFrame(nextCapture)
                    val decodeStart = System.nanoTime()
                    waitNs += decodeStart - captureStart
                    val bytes = Base64.decode(jpeg.substringAfter(','), Base64.DEFAULT)
                    val bitmap = checkNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size))
                    try {
                        check(bitmap.width == width && bitmap.height == height)
                        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
                    } finally {
                        bitmap.recycle()
                    }
                    decodeNs += System.nanoTime() - decodeStart
                }
                val codecStart = System.nanoTime()
                withTimeoutOrNull(5_000) {
                    var input = encoder.dequeueInputBuffer(10_000)
                    while (input < 0) {
                        drain(10_000)
                        input = encoder.dequeueInputBuffer(10_000)
                    }
                    if (!end) {
                        val convertStart = System.nanoTime()
                        writeYuv(checkNotNull(encoder.getInputImage(input)), pixels, width, height)
                        convertNs += System.nanoTime() - convertStart
                    }
                    encoder.queueInputBuffer(input, 0, if (end) 0 else width * height * 3 / 2,
                        timestampUs(index), if (end) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                    if (end) {
                        while (!drain(10_000)) currentCoroutineContext().ensureActive()
                    } else drain(0)
                } ?: error("Encoder timeout")
                codecNs += System.nanoTime() - codecStart
                if (!end) withContext(Dispatchers.Main) { onProgress(index + 1) }
            }
            check(written == frames) { "Incomplete video" }
            muxer.stop()
            val totalNs = System.nanoTime() - start
            "frames=$written encoder=${encoder.name} hardware=${encoder.codecInfo.isHardwareAccelerated} " +
                "totalMs=${totalNs / 1_000_000} waitMs=${waitNs / 1_000_000} " +
                "decodeMs=${decodeNs / 1_000_000} convertMs=${convertNs / 1_000_000} codecMs=${(codecNs - convertNs) / 1_000_000}"
        } finally {
            muxer.release()
        }
    } finally {
        encoder.release()
    }
}

// Limited-range BT.601. Flexible YUV permits both planar and interleaved chroma.
private fun writeYuv(image: Image, pixels: IntArray, width: Int, height: Int) {
    val (y, u, v) = image.planes
    val luma = y.buffer
    val blue = u.buffer
    val red = v.buffer
    val yStride = y.rowStride
    val uStride = u.rowStride
    val vStride = v.rowStride
    val yStep = y.pixelStride
    val uStep = u.pixelStride
    val vStep = v.pixelStride
    // Batch contiguous luma writes across the direct buffer boundary.
    val line = ByteArray(width)
    for (row in 0 until height) {
        for (col in 0 until width) {
            val color = pixels[row * width + col]
            val r = color shr 16 and 255
            val g = color shr 8 and 255
            val b = color and 255
            line[col] = (16 + ((66 * r + 129 * g + 25 * b + 128) shr 8)).toByte()
            if (row % 2 == 0 && col % 2 == 0) {
                blue.put(row / 2 * uStride + col / 2 * uStep,
                    (128 + ((-38 * r - 74 * g + 112 * b + 128) shr 8)).toByte())
                red.put(row / 2 * vStride + col / 2 * vStep,
                    (128 + ((112 * r - 94 * g - 18 * b + 128) shr 8)).toByte())
            }
        }
        if (yStep == 1) {
            luma.position(row * yStride)
            luma.put(line)
        } else {
            for (col in line.indices) luma.put(row * yStride + col * yStep, line[col])
        }
    }
}
