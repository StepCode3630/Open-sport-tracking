package org.ssmap

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.core.content.edit
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

internal enum class Appearance(@param:StringRes val label: Int) {
    SYSTEM(R.string.appearance_system), LIGHT(R.string.appearance_light), DARK(R.string.appearance_dark)
}

internal data class MapAppearance(
    val theme: Appearance = Appearance.SYSTEM,
    val highContrast: Boolean = false,
    val outdoor: Boolean = false,
) {
    val enhanced get() = highContrast || outdoor

    fun isDark(appDark: Boolean) = when (theme) {
        Appearance.SYSTEM -> appDark
        Appearance.LIGHT -> false
        Appearance.DARK -> true
    }
}

internal object AppearanceSettings {
    var map by mutableStateOf(MapAppearance())
        private set

    // Keep the original keys so existing recording preferences immediately apply everywhere.
    private fun mapPreferences(context: Context) =
        context.getSharedPreferences(RecordingService.RECORDING_OPTIONS, Context.MODE_PRIVATE)

    fun setMap(context: Context, value: MapAppearance) {
        mapPreferences(context).edit {
            putString("map-theme", value.theme.name)
            putBoolean("map-high-contrast", value.highContrast)
            putBoolean("outdoor", value.outdoor)
        }
        map = value
    }

    private var loaded = false
    var choice by mutableStateOf(Appearance.SYSTEM)
        private set

    fun load(context: Context) {
        if (loaded) return
        val prefs = mapPreferences(context)
        val mapTheme = prefs.getString("map-theme", null)
        map = MapAppearance(
            Appearance.entries.firstOrNull { it.name == mapTheme } ?: Appearance.SYSTEM,
            prefs.getBoolean("map-high-contrast", false),
            prefs.getBoolean("outdoor", false),
        )
        loaded = true
        val saved = context.getSharedPreferences("appearance", Context.MODE_PRIVATE).getString("theme", null)
        choice = Appearance.entries.firstOrNull { it.name == saved } ?: Appearance.SYSTEM
    }

    fun set(context: Context, value: Appearance) {
        choice = value
        context.getSharedPreferences("appearance", Context.MODE_PRIVATE).edit { putString("theme", value.name) }
    }
}

@Composable
internal fun useDarkAppearance(): Boolean {
    if (androidx.compose.ui.platform.LocalInspectionMode.current) return isSystemInDarkTheme()
    val context = LocalContext.current
    AppearanceSettings.load(context.applicationContext)
    val system = isSystemInDarkTheme()
    return when (AppearanceSettings.choice) {
        Appearance.SYSTEM -> system
        Appearance.LIGHT -> false
        Appearance.DARK -> true
    }
}

internal fun effectiveDarkAppearance(context: Context): Boolean {
    AppearanceSettings.load(context.applicationContext)
    return when (AppearanceSettings.choice) {
        Appearance.SYSTEM -> context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        Appearance.LIGHT -> false
        Appearance.DARK -> true
    }
}
