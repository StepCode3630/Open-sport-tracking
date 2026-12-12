package org.ssmap

import android.graphics.BitmapFactory
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.util.Base64
import android.webkit.WebView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONTokener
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

private suspend fun WebView.captureFrame(replay: WorkoutReplay, index: Int): String {
    val frame = replay.at(videoTime(index, replay.durationMillis))
    fun position(offset: Int): String {
        val at = videoTime((index + offset).coerceIn(0, VIDEO_FRAMES - 1), replay.durationMillis)
        val sample = replay.at(at).takeIf { it.section == frame.section } ?: frame
        return "[${sample.longitude},${sample.latitude}]"
    }
    val script = "window.renderVideoFrame(${position(0)},${position(-5)},${position(9)}," +
        "${frame.section},${frame.routeProgress},${frame.distanceMeters})"
    return withTimeoutOrNull(15_000) {
        if (evaluate(script) != "true") throw VideoMapUnavailable()
        while (evaluate("window.videoFrame == null") == "true") delay(25)
        evaluate("window.videoFrame")
    } ?: throw VideoMapUnavailable()
}

internal suspend fun exportReplayVideo(
    view: WebView,
    replay: WorkoutReplay,
    file: File,
    onProgress: (Int) -> Unit,
) = withContext(Dispatchers.IO) {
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
                    val data = withContext(Dispatchers.Main) { view.captureFrame(replay, index) }
                    val jpeg = JSONTokener(data).nextValue() as String
                    if (!jpeg.startsWith("data:image/jpeg;base64,")) throw VideoMapUnavailable()
                    val bytes = Base64.decode(jpeg.substringAfter(','), Base64.DEFAULT)
                    val bitmap = checkNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size))
                    try {
                        check(bitmap.width == WIDTH && bitmap.height == HEIGHT)
                        bitmap.getPixels(pixels, 0, WIDTH, 0, 0, WIDTH, HEIGHT)
                    } finally {
                        bitmap.recycle()
                    }
                }
                withTimeoutOrNull(5_000) {
                    var input = encoder.dequeueInputBuffer(10_000)
                    while (input < 0) {
                        drain(10_000)
                        input = encoder.dequeueInputBuffer(10_000)
                    }
                    if (!end) writeYuv(checkNotNull(encoder.getInputImage(input)), pixels)
                    encoder.queueInputBuffer(input, 0, if (end) 0 else WIDTH * HEIGHT * 3 / 2,
                        videoTimestampUs(index), if (end) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                    if (end) {
                        while (!drain(10_000)) currentCoroutineContext().ensureActive()
                    } else drain(0)
                } ?: error("Encoder timeout")
                if (!end) withContext(Dispatchers.Main) { onProgress(index + 1) }
            }
            check(written == VIDEO_FRAMES) { "Incomplete video" }
            muxer.stop()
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
    for (row in 0 until HEIGHT) {
        for (col in 0 until WIDTH) {
            val color = pixels[row * WIDTH + col]
            val r = color shr 16 and 255
            val g = color shr 8 and 255
            val b = color and 255
            luma.put(row * y.rowStride + col * y.pixelStride,
                (16 + ((66 * r + 129 * g + 25 * b + 128) shr 8)).toByte())
            if (row % 2 == 0 && col % 2 == 0) {
                blue.put(row / 2 * u.rowStride + col / 2 * u.pixelStride,
                    (128 + ((-38 * r - 74 * g + 112 * b + 128) shr 8)).toByte())
                red.put(row / 2 * v.rowStride + col / 2 * v.pixelStride,
                    (128 + ((112 * r - 94 * g - 18 * b + 128) shr 8)).toByte())
            }
        }
    }
}
