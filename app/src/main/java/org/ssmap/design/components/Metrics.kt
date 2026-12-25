package org.ssmap.design.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.ssmap.*
import org.ssmap.design.preview.ComponentPreview
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.theme.Spacing

@Composable
internal fun Heading(text: String, compact: Boolean = false) {
    Text(text, modifier = Modifier.semantics { heading() }, fontWeight = FontWeight.SemiBold,
        style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineLarge)
}

@Composable
internal fun ActionLabel(icon: Int, label: Int) {
    Icon(painterResource(icon), null, Modifier.size(20.dp))
    Spacer(Modifier.size(8.dp))
    Text(stringResource(label))
}

@Composable
internal fun Metric(label: Int, value: String, modifier: Modifier = Modifier,
                    valueStyle: TextStyle = MaterialTheme.typography.headlineLarge, editable: Boolean = false) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
        androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.small)) {
            Text(stringResource(label), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (editable) Icon(painterResource(R.drawable.ic_edit), null, Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.primary)
        }
        val unitSize = MaterialTheme.typography.bodyMedium.fontSize
        val reading = buildAnnotatedString {
            append(value)
            val split = value.lastIndexOf(' ')
            if (split > 0 && value.substring(split + 1) in setOf("km", "m", "km/h", "min/km", "%")) {
                addStyle(SpanStyle(fontSize = unitSize, fontWeight = FontWeight.Medium), split + 1, value.length)
            }
        }
        Text(reading, style = valueStyle.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.SemiBold)
    }
}

@ComponentPreview
@Composable
private fun MetricsPreview() = DesignPreview {
    Column {
        Heading("Sortie à vélo")
        Metric(R.string.distance, "5,4 km")
    }
}
