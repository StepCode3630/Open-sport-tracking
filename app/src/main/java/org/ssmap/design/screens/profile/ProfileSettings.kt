package org.ssmap.design.screens.profile

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.mutableStateOf
import java.util.Locale
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.ssmap.*
import org.ssmap.design.components.Heading
import org.ssmap.design.components.MapSettings
import org.ssmap.design.preview.ComponentPreview
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.Samples
import org.ssmap.design.theme.Spacing

@Composable
internal fun ProfileSettings(
    identity: ProfileIdentity, pinned: List<ProfileSection>, hidden: List<ProfileSection>,
    customize: Boolean, editIdentity: Boolean, appearance: Appearance, back: () -> Unit,
    onEdit: () -> Unit, onCustomize: () -> Unit, onAppearance: (Appearance) -> Unit,
    onPin: (List<ProfileSection>) -> Unit, onIdentity: (ProfileIdentity) -> Unit,
    onReview: () -> Unit, onCommunityLink: (CommunityLink) -> Unit, archive: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.page),
        verticalArrangement = Arrangement.spacedBy(Spacing.panel)) {
        ProfileBackTitle(when {
            customize -> R.string.profile_customize
            editIdentity -> R.string.profile_identity
            else -> R.string.settings
        }, back)
        if (customize) {
            ProfileEditor(pinned, hidden, onPin)
        } else if (editIdentity) {
            ProfileIdentityEditor(identity, onIdentity)
        } else {
            ProfileRow(R.drawable.ic_tab_profile, R.string.profile_identity, onEdit)
            CustomizeRow(onCustomize)
            LanguageRow()
            ProfileRow(R.drawable.ic_info, R.string.intro_review, onReview)
            Heading(stringResource(R.string.app_theme), compact = true)
            Column(Modifier.selectableGroup()) {
                Appearance.entries.forEach { option ->
                    val checked = appearance == option
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .selectable(checked, role = Role.RadioButton) { onAppearance(option) },
                        verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = checked, onClick = null)
                        Text(stringResource(option.label), Modifier.padding(start = 12.dp))
                    }
                }
            }
            Heading(stringResource(R.string.recording_map_appearance), compact = true)
            MapSettings()
            archive()
            val showPrivacy = remember { mutableStateOf(false) }
            ProfileRow(R.drawable.ic_info, R.string.privacy_policy, { showPrivacy.value = true })
            if (showPrivacy.value) {
                val resources = LocalResources.current
                val policy = remember(resources) {
                    resources.openRawResource(R.raw.privacy).bufferedReader().use { it.readText().trim() }
                }
                AlertDialog(
                    onDismissRequest = { showPrivacy.value = false },
                    title = { Text(stringResource(R.string.privacy_policy)) },
                    text = {
                        SelectionContainer {
                            Text(policy, Modifier.verticalScroll(rememberScrollState()))
                        }
                    },
                    confirmButton = {
                        TextButton({ showPrivacy.value = false }) { Text(stringResource(R.string.itinerary_close)) }
                    },
                )
            }
            Heading(stringResource(R.string.community_title), compact = true)
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
                ProfileRow(R.drawable.ic_star_outline, R.string.community_star, { onCommunityLink(CommunityLink.STAR) })
                ProfileRow(R.drawable.ic_info, R.string.community_bug, { onCommunityLink(CommunityLink.BUG) })
                ProfileRow(R.drawable.ic_add, R.string.community_feature, { onCommunityLink(CommunityLink.FEATURE) })
                ProfileRow(R.drawable.ic_intro_code, R.string.community_source, { onCommunityLink(CommunityLink.SOURCE) })
            }
        }
    }
}

@Composable
internal fun LanguageRow(button: @Composable (String, () -> Unit) -> Unit = { label, choose ->
    ProfileRow(R.drawable.ic_settings, R.string.app_language, choose, label)
}) {
    fun Locale.displayLabel() = getDisplayLanguage(this).replaceFirstChar { it.uppercase() }
    val activity = LocalActivity.current
    val open = remember { mutableStateOf(false) }
    val language = appLocale
    button(language.displayLabel()) { open.value = true }
    if (open.value) {
        AlertDialog(
            onDismissRequest = { open.value = false },
            title = { Text(stringResource(R.string.language_picker)) },
            text = {
                Column(Modifier.selectableGroup()) {
                    for (locale in listOf(Locale.FRENCH, Locale.ENGLISH)) {
                        val selected = language == locale
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .selectable(selected, role = Role.RadioButton) {
                                open.value = false
                                activity?.chooseLanguage(locale)
                            }, verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected, onClick = null)
                            Text(locale.displayLabel(),
                                Modifier.padding(start = 12.dp))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { open.value = false }) { Text(stringResource(R.string.itinerary_close)) }
            },
        )
    }
}

