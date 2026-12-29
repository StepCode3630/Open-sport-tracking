package org.ssmap.design.screens.profile

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.text.input.PasswordVisualTransformation
import org.ssmap.AssistantConnection
import org.ssmap.AssistantSession
import org.ssmap.OLLAMA
import org.ssmap.providers
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import org.ssmap.R
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.ScreenPreview
import org.ssmap.design.theme.Spacing

private typealias DiscoverModels = (AssistantConnection, (List<String>) -> Unit) -> Unit

@Composable
internal fun AssistantScreen(
    session: AssistantSession?, settings: Boolean, busy: Boolean, notice: Int, question: String,
    onQuestion: (String) -> Unit, onSettings: (Boolean) -> Unit, discover: DiscoverModels, test: (AssistantConnection) -> Unit,
    configure: (AssistantConnection?) -> Unit, clear: () -> Unit, send: () -> Unit, close: () -> Unit,
) {
    val back = { if (settings) onSettings(false) else close() }
    BackHandler(onBack = back)
    if (settings) {
        AssistantSettings(session, busy, notice, discover, test, configure, clear, back)
        return
    }

    val colors = MaterialTheme.colorScheme
    val drift by rememberInfiniteTransition(label = "Assistant").animateFloat(
        0.15f, 0.85f, infiniteRepeatable(tween(9000), RepeatMode.Reverse), label = "Gradients"
    )
    val openSettings = { onSettings(true) }
    Column(Modifier.fillMaxSize().imePadding().drawBehind {
        drawRect(colors.surface)
        val x = size.width * drift
        drawRect(Brush.radialGradient(listOf(colors.secondary.copy(alpha = 0.25f), Color.Transparent),
            Offset(x, size.height * 0.28f), size.maxDimension * 0.65f))
        drawRect(Brush.radialGradient(listOf(colors.tertiary.copy(alpha = 0.22f), Color.Transparent),
            Offset(size.width - x, size.height * 0.78f), size.maxDimension * 0.6f))
    }.padding(Spacing.page)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { ProfileBackTitle(R.string.ai_assistant, back) }
            IconButton(onClick = openSettings, enabled = !busy) {
                Icon(painterResource(R.drawable.ic_gear), stringResource(R.string.ai_settings))
            }
        }
        val history = session?.history.orEmpty()
        session?.connection?.let {
            Text("${it.endpoint()?.host} · ${it.model}", style = MaterialTheme.typography.labelMedium, maxLines = 2)
        }
        if (history.isEmpty()) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.panel, Alignment.CenterVertically)) {
                Icon(painterResource(R.drawable.ic_sparkles), null, Modifier.size(48.dp), tint = colors.primary)
                Text(stringResource(R.string.ai_intro), style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center)
            }
        } else {
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), reverseLayout = true,
                verticalArrangement = Arrangement.spacedBy(Spacing.panel)) {
                items(history.asReversed()) { exchange ->
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.panel)) {
                        Surface(Modifier.align(Alignment.End), shape = MaterialTheme.shapes.large,
                            color = colors.primaryContainer) {
                            Text(exchange.question, Modifier.padding(Spacing.panel))
                        }
                        Surface(shape = MaterialTheme.shapes.large) {
                            Text(exchange.answer, Modifier.padding(Spacing.panel))
                        }
                    }
                }
            }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (notice != 0) Text(stringResource(notice), color = colors.error)
        if (session != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(question, onQuestion, Modifier.weight(1f), enabled = !busy,
                    label = { Text(stringResource(R.string.ai_message)) }, maxLines = 4)
                TextButton(onClick = send, enabled = !busy && question.isNotBlank()) {
                    Text(stringResource(R.string.ai_send))
                }
            }
        } else if (!busy) {
            Surface(shape = MaterialTheme.shapes.extraLarge, color = colors.surfaceContainerHigh) {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(Spacing.panel),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.ai_disconnected), textAlign = TextAlign.Center)
                    TextButton(onClick = openSettings) { Text(stringResource(R.string.ai_settings)) }
                }
            }
        }
    }
}

