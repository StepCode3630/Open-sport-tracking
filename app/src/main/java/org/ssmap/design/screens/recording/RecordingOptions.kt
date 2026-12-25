package org.ssmap.design.screens.recording

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.ssmap.*
import org.ssmap.design.preview.ComponentPreview
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.ScreenPreview
import org.ssmap.design.screens.profile.ProfileBackTitle
import org.ssmap.design.screens.profile.ProfileTabs
import org.ssmap.design.theme.Spacing

@Composable
internal fun AutoPauseHelp(dismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.auto_pause)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                Text(stringResource(R.string.auto_pause_explanation))
                Text(stringResource(R.string.auto_pause_manual_explanation))
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.dismiss)) } },
    )
}

@ComponentPreview
@Composable
private fun AutoPauseHelpPreview() = DesignPreview { AutoPauseHelp {} }

internal val routeTabs = listOf(ProfileSection.FAVORITES, ProfileSection.ROUTES, ProfileSection.WORKOUTS)

@Composable
internal fun RoutePicker(page: Int, select: (Int) -> Unit, back: () -> Unit, clear: () -> Unit,
                         library: @Composable () -> Unit) {
    Dialog(onDismissRequest = back, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding()) {
                ProfileBackTitle(R.string.recording_choose_itinerary, back)
                ProfileTabs(routeTabs, page, suggestions = true, onSelect = select)
                Box(Modifier.weight(1f)) { library() }
                TextButton(onClick = clear, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.recording_no_itinerary))
                }
            }
        }
    }
}

@ScreenPreview
@Composable
private fun RoutePickerPreview() = DesignPreview {
    RoutePicker(0, {}, {}, {}) {
        Text(stringResource(R.string.no_route_suggestions), Modifier.padding(Spacing.panel))
    }
}
