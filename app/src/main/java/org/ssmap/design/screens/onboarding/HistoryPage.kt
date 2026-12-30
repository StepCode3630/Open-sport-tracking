package org.ssmap.design.screens.onboarding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.ssmap.R
import org.ssmap.design.preview.ScreenPreview
import org.ssmap.design.theme.Spacing

@Composable
internal fun HistoryPage(height: Dp, busy: Boolean, message: String?, restore: () -> Unit, strava: () -> Unit) {
    var explain by remember { mutableStateOf(false) }
    if (explain) AlertDialog(
        onDismissRequest = { explain = false },
        title = { Text(stringResource(R.string.archive_restore)) },
        text = {
            Text(stringResource(R.string.archive_contents) + "\n\n" + stringResource(R.string.archive_merge),
                Modifier.verticalScroll(rememberScrollState()))
        },
        confirmButton = { TextButton({ explain = false; restore() }) { Text(stringResource(R.string.intro_next)) } },
        dismissButton = { TextButton({ explain = false }) { Text(stringResource(R.string.cancel)) } },
    )
    Column(Modifier.padding(horizontal = Spacing.page), verticalArrangement = Arrangement.spacedBy(Spacing.panel)) {
        Image(painterResource(R.drawable.onboarding_history), null,
            Modifier.fillMaxWidth().height(height).padding(bottom = Spacing.gap))
        IntroHeading(R.string.intro_history)
        ImportChoice(R.string.intro_strava, R.string.intro_zip, !busy, strava) {
            Icon(painterResource(R.drawable.ic_download), null, Modifier.size(48.dp).padding(4.dp))
        }
        ImportChoice(R.string.archive_restore, R.string.intro_restore, !busy, { explain = true }) {
            Icon(painterResource(R.drawable.ic_intro_folder), null, Modifier.size(48.dp).padding(4.dp))
        }
        if (busy || message != null) Text(if (busy) stringResource(R.string.archive_busy) else message.orEmpty(),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    }
}

@Composable
private fun ImportChoice(title: Int, subtitle: Int, enabled: Boolean, action: () -> Unit, icon: @Composable () -> Unit) {
    Surface(action, Modifier.fillMaxWidth(), enabled = enabled, shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Row(Modifier.heightIn(min = 98.dp).padding(Spacing.page), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.page)) {
            icon()
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(title), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(subtitle), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@ScreenPreview
@Preview(locale = "en", widthDp = 390, heightDp = 844)
@Composable
private fun HistoryPreview() = IntroPreview(3)
