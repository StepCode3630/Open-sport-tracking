package org.ssmap

internal const val LAST_RECORDING_SPORT = "last-recording-sport"

internal fun lastRecordingSport(name: String?): Sport =
    Sport.entries.firstOrNull { it.name == name } ?: Sport.CYCLING

internal fun autoPauseKey(sport: Sport): String = "auto-pause-${sport.name}"

internal fun autoPauseEnabled(sport: Sport, getBoolean: (String, Boolean) -> Boolean): Boolean =
    getBoolean(autoPauseKey(sport), getBoolean("auto-pause", false))
