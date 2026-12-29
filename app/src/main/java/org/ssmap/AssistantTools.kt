package org.ssmap

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

internal fun assistantTools() = JSONArray().put(JSONObject("""
    {"type":"function","function":{"name":"consulter",
    "description":"Consulter les données sportives locales. statistiques pour les totaux, sorties pour les détails, comparaison pour deux périodes, progression pour une évolution, records pour les records personnels historiques.",
    "parameters":{"type":"object","properties":{
        "rubrique":{"type":"string","enum":[${Lookup.entries.joinToString { JSONObject.quote(it.name) }}]},
        "sport":{"type":"string","enum":["CYCLING","RUNNING","WALKING","tous"]},
        "debut":{"type":"string","description":"AAAA-MM-JJ inclus, omettre pour tout l'historique"},
        "fin":{"type":"string","description":"AAAA-MM-JJ inclus"},
        "debut_reference":{"type":"string","description":"AAAA-MM-JJ pour comparaison"},
        "fin_reference":{"type":"string","description":"AAAA-MM-JJ pour comparaison"},
        "nom":{"type":"string","description":"Uniquement si un nom de sortie est cité, sinon omettre"}
    },"required":["rubrique"]}}}
"""))

internal fun toolQueries(message: JSONObject, today: LocalDate): List<AssistantQuery> {
    val calls = message.optJSONArray("tool_calls") ?: return emptyList()
    return (0 until minOf(3, calls.length())).mapNotNull { index ->
        val function = calls.optJSONObject(index)?.optJSONObject("function") ?: return@mapNotNull null
        if (function.optString("name") != "consulter") return@mapNotNull null
        val args = try { JSONObject(function.optString("arguments")) } catch (_: JSONException) { return@mapNotNull null }
        val lookup = Lookup.entries.find { it.name == args.optString("rubrique") } ?: return@mapNotNull null
        val sport = when (val code = args.optString("sport")) {
            "", "tous" -> null
            else -> Sport.entries.find { it.name == code } ?: return@mapNotNull null
        }
        fun range(suffix: String): ClosedRange<LocalDate>? {
            val start = args.optString("debut$suffix")
            val end = args.optString("fin$suffix")
            if (start.isBlank() && end.isBlank()) return null
            val from = LocalDate.parse(start)
            val through = if (end.isBlank()) today else LocalDate.parse(end)
            require(from.year in 1..9999 && through.year in 1..9999 && through >= from)
            return from..if (lookup == Lookup.objectifs) through else minOf(today, through)
        }
        try {
            AssistantQuery(lookup, sport, range(""), range("_reference"),
                if (lookup == Lookup.sorties) args.optString("nom").take(120) else "")
        } catch (_: java.time.DateTimeException) { null }
        catch (_: IllegalArgumentException) { null }
    }.distinct()
}

// Also works with providers that decline tools or return plain text instead of a call.
internal fun localQuery(question: String, today: LocalDate): AssistantQuery {
    fun normalize(value: String) = java.text.Normalizer.normalize(value.lowercase(), java.text.Normalizer.Form.NFD)
        .replace(Regex("""\p{M}+"""), "")
    val text = normalize(question)
    fun mentions(vararg words: String) = words.any { normalize(it) in text }
    val sport = when {
        mentions("vélo", "cycl") -> Sport.CYCLING
        mentions("course", "couru", "running", "jogging") -> Sport.RUNNING
        mentions("marche", "pied") -> Sport.WALKING
        else -> null
    }
    val lookup = when {
        mentions("objectif", "cible") -> Lookup.objectifs
        mentions("record") -> Lookup.records
        mentions("profil", "prénom", "mon nom", "poids", "taille", "sport favori", "pseudo") || Regex("""\bage\b""").containsMatchIn(text) -> Lookup.profil
        mentions("compar", "progress", "évol", "différence") -> Lookup.comparaison
        mentions("dernière sortie", "dernières sorties", "liste", "détail", "ma sortie", "quelles sorties") -> Lookup.sorties
        else -> Lookup.statistiques
    }
    val month = YearMonth.from(today)
    val months = java.time.Month.entries.associateBy { normalize(it.getDisplayName(TextStyle.FULL, Locale.FRENCH)) }
    val named = Regex("""\b(${months.keys.joinToString("|")})\b(?: +([12]\d{3}))?""").findAll(text).map {
        val item = YearMonth.of(it.groupValues[2].toIntOrNull() ?: today.year, months.getValue(it.groupValues[1]))
        item.atDay(1)..item.atEndOfMonth()
    }.take(2).toList()
    val year = Regex("""\b(?:19|20)\d{2}\b""").find(text)?.value?.toInt()
    val dates = when {
        named.isNotEmpty() -> named.first()
        mentions("hier") -> today.minusDays(1)..today.minusDays(1)
        mentions("aujourd") -> today..today
        mentions("semaine dernière", "semaine passée") -> StatisticsPeriod.ThisWeek.dates(today).start.let { it.minusWeeks(1)..it.minusDays(1) }
        mentions("semaine") -> StatisticsPeriod.ThisWeek.dates(today)
        mentions("mois dernier", "mois passé") && !mentions("ce mois") -> month.minusMonths(1).let { it.atDay(1)..it.atEndOfMonth() }
        mentions("ce mois", "du mois") || lookup == Lookup.comparaison -> StatisticsPeriod.ThisMonth.dates(today)
        year != null -> LocalDate.of(year, 1, 1)..LocalDate.of(year, 12, 31)
        mentions("cette année") -> StatisticsPeriod.ThisYear.dates(today)
        else -> null
    }
    val prior = when {
        named.size == 2 -> named.last()
        mentions("mois dernier") -> month.minusMonths(1).let { it.atDay(1)..it.atEndOfMonth() }
        else -> null
    }
    return AssistantQuery(lookup, sport, dates, prior)
}
