package org.ssmap.design.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.ssmap.*
import org.ssmap.design.preview.ComponentPreview
import org.ssmap.design.preview.DesignPreview

internal enum class AppTab(val label: Int, val icon: Int) {
    MAP(R.string.tab_map, R.drawable.ic_tab_map),
    RECORD(R.string.record_title, R.drawable.ic_tab_record),
    PROFILE(R.string.tab_profile, R.drawable.ic_tab_profile),
}

@Composable
internal fun AppLayout(
    tab: AppTab, signal: Boolean?, opacity: () -> Float, select: (AppTab) -> Unit,
    cachedMinutes: Int? = null,
    locked: Boolean = false,
    content: @Composable (PaddingValues) -> Unit,
) {
    val mapTab = tab != AppTab.PROFILE
    Scaffold(
        modifier = if (locked) Modifier.clearAndSetSemantics {} else Modifier,
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = { AppNavigation(tab, signal, cachedMinutes, select) },
    ) { insets ->
        Box(Modifier.fillMaxSize().then(if (mapTab) Modifier else Modifier.padding(insets).consumeWindowInsets(insets))
            .graphicsLayer { alpha = opacity() }) {
            content(insets)
            if (mapTab) MapSystemBarBackgrounds()
        }
    }
}

@Composable
internal fun AppNavigation(tab: AppTab, signal: Boolean?, cachedMinutes: Int? = null, select: (AppTab) -> Unit) {
    val targetBackdrop = when (signal) {
        true -> colorResource(R.color.sunflower_gold)
        false -> colorResource(R.color.prussian_blue)
        null -> Color.Transparent
    }
    var lastSignal by remember { mutableStateOf(false) }
    LaunchedEffect(signal) {
        if (signal != null) lastSignal = signal
    }
    val backdrop by animateColorAsState(targetBackdrop, animationSpec = tween(220), label = "gps banner color")
    val navigationShape = RoundedCornerShape(40.dp)
    val barModifier = Modifier.padding(horizontal = 12.dp).padding(bottom = 16.dp).widthIn(max = 500.dp)
    val colors = MaterialTheme.colorScheme
    val dark = useDarkAppearance()
    val navSize = if (LocalDensity.current.fontScale <= 1.1f) Modifier.height(72.dp) else Modifier
    Box(Modifier.fillMaxWidth().windowInsetsPadding(
        WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
        contentAlignment = Alignment.Center) {
        Column(barModifier.fillMaxWidth().clip(navigationShape).background(backdrop)) {
            // Keep the locate button under the user's thumb while the GPS badge appears.
            Box(Modifier.heightIn(min = if (tab == AppTab.MAP) 44.dp else 0.dp),
                contentAlignment = Alignment.BottomCenter) {
                androidx.compose.animation.AnimatedVisibility(visible = signal != null,
                    enter = expandVertically(tween(220)) + fadeIn(tween(150)),
                    exit = shrinkVertically(tween(180)) + fadeOut(tween(120))) {
                    GpsSignalBanner(signal ?: lastSignal, cachedMinutes)
                }
            }
            NavigationBar(
                modifier = navSize.clip(navigationShape)
                    .border(1.dp, colors.outlineVariant, navigationShape),
                windowInsets = WindowInsets(0),
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                AppTab.entries.forEach { item ->
                    NavigationBarItem(
                        selected = tab == item,
                        onClick = { select(item) },
                        icon = { Icon(painterResource(item.icon), contentDescription = null) },
                        label = { Text(stringResource(item.label)) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = colors.primaryContainer,
                            selectedTextColor = colors.primary,
                            indicatorColor = if (dark) colors.secondaryContainer else colors.onSurface,
                            unselectedIconColor = colors.onSurfaceVariant,
                            unselectedTextColor = colors.onSurfaceVariant,
                        ),
                    )
                }
            }
        }
    }
}

@ComponentPreview
@Composable
private fun NavigationPreview() = DesignPreview {
    AppNavigation(AppTab.MAP, true) {}
}
