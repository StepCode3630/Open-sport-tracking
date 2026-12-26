package org.ssmap.design.screens.recording

import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.ssmap.PANEL_FLING_DP_PER_SECOND
import org.ssmap.R
import org.ssmap.RecordingPanelSize
import org.ssmap.design.theme.Spacing
import org.ssmap.panelDestination

@Composable
internal fun ColumnScope.ResizablePanel(
    size: RecordingPanelSize, resize: (RecordingPanelSize) -> Unit, available: Dp,
    header: @Composable () -> Unit, notice: (@Composable () -> Unit)?,
    details: @Composable () -> Unit, extra: (@Composable () -> Unit)?,
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val change by rememberUpdatedState(resize)
    var minimum by remember { mutableFloatStateOf(0f) }
    var primary by remember { mutableFloatStateOf(0f) }
    var additional by remember { mutableFloatStateOf(0f) }
    var drag by remember { mutableStateOf<Float?>(null) }
    val standard = minimum + minOf(primary, with(density) { available.toPx() * .4f })
    val expanded = if (extra == null) null else minimum + minOf(primary + additional,
        with(density) { available.toPx() * .6f })
    val height = when (size) {
        RecordingPanelSize.COMPACT -> minimum
        RecordingPanelSize.STANDARD -> standard
        RecordingPanelSize.EXPANDED -> expanded ?: standard
    }
    val animated by animateFloatAsState(drag ?: height,
        animationSpec = if (drag != null) snap() else spring(dampingRatio = .9f), label = "panel height")
    val destination by rememberUpdatedState { position: Float, velocity: Float ->
        panelDestination(position - minimum, standard - minimum, expanded?.minus(minimum), velocity / density.density)
    }
    var startTime by remember { mutableLongStateOf(0L) }
    var travel by remember { mutableFloatStateOf(0f) }
    val movement = rememberDraggableState { delta ->
        travel += delta
        val previous = drag ?: animated
        val next = (previous - delta).coerceIn(minimum, maxOf(minimum, expanded ?: standard))
        if (destination(previous, 0f) != destination(next, 0f)) {
            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }
        drag = next
    }
    val last = if (extra == null) RecordingPanelSize.STANDARD else RecordingPanelSize.EXPANDED
    val grow = size == RecordingPanelSize.COMPACT
    val up = stringResource(if (extra == null) R.string.recording_show_setup else R.string.recording_panel_expand)
    val down = stringResource(if (extra == null) R.string.recording_hide_setup else R.string.recording_panel_collapse)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val active = pressed || drag != null
    val width by animateDpAsState(if (active) 64.dp else 48.dp, label = "handle width")
    val thickness by animateDpAsState(if (active) 6.dp else 5.dp, label = "handle thickness")
    val color by animateColorAsState(if (active) colorResource(R.color.sunflower_gold)
        else androidx.compose.material3.MaterialTheme.colorScheme.outline, label = "handle color")
    Column(Modifier.draggable(movement, Orientation.Vertical,
        onDragStarted = {
            startTime = SystemClock.uptimeMillis()
            travel = 0f
            drag = animated
        },
        onDragStopped = { velocity ->
            // A moving handle can underreport release velocity on short swipes.
            val elapsed = (SystemClock.uptimeMillis() - startTime).coerceAtLeast(60L)
            val speed = if (elapsed <= 250 && kotlin.math.abs(velocity) < PANEL_FLING_DP_PER_SECOND * density.density)
                travel * 1000 / elapsed else velocity
            drag?.let { change(destination(it, speed)) }
            drag = null
        })) {
        Box(Modifier.fillMaxWidth().height(48.dp).semantics {
            contentDescription = if (grow) up else down
            if (size != last) expand(up) {
                change(size.step(true))
                true
            }
            if (!grow) collapse(down) {
                change(size.step(false))
                true
            }
        }.clickable(interactionSource = interaction, indication = null, role = Role.Button) {
            change(size.step(grow))
        }, contentAlignment = Alignment.Center) {
            Box(Modifier.size(width, thickness).background(color, CircleShape))
        }
        header()
    }
    val scroll = androidx.compose.runtime.key(size) { rememberScrollState() }
    Column(Modifier.weight(1f, fill = false).fillMaxWidth()
        .height(with(density) { (drag ?: animated).coerceAtLeast(0f).toDp() }).verticalScroll(scroll)) {
        Column(Modifier.onSizeChanged { minimum = it.height.toFloat() }, verticalArrangement = Arrangement.spacedBy(Spacing.gap)) {
            notice?.invoke()
        }
        if (size != RecordingPanelSize.COMPACT || drag != null || animated > minimum + 1f) {
            Column(Modifier.onSizeChanged { primary = it.height.toFloat() }.padding(top = Spacing.gap),
                verticalArrangement = Arrangement.spacedBy(Spacing.gap)) { details() }
        }
        if (extra != null && (drag != null || size == last || animated > standard + 1f)) {
            Column(Modifier.onSizeChanged { additional = it.height.toFloat() }.padding(top = Spacing.gap),
                verticalArrangement = Arrangement.spacedBy(Spacing.gap)) { extra() }
        }
    }
}
