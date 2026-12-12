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
import kotlin.math.roundToLong

private const val WIDTH = 720
private const val HEIGHT = 1280
private const val FPS = 30
internal const val VIDEO_FRAMES = 5 * FPS

internal fun videoTime(index: Int, duration: Long): Long =
    (duration.toDouble() * index / (VIDEO_FRAMES - 1)).roundToLong()

internal fun videoTimestampUs(index: Int): Long = index * 1_000_000L / FPS

internal class VideoMapUnavailable : Exception()

internal fun videoFrameRequest(replay: WorkoutReplay, index: Int): String {
    val frame = replay.at(videoTime(index, replay.durationMillis))
    fun position(offset: Int): String {
        val at = videoTime((index + offset).coerceIn(0, VIDEO_FRAMES - 1), replay.durationMillis)
        val sample = replay.at(at).takeIf { it.section == frame.section } ?: frame
        return "[${sample.longitude},${sample.latitude}]"
    }
    return "[${position(0)},${position(-5)},${position(9)}," +
        "${frame.section},${frame.routeProgress},${frame.distanceMeters}]"
}

internal suspend fun exportReplayVideo(
    view: WebView,
    replay: WorkoutReplay,
    file: File,
    onProgress: (Int) -> Unit,
): Unit = withContext(Dispatchers.Main) {
    val start = System.nanoTime()
    // A separate port keeps late frames from a cancelled export out of the next one.
    val (port, remote) = view.createWebMessageChannel()
    val frames = Channel<String>(1)
    var captureNs = 0L
    var requestedAt = 0L
    fun request(index: Int) {
        requestedAt = System.nanoTime()
        port.postMessage(WebMessage(videoFrameRequest(replay, index)))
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
        val stats = encodeVideo(file, onProgress, start) { index ->
            val jpeg = withTimeoutOrNull(15_000) { frames.receive() } ?: throw VideoMapUnavailable()
            if (!jpeg.startsWith("data:image/jpeg;base64,")) throw VideoMapUnavailable()
            // Render one frame ahead while the encoder processes this JPEG.
            if (index + 1 < VIDEO_FRAMES) withContext(Dispatchers.Main) { request(index + 1) }
            jpeg
        }
        val render = withTimeoutOrNull(500) { view.evaluate("window.videoStats()") }
        Log.i("ReplayVideo", "$stats captureMs=${captureNs / 1_000_000} mapAndJpegMs=$render")
    } finally {
        port.close()
    }
}

private suspend fun encodeVideo(
    file: File,
    onProgress: (Int) -> Unit,
    start: Long,
    nextFrame: suspend (Int) -> String,
) = withContext(Dispatchers.IO) {
    var waitNs = 0L
    var decodeNs = 0L
    var convertNs = 0L
    var codecNs = 0L
    val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, WIDTH, HEIGHT).apply {
        setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
        setInteger(MediaFormat.KEY_BIT_RATE, 5_000_000)
        setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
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
            val pixels = IntArray(WIDTH * HEIGHT)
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
            for (index in 0..VIDEO_FRAMES) {
                val end = index == VIDEO_FRAMES
                if (!end) {
                    val captureStart = System.nanoTime()
                    val jpeg = nextFrame(index)
                    val decodeStart = System.nanoTime()
                    waitNs += decodeStart - captureStart
                    val bytes = Base64.decode(jpeg.substringAfter(','), Base64.DEFAULT)
                    val bitmap = checkNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size))
                    try {
                        check(bitmap.width == WIDTH && bitmap.height == HEIGHT)
                        bitmap.getPixels(pixels, 0, WIDTH, 0, 0, WIDTH, HEIGHT)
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
                        writeYuv(checkNotNull(encoder.getInputImage(input)), pixels)
                        convertNs += System.nanoTime() - convertStart
                    }
                    encoder.queueInputBuffer(input, 0, if (end) 0 else WIDTH * HEIGHT * 3 / 2,
                        videoTimestampUs(index), if (end) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                    if (end) {
                        while (!drain(10_000)) currentCoroutineContext().ensureActive()
                    } else drain(0)
                } ?: error("Encoder timeout")
                codecNs += System.nanoTime() - codecStart
                if (!end) withContext(Dispatchers.Main) { onProgress(index + 1) }
            }
            check(written == VIDEO_FRAMES) { "Incomplete video" }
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
private fun writeYuv(image: Image, pixels: IntArray) {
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
    val line = ByteArray(WIDTH)
    for (row in 0 until HEIGHT) {
        for (col in 0 until WIDTH) {
            val color = pixels[row * WIDTH + col]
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
