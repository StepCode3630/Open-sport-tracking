package org.ssmap.design.screens.video

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.ssmap.design.components.PrimaryButton
import org.ssmap.*
import org.ssmap.design.components.ActionLabel
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.PreviewBackdrop
import org.ssmap.design.preview.ScreenPreview
import org.ssmap.design.theme.Spacing

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VideoPlayer(radius: Int, saving: Boolean, ready: Boolean, failed: Boolean,
    onSave: () -> Unit, onShare: () -> Unit, close: () -> Unit, player: @Composable () -> Unit) {
    Dialog(onDismissRequest = { if (!saving) close() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().padding(Spacing.panel), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.video_preview), style = MaterialTheme.typography.titleLarge)
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (failed) Text(stringResource(R.string.video_play_error))
                    else player()
                }
                Text(videoPrivacyLabel(radius), style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                    PrimaryButton(onClick = onSave, enabled = ready && !saving && !failed) {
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

@ScreenPreview
@Composable
private fun VideoPlayerPreview() = DesignPreview {
    VideoPlayer(0, false, true, false, {}, {}, {}) { PreviewBackdrop("Vidéo") }
}