@Composable
internal fun ArchiveConfirmation(plan: ArchivePlan, decide: (Boolean) -> Unit) {
    AlertDialog(
        onDismissRequest = { decide(false) },
        title = { Text(stringResource(R.string.archive_restore)) },
        text = {
            Text(stringResource(R.string.archive_summary, plan.newWorkouts, plan.newRoutes,
                plan.workouts.size - plan.newWorkouts, plan.routes.size - plan.newRoutes),
                Modifier.verticalScroll(rememberScrollState()))
        },
        confirmButton = {
            if (plan.total > 0) TextButton(onClick = { decide(true) }) {
                Text(stringResource(R.string.archive_confirm))
            } else TextButton(onClick = { decide(false) }) { Text(stringResource(R.string.itinerary_close)) }
        },
        dismissButton = {
            if (plan.total > 0) TextButton(onClick = { decide(false) }) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@ComponentPreview
@Composable
private fun ArchiveConfirmationPreview() = DesignPreview {
    ArchiveConfirmation(ArchivePlan(listOf(true, false), listOf(true))) {}
}

@Composable
internal fun ArchiveSettings(busy: Boolean, message: String?, export: () -> Unit, restore: () -> Unit, strava: () -> Unit) {
    Heading(stringResource(R.string.archive_title), compact = true)
    Text(stringResource(R.string.archive_contents), style = MaterialTheme.typography.bodyMedium)
    Text(stringResource(R.string.archive_merge), style = MaterialTheme.typography.bodyMedium)
    if (busy || message != null) {
        Text(if (busy) stringResource(R.string.archive_busy) else message.orEmpty(),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    }
    if (!busy) {
        ProfileRow(R.drawable.ic_download, R.string.archive_export, export)
        ProfileRow(R.drawable.ic_add, R.string.archive_restore, restore)
        Heading(stringResource(R.string.strava_title), compact = true)
        Text(stringResource(R.string.strava_help), style = MaterialTheme.typography.bodyMedium)
        ProfileRow(R.drawable.ic_add, R.string.strava_open, strava)
    }
}

@Composable
internal fun CustomizeRow(onClick: () -> Unit) {
    ProfileRow(R.drawable.ic_settings, R.string.profile_customize, onClick)
}

@Composable
internal fun ProfileRow(@DrawableRes icon: Int, @StringRes label: Int, onClick: () -> Unit, value: String? = null) {
    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
        .background(MaterialTheme.colorScheme.surfaceContainerLow)
        .clickable(role = Role.Button, onClick = onClick).padding(Spacing.page),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.panel)) {
        Icon(painterResource(icon), null)
        Text(stringResource(label), Modifier.weight(1f))
        if (value != null) Text(value)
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

@ComponentPreview
@Composable
private fun ProfileSettingsPreview() = DesignPreview {
    ProfileSettings(Samples.identity, ProfileSection.pinned(null), emptyList(), false, false,
        Appearance.SYSTEM, {}, {}, {}, {}, {}, {}, {}, {}) { ArchiveSettings(false, null, {}, {}, {}) }
}

@ComponentPreview
@Composable
private fun ProfileSectionsPreview() = DesignPreview {
    val pinned = ProfileSection.pinned(null)
    Column { ProfileEditor(pinned, ProfileSection.available - pinned) {} }
}

@Composable
internal fun StravaConfirmation(rows: List<StravaRow>, decide: (Set<Int>) -> Unit) {
    val selected = remember(rows) {
        mutableStateMapOf<Int, Unit>().apply {
            rows.forEachIndexed { index, row -> if (row.selectedByDefault) put(index, Unit) }
        }
    }
    val count = selected.size
    AlertDialog(
        onDismissRequest = { decide(emptySet()) },
        title = { Text(stringResource(R.string.strava_title)) },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(Spacing.panel)) {
                item {
                    Text(stringResource(R.string.strava_summary, count, selected.keys.count { !rows[it].gps },
                        rows.count { it.match != null }, rows.count { it.unreadable != null },
                        rows.count { it.workout == null && it.unreadable == null }))
                }
                items(rows.size) { index ->
                    val row = rows[index]
                    val checked = index in selected
                    val modifier = if (row.workout == null) Modifier else Modifier.fillMaxWidth()
                        .toggleable(checked, role = Role.Checkbox) {
                            if (it) selected[index] = Unit else selected.remove(index)
                        }
                    Row(modifier) {
                        if (row.workout != null) Checkbox(checked, onCheckedChange = null, modifier = Modifier.padding(end = 8.dp))
                        Column {
                            Text(row.title, style = MaterialTheme.typography.titleSmall)
                            Text(listOf(row.date, row.type).filter { it.isNotBlank() }.joinToString(" · "))
                            val workout = row.workout
                            if (workout != null) {
                                Text(listOf(stringResource(workout.sport.label), distance(workout.distanceMeters),
                                    workoutDuration(workout)).joinToString(" · "))
                            }
                            if (row.unreadable != null) Text(stringResource(R.string.strava_unreadable, row.unreadable),
                                color = MaterialTheme.colorScheme.error)
                            Text(stringResource(when {
                                workout == null -> R.string.strava_excluded
                                row.gps -> R.string.strava_gps
                                else -> R.string.strava_no_gps
                            }))
                            row.match?.let { match ->
                                val source = if (match.id == 0L) R.string.strava_zip_match else R.string.strava_history_match
                                Text(stringResource(source, match.name.ifBlank { stringResource(match.sport.label) },
                                    workoutDate(match.startedAt), distance(match.distanceMeters)),
                                    color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (rows.any { it.workout != null }) TextButton(enabled = count > 0, onClick = { decide(selected.keys.toSet()) }) { Text(stringResource(R.string.strava_confirm, count)) }
            else TextButton(onClick = { decide(emptySet()) }) { Text(stringResource(R.string.itinerary_close)) }
        },
        dismissButton = {
            if (rows.any { it.workout != null }) TextButton(onClick = { decide(emptySet()) }) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@ComponentPreview
@Composable
private fun StravaConfirmationPreview() = DesignPreview {
    StravaConfirmation(listOf(StravaRow("Sortie du matin", "Gravel Ride", "May 3, 2024",
        Workout(sport = Sport.CYCLING, startedAt = 0), match = StravaStart(1, Sport.CYCLING, 0, "Lac", 1200.0), unreadable = "activities/1.fit"))) {}
}
