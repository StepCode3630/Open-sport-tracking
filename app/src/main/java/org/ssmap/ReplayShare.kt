package org.ssmap

import android.content.Intent
import android.util.Base64
import android.webkit.WebView
import android.widget.Toast
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONTokener
import java.io.File
import kotlin.coroutines.resume

internal suspend fun WebView.evaluate(script: String): String = suspendCancellableCoroutine { continuation ->
    evaluateJavascript(script) { continuation.resume(it) }
}

internal suspend fun ReplayActivity.shareReplay(view: WebView, details: List<String>) {
    try {
        view.evaluate("window.prepareReplayImage(${JSONArray(details)})")
        val result = withTimeoutOrNull(6000) {
            while (view.evaluate("window.replayImage != null") != "true") delay(100)
            view.evaluate("window.replayImage")
        } ?: error("Image timeout")
        view.evaluate("window.replayImage = null")
        val uri = withContext(Dispatchers.IO) {
            val image = JSONTokener(result).nextValue() as String
            require(image.startsWith("data:image/jpeg;base64,"))
            val directory = File(cacheDir, "replays").apply { mkdirs() }
            val expiry = System.currentTimeMillis() - 86_400_000
            directory.listFiles()?.filter { it.lastModified() < expiry }?.forEach { it.delete() }
            val file = File.createTempFile("$activityFilePrefix-", ".jpg", directory)
            file.writeBytes(Base64.decode(image.substringAfter(','), Base64.DEFAULT))
            FileProvider.getUriForFile(this@shareReplay, "$packageName.replay", file)
        }
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(send, getString(R.string.replay_share)))
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        Toast.makeText(this, R.string.replay_share_error, Toast.LENGTH_LONG).show()
    }
}
