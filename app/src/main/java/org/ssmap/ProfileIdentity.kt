package org.ssmap

import android.annotation.SuppressLint
import android.app.DatePickerDialog
import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.view.ContextThemeWrapper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import java.time.LocalDate
import java.time.Period
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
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

private fun profileDate(value: String?): LocalDate? =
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

@Composable
internal fun ProfileIdentityEditor(identity: ProfileIdentity, save: (ProfileIdentity) -> Unit) {
    var firstName by rememberSaveable { mutableStateOf(identity.firstName) }
    var lastName by rememberSaveable { mutableStateOf(identity.lastName) }
    var nickname by rememberSaveable { mutableStateOf(identity.nickname) }
    var biography by rememberSaveable { mutableStateOf(identity.biography) }
    var birthDateText by rememberSaveable { mutableStateOf(identity.birthDate?.toString()) }
    var height by rememberSaveable { mutableStateOf(identity.heightCm?.toString().orEmpty().replace('.', ',')) }
    var weight by rememberSaveable { mutableStateOf(identity.weightKg?.toString().orEmpty().replace('.', ',')) }
    var sport by rememberSaveable { mutableStateOf(identity.favoriteSport) }
    var sportsOpen by rememberSaveable { mutableStateOf(false) }
    val birthDate = profileDate(birthDateText)
    val heightCm = profileMeasurement(height)
    val weightKg = profileMeasurement(weight)
    val invalidHeight = height.isNotBlank() && heightCm == null
    val invalidWeight = weight.isNotBlank() && weightKg == null
    val context = LocalContext.current
    val today = LocalDate.now()
    val age = birthDate?.let { profileAge(it, today) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.profile_optional), style = MaterialTheme.typography.bodyMedium)
        OutlinedTextField(firstName, { firstName = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(stringResource(R.string.profile_first_name)) })
        OutlinedTextField(lastName, { lastName = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(stringResource(R.string.profile_last_name)) })
        OutlinedTextField(nickname, { nickname = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(stringResource(R.string.profile_nickname)) })
        OutlinedTextField(biography, { biography = it }, Modifier.fillMaxWidth(), minLines = 2, maxLines = 4,
            label = { Text(stringResource(R.string.profile_bio)) })
        Heading(stringResource(R.string.profile_birth_date), compact = true)
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = {
                val initial = birthDate ?: today.minusYears(25)
                DatePickerDialog(context.frenchCalendar(), { _, year, month, day ->
                    birthDateText = LocalDate.of(year, month + 1, day).toString()
                }, initial.year, initial.monthValue - 1, initial.dayOfMonth).apply {
                    datePicker.maxDate = System.currentTimeMillis()
                }.show()
            }, modifier = Modifier.weight(1f)) {
                Text(birthDate?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(Locale.FRENCH))
                    ?: stringResource(R.string.profile_choose_date))
            }
            if (birthDate != null) {
                IconButton(onClick = { birthDateText = null }) {
                    Icon(painterResource(R.drawable.ic_remove), stringResource(R.string.profile_clear_date))
                }
            }
        }
        if (age != null) Text(pluralStringResource(R.plurals.profile_age, age, age))
        OutlinedTextField(height, { height = it }, Modifier.fillMaxWidth(), isError = invalidHeight, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            label = { Text(stringResource(R.string.profile_height)) },
            supportingText = if (invalidHeight) ({ Text(stringResource(R.string.profile_measurement_error)) }) else null)
        OutlinedTextField(weight, { weight = it }, Modifier.fillMaxWidth(), isError = invalidWeight, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            label = { Text(stringResource(R.string.profile_weight)) },
            supportingText = if (invalidWeight) ({ Text(stringResource(R.string.profile_measurement_error)) }) else null)
        Heading(stringResource(R.string.profile_favorite_sport), compact = true)
        Column {
            OutlinedButton(onClick = { sportsOpen = true }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(sport?.label ?: R.string.profile_no_sport))
            }
            DropdownMenu(expanded = sportsOpen, onDismissRequest = { sportsOpen = false }) {
                (listOf(null) + Sport.entries).forEach { choice ->
                    DropdownMenuItem(text = { Text(stringResource(choice?.label ?: R.string.profile_no_sport)) },
                        onClick = { sport = choice; sportsOpen = false })
                }
            }
        }
        Button(enabled = !invalidHeight && !invalidWeight && (birthDate == null || age != null), onClick = {
            save(ProfileIdentity(firstName.trim(), lastName.trim(), nickname.trim(), biography.trim(),
                birthDate, heightCm, weightKg, sport))
        }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Text(stringResource(R.string.profile_save))
        }
    }
}

@ComponentPreview
@Composable
private fun ProfileIdentityPreview() = DesignPreview {
    Column { ProfileIdentityEditor(Samples.identity) {} }
}