@Composable
private fun AssistantSettings(
    session: AssistantSession?, busy: Boolean, notice: Int, discover: DiscoverModels, test: (AssistantConnection) -> Unit,
    configure: (AssistantConnection?) -> Unit, clear: () -> Unit, back: () -> Unit,
) {
    var draft by remember(session?.connection) { mutableStateOf(session?.connection ?: AssistantConnection()) }
    val tags = draft.tagsUrl()
    val insecure = tags != null && !tags.isHttps && tags.host !in setOf("localhost", "127.0.0.1")
    var accepted by remember(draft.url, draft.local) { mutableStateOf(false) }
    val allowed = !insecure || accepted
    var models by remember(tags) { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(tags, allowed) {
        if (tags != null && allowed) {
            kotlinx.coroutines.delay(800)
            if (!busy) discover(draft.copy(token = "")) { models = it }
        }
    }
    var tested by remember(draft.url) { mutableStateOf<AssistantConnection?>(null) }
    var deletion by remember { mutableStateOf<Int?>(null) }
    deletion?.let { action ->
        AlertDialog(onDismissRequest = { deletion = null },
            title = { Text(stringResource(action)) },
            text = { Text(stringResource(R.string.ai_loss)) },
            confirmButton = {
                TextButton(onClick = {
                    deletion = null
                    when (action) {
                        R.string.ai_clear -> clear()
                        R.string.ai_disconnect -> configure(null)
                        else -> configure(draft)
                    }
                }) { Text(stringResource(action)) }
            },
            dismissButton = { TextButton(onClick = { deletion = null }) { Text(stringResource(R.string.cancel)) } })
    }
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(Spacing.page),
        verticalArrangement = Arrangement.spacedBy(Spacing.panel)) {
        ProfileBackTitle(R.string.ai_settings, back)
        Text(stringResource(R.string.ai_modes), style = MaterialTheme.typography.titleLarge)
        for (local in listOf(false, true)) {
            Row(Modifier.fillMaxWidth().selectable(draft.local == local, enabled = !busy, role = Role.RadioButton) {
                if (local != draft.local) draft = AssistantConnection(local, if (local) OLLAMA else providers.values.first())
            }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.panel)) {
                RadioButton(selected = draft.local == local, enabled = !busy, onClick = null)
                Text(stringResource(if (local) R.string.ai_local else R.string.ai_provider))
            }
        }
        if (draft.local) Text(stringResource(R.string.ai_local_info)) else {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.panel)) {
                providers.forEach { (name, url) ->
                    FilterChip(draft.url == url, {
                        if (draft.url != url) draft = AssistantConnection(url = url)
                    }, { Text(name) }, enabled = !busy)
                }
            }
        }
        OutlinedTextField(draft.url, { draft = draft.copy(url = it.trim(), token = "") },
            Modifier.fillMaxWidth(), enabled = !busy, singleLine = true, label = { Text(stringResource(R.string.ai_url)) })
        if (insecure) {
            Text(stringResource(R.string.ai_http), color = MaterialTheme.colorScheme.error)
            Row(Modifier.fillMaxWidth().selectable(accepted, enabled = !busy, role = Role.Checkbox) {
                accepted = !accepted
            }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.panel)) {
                Checkbox(checked = accepted, onCheckedChange = null)
                Text(stringResource(R.string.ai_accept))
            }
        }
        if (draft.local && allowed) {
            TextButton({ discover(draft) { models = it } }, enabled = !busy && tags != null) {
                Text(stringResource(R.string.ai_refresh))
            }
            if (models.isNotEmpty()) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.panel)) {
                    models.forEach { name ->
                        FilterChip(draft.model == name, { draft = draft.copy(model = name) }, { Text(name) }, enabled = !busy)
                    }
                }
            }
        }
        OutlinedTextField(draft.model, { draft = draft.copy(model = it.trim()) },
            Modifier.fillMaxWidth(), enabled = !busy, singleLine = true, label = { Text(stringResource(R.string.ai_model)) })
        OutlinedTextField(draft.token, { draft = draft.copy(token = it.trim()) },
            Modifier.fillMaxWidth(), enabled = !busy, singleLine = true, visualTransformation = PasswordVisualTransformation(),
            label = { Text(stringResource(if (draft.local) R.string.ai_optional else R.string.ai_key)) })
        Text(stringResource(R.string.ai_privacy), style = MaterialTheme.typography.bodySmall)
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (notice != 0 && allowed && (notice != R.string.ai_success || tested == draft)) Text(stringResource(notice))
        OutlinedButton({ tested = draft; test(draft) }, Modifier.fillMaxWidth(), enabled = !busy && allowed) { Text(stringResource(R.string.ai_test)) }
        Button({
            if (!session?.history.isNullOrEmpty() && session?.connection != draft && draft.endpoint() != null)
                deletion = R.string.ai_save
            else configure(draft)
        }, Modifier.fillMaxWidth(), enabled = !busy && allowed) { Text(stringResource(R.string.ai_save)) }
        if (!session?.history.isNullOrEmpty()) {
            TextButton({ deletion = R.string.ai_clear }, enabled = !busy) { Text(stringResource(R.string.ai_clear)) }
        }
        if (session != null || notice == R.string.ai_storage) {
            TextButton({ deletion = R.string.ai_disconnect }, enabled = !busy) { Text(stringResource(R.string.ai_disconnect)) }
        }
    }
}

@ScreenPreview
@Composable
private fun AssistantPreview() = DesignPreview {
    AssistantScreen(null, false, false, 0, "", {}, {}, { _, _ -> }, {}, {}, {}, {}, {})
}

@ScreenPreview
@Composable
private fun AssistantSettingsPreview() = DesignPreview { AssistantSettings(null, false, 0, { _, _ -> }, {}, {}, {}, {}) }
