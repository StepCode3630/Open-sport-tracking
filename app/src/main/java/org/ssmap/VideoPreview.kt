package org.ssmap

import android.content.Intent
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import java.io.File

internal fun ReplayActivity.shareVideo(file: File) {
    val uri = FileProvider.getUriForFile(this, "$packageName.replay", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "video/mp4"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    startActivity(Intent.createChooser(send, getString(R.string.replay_share)))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VideoPreview(file: File, radius: Int, saving: Boolean, onSave: () -> Unit, onShare: () -> Unit, close: () -> Unit) {
    var failed by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = { if (!saving) close() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.video_preview), style = MaterialTheme.typography.titleLarge)
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (failed) Text(stringResource(R.string.video_play_error))
                    else AndroidView(factory = { context ->
                        VideoView(context).apply {
                            setMediaController(MediaController(context))
                            setOnPreparedListener { ready = true; start() }
                            setOnErrorListener { _, _, _ -> failed = true; true }
                            setVideoPath(file.absolutePath)
                        }
                    }, onRelease = { it.stopPlayback() }, update = {})
                }
                Text(videoPrivacyLabel(radius), style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onSave, enabled = ready && !saving && !failed) {
                        ActionLabel(R.drawable.ic_download, R.string.video_save_file)
                    }
                    TextButton(onClick = onShare, enabled = ready && !saving && !failed) {
                        ActionLabel(R.drawable.ic_share, R.string.replay_share)
                    }
                    TextButton(onClick = close, enabled = !saving) { Text(stringResource(R.string.video_close)) }
                }
            }
        }
    }
}
