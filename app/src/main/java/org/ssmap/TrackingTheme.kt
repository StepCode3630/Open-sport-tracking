package org.ssmap

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.annotation.ColorRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import org.ssmap.design.components.LocalMapChange
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import org.ssmap.design.theme.AppTheme

internal fun Context.rgbHex(@ColorRes id: Int) = "%06x".format(getColor(id) and 0xffffff)

@Composable
internal fun TrackingTheme(content: @Composable () -> Unit) {
    val dark = useDarkAppearance()
    val view = LocalView.current
    if (!androidx.compose.ui.platform.LocalInspectionMode.current) SideEffect {
        var context = view.context
        while (context is ContextWrapper && context !is Activity) context = context.baseContext
        (context as? Activity)?.window?.let { window ->
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    val change = remember(view) {
        { value: MapAppearance -> AppearanceSettings.setMap(view.context, value) }
    }
    CompositionLocalProvider(LocalMapChange provides change) {
        AppTheme(dark, content)
    }
}
