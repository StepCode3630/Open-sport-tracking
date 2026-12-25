package org.ssmap.design.screens.map

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import org.ssmap.*
import org.ssmap.design.components.MapIconButton
import org.ssmap.design.preview.ComponentPreview
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.theme.Spacing

@Composable
internal fun PlaceSearchContent(
    query: String, expanded: Boolean, pending: Boolean, results: List<MapPlace>?, failed: Boolean,
    update: (String) -> Unit, expand: () -> Unit, submit: () -> Unit, close: () -> Unit,
    onSelect: (MapPlace) -> Unit, onToolbarHeight: (Int) -> Unit, tools: @Composable () -> Unit,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.gap)) {
        Row(Modifier.fillMaxWidth().onSizeChanged { onToolbarHeight(it.height) },
            horizontalArrangement = Arrangement.spacedBy(Spacing.gap), verticalAlignment = Alignment.CenterVertically) {
            BoxWithConstraints(Modifier.weight(1f)) {
                val fieldWidth = maxWidth
                val width by animateDpAsState(if (expanded) fieldWidth else if (AppearanceSettings.map.outdoor) 56.dp else 48.dp, label = "place search width")
                Box(Modifier.width(width).then(if (expanded) Modifier.clipToBounds() else Modifier)) {
                    if (expanded) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = update,
                            modifier = Modifier.wrapContentWidth(Alignment.Start, unbounded = true)
                                .requiredWidth(fieldWidth).focusRequester(focus)
                                .then(if (pending) Modifier.searchLoadingBorder() else Modifier),
                            singleLine = true,
                            placeholder = { Text(stringResource(R.string.place_query)) },
                            shape = CircleShape,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = if (pending) MaterialTheme.colorScheme.outline else Color.Unspecified,
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                            ),
                            leadingIcon = {
                                MapIconButton(R.drawable.ic_arrow_back, R.string.dismiss, close)
                            },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { submit() }),
                        )
                        LaunchedEffect(Unit) {
                            focus.requestFocus()
                            keyboard?.show()
                        }
                    } else {
                        MapIconButton(R.drawable.ic_map_search, R.string.search_place, expand, floating = true)
                    }
                }
            }
            tools()
        }
        val status = when {
            failed -> R.string.place_search_error
            results?.isEmpty() == true -> R.string.place_search_empty
            else -> null
        }
        if (expanded && !pending && (status != null || !results.isNullOrEmpty())) {
            Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, shadowElevation = 2.dp) {
                if (status != null) {
                    Text(stringResource(status), Modifier.padding(Spacing.page).semantics { liveRegion = LiveRegionMode.Polite })
                } else {
                    LazyColumn(Modifier.heightIn(max = 260.dp)) {
                        items(results.orEmpty()) { place ->
                            Text(place.label, Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable {
                                onSelect(place)
                                close()
                            }.padding(horizontal = 16.dp, vertical = 12.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Modifier.searchLoadingBorder(): Modifier {
    val gold = colorResource(R.color.sunflower_gold)
    val loading = stringResource(R.string.place_search_loading)
    val progress by rememberInfiniteTransition(label = "search loading").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1450, easing = LinearEasing)),
        label = "border position",
    )
    return semantics {
        stateDescription = loading
        liveRegion = LiveRegionMode.Polite
    }.drawWithCache {
        val inset = 1.5.dp.toPx()
        val radius = (size.minDimension / 2 - inset).coerceAtLeast(0f)
        val outline = Path().apply {
            addRoundRect(RoundRect(Rect(inset, inset, size.width - inset, size.height - inset), CornerRadius(radius)))
        }
        val measure = PathMeasure().apply { setPath(outline, true) }
        val length = measure.length
        val trail = length * 0.1f
        val steps = (trail / 0.5.dp.toPx()).toInt().coerceAtLeast(1)
        onDrawWithContent {
            drawContent()
            if (length <= 0f) return@onDrawWithContent
            val head = progress * length
            for (step in 1..steps) {
                val fraction = step.toFloat() / steps
                val distance = (head - trail * (1f - fraction) + length) % length
                drawCircle(gold, radius = inset * (0.5f + 0.5f * fraction),
                    center = measure.getPosition(distance), alpha = fraction * fraction)
            }
        }
    }
}

@ComponentPreview
@Composable
private fun PlaceSearchPreview() = DesignPreview {
    PlaceSearchContent("", false, false, null, false, {}, {}, {}, {}, {}, {}) {
        MapIconButton(R.drawable.ic_map_tools, R.string.map_tools, {})
    }
}

@ComponentPreview
@Composable
private fun PlaceSearchLoadingPreview() = DesignPreview {
    PlaceSearchContent("Lausanne", true, true, null, false, {}, {}, {}, {}, {}, {}) {
        MapIconButton(R.drawable.ic_map_tools, R.string.map_tools, {})
    }
}
