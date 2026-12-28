package org.ssmap.design.screens.profile

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import org.ssmap.*
import org.ssmap.design.components.Heading
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.Samples
import org.ssmap.design.preview.ScreenPreview
import org.ssmap.design.screens.statistics.DashboardSample
import org.ssmap.design.theme.Spacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfilePages(
    identity: ProfileIdentity, photo: ProfilePhoto?, photoReady: Boolean,
    tabs: List<ProfileSection>, hidden: List<ProfileSection>, section: ProfileSection,
    select: (ProfileSection) -> Unit, onAssistant: () -> Unit, onSettings: () -> Unit, onPhoto: () -> Unit,
    onEdit: () -> Unit, onCustomize: () -> Unit,
    content: @Composable (ProfileSection, (ProfileSection) -> Unit) -> Unit,
) {
    val initialPage = if (section in hidden) tabs.lastIndex else tabs.indexOf(section)
    val pager = rememberPagerState(initialPage = initialPage) { tabs.size }
    val scroll = TopAppBarDefaults.enterAlwaysScrollBehavior()
    val nested = section in hidden
    BackHandler(enabled = nested) { select(ProfileSection.MORE) }
    LaunchedEffect(pager.settledPage) {
        val page = tabs[pager.settledPage]
        if (page != ProfileSection.MORE || !nested) select(page)
        scroll.state.heightOffset = 0f
    }
    Column(Modifier.fillMaxSize().nestedScroll(scroll.nestedScrollConnection)) {
        Column(Modifier.clipToBounds().layout { measurable, constraints ->
            val header = measurable.measure(constraints)
            val offset = scroll.state.heightOffset.roundToInt().coerceIn(-header.height, 0)
            layout(header.width, header.height + offset) { header.placeRelative(0, offset) }
        }.onSizeChanged { scroll.state.heightOffsetLimit = -it.height.toFloat() }) {
            ProfileTop(identity, photo, photoReady, onAssistant, onSettings, onPhoto, onEdit)
        }
        ProfileTabs(tabs, pager.currentPage) { index ->
            select(tabs[index])
            pager.requestScrollToPage(index)
        }
        HorizontalPager(pager, Modifier.weight(1f), verticalAlignment = Alignment.Top) { index ->
            val tab = tabs[index]
            val child = tab == ProfileSection.MORE && nested
            Column(Modifier.fillMaxSize()) {
                if (child) ProfileBackTitle(section.label) { select(ProfileSection.MORE) }
                val destination = if (child) section else tab
                if (destination == ProfileSection.MORE) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(Spacing.page),
                        verticalArrangement = Arrangement.spacedBy(Spacing.gap)) {
                        hidden.forEach { item ->
                            ProfileRow(item.icon, item.label, onClick = { select(item) })
                        }
                        CustomizeRow(onCustomize)
                    }
                } else content(destination) { target ->
                    select(target)
                    pager.requestScrollToPage(if (target in hidden) tabs.lastIndex else tabs.indexOf(target))
                }
            }
        }
    }
}

@Composable
internal fun ProfileBackTitle(@StringRes label: Int, back: () -> Unit) = ProfileBackTitle(stringResource(label), back)

@Composable
internal fun ProfileBackTitle(label: String, back: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = back) {
            Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.profile_back))
        }
        Heading(label, compact = true)
    }
}

@Composable
internal fun ProfileTabs(tabs: List<ProfileSection>, currentPage: Int, suggestions: Boolean = false, onSelect: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth()
        .background(colors.surfaceContainer, CircleShape).padding(Spacing.small).selectableGroup(),
        verticalAlignment = Alignment.CenterVertically) {
        tabs.forEachIndexed { index, tab ->
            val selected = index == currentPage
            val label = stringResource(if (suggestions && tab == ProfileSection.FAVORITES) R.string.route_suggestions else tab.label)
            val tabModifier = when {
                selected -> Modifier.weight(2f).background(colors.primaryContainer, CircleShape)
                LocalDensity.current.fontScale > 1.2f -> Modifier.size(48.dp)
                else -> Modifier.weight(1f)
            }
            Row(tabModifier.heightIn(min = 48.dp).clip(CircleShape).selectable(selected, role = Role.Tab) {
                onSelect(index)
            }, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(tab.icon), if (selected) null else label,
                    tint = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant)
                if (selected) Text(label, Modifier.padding(horizontal = 6.dp),
                    style = MaterialTheme.typography.titleSmall, color = colors.onPrimaryContainer)
            }
        }
    }
}

@ScreenPreview
@Composable
private fun ProfileHomePreview() = DesignPreview {
    val pinned = ProfileSection.pinned(null)
    ProfilePages(Samples.identity, null, true, pinned + ProfileSection.MORE, ProfileSection.available - pinned,
        ProfileSection.STATISTICS, {}, {}, {}, {}, {}, {}) { _, _ -> DashboardSample() }
}
