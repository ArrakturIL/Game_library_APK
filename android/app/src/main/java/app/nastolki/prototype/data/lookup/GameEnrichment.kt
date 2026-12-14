package app.nastolki.prototype.data.lookup

import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.data.catalog.GameFields
import org.json.JSONArray
import org.json.JSONObject

internal const val ENRICHMENT_DAY = 86_400_000L
internal const val ENRICHMENT_COVER_RETRY = 7 * ENRICHMENT_DAY

internal data class EnrichmentOffer(
    val id: String,
    val from: String,
    val to: String? = null,
    val fill: GameFields? = null,
)

internal fun GameDocument.lookupKey() = "$id|$title"
internal fun GameDocument.bggNumber() = JSONObject(raw).optInt("bggId").takeIf { it in 1..10_000_000 }
internal fun coverWork(games: List<GameDocument>, tried: Map<String, Long>, now: Long) =
    games.filter { g ->
        g.deletedAt == null && g.fields().coverUrl.isBlank() &&
            tried[g.lookupKey()]?.let { now - it >= ENRICHMENT_COVER_RETRY } != false
    }.distinctBy(GameDocument::id).take(40)

internal fun titleWork(games: List<GameDocument>, skipped: Set<String>) =
    games.filter { it.deletedAt == null && it.bggNumber() == null && it.lookupKey() !in skipped }
        .sortedByDescending(GameDocument::updatedAt).map(GameDocument::title).distinct().take(150)

internal fun GameDocument.needsEnrichment(): Boolean = fields().let {
    listOf(it.minPlayers, it.minMinutes, it.minAge, it.complexity, it.categories).count(String::isBlank) >= 2
}

/** Validate just the new fields, not older fields imported by another client. */
internal fun emptyEnrichment(g: GameFields, info: GameFields?): GameFields? {
    if (info == null) return null
    fun number(existing: String, candidate: String, range: IntRange) =
        candidate.toIntOrNull()?.takeIf { existing.isBlank() && it in range }?.toString().orEmpty()
    fun pair(lo: String, hi: String, newLo: String, newHi: String, range: IntRange): Pair<String, String> {
        val a = number(lo, newLo, range)
        val b = number(hi, newHi, range)
        val effectiveLo = (lo.ifBlank { a }).toIntOrNull()
        val effectiveHi = (hi.ifBlank { b }).toIntOrNull()
        return if (effectiveLo != null && effectiveHi != null && effectiveLo > effectiveHi) "" to "" else a to b
    }
    val players = pair(g.minPlayers, g.maxPlayers, info.minPlayers, info.maxPlayers, 1..100)
    val minutes = pair(g.minMinutes, g.maxMinutes, info.minMinutes, info.maxMinutes, 1..6000)
    return GameFields(
        year = number(g.year, info.year, 1800..2100),
        coverUrl = info.coverUrl.takeIf { g.coverUrl.isBlank() }.orEmpty(),
        minPlayers = players.first, maxPlayers = players.second,
        minMinutes = minutes.first, maxMinutes = minutes.second,
        minAge = number(g.minAge, info.minAge, 1..99),
        complexity = info.complexity.toDoubleOrNull()?.takeIf { g.complexity.isBlank() && it in 1.0..5.0 }?.toString().orEmpty(),
        categories = info.categories.takeIf { g.categories.isBlank() }.orEmpty(),
    ).takeUnless { it == GameFields() }
}

internal fun EnrichmentOffer.current(game: GameDocument): EnrichmentOffer? {
    if (id != game.id || from != game.title || game.deletedAt != null) return null
    val to = to?.trim()?.takeIf { it.length in 1..240 && it != from }
    val fill = emptyEnrichment(game.fields(), fill)
    return if (to != null || fill != null) copy(to = to, fill = fill) else null
}

/** Called against the latest owned row inside its Room transaction. */
internal fun applyEnrichment(game: GameDocument, offer: EnrichmentOffer, now: Long): GameDocument? {
    val effective = offer.current(game) ?: return null
    val next = JSONObject(game.raw)
    effective.to?.let { next.put("title", it) }
    effective.fill?.let { f ->
        mapOf("year" to f.year, "minPlayers" to f.minPlayers, "maxPlayers" to f.maxPlayers,
            "minMinutes" to f.minMinutes, "maxMinutes" to f.maxMinutes, "minAge" to f.minAge).forEach { (key, value) ->
            value.toIntOrNull()?.let { next.put(key, it) }
        }
        if (f.coverUrl.isNotBlank()) next.put("coverUrl", f.coverUrl)
        f.complexity.toDoubleOrNull()?.let { next.put("complexity", it) }
        if (f.categories.isNotBlank()) next.put("categories", JSONArray(f.categories.split(',').map(String::trim).filter(String::isNotBlank).distinct()))
    }
    return GameDocument.read(next.put("updatedAt", maxOf(now, game.updatedAt + 1)).toString())
}
