package org.ssmap

import android.content.SharedPreferences
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.edit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.ssmap.design.screens.profile.ProfilePages
import org.ssmap.design.screens.profile.ProfileSettings

internal const val PROFILE_SLOTS = 3

internal enum class CommunityLink(val path: String) {
    STAR(""),
    BUG("/issues/new?template=bug_report.yml"),
    FEATURE("/issues/new?template=feature_request.yml"),
    SOURCE("/tree/main"),
}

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
    var review by rememberSaveable { mutableStateOf(false) }
    if (review) {
        Dialog(onDismissRequest = {}, properties = DialogProperties(usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false)) {
            BackHandler { review = false }
            OnboardingRoute { review = false }
        }
    }
    if (settings || customize) {
        val urls = LocalUriHandler.current
        val back = {
            when {
                customize -> customize = false
                editIdentity -> editIdentity = false
                else -> settings = false
            }
        }
        BackHandler(onBack = back)
        ProfileSettings(identity, pinned, hidden, customize, editIdentity, AppearanceSettings.choice, back,
            onEdit = { editIdentity = true }, onCustomize = { customize = true },
            onAppearance = { AppearanceSettings.set(context, it) },
            onPin = { updated ->
                pinned = updated
                preferences.edit { putString("pinned", updated.joinToString(",") { it.name }) }
            },
            onIdentity = {
                it.save(preferences)
                identity = it
                editIdentity = false
            }, onReview = { review = true }, onCommunityLink = { link ->
                try {
                    urls.openUri("https://github.com/StepCode3630/Open-sport-tracking${link.path}")
                } catch (_: IllegalArgumentException) {
                    Toast.makeText(context, R.string.community_link_error, Toast.LENGTH_LONG).show()
                }
            }, archive = { ArchiveActions() })
        return
    }

    ProfilePages(identity, photo, photoReady, tabs, hidden, section, ::select,
        onSettings = { settings = true }, onPhoto = { viewer = true },
        onEdit = { editIdentity = true; settings = true }, onCustomize = { customize = true }, content = content)
}
