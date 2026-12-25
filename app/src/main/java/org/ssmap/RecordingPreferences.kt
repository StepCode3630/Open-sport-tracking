package org.ssmap

internal fun autoPauseKey(sport: Sport): String = "auto-pause-${sport.name}"

internal fun autoPauseEnabled(sport: Sport, getBoolean: (String, Boolean) -> Boolean): Boolean =
    getBoolean(autoPauseKey(sport), getBoolean("auto-pause", false))
