package org.ssmap.design.screens.map

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.ssmap.MapPreset
import org.ssmap.R
import org.ssmap.design.preview.ComponentPreview
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.theme.Spacing
import org.ssmap.useDarkAppearance
import org.ssmap.AppearanceSettings
import org.ssmap.design.components.MapSettings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MapStyleSheet(preset: MapPreset, onSelect: (MapPreset) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        MapStyleOptions(preset, onSelect)
    }
}

@Composable
private fun MapStyleOptions(preset: MapPreset, onSelect: (MapPreset) -> Unit) {
    val dark = AppearanceSettings.map.isDark(useDarkAppearance())
    val colors = MaterialTheme.colorScheme
    val gap = Arrangement.spacedBy(Spacing.panel)
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = Spacing.page)
        .padding(bottom = Spacing.page), verticalArrangement = gap) {
        Text(stringResource(R.string.recording_map_appearance), style = MaterialTheme.typography.headlineSmall)
        Column { MapSettings() }
        Text(stringResource(R.string.map_style), style = MaterialTheme.typography.headlineSmall)
        Column(Modifier.selectableGroup(), verticalArrangement = gap) {
            for (pair in MapPreset.entries.chunked(2)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = gap) {
                    for (option in pair) {
                        MapStyleCard(option, option == preset, dark, Modifier.weight(1f)) { onSelect(option) }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        Text(stringResource(R.string.map_preview_credit), style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant)
    }
}

@Composable
private fun MapStyleCard(option: MapPreset, selected: Boolean, dark: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.selectable(selected, role = Role.RadioButton, onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) colors.primaryContainer else colors.surface,
        border = if (selected) BorderStroke(2.dp, colors.primaryContainer)
            else BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column {
            Box {
                Image(painterResource(if (dark) option.darkPreview else option.preview),
                    stringResource(option.description), Modifier.fillMaxWidth().aspectRatio(1.8f))
                if (selected) {
                    Icon(painterResource(R.drawable.ic_check), null,
                        Modifier.align(Alignment.TopEnd).padding(Spacing.gap).size(24.dp)
                            .background(colors.primaryContainer, CircleShape).padding(Spacing.small),
                        tint = colors.onPrimaryContainer)
                }
            }
            Text(stringResource(option.label), Modifier.fillMaxWidth()
                .padding(horizontal = Spacing.small, vertical = Spacing.panel),
                color = if (selected) colors.onPrimaryContainer else colors.onSurface,
                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center)
        }
    }
}

@ComponentPreview
@Composable
private fun MapStyleOptionsPreview() = DesignPreview {
    MapStyleOptions(MapPreset.CYCLING) {}
}
