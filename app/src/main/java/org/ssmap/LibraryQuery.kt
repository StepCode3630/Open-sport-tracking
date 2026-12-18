package org.ssmap

import java.io.Serializable
import java.text.Normalizer
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

internal enum class LibrarySort { DATE, NAME, DISTANCE, DURATION }

private val accents = Regex("\\p{M}+")

private fun String.searchKey() =
    Normalizer.normalize(lowercase(Locale.FRENCH), Normalizer.Form.NFD).replace(accents, "")

internal fun distanceBound(text: String): Double? =
    text.trim().replace(',', '.').toDoubleOrNull()?.times(1000)?.takeIf { it.isFinite() && it >= 0 }

internal data class LibraryQuery(
    val text: String = "",
    val favorites: Boolean = false,
    val sport: Sport? = null,
    val imported: Boolean? = null,
    val from: LocalDate? = null,
    val until: LocalDate? = null,
    val profile: ItineraryProfile? = null,
    val minimum: String = "",
    val maximum: String = "",
    val sort: LibrarySort = LibrarySort.DATE,
    val ascending: Boolean = false,
) : Serializable {
    val validDistances: Boolean get() {
        val min = distanceBound(minimum)
        val max = distanceBound(maximum)
        return (minimum.isBlank() || min != null) && (maximum.isBlank() || max != null) &&
            (min == null || max == null || min <= max)
    }

    val filtered: Boolean get() = sport != null || imported != null || from != null || until != null ||
        profile != null || minimum.isNotBlank() || maximum.isNotBlank()

    fun <T : LibraryItem> select(items: List<T>, zone: ZoneId, title: (T) -> String): List<T> {
        val start = from?.atStartOfDay(zone)?.toInstant()?.toEpochMilli()
        val end = until?.plusDays(1)?.atStartOfDay(zone)?.toInstant()?.toEpochMilli()
        val min = distanceBound(minimum)
        val max = distanceBound(maximum)
        val query = text.trim().searchKey()
        val matches = items.filter { item ->
            (!favorites || item.favorite) &&
                (min == null || item.distanceMeters >= min) && (max == null || item.distanceMeters <= max) &&
                when (item) {
                    is Workout -> (sport == null || item.sport == sport) &&
                        (imported == null || item.imported == imported) && item.matchesPeriod(start, end)
                    is ItinerarySummary -> profile == null || item.profile == profile
                } && (query.isEmpty() || query in title(item).searchKey() || query in item.description.searchKey())
        }
        // The DAO supplies newest first. Keep that order as the tie breaker.
        val order = when (sort) {
            LibrarySort.NAME -> {
                val names = matches.associate { it.id to title(it).searchKey() }
                compareBy<T> { names[it.id] }
            }
            LibrarySort.DISTANCE -> compareBy<T> { it.distanceMeters }
            LibrarySort.DURATION -> {
                val times = if (ascending) naturalOrder<Long>() else reverseOrder<Long>()
                return matches.sortedWith(compareBy(nullsLast(times)) { (it as? Workout)?.measuredActiveMillis })
            }
            LibrarySort.DATE -> return if (ascending) matches.asReversed() else matches
        }
        return matches.sortedWith(if (ascending) order else order.reversed())
    }
}
