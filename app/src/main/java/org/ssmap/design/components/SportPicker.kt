package org.ssmap.design.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.ssmap.*
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.ScreenPreview

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SportPicker(
    selected: Sport,
    favorites: Set<Sport>,
    onDismiss: () -> Unit,
    onSelect: (Sport) -> Unit,
    onToggleFavorite: (Sport) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val search = normalizeSportSearch(query.trim())
    val matches = Sport.entries.map { it to stringResource(it.label) }
        .filter { (_, label) -> normalizeSportSearch(label).contains(search) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Text(stringResource(R.string.choose_sport), style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 24.dp).semantics { heading() })
        OutlinedTextField(value = query, onValueChange = { query = it }, singleLine = true,
            label = { Text(stringResource(R.string.search_sport)) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp))
        LazyColumn(Modifier.padding(bottom = 12.dp)) {
            if (matches.isEmpty()) {
                item { Text(stringResource(R.string.no_matching_sport), modifier = Modifier.padding(24.dp)) }
            }
            items(matches, key = { (sport, _) -> sport.name }) { (sport, label) ->
                val favorite = sport in favorites
                val scale by animateFloatAsState(if (favorite) 1f else 0.999f,
                    animationSpec = keyframes { durationMillis = 220; 1.22f at 100 }, label = "favorite")
                ListItem(
                    headlineContent = { Text(label) },
                    leadingContent = { SportIcon(sport, Modifier.size(24.dp)) },
                    trailingContent = {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (sport == selected) Icon(painterResource(R.drawable.ic_check), contentDescription = null,
                                modifier = Modifier.size(16.dp))
                            IconToggleButton(checked = favorite, onCheckedChange = { onToggleFavorite(sport) }) {
                                Icon(painterResource(if (favorite) R.drawable.ic_star else R.drawable.ic_star_outline),
                                    stringResource(if (favorite) R.string.remove_favorite_sport else R.string.add_favorite_sport, label),
                                    modifier = Modifier.scale(scale))
                            }
                        }
                    },
                    modifier = Modifier.selectable(selected = sport == selected, role = Role.RadioButton,
                        onClick = { onSelect(sport) }),
                )
            }
        }
    }
}

@ScreenPreview
@Composable
private fun SportPickerPanelPreview() = DesignPreview {
    SportPicker(Sport.CYCLING, setOf(Sport.CYCLING, Sport.WALKING), {}, {}, {})
}
