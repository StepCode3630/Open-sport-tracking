package org.ssmap.design.screens.map

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.ssmap.*
import org.ssmap.R
import org.ssmap.design.preview.*
import org.ssmap.design.theme.Spacing

@Composable
internal fun OfflineOverlay(
    frame: Rect?, draft: OfflineArea?, areas: List<OfflineArea>, active: OfflineArea?,
    rectangles: Map<Long, Rect>, online: Boolean, insets: PaddingValues,
    cancel: () -> Unit, download: (OfflineArea) -> Unit, list: () -> Unit, focus: (OfflineArea) -> Unit,
) {
    BackHandler(onBack = cancel)
    val ink = colorResource(R.color.prussian_blue)
    val gold = colorResource(R.color.sunflower_gold)
    val blue = colorResource(R.color.wisteria_blue)
    var selected by remember { mutableStateOf<Long?>(null) }
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.matchParentSize()) {
            for ((id, rect) in rectangles) {
                val color = if (id == active?.id) gold else blue
                drawRect(color.copy(alpha = .25f), rect.topLeft, rect.size)
                drawRect(ink, rect.topLeft, rect.size, style = Stroke(if (selected == id) 7.dp.toPx() else 3.dp.toPx()))
                drawRect(color, rect.topLeft, rect.size, style = Stroke(if (selected == id) 4.dp.toPx() else 2.dp.toPx()))
            }
            if (frame != null) {
                clipRect(frame.left, frame.top, frame.right, frame.bottom, ClipOp.Difference) {
                    drawRect(ink.copy(alpha = .44f))
                }
                drawRect(ink, frame.topLeft, frame.size, style = Stroke(5.dp.toPx()))
                drawRect(gold, frame.topLeft, frame.size, style = Stroke(3.dp.toPx()))
            }
        }
        BoxWithConstraints(Modifier.matchParentSize().padding(insets).consumeWindowInsets(insets).imePadding()
            .padding(Spacing.panel)) {
            Surface(Modifier.align(Alignment.TopCenter), shape = MaterialTheme.shapes.medium, shadowElevation = 2.dp) {
                if (frame != null) Text(stringResource(R.string.area_hint), Modifier.padding(Spacing.gap),
                    style = MaterialTheme.typography.bodySmall)
                else Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(list) { Text(stringResource(R.string.area_list)) }
                    Text(stringResource(R.string.offline_maps_title), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    TextButton(cancel) { Text(stringResource(R.string.dismiss)) }
                }
            }
            Surface(Modifier.align(Alignment.BottomCenter).widthIn(max = 500.dp).fillMaxWidth()
                .heightIn(max = maxHeight * .48f), shape = MaterialTheme.shapes.large, shadowElevation = 4.dp) {
                if (frame == null) {
                    Column(Modifier.padding(Spacing.panel)) {
                        Text(stringResource(R.string.area_overview), style = MaterialTheme.typography.labelMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                            items(areas, key = { it.id }) { area ->
                                FilterChip(selected == area.id, { selected = area.id; focus(area) }, { Text(area.name) })
                            }
                        }
                    }
                } else if (draft != null) AreaForm(draft, areas, online, cancel, download)
                else Column(Modifier.padding(Spacing.panel)) {
                    Text(stringResource(R.string.offline_map_zoom_in))
                    TextButton(cancel) { Text(stringResource(R.string.cancel)) }
                }
            }
        }
    }
}

@ScreenPreview
@Composable
private fun OfflineOverlayPreview() = DesignPreview {
    Box {
        PreviewBackdrop()
        OfflineOverlay(Rect(60f, 160f, 700f, 740f), Samples.area, emptyList(), null, emptyMap(),
            true, PaddingValues(0.dp), {}, {}, {}, {})
    }
}
