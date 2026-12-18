package app.nastolki.prototype.data.catalog

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

private const val FRESH = 14 * 86_400_000L

/**
 * Что BGG знает о сериях и дополнениях, и отказы «Не надо» — на этом телефоне, как в PWA (localStorage).
 * Сервер спрашиваем только о новых играх или о тех, что старше двух недель.
 */
internal class GroupHints(context: Context) {
    private val prefs = context.getSharedPreferences("group_hints", Context.MODE_PRIVATE)

    fun links(): Map<Int, BggLinks> {
        val all = runCatching { JSONObject(prefs.getString("links", "{}")!!) }.getOrDefault(JSONObject())
        return all.keys().asSequence().mapNotNull { id ->
            val o = all.optJSONObject(id) ?: return@mapNotNull null
            id.toIntOrNull()?.let { it to BggLinks(o.strings("series"), o.ints("expands"), o.optBoolean("isExpansion")) }
        }.toMap()
    }

    fun stale(ids: Collection<Int>, now: Long): List<Int> {
        val all = runCatching { JSONObject(prefs.getString("links", "{}")!!) }.getOrDefault(JSONObject())
        return ids.distinct().filter { id -> all.optJSONObject("$id")?.let { now - it.optLong("at") > FRESH } ?: true }
    }

    fun remember(found: Map<Int, BggLinks>, now: Long) {
        val all = runCatching { JSONObject(prefs.getString("links", "{}")!!) }.getOrDefault(JSONObject())
        for ((id, l) in found) all.put("$id", JSONObject().put("series", JSONArray(l.series)).put("expands", JSONArray(l.expands))
            .put("isExpansion", l.isExpansion).put("at", now))
        prefs.edit().putString("links", all.toString()).apply()
    }

    fun dismissed(): Set<String> = runCatching { JSONArray(prefs.getString("no", "[]")!!) }.getOrDefault(JSONArray())
        .let { a -> (0 until a.length()).mapTo(HashSet()) { a.optString(it) } }

    fun dismiss(key: String): Set<String> {
        val next = dismissed() + key
        prefs.edit().putString("no", JSONArray(next.toList()).toString()).apply()
        return next
    }
}

private fun JSONObject.strings(key: String) = optJSONArray(key)?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty()
private fun JSONObject.ints(key: String) = optJSONArray(key)?.let { a -> (0 until a.length()).map { a.optInt(it) }.filter { it > 0 } }.orEmpty()
