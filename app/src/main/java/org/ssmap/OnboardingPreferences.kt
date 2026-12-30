package org.ssmap

import android.content.SharedPreferences
import androidx.core.content.edit

internal const val FAVORITE_SPORTS = "favoriteSports"
internal const val INITIAL_SPORT = "onboarding_initial_sport"
internal const val ONBOARDING_STEP = "onboarding_step"
internal const val ONBOARDING_VERSION = "onboarding_version"
private const val DRAFT = "onboarding_sports"

internal fun shouldIntroduce(
    completed: Boolean, interrupted: Boolean, unavailable: Boolean, existing: Boolean,
): Boolean = !completed && !unavailable && (interrupted || !existing)

internal fun draftSports(names: String?): List<Sport> =
    names?.split(',')?.mapNotNull { name -> Sport.entries.find { it.name == name } }?.distinct()
        ?: listOf(Sport.CYCLING)

internal class OnboardingPreferences(private val prefs: SharedPreferences) {
    val complete get() = prefs.getInt(ONBOARDING_VERSION, 0) > 0
    val started get() = prefs.contains(ONBOARDING_STEP)
    val page get() = prefs.getInt(ONBOARDING_STEP, 0).coerceIn(0, 3)
    val choseSports get() = prefs.contains(DRAFT)
    val sports get() = draftSports(prefs.getString(DRAFT, null))
    val favorites get() = Sport.entries.filter { it.name in prefs.getStringSet(FAVORITE_SPORTS, null).orEmpty() }.toSet()

    fun save(page: Int, sports: List<Sport>) = prefs.edit {
        putInt(ONBOARDING_STEP, page)
        if (page > 0) putString(DRAFT, sports.joinToString(",") { it.name })
    }

    fun finish(sports: List<Sport>?) = prefs.edit {
        if (sports != null) {
            putStringSet(FAVORITE_SPORTS, sports.map { it.name }.toSet())
            putString(INITIAL_SPORT, sports.firstOrNull()?.name)
        }
        putInt(ONBOARDING_VERSION, 1)
        remove(ONBOARDING_STEP)
        remove(DRAFT)
    }
}
