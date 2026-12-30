package org.ssmap.design.screens.onboarding

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.ssmap.R
import org.ssmap.design.preview.ScreenPreview
import org.ssmap.design.theme.Spacing

@Composable
internal fun DiscoveryPage(height: Dp, play: () -> Unit) {
    MapHeader(height, R.drawable.onboarding_replay) {
        FilledIconButton(play, Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 38.dp).size(58.dp),
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer)) {
            Icon(painterResource(R.drawable.ic_replay_play), stringResource(R.string.intro_play), Modifier.size(36.dp))
        }
        Text(stringResource(R.string.map_preview_credit),
            Modifier.align(Alignment.BottomStart).padding(horizontal = Spacing.page),
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Column(Modifier.padding(Spacing.page), verticalArrangement = Arrangement.spacedBy(Spacing.page)) {
        IntroHeading(R.string.intro_discover)
        IntroLine(R.drawable.ic_tab_map, R.string.intro_explore, R.string.intro_follow)
        IntroLine(R.drawable.ic_intro_pulse, R.string.intro_record, R.string.intro_live)
        IntroLine(R.drawable.ic_layers, R.string.intro_replay, R.string.intro_fly)
    }
}

@ScreenPreview
@Preview(locale = "en", widthDp = 390, heightDp = 844)
@Composable
private fun DiscoveryPreview() = IntroPreview(2)
