package org.ssmap

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

internal enum class Appearance(@StringRes val label: Int) {
    SYSTEM(R.string.appearance_system), LIGHT(R.string.appearance_light), DARK(R.string.appearance_dark)
}

internal object AppearanceSettings {
    private var loaded = false
    var choice by mutableStateOf(Appearance.SYSTEM)
        private set

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val saved = context.getSharedPreferences("appearance", Context.MODE_PRIVATE).getString("theme", null)
        choice = Appearance.entries.firstOrNull { it.name == saved } ?: Appearance.SYSTEM
    }

    fun set(context: Context, value: Appearance) {
        choice = value
        context.getSharedPreferences("appearance", Context.MODE_PRIVATE).edit().putString("theme", value.name).apply()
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
