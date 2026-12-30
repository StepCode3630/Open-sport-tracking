package org.ssmap

import android.content.Context
import android.content.Intent
import androidx.activity.compose.LocalActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import org.ssmap.design.screens.onboarding.OnboardingScreen

@Composable
internal fun FirstLaunch(
    preferences: OnboardingPreferences,
    workouts: Flow<SavedWorkouts>,
    routes: Flow<List<ItinerarySummary>>,
    pendingAction: Boolean,
    existingSettings: () -> Boolean,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val app = context.applicationContext as TrackingApp
    var show by remember { mutableStateOf<Boolean?>(if (preferences.complete || pendingAction) false else null) }
    LaunchedEffect(Unit) {
        if (show != null) return@LaunchedEffect
        val saved = workouts.first()
        if (saved.open != null || app.liveRecording.value != null) {
            preferences.finish(null)
            show = false
            return@LaunchedEffect
        }
        // A failed read cannot establish that the library is empty.
        val itineraries = routes.catch { if (it !is Exception) throw it }.firstOrNull()
        if (saved.readFailed || itineraries == null) {
            show = false
            return@LaunchedEffect
        }
        @Suppress("DEPRECATION")
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        val existing = existingSettings() || info.lastUpdateTime > info.firstInstallTime ||
            saved.history.isNotEmpty() || itineraries.isNotEmpty()
        show = shouldIntroduce(preferences.complete, preferences.started,
            app.liveRecording.value != null, existing)
        if (show == true) preferences.save(preferences.page, preferences.sports)
        else preferences.finish(null)
    }
    when (show) {
        null -> Unit
        false -> content()
        true -> TrackingTheme {
            OnboardingRoute(preferences) { show = false }
        }
    }
}

@Composable
internal fun OnboardingRoute(preferences: OnboardingPreferences? = null, close: () -> Unit) {
    val activity = checkNotNull(LocalActivity.current)
    val review = preferences == null
    var page by rememberSaveable { mutableIntStateOf(preferences?.page ?: 0) }
    var sports by rememberSaveable {
        mutableStateOf<List<Sport>>(preferences?.sports ?:
            OnboardingPreferences(activity.getPreferences(Context.MODE_PRIVATE)).favorites.toList())
    }
    Surface(color = MaterialTheme.colorScheme.background) {
        ArchiveActions { busy, message, _, restore, strava ->
            OnboardingScreen(page, sports, review, onPage = {
                page = it
                preferences?.save(page, sports)
            }, toggle = { sport ->
                sports = if (sport in sports) sports - sport else sports + sport
                preferences?.save(page, sports)
            }, play = {
                activity.startActivity(Intent(activity, ReplayActivity::class.java).putExtra(ReplayActivity.DEMO, true))
            }, busy = busy, message = message, restore = restore, strava = strava, finish = {
                preferences?.finish(sports.takeIf { preferences.choseSports })
                close()
            })
        }
    }
}
