package org.ssmap

import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth

internal fun assistantContext(
    profile: ProfileIdentity,
    stats: PeriodStatistics,
    goals: List<GoalProgress>,
    today: LocalDate,
): String = buildString {
    appendLine("Date locale $today. Profil : " + JSONObject()
        .put("prénom", profile.firstName).put("nom", profile.lastName).put("pseudo", profile.nickname)
        .put("bio", profile.biography.take(1000)).put("naissance", profile.birthDate?.toString())
        .put("taille_cm", profile.heightCm).put("poids_kg", profile.weightKg)
        .put("sport_favori", profile.favoriteSport?.name ?: "non renseigné"))
    appendLine("Totaux : période, sport, sorties, mètres, temps actif en ms, D+ en m. null = inconnu.")
    val periods = mapOf(
        StatisticsPeriod.ThisWeek to "Cette semaine",
        StatisticsPeriod.ThisMonth to "Ce mois",
        StatisticsPeriod.ThisYear to "Cette année",
        StatisticsPeriod.AllTime to "Historique complet",
    )
    for ((period, label) in periods) {
        val dates = period.dates(today)
        val rows = stats.activities.filter { it.departure.toLocalDate() in dates }
        for ((sport, group) in rows.groupBy { it.workout.sport } + mapOf(null to rows)) {
            val totals = group.fold(ActivityTotals()) { sum, row -> sum.add(row.workout, row.track) }
            val extra = if (period == StatisticsPeriod.AllTime) stats.undated
                .filter { sport == null || it.sport == sport }.sumOf { it.distanceMeters } else 0.0
            val start = if (period == StatisticsPeriod.AllTime) "depuis le début" else "du ${dates.start}"
            appendLine("$label $start au $today,${sport ?: "tous"},${totals.count},${totals.distanceMeters + extra},${totals.activeMillis},${totals.gainMeters}")
        }
    }
    appendLine("Détails des 30 dernières sorties datées au maximum : date, sport, mètres, ms actives, D+ en m, nom.")
    for (row in stats.activities.takeLast(30)) with(row.workout) {
        appendLine("${row.departure.toLocalDate()},$sport,$distanceMeters,$measuredActiveMillis,${row.track.gainMeters},${JSONObject.quote(name.take(120))}")
    }
    appendLine("Objectifs mensuels (30 les plus proches) : mois, sport, mesure (m ou ms), réalisé/cible, état.")
    val month = YearMonth.from(today)
    for (progress in goals.sortedBy { kotlin.math.abs(it.goal.month.until(month, java.time.temporal.ChronoUnit.MONTHS)) }.take(30)) {
        val goal = progress.goal
        val target = goal.target
        val state = when {
            goal.pendingDay != null -> "en attente"
            goal.result != null -> "terminé"
            goal.month > month -> "à venir"
            else -> "en cours"
        }
        appendLine("${goal.month},${target.sport ?: "tous"},${target.metric},${progress.value}/${target.amount},$state")
    }
}
