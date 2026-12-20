package org.ssmap

import android.content.SharedPreferences
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private const val PROFILE_SLOTS = 3

internal enum class ProfileSection(
    @param:StringRes @get:StringRes val label: Int,
    @param:DrawableRes @get:DrawableRes val icon: Int,
) {
    STATISTICS(R.string.dashboard_title, R.drawable.ic_statistics),
    WORKOUTS(R.string.history, R.drawable.ic_workouts),
    ROUTES(R.string.itineraries, R.drawable.ic_tab_map),
    FAVORITES(R.string.favorite_sports, R.drawable.ic_star),
    RECORDS(R.string.records, R.drawable.ic_records),
    GOALS(R.string.goals, R.drawable.ic_goals),
    MORE(R.string.profile_more, R.drawable.ic_more);

    companion object {
        val available = entries - MORE

        fun pinned(saved: String?): List<ProfileSection> {
            if (saved == null) return listOf(STATISTICS, WORKOUTS, ROUTES)
            return saved.split(',').mapNotNull { id -> available.find { it.name == id } }
                .distinct().take(PROFILE_SLOTS)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfileNavigation(
    preferences: SharedPreferences,
    content: @Composable (ProfileSection, (ProfileSection) -> Unit) -> Unit,
) {
    var pinned by remember { mutableStateOf(ProfileSection.pinned(preferences.getString("pinned", null))) }
    val tabs = pinned + ProfileSection.MORE
    val hidden = ProfileSection.available - pinned
    var section by remember {
        val saved = preferences.getString("section", null)
        mutableStateOf(ProfileSection.entries.find { it.name == saved } ?: tabs.first())
    }
    fun select(value: ProfileSection) {
        if (section == value) return
        section = value
        preferences.edit { putString("section", value.name) }
    }

    val context = LocalContext.current.applicationContext
    var identity by remember(preferences) { mutableStateOf(ProfileIdentity(preferences)) }
    var photo by remember { mutableStateOf<ProfilePhoto?>(null) }
    var photoReady by remember { mutableStateOf(false) }
    var viewer by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(context) {
        try {
            photo = withContext(Dispatchers.IO) { context.loadProfilePhoto() }
        } catch (failure: CancellationException) {
            throw failure
        } catch (_: Exception) {
            Toast.makeText(context, R.string.profile_photo_read_error, Toast.LENGTH_LONG).show()
        }
        photoReady = true
    }
    if (viewer && photoReady) ProfilePhotoViewer(photo, { viewer = false }) { photo = it }

    var editIdentity by rememberSaveable { mutableStateOf(false) }
    var settings by rememberSaveable { mutableStateOf(false) }
    var customize by rememberSaveable { mutableStateOf(false) }
    if (settings || customize) {
        val back = {
            when {
                customize -> customize = false
                editIdentity -> editIdentity = false
                else -> settings = false
            }
        }
        BackHandler(onBack = back)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.page),
            verticalArrangement = Arrangement.spacedBy(Spacing.panel)) {
            ProfileBackTitle(when {
                customize -> R.string.profile_customize
                editIdentity -> R.string.profile_identity
                else -> R.string.settings
            }, back)
            if (customize) {
                ProfileEditor(pinned, hidden) { updated ->
                    pinned = updated
                    preferences.edit { putString("pinned", updated.joinToString(",") { it.name }) }
                }
            } else if (editIdentity) {
                ProfileIdentityEditor(identity) {
                    it.save(preferences)
                    identity = it
                    editIdentity = false
                }
            } else {
                ProfileRow(R.drawable.ic_tab_profile, R.string.profile_identity) { editIdentity = true }
                CustomizeRow { customize = true }
                Heading(stringResource(R.string.appearance), compact = true)
                Column(Modifier.selectableGroup()) {
                    Appearance.entries.forEach { option ->
                        val checked = AppearanceSettings.choice == option
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .selectable(checked, role = Role.RadioButton) { AppearanceSettings.set(context, option) },
                            verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = checked, onClick = null)
                            Text(stringResource(option.label), Modifier.padding(start = 12.dp))
                        }
                    }
                }
            }
        }
        return
    }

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
            ProfileTop(identity, photo, photoReady, { settings = true }, { viewer = true }) {
                editIdentity = true
                settings = true
            }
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
                        CustomizeRow { customize = true }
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
private fun ProfileHeader(identity: ProfileIdentity, photo: ProfilePhoto?, photoReady: Boolean, openPhoto: () -> Unit, edit: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(Spacing.page), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
            val name = listOf(identity.firstName, identity.lastName).filter(String::isNotBlank).joinToString(" ")
            if (name.isNotEmpty()) Text(name, style = MaterialTheme.typography.headlineSmall,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (identity.nickname.isNotEmpty()) Text(identity.nickname, style = MaterialTheme.typography.titleSmall,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (identity.biography.isNotEmpty()) Text(identity.biography, style = MaterialTheme.typography.bodyMedium,
                maxLines = 4, overflow = TextOverflow.Ellipsis)
            if (name.isEmpty() && identity.nickname.isEmpty() && identity.biography.isEmpty()) {
                TextButton(onClick = edit) {
                    Icon(painterResource(R.drawable.ic_edit), null)
                    Text(stringResource(R.string.profile_identity), Modifier.padding(start = 8.dp))
                }
            }
        }
        IconButton(onClick = openPhoto, enabled = photoReady, modifier = Modifier.size(76.dp)) {
            val label = stringResource(R.string.profile_photo_open)
            ProfilePicture(photo, Modifier.fillMaxSize().clip(CircleShape)
                .semantics { contentDescription = label })
        }
    }
}

