package org.ssmap

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.colorResource

@Composable
internal fun TrackingTheme(content: @Composable () -> Unit) {
    val darkTheme = isSystemInDarkTheme()
    val graphite = colorResource(R.color.graphite)
    val jetBlack = colorResource(R.color.jet_black)
    val goldenBronze = colorResource(R.color.golden_bronze)
    val alabasterGrey = colorResource(R.color.alabaster_grey)
    val white = colorResource(R.color.white)

    val colors = remember(darkTheme, graphite, jetBlack, goldenBronze, alabasterGrey, white) {
        if (darkTheme) {
            darkColorScheme(
                primary = goldenBronze,
                onPrimary = jetBlack,
                primaryContainer = goldenBronze,
                onPrimaryContainer = jetBlack,
                secondaryContainer = lerp(graphite, goldenBronze, 0.23f),
                onSecondaryContainer = white,
                surface = jetBlack,
                surfaceContainerLow = lerp(jetBlack, white, 0.06f),
                surfaceContainer = lerp(graphite, white, 0.06f),
                onSurface = white,
                onSurfaceVariant = alabasterGrey,
                outline = lerp(white, jetBlack, 0.50f),
                outlineVariant = lerp(graphite, alabasterGrey, 0.23f),
            )
        } else {
            lightColorScheme(
                primary = jetBlack,
                onPrimary = white,
                primaryContainer = goldenBronze,
                onPrimaryContainer = jetBlack,
                secondaryContainer = lerp(goldenBronze, white, 0.68f),
                onSecondaryContainer = jetBlack,
                surface = white,
                surfaceContainerLow = lerp(white, alabasterGrey, 0.38f),
                surfaceContainer = alabasterGrey,
                onSurface = jetBlack,
                onSurfaceVariant = graphite,
                outline = lerp(graphite, white, 0.27f),
                outlineVariant = lerp(alabasterGrey, graphite, 0.25f),
            )
        }
    }
    MaterialTheme(colorScheme = colors, content = content)
}
