package org.ssmap.design.screens.map

import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import org.ssmap.*
import org.ssmap.design.components.MapIconButton
import org.ssmap.design.preview.ComponentPreview
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.theme.Spacing

@Composable
internal fun PlaceSearchContent(
    query: String, expanded: Boolean, pending: Boolean, results: List<MapPlace>?, failed: Boolean, canSubmit: Boolean,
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
                val width by animateDpAsState(if (expanded) fieldWidth else 48.dp, label = "place search width")
                Box(Modifier.width(width).then(if (expanded) Modifier.clipToBounds() else Modifier)) {
                    if (expanded) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = update,
                            modifier = Modifier.wrapContentWidth(Alignment.Start, unbounded = true)
                                .requiredWidth(fieldWidth).focusRequester(focus),
                            readOnly = pending,
                            singleLine = true,
                            placeholder = { Text(stringResource(R.string.place_query)) },
                            shape = CircleShape,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                            ),
                            leadingIcon = {
                                MapIconButton(R.drawable.ic_map_search, R.string.place_search_submit, submit, enabled = canSubmit)
                            },
                            trailingIcon = {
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
            pending -> R.string.place_search_loading
            failed -> R.string.place_search_error
            results?.isEmpty() == true -> R.string.place_search_empty
            else -> null
        }
        if (expanded && (status != null || !results.isNullOrEmpty())) {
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

@ComponentPreview
@Composable
private fun PlaceSearchPreview() = DesignPreview {
    PlaceSearchContent("", false, false, null, false, false, {}, {}, {}, {}, {}, {}) {
        MapIconButton(R.drawable.ic_map_tools, R.string.map_tools, {})
    }
}
