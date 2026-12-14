package app.nastolki.prototype.data.lookup

import android.content.Context
import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.data.catalog.GameFields
import app.nastolki.prototype.data.catalog.normalizeTitle
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONObject

/** Suggestions and third-party shelf covers are device-local, never shared through /api/sync. */
internal class EnrichmentCache(context: Context, accountId: String?) {
    private val prefs = context.getSharedPreferences("game_enrichment", Context.MODE_PRIVATE)
    private val scope = accountId?.let { "profile:$it:" } ?: "offline:"
    private fun read(key: String) = runCatching {
        JSONObject(prefs.getString(scope + key, "{}").orEmpty())
    }.getOrElse { JSONObject() }
    private fun write(key: String, value: JSONObject) = prefs.edit().putString(scope + key, value.toString()).apply()

    fun offers(): List<EnrichmentOffer> {
        val state = read("offers")
        return state.keys().asSequence().mapNotNull { id ->
            val row = state.optJSONObject(id) ?: return@mapNotNull null
            val from = row.optString("from").takeIf(String::isNotBlank) ?: return@mapNotNull null
            EnrichmentOffer(id, from, row.optString("to").takeIf(String::isNotBlank), row.optJSONObject("fill")?.let(GameFields::from))
        }.toList()
    }

    fun save(offers: List<EnrichmentOffer>) {
        val old = read("offers")
        val skipped = dismissed()
        for (offer in offers) {
            if ("${offer.id}|${offer.from}" in skipped) continue
            val row = JSONObject().put("from", offer.from)
            offer.to?.let { row.put("to", it) }
            offer.fill?.let { fields -> row.put("fill", JSONObject().also(fields::writeDetails)) }
            old.put(offer.id, row)
        }
        write("offers", old)
    }

    fun remove(offer: EnrichmentOffer, dismiss: Boolean) {
        if (dismiss) write("dismissed", read("dismissed").put("${offer.id}|${offer.from}", true))
        write("offers", read("offers").apply { if (optJSONObject(offer.id)?.optString("from") == offer.from) remove(offer.id) })
    }

    fun dismissed(): Set<String> = read("dismissed").keys().asSequence().toSet()
    fun tried(): Map<String, Long> = read("coverAttempts").let { data ->
        data.keys().asSequence().associateWith { data.optLong(it) }
    }

    fun markCover(game: GameDocument, now: Long) {
        val state = tried().filterValues { now - it < ENRICHMENT_COVER_RETRY }
        write("coverAttempts", JSONObject(state).put(coverRetryKey(game), now))
    }

    fun seen(game: GameDocument): String? = read("seenCovers").optString(game.lookupKey()).takeIf(String::isNotBlank)
    fun rememberSeen(game: GameDocument, url: String) {
        val state = read("seenCovers").put(game.lookupKey(), url)
        write("seenCovers", JSONObject(state.keys().asSequence().toList().takeLast(300).associateWith { state.getString(it) }))
    }

    // One daily metadata batch and at most one cover batch per account in a foreground interval.
    fun due(kind: String, interval: Long, now: Long) =
        now - prefs.getLong(scope + kind, 0L) >= interval
    fun markBatch(kind: String, now: Long) = prefs.edit().putLong(scope + kind, now).apply()
    fun afterImport() = prefs.edit().remove(scope + "infoBatch").remove(scope + "coverBatch").apply()
}

internal fun GameDocument.withCachedCover(url: String?) =
    if (url.isNullOrBlank() || fields().coverUrl.isNotBlank()) this
    else GameDocument.read(JSONObject(raw).put("coverUrl", url).toString())

private fun bggName(value: String) = normalizeTitle(value.replace(Regex("""\s*\([^)]*\)\s*$"""), "")
    .replace(Regex("""[«»"'’`:;,.!?–—-]+"""), " "))
internal fun matchesBggName(title: String, names: List<String>): Boolean {
    if (Regex("[а-яё]", RegexOption.IGNORE_CASE).containsMatchIn(title) || names.isEmpty()) return true
    val a = bggName(title)
    return names.any { name ->
        val b = bggName(name)
        a == b || a.startsWith("$b ") || b.startsWith("$a ") ||
            (minOf(a.length, b.length) >= 4 && lookupEditDistance(a, b) <= (maxOf(a.length, b.length) / 4).coerceIn(2, 4))
    }
}

internal suspend fun checkEnrichmentOffers(
    games: List<GameDocument>, api: LookupClient, cache: EnrichmentCache, imageLoads: suspend (String) -> Boolean,
    now: Long,
) {
    if (games.isEmpty() || !cache.due("infoBatch", ENRICHMENT_DAY, now)) return
    val skipped = cache.dismissed()
    val eligible = games.filter { it.deletedAt == null && it.lookupKey() !in skipped }
    val previous = cache.offers().associateBy(EnrichmentOffer::id)
    val titles = titleWork(eligible, skipped)
    val bgg = eligible.filter { it.bggNumber() != null && (it.fields().coverUrl.isBlank() || it.needsEnrichment()) }.take(100)
    val incomplete = eligible.filter { g -> g.needsEnrichment() && previous[g.id]?.takeIf { it.from == g.title }?.fill == null }.take(40)
    if (titles.isEmpty() && bgg.isEmpty() && incomplete.isEmpty()) return
    cache.markBatch("infoBatch", now)
    val fixes = try { api.titleSuggestions(titles) } catch (_: LookupFailure) { emptyMap() }
    val viaBgg = try { api.enrichmentFromBgg(bgg.mapNotNull(GameDocument::bggNumber)) } catch (_: LookupFailure) { emptyMap() }
    val fills = mutableMapOf<String, GameFields>()
    for (g in bgg) {
        val hit = viaBgg[g.bggNumber()] ?: continue
        if (!matchesBggName(g.title, hit.alternateTitles)) continue
        val info = emptyEnrichment(g.fields(), hit.fields) ?: continue
        val cover = info.coverUrl.takeIf(String::isNotBlank)
        val verified = if (cover != null && !imageLoads(cover)) info.copy(coverUrl = "") else info
        if (verified != GameFields()) fills[g.id] = verified
    }
    for (g in incomplete) {
        if (g.id in fills) continue
        val info = try {
            api.gameInfo(fixes[g.title] ?: g.title, g.fields().year.toIntOrNull(), g.bggNumber())
        } catch (_: LookupFailure) {
            // An unavailable service or rate limit must not cause repeated requests for the rest of the batch.
            break
        }
        emptyEnrichment(g.fields(), info)?.let { fills[g.id] = it }
    }
    currentCoroutineContext().ensureActive()
    cache.save(eligible.mapNotNull { g ->
        val old = previous[g.id]?.current(g)
        EnrichmentOffer(g.id, g.title, fixes[g.title] ?: old?.to, fills[g.id] ?: old?.fill).current(g)
    })
}
