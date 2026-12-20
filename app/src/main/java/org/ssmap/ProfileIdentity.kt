package org.ssmap

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.view.ContextThemeWrapper
import androidx.core.content.edit
import java.time.LocalDate
import java.time.Period
import java.util.Locale

internal data class ProfileIdentity(
    val firstName: String,
    val lastName: String,
    val nickname: String,
    val biography: String,
    val birthDate: LocalDate?,
    val heightCm: Double?,
    val weightKg: Double?,
    val favoriteSport: Sport?,
) {
    constructor(preferences: SharedPreferences) : this(
        preferences.getString("first_name", "").orEmpty(),
        preferences.getString("last_name", "").orEmpty(),
        preferences.getString("nickname", "").orEmpty(),
        preferences.getString("biography", "").orEmpty(),
        profileDate(preferences.getString("birth_date", null)),
        profileMeasurement(preferences.getString("height_cm", null).orEmpty()),
        profileMeasurement(preferences.getString("weight_kg", null).orEmpty()),
        Sport.entries.firstOrNull { it.name == preferences.getString("favorite_sport", null) },
    )

    fun save(preferences: SharedPreferences) = preferences.edit {
        putString("first_name", firstName)
        putString("last_name", lastName)
        putString("nickname", nickname)
        putString("biography", biography)
        putString("birth_date", birthDate?.toString())
        putString("height_cm", heightCm?.toString())
        putString("weight_kg", weightKg?.toString())
        putString("favorite_sport", favoriteSport?.name)
    }
}

internal fun profileDate(value: String?): LocalDate? =
    value?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

internal fun profileAge(birthDate: LocalDate, today: LocalDate): Int? =
    if (birthDate > today) null else Period.between(birthDate, today).years

internal fun profileMeasurement(value: String): Double? =
    value.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }

// The wrapper only selects French for Android's calendar resources.
@SuppressLint("AppBundleLocaleChanges")
internal fun Context.frenchCalendar() = ContextThemeWrapper(this, R.style.AppTheme).apply {
    applyOverrideConfiguration(Configuration().apply { setLocale(Locale.FRENCH) })
}
