package org.ssmap.design.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.ssmap.ItineraryProfile
import org.ssmap.R
import org.ssmap.Sport
import org.ssmap.design.preview.ComponentPreview
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.theme.Spacing

internal val ItineraryProfile.sport: Sport?
    get() = when (this) {
        ItineraryProfile.BIKE -> Sport.CYCLING
        ItineraryProfile.WALK -> Sport.WALKING
        ItineraryProfile.GPX -> null
    }

@Composable
internal fun SportIcon(sport: Sport, modifier: Modifier = Modifier) {
    val icon = when (sport) {
        Sport.CYCLING -> R.drawable.ic_sport_cycling
        Sport.RUNNING -> R.drawable.ic_sport_running
        Sport.WALKING -> R.drawable.ic_sport_walking
    }
    Icon(painterResource(icon), contentDescription = null, modifier = modifier.size(20.dp))
}

@Composable
internal fun SportLabel(sport: Sport?, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(Spacing.small),
        verticalAlignment = Alignment.CenterVertically) {
        if (sport != null) SportIcon(sport)
        content()
    }
}

@ComponentPreview
@Composable
private fun SportIconsPreview() = DesignPreview {
    Column {
        Sport.entries.forEach { sport ->
            SportLabel(sport) { Text(stringResource(sport.label)) }
        }
    }
}
