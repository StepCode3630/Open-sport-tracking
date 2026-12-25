package org.ssmap.design.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.ssmap.*
import org.ssmap.design.preview.ComponentPreview
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.theme.Spacing

internal val LocalMapChange = staticCompositionLocalOf<(MapAppearance) -> Unit> { {} }

@Composable
internal fun MapSettingsDialog(dismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.recording_map_appearance)) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { MapSettings() } },
        confirmButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.dismiss)) } },
    )
}

@Composable
internal fun MapSettings() {
    val appearance = AppearanceSettings.map
    val change = LocalMapChange.current
    Column(Modifier.selectableGroup()) {
        Appearance.entries.forEach { option ->
            val checked = appearance.theme == option
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(checked, role = Role.RadioButton) {
                change(appearance.copy(theme = option))
            }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                RadioButton(checked, onClick = null)
                Text(stringResource(if (option == Appearance.SYSTEM) R.string.recording_map_match_app else option.label))
            }
        }
    }
    AppearanceSwitch(R.string.outdoor_mode, R.string.outdoor_description, appearance.outdoor) {
        change(appearance.copy(outdoor = it))
    }
    if (!appearance.outdoor) {
        AppearanceSwitch(R.string.recording_map_high_contrast, R.string.recording_map_high_contrast_description,
            appearance.highContrast) { change(appearance.copy(highContrast = it)) }
    }
}

@Composable
private fun AppearanceSwitch(title: Int, description: Int, checked: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(checked, role = Role.Switch, onValueChange = change),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.gap)) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(description), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, onCheckedChange = null)
    }
}

@ComponentPreview
@Composable
private fun MapSettingsPreview() = DesignPreview { MapSettingsDialog {} }
