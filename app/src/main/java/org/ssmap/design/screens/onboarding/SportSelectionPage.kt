package org.ssmap.design.screens.onboarding

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.ssmap.R
import org.ssmap.Sport
import org.ssmap.design.components.SportIcon
import org.ssmap.design.preview.ScreenPreview
import org.ssmap.design.theme.Spacing

@Composable
internal fun SportSelectionPage(sports: List<Sport>, review: Boolean, toggle: (Sport) -> Unit, hero: Dp) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.padding(Spacing.page), verticalArrangement = Arrangement.spacedBy(Spacing.panel)) {
        IntroHeading(R.string.intro_sports)
        Text(stringResource(R.string.intro_choose), style = MaterialTheme.typography.titleMedium,
            color = colors.onSurfaceVariant, modifier = Modifier.padding(bottom = Spacing.gap))
        for (sport in Sport.entries) {
            val checked = sport in sports
            val outline by animateColorAsState(if (checked) colors.primary else colors.outlineVariant, label = "sport")
            Surface(shape = MaterialTheme.shapes.medium, color = colors.surface,
                border = BorderStroke(if (checked) 2.dp else 1.dp, outline)) {
                Row(Modifier.fillMaxWidth().heightIn(min = (hero * .25f).coerceIn(82.dp, 112.dp))
                    .toggleable(checked, role = Role.Checkbox) { toggle(sport) }.padding(Spacing.page),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.page)) {
                    CompositionLocalProvider(LocalContentColor provides if (checked) colors.primary else colors.onSurface) {
                        SportIcon(sport, Modifier.size(42.dp))
                    }
                    Text(stringResource(if (sport == Sport.RUNNING) R.string.intro_running else sport.label),
                        Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                    Box(Modifier.size(24.dp).border(2.dp, outline, CircleShape), contentAlignment = Alignment.Center) {
                        if (checked) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(18.dp), tint = outline)
                    }
                }
            }
        }
        Text(if (review) stringResource(R.string.intro_review_note) else
            stringResource(R.string.intro_first, stringResource((sports.firstOrNull() ?: Sport.CYCLING).label)),
            Modifier.padding(top = Spacing.gap), style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
    }
}

@ScreenPreview
@Preview(locale = "en", widthDp = 390, heightDp = 844)
@Composable
private fun SportsPreview() = IntroPreview(1)
