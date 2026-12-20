package org.ssmap.design.screens.video

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.ssmap.*
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.ScreenPreview

@Composable
internal fun RenderProgress(modifier: Modifier, videoProgress: Int, frames: Int, remainingSeconds: Long?, cancel: () -> Unit) {
    Surface(modifier) {
        Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.video_progress, videoProgress, frames),
                style = MaterialTheme.typography.titleLarge)
            LinearProgressIndicator(progress = { videoProgress.toFloat() / frames },
                modifier = Modifier.fillMaxWidth())
            remainingSeconds?.let {
                Text(stringResource(R.string.video_remaining, DateUtils.formatElapsedTime(it)))
            }
            Text(stringResource(R.string.video_keep_open))
            TextButton(onClick = cancel) { Text(stringResource(R.string.cancel)) }
        }
    }
}

@ScreenPreview
@Composable
private fun RenderProgressPreview() = DesignPreview {
    RenderProgress(Modifier.fillMaxSize(), 120, 480, 32) {}
}
