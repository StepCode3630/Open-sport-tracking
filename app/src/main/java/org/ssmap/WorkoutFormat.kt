package org.ssmap

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import kotlin.math.roundToLong

@Composable
internal fun elevation(meters: Double?) = if (meters == null) stringResource(R.string.no_speed)
    else stringResource(R.string.replay_elevation_value, meters.roundToLong())

internal fun paceTime(seconds: Double): String {
    val rounded = seconds.roundToLong()
    return "${rounded / 60}:${(rounded % 60).toString().padStart(2, '0')}"
}

@Composable
internal fun performance(metersPerSecond: Double?, running: Boolean): String = when {
    !running -> speed(metersPerSecond)
    metersPerSecond == null || metersPerSecond <= 0 -> stringResource(R.string.no_speed)
    else -> stringResource(R.string.pace_value, paceTime(1000 / metersPerSecond))
}
