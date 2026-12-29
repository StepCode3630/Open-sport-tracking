package org.ssmap

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.round
import kotlin.math.roundToLong

internal enum class Lookup { profil, statistiques, sorties, objectifs, records, comparaison, progression }

internal data class AssistantQuery(
    val lookup: Lookup,
    val sport: Sport? = null,
    val dates: ClosedRange<LocalDate>? = null,
    val previous: ClosedRange<LocalDate>? = null,
    val name: String = "",
)

private fun Double.rounded() = round(this * 1000) / 1000
private fun Double.km() = (this / 1000).rounded()
private fun formatSeconds(seconds: Long) = "${seconds / 3600}h ${seconds / 60 % 60}min ${seconds % 60}s"

internal fun goalSummary(progress: GoalProgress, today: LocalDate): Map<String, Any> {
    val goal = progress.goal
    val target = goal.target
    fun format(n: Double): Any = when (target.metric) {
        GoalMetric.DISTANCE -> n.km()
        GoalMetric.ACTIVE_TIME -> formatSeconds((n / 1000).roundToLong())
        else -> n.rounded()
    }
    val unit = when (target.metric) {
        GoalMetric.DISTANCE -> "distance_km"
        GoalMetric.ACTIVE_TIME -> "temps_actif"
        GoalMetric.ASCENT -> "dénivelé_positif_m"
        GoalMetric.WORKOUTS -> "sorties"
        GoalMetric.ACTIVE_DAYS -> "jours_actifs"
    }
    val state = when {
        goal.pendingDay != null -> "en attente"
        goal.result != null -> "terminé"
        goal.month > YearMonth.from(today) -> "à venir"
        else -> "en cours"
    }
    return buildMap {
        put("mois", goal.month.toString())
        put("sport", target.sport?.name ?: "tous")
        put("état", state)
        put("mesure", unit)
        put("réalisé", format(progress.value))
        put("cible", format(target.amount))
        put("reste", format((target.amount - progress.value).coerceAtLeast(0.0)))
        put("pourcentage", (progress.value / target.amount * 100).rounded())
        if (state == "en cours" && goal.month == YearMonth.from(today)) {
            put("jours_après_aujourd'hui", today.lengthOfMonth() - today.dayOfMonth)
            put("projection_linéaire_fin_de_mois", format(progress.value / today.dayOfMonth * today.lengthOfMonth()))
        }
    }
}

private fun recordSummary(record: PersonalRecord): Map<String, Any> = with(record) {
    val (label, score) = when (event) {
        RecordEvent.LongestDistance -> "distance_km" to value.toDouble().km()
        RecordEvent.LongestActiveTime -> "temps_actif" to formatSeconds(value)
        RecordEvent.GreatestAscent -> "dénivelé_positif_m" to value
        is RecordEvent.Fastest -> "temps_sur_${event.meters.km()}km" to formatSeconds(value)
        is RecordEvent.Farthest -> "km_en_${formatSeconds(event.millis / 1000)}" to value.toDouble().km()
    }
    mapOf("sport" to sport.name, "date" to Instant.ofEpochMilli(startedAt).atZone(ZoneId.systemDefault()).toLocalDate().toString(),
        label to score)
}

internal fun activitySummary(rows: List<ActivityStatistics>, extra: Double = 0.0): Map<String, Any?> {
    val total = rows.fold(ActivityTotals()) { sum, row -> sum.add(row.workout, row.track) }
    val performance = SportPerformance(rows)
    val days = rows.map { it.departure.toLocalDate() }.distinct()
    var streak = 0
    var best = 0
    for ((index, day) in days.withIndex()) {
        streak = if (days.getOrNull(index - 1)?.plusDays(1) == day) streak + 1 else 1
        best = maxOf(best, streak)
    }
    return buildMap {
        put("sorties_datées", total.count)
        put("distance_km", (total.distanceMeters + extra).km())
        if (extra > 0) put("dont_km_sans_date", extra.km())
        put("temps_actif_connu", total.activeMillis?.let { formatSeconds(it / 1000) })
        put("dénivelé_positif_connu_m", total.gainMeters?.rounded())
        put("jours_actifs", days.size)
        put("meilleure_série_jours", best)
        put("vitesse_moyenne_km_h", performance.averageMetersPerSecond?.let { (it * 3.6).rounded() })
        put("allure_par_km", performance.averageSecondsPerKm?.let { formatSeconds(it.roundToLong()) })
        if (rows.isNotEmpty()) put("km_par_sortie_datée", (total.distanceMeters / rows.size).km())
    }
}

