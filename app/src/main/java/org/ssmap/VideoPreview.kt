package org.ssmap

import android.content.Intent
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import java.io.File
import org.ssmap.design.screens.video.VideoPlayer

internal fun ReplayActivity.shareVideo(file: File) {
    val uri = FileProvider.getUriForFile(this, "$packageName.replay", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "video/mp4"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    startActivity(Intent.createChooser(send, getString(R.string.replay_share)))
}

@Composable
internal fun VideoPreview(file: File, radius: Int, saving: Boolean, onSave: () -> Unit, onShare: () -> Unit, close: () -> Unit) {
    var failed by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    VideoPlayer(radius, saving, ready, failed, onSave, onShare, close) {
        AndroidView(factory = { context ->
            VideoView(context).apply {
                setMediaController(MediaController(context))
                setOnPreparedListener { ready = true; start() }
                setOnErrorListener { _, _, _ -> failed = true; true }
                setVideoPath(file.absolutePath)
            }
        }, onRelease = { it.stopPlayback() }, update = {})
    }
}
