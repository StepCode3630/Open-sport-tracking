package org.ssmap.design.screens.profile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.ssmap.*
import org.ssmap.design.components.SportIcon
import org.ssmap.design.components.SportLabel
import org.ssmap.design.preview.ComponentPreview
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.screens.statistics.Caption
import org.ssmap.design.theme.Spacing

@Composable
internal fun targetFields(metric: GoalMetric, initial: Double? = null): Double? {
    if (metric == GoalMetric.ACTIVE_TIME) {
        val parts = initial?.let { duration(it.toLong()).split(':') }
        val labels = listOf(R.string.target_hours, R.string.target_minutes, R.string.target_seconds)
        val fields = labels.indices.map { i ->
            rememberSaveable { mutableStateOf(parts?.get(i).orEmpty()) }
        }
        val result = targetTime(fields[0].value, fields[1].value, fields[2].value)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            fields.forEachIndexed { i, field ->
                OutlinedTextField(field.value, { field.value = it }, Modifier.weight(1f), singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), label = { Text(stringResource(labels[i])) })
            }
        }
        if (result == null && fields.any { it.value.isNotEmpty() }) {
            Text(stringResource(R.string.target_bad_time), color = MaterialTheme.colorScheme.error)
        }
        return result?.toDouble()
    }
    var input by rememberSaveable(metric) { mutableStateOf(initial?.let { targetNumber(metric, it) }.orEmpty()) }
    val value = parseTarget(metric, input)
    val whole = metric == GoalMetric.WORKOUTS || metric == GoalMetric.ACTIVE_DAYS
    val label = when (metric) {
        GoalMetric.DISTANCE -> R.string.target_km
        GoalMetric.ASCENT -> R.string.target_m
        else -> metric.label
    }
    val invalid = input.isNotEmpty() && value == null
    OutlinedTextField(input, { input = it }, Modifier.fillMaxWidth(), singleLine = true, isError = invalid,
        keyboardOptions = KeyboardOptions(keyboardType = if (whole) KeyboardType.Number else KeyboardType.Decimal),
        label = { Text(stringResource(label)) })
    if (invalid) Text(stringResource(if (whole) R.string.target_bad_count else R.string.target_bad_amount),
        color = MaterialTheme.colorScheme.error)
    return value
}

@Composable
internal fun ProfileDetail(title: Int, dismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding()) {
                ProfileBackTitle(title, dismiss)
                content()
            }
        }
    }
}

@Composable
internal fun ProgressHeading(title: String, sport: Sport? = null, action: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        SportLabel(sport, Modifier.weight(1f)) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        }
        action()
    }
}

@Composable
internal fun ProgressRow(label: String, caption: String?, value: String, open: (() -> Unit)?, sport: Sport? = null) {
    val link = if (open == null) Modifier else Modifier.clickable(role = Role.Button, onClick = open)
    Row(Modifier.fillMaxWidth().then(link).heightIn(min = 56.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.gap)) {
        if (sport != null) SportIcon(sport)
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (caption != null) Caption(caption)
        }
        Text(value, style = MaterialTheme.typography.titleMedium)
        if (open != null) Icon(painterResource(R.drawable.ic_chevron_right), null)
    }
}

@ComponentPreview
@Composable
private fun ProfileTargetsPreview() = DesignPreview {
    Column {
        ProgressHeading("Objectifs")
        ProgressRow("Distance", "Juin", "54 km", {})
    }
}

@Composable
internal fun SummaryHeading(title: Int, action: Int, showAll: () -> Unit, custom: String) {
    ProgressHeading(custom.ifBlank { stringResource(title) }) {
        TextButton(onClick = showAll) { Text(stringResource(action)) }
    }
}

@Composable
internal fun ProgressStatus(loading: Boolean, error: Int, retry: () -> Unit) {
    if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 16.dp))
    else {
        Caption(stringResource(error))
        TextButton(onClick = retry) { Text(stringResource(R.string.dashboard_retry)) }
    }
}
