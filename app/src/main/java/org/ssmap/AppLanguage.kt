package org.ssmap

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.core.content.edit
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow

internal val appLanguage = MutableStateFlow(Locale.FRENCH)
internal val appLocale get() = appLanguage.value
internal val activityFilePrefix get() = if (appLocale.language == "fr") "sortie" else "activity"
internal val decimalSeparator get() = if (appLocale.language == "fr") ',' else '.'

private val Context.languagePreferences get() = getSharedPreferences("language", Context.MODE_PRIVATE)

internal fun Context.readLanguage(): Locale {
    val system = resources.configuration.locales[0].language
    val tag = if (Build.VERSION.SDK_INT >= 33) system else languagePreferences.getString("tag", system)
    return if (tag == "fr") Locale.FRENCH else Locale.ENGLISH
}

internal fun Context.localized(): Context {
    val locale = readLanguage()
    if (resources.configuration.locales[0].language == locale.language) return this
    return createConfigurationContext(Configuration().apply { setLocale(locale) })
}

internal fun Activity.chooseLanguage(locale: Locale) {
    if (Build.VERSION.SDK_INT >= 33) {
        getSystemService(LocaleManager::class.java).applicationLocales = LocaleList(locale)
    } else {
        languagePreferences.edit { putString("tag", locale.language) }
        appLanguage.value = locale
        recreate()
    }
}
