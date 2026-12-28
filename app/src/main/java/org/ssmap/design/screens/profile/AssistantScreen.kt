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
import androidx.compose.runtime.saveable.rememberSaveable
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
import org.ssmap.R
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.ScreenPreview
import org.ssmap.design.theme.Spacing

@Composable
internal fun AssistantScreen(close: () -> Unit) {
    var settings by rememberSaveable { mutableStateOf(false) }
    val back = { if (settings) settings = false else close() }
    BackHandler(onBack = back)
    if (settings) {
        AssistantSettings(back)
        return
    }

    val colors = MaterialTheme.colorScheme
    val drift by rememberInfiniteTransition(label = "Assistant").animateFloat(
        0.15f, 0.85f, infiniteRepeatable(tween(9000), RepeatMode.Reverse), label = "Gradients"
    )
    val openSettings = { settings = true }
    Column(Modifier.fillMaxSize().drawBehind {
        drawRect(colors.surface)
        val x = size.width * drift
        drawRect(Brush.radialGradient(listOf(colors.secondary.copy(alpha = 0.25f), Color.Transparent),
            Offset(x, size.height * 0.28f), size.maxDimension * 0.65f))
        drawRect(Brush.radialGradient(listOf(colors.tertiary.copy(alpha = 0.22f), Color.Transparent),
            Offset(size.width - x, size.height * 0.78f), size.maxDimension * 0.6f))
    }.padding(Spacing.page)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { ProfileBackTitle(R.string.ai_assistant, back) }
            IconButton(onClick = openSettings) {
                Icon(painterResource(R.drawable.ic_gear), stringResource(R.string.ai_settings))
            }
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.panel, Alignment.CenterVertically)) {
            Icon(painterResource(R.drawable.ic_sparkles), null, Modifier.size(48.dp), tint = colors.primary)
            Text(stringResource(R.string.ai_intro), style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center)
        }
        Surface(shape = MaterialTheme.shapes.extraLarge, color = colors.surfaceContainerHigh) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(Spacing.panel),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.ai_disconnected), textAlign = TextAlign.Center)
                TextButton(onClick = openSettings) { Text(stringResource(R.string.ai_settings)) }
            }
        }
    }
}

@Composable
private fun AssistantSettings(back: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.page),
        verticalArrangement = Arrangement.spacedBy(Spacing.panel)) {
        ProfileBackTitle(R.string.ai_settings, back)
        Text(stringResource(R.string.ai_modes), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.ai_unavailable))
        ListItem(headlineContent = { Text(stringResource(R.string.ai_provider)) },
            supportingContent = { Text(stringResource(R.string.ai_provider_info)) })
        ListItem(headlineContent = { Text(stringResource(R.string.ai_local)) },
            supportingContent = { Text(stringResource(R.string.ai_local_info)) })
    }
}

@ScreenPreview
@Composable
private fun AssistantPreview() = DesignPreview { AssistantScreen {} }

@ScreenPreview
@Composable
private fun AssistantSettingsPreview() = DesignPreview { AssistantSettings {} }