internal class AssistantContext(
    private val profile: ProfileIdentity,
    private val history: StatisticsHistory,
    private val goals: suspend () -> List<GoalProgress>,
    val today: LocalDate,
) {
    private var cached: PeriodStatistics? = null

    suspend fun read(query: AssistantQuery): Map<String, Any?> = with(query) {
        val sports = sport?.let { listOf(it) } ?: Sport.entries
        val month = YearMonth.from(today)
        when (lookup) {
            Lookup.profil -> return mapOf("prénom" to profile.firstName, "nom" to profile.lastName,
                "pseudo" to profile.nickname, "bio" to profile.biography.take(1000),
                "naissance" to profile.birthDate?.toString(), "âge" to profile.birthDate?.let { profileAge(it, today) },
                "taille_cm" to profile.heightCm, "poids_kg" to profile.weightKg, "sport_favori" to profile.favoriteSport?.name)
            Lookup.objectifs -> {
                val selected = goals().filter { (sport == null || it.goal.target.sport == sport) &&
                    (dates == null || it.goal.month in YearMonth.from(dates.start)..YearMonth.from(dates.endInclusive)) }
                    .sortedBy { kotlin.math.abs(ChronoUnit.MONTHS.between(month, it.goal.month)) }
                return mapOf("nombre" to selected.size, "objectifs" to selected.take(30).map { goalSummary(it, today) })
            }
            Lookup.records -> return mapOf("records_personnels_standard_historique" to sports.flatMap { item ->
                history.records(item).values.map { recordSummary(it.last()) }
            })
            else -> Unit
        }
        val stats = cached ?: history.calculate(StatisticsPeriod.AllTime, today = today).also { cached = it }
        val matching = stats.activities.filter { it.workout.sport in sports &&
            (name.isBlank() || it.workout.name.contains(name, ignoreCase = true)) }
        fun rows(range: ClosedRange<LocalDate>?) =
            if (range == null) matching else matching.filter { it.departure.toLocalDate() in range }
        fun summary(range: ClosedRange<LocalDate>?): Map<String, Any?> {
            val selected = rows(range)
            val extra = if (range == null) stats.undated.filter { it.sport in sports }.sumOf { it.distanceMeters } else 0.0
            val from = range?.start ?: selected.firstOrNull()?.departure?.toLocalDate()
            val end = range?.endInclusive ?: today
            return buildMap {
                put("du", from?.toString() ?: "début")
                put("au", end.toString())
                putAll(activitySummary(selected, extra))
                if (from != null && from <= end) {
                    val daily = selected.sumOf { it.workout.distanceMeters } / (ChronoUnit.DAYS.between(from, end) + 1)
                    put("km_par_7_jours", (daily * 7).km())
                    put("km_par_30_jours", (daily * 30).km())
                }
            }
        }
        return buildMap {
            put("sport", sport?.name ?: "tous")
            when (lookup) {
                Lookup.sorties -> {
                    val found = rows(dates)
                    put("nombre_total_datées", found.size)
                    if (found.size == 2) {
                        val first = found.first().workout
                        val last = found.last().workout
                        put("écart_km_plus_récente_moins_ancienne", (last.distanceMeters - first.distanceMeters).km())
                    }
                    put("dernières_sorties", found.takeLast(30).map { row ->
                        val speed = SportPerformance(listOf(row)).averageMetersPerSecond
                        mapOf("nom" to row.workout.name.take(120), "date" to row.departure.toLocalDate().toString(),
                            "heure" to row.departure.toLocalTime().withNano(0).toString(),
                            "vitesse_moyenne_km_h" to speed?.let { (it * 3.6).rounded() },
                            "sport" to row.workout.sport.name, "distance_km" to row.workout.distanceMeters.km(),
                            "temps_actif" to row.workout.measuredActiveMillis?.let { formatSeconds(it / 1000) },
                            "dénivelé_positif_m" to row.track.gainMeters?.rounded())
                    })
                }
                Lookup.comparaison, Lookup.progression -> {
                    val current = dates ?: StatisticsPeriod.ThisMonth.dates(today)
                    val prior = previous ?: current.start.minusDays(ChronoUnit.DAYS.between(current.start, current.endInclusive) + 1)..current.start.minusDays(1)
                    put("référence", summary(prior))
                    put("période", summary(current))
                    val before = rows(prior).sumOf { it.workout.distanceMeters }
                    val after = rows(current).sumOf { it.workout.distanceMeters }
                    put("écart_km", (after - before).km())
                    if (before > 0) put("variation_distance_pourcent", ((after - before) * 100 / before).rounded())
                }
                else -> put("statistiques", summary(dates))
            }
        }
    }
}