@Composable
internal fun ProfileBackTitle(@StringRes label: Int, back: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = back) {
            Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.profile_back))
        }
        Heading(stringResource(label), compact = true)
    }
}

@Composable
private fun CustomizeRow(onClick: () -> Unit) {
    ProfileRow(R.drawable.ic_settings, R.string.profile_customize, onClick)
}

@Composable
private fun ProfileRow(@DrawableRes icon: Int, @StringRes label: Int, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
        .background(MaterialTheme.colorScheme.surfaceContainerLow)
        .clickable(role = Role.Button, onClick = onClick).padding(Spacing.page),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.panel)) {
        Icon(painterResource(icon), null)
        Text(stringResource(label), Modifier.weight(1f))
        Icon(painterResource(R.drawable.ic_chevron_right), null)
    }
}

@Composable
private fun ProfileEditor(pinned: List<ProfileSection>, hidden: List<ProfileSection>,
    update: (List<ProfileSection>) -> Unit) {
    Heading(stringResource(R.string.profile_visible), compact = true)
    pinned.forEachIndexed { index, item ->
        val label = stringResource(item.label)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f))
            fun move(to: Int) = update(pinned.toMutableList().apply { add(to, removeAt(index)) })
            IconButton(enabled = index > 0, onClick = { move(index - 1) }) {
                Icon(painterResource(R.drawable.ic_chevron_right), stringResource(R.string.profile_move_up, label),
                    Modifier.rotate(-90f))
            }
            IconButton(enabled = index < pinned.lastIndex, onClick = { move(index + 1) }) {
                Icon(painterResource(R.drawable.ic_chevron_right), stringResource(R.string.profile_move_down, label),
                    Modifier.rotate(90f))
            }
            IconButton(onClick = { update(pinned - item) }) {
                Icon(painterResource(R.drawable.ic_remove), stringResource(R.string.profile_unpin, label))
            }
        }
    }
    if (hidden.isNotEmpty()) Heading(stringResource(R.string.profile_in_more), compact = true)
    hidden.forEach { item ->
        val label = stringResource(item.label)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f))
            IconButton(enabled = pinned.size < PROFILE_SLOTS, onClick = { update(pinned + item) }) {
                Icon(painterResource(R.drawable.ic_add), stringResource(R.string.profile_pin, label))
            }
        }
    }
}

@Composable
private fun ProfileTabs(tabs: List<ProfileSection>, currentPage: Int, onSelect: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth()
        .background(colors.surfaceContainer, CircleShape).padding(Spacing.small).selectableGroup(),
        verticalAlignment = Alignment.CenterVertically) {
        tabs.forEachIndexed { index, tab ->
            val selected = index == currentPage
            val label = stringResource(tab.label)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfileTop(identity: ProfileIdentity, photo: ProfilePhoto?, photoReady: Boolean,
    settingsAction: () -> Unit, openPhoto: () -> Unit, edit: () -> Unit) {
    TopAppBar(
        title = { Heading(stringResource(R.string.tab_profile)) },
        actions = {
            IconButton(onClick = settingsAction) {
                Icon(painterResource(R.drawable.ic_gear), stringResource(R.string.settings))
            }
        },
        windowInsets = WindowInsets(0),
    )
    ProfileHeader(identity, photo, photoReady, openPhoto, edit)
}

@ScreenPreview
@Composable
private fun ProfileHomePreview() = DesignPreview {
    Column {
        ProfileTop(Samples.identity, null, true, {}, {}, {})
        ProfileTabs(ProfileSection.pinned(null) + ProfileSection.MORE, 0) {}
        DashboardSample()
    }
}

@ComponentPreview
@Composable
private fun EmptyProfilePreview() = DesignPreview {
    ProfileHeader(Samples.identity.copy(firstName = "", lastName = "", nickname = "", biography = ""), null, true, {}, {})
}

@ComponentPreview
@Composable
private fun ProfileSettingsPreview() = DesignPreview {
    Column {
        ProfileBackTitle(R.string.settings) {}
        ProfileRow(R.drawable.ic_tab_profile, R.string.profile_identity) {}
        CustomizeRow {}
    }
}

@ComponentPreview
@Composable
private fun ProfileSectionsPreview() = DesignPreview {
    val pinned = ProfileSection.pinned(null)
    Column { ProfileEditor(pinned, ProfileSection.available - pinned) {} }
}
