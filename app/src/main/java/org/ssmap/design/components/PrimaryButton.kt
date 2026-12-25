package org.ssmap.design.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.ssmap.AppearanceSettings
import org.ssmap.R
import org.ssmap.design.preview.ComponentPreview
import org.ssmap.design.preview.DesignPreview

@Composable
internal fun PrimaryButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Button(
        onClick = onClick, enabled = enabled,
        modifier = modifier.heightIn(min = if (AppearanceSettings.map.outdoor) 64.dp else 56.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        colors = ButtonDefaults.buttonColors(containerColor = colors.primaryContainer, contentColor = colors.onPrimaryContainer),
        border = if (enabled) BorderStroke(1.dp, colors.primary) else null,
        content = content,
    )
}

@ComponentPreview
@Composable
private fun PrimaryButtonPreview() = DesignPreview {
    PrimaryButton({}) { ActionLabel(R.drawable.ic_download, R.string.area_download) }
}
