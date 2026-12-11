package app.nastolki.prototype.data.party

import android.content.Context
import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.data.catalog.normalizeTitle
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.util.UUID

internal val partyColors = listOf(
    "#D23A2A", "#2F6FD0", "#F2C230", "#8A4FC8", "#F07F22",
    "#F4F0E6", "#2B2B2B", "#E35A9A", "#3FB8B0", "#7BC043",
)
internal const val DAY_MS = 86_400_000L
internal data class PartyPlayer(val id: String, val name: String, val color: String, val createdAt: Long)
internal data class PartySeat(val pid: String, val name: String, val color: String, val score: Double?, val win: Boolean)
internal data class PartyPlay(val id: String, val gameId: String?, val gameTitle: String, val at: Long,
    val minutes: Int?, val seats: List<PartySeat>, val note: String?)

internal fun winningSeats(scores: List<Double?>, low: Boolean): Set<Int> {
    val best = scores.filterNotNull().filter(Double::isFinite).let { if (low) it.minOrNull() else it.maxOrNull() }
        ?: return emptySet()
    return scores.indices.filterTo(mutableSetOf()) { scores[it] == best }
}

internal fun randomOrder(n: Int, random: SecureRandom): List<Int> {
    val values = MutableList(n) { it }
    for (i in values.lastIndex downTo 1) {
        val j = random.nextInt(i + 1)
        val prior = values[i]
        values[i] = values[j]
        values[j] = prior
    }
    return values
}

internal fun assignTeams(n: Int, teams: Int, random: SecureRandom): List<Int> {
    val size = teams.coerceIn(2, 4)
    val result = MutableList(n) { 0 }
    randomOrder(n, random).forEachIndexed { i, seat -> result[seat] = i % size }
    return result
}

internal fun flipSand(total: Long, remaining: Long): Long = total - remaining.coerceIn(0L, total)
internal fun remainingSand(end: Long, now: Long): Long = (end - now).coerceAtLeast(0L)
internal fun sandClock(remaining: Long): String {
    val seconds = (remaining.coerceAtLeast(0L) + 999L) / 1000L
    return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}

internal fun dustyGameIds(games: List<GameDocument>, plays: List<PartyPlay>, now: Long = System.currentTimeMillis()): Set<String> {
    if (plays.isEmpty()) return emptySet()
    val byId = mutableMapOf<String, Long>()
    val byName = mutableMapOf<String, Long>()
    for (play in plays) {
        play.gameId?.let { byId[it] = maxOf(byId[it] ?: 0L, play.at) }
        val name = normalizeTitle(play.gameTitle)
        byName[name] = maxOf(byName[name] ?: 0L, play.at)
    }
    val limit = now - 180 * DAY_MS
    return games.filter { game ->
        val last = maxOf(byId[game.id] ?: 0L, byName[normalizeTitle(game.title)] ?: 0L)
        val added = runCatching { JSONObject(game.raw).optLong("createdAt", now) }.getOrDefault(now)
        (last.takeIf { it > 0L } ?: added) < limit
    }.mapTo(mutableSetOf(), GameDocument::id)
}

internal data class PartyDraft(
    val gameId: String?, val title: String, val low: Boolean, val rounds: Int, val startedAt: Long,
    val players: List<PartyPlayer>, val scores: Map<Pair<Int, String>, Double>,
)

internal class PartyJournal(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("nastolki-party-journal-v1", Context.MODE_PRIVATE)
    private fun read(key: String): List<JSONObject> = runCatching {
        val rows = JSONArray(prefs.getString(key, "[]"))
        (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }
    }.getOrDefault(emptyList())

    fun draft(): PartyDraft? = runCatching {
        val item = JSONObject(prefs.getString("draft", "{}"))
        if (!item.has("startedAt")) return null
        val rows = item.getJSONArray("players")
        val players = (0 until rows.length()).map { i -> rows.getJSONObject(i).let { row ->
            PartyPlayer(row.getString("id"), row.getString("name"), row.getString("color"), row.getLong("createdAt"))
        } }
        val marks = item.getJSONArray("scores")
        val scores = (0 until marks.length()).associate { i -> marks.getJSONObject(i).let { mark ->
            (mark.getInt("round") to mark.getString("player")) to mark.getDouble("value")
        } }
        PartyDraft(item.optionalText("gameId"), item.optString("title"), item.optBoolean("low"), item.optInt("rounds", 1),
            item.getLong("startedAt"), players, scores)
    }.getOrNull()

    fun saveDraft(draft: PartyDraft) {
        val row = JSONObject().put("gameId", draft.gameId).put("title", draft.title)
            .put("low", draft.low).put("rounds", draft.rounds).put("startedAt", draft.startedAt)
            .put("players", JSONArray(draft.players.map { p ->
                JSONObject().put("id", p.id).put("name", p.name).put("color", p.color).put("createdAt", p.createdAt)
            })).put("scores", JSONArray(draft.scores.map { (k, v) ->
                JSONObject().put("round", k.first).put("player", k.second).put("value", v)
            }))
        prefs.edit().putString("draft", row.toString()).apply()
    }
    fun clearDraft() { prefs.edit().remove("draft").apply() }

    fun players(): List<PartyPlayer> = read("players").filterNot { it.has("deletedAt") }.mapNotNull { row ->
        runCatching { PartyPlayer(row.getString("id"), row.getString("name"), row.getString("color"), row.getLong("createdAt")) }.getOrNull()
    }
    fun addPlayer(raw: String): PartyPlayer? {
        val name = raw.trim().take(40).takeIf(String::isNotEmpty) ?: return null
        val active = players()
        active.find { it.name.equals(name, ignoreCase = true) }?.let { return it }
        val used = active.mapTo(mutableSetOf()) { it.color }
        val p = PartyPlayer(UUID.randomUUID().toString(), name, partyColors.firstOrNull { it !in used }
            ?: partyColors[active.size % partyColors.size], System.currentTimeMillis())
        write("players", read("players") + JSONObject().put("id", p.id).put("name", p.name)
            .put("color", p.color).put("createdAt", p.createdAt).put("updatedAt", p.createdAt))
        return p
    }
    fun updatePlayer(id: String, name: String? = null, color: String? = null, remove: Boolean = false) {
        write("players", read("players").map {
            if (it.optString("id") == id && !it.has("deletedAt")) {
                name?.trim()?.take(40)?.takeIf(String::isNotEmpty)?.let { value -> it.put("name", value) }
                color?.takeIf(partyColors::contains)?.let { value -> it.put("color", value) }
                val now = System.currentTimeMillis()
                it.put("updatedAt", now)
                if (remove) it.put("deletedAt", now)
            }
            it
        })
    }
    fun plays(): List<PartyPlay> = read("plays").filterNot { it.has("deletedAt") }.mapNotNull { row ->
        runCatching {
            val seats = row.getJSONArray("seats")
            PartyPlay(row.getString("id"), row.optionalText("gameId"), row.getString("gameTitle"),
                row.getLong("at"), row.optInt("minutes").takeIf { it > 0 },
                (0 until seats.length()).map { i ->
                    val seat = seats.getJSONObject(i)
                    PartySeat(seat.optString("pid"), seat.getString("name"), seat.getString("color"),
                        seat.optDouble("score").takeIf(Double::isFinite), seat.optBoolean("win"))
                }, row.optionalText("note"))
        }.getOrNull()
    }.sortedByDescending(PartyPlay::at)

    fun record(gameId: String?, title: String, at: Long, minutes: Int?, seats: List<PartySeat>, note: String): String {
        val now = System.currentTimeMillis()
        val id = UUID.randomUUID().toString()
        val json = JSONObject().put("id", id).put("gameId", gameId).put("gameTitle", title.trim().take(240))
            .put("at", at).put("minutes", minutes?.takeIf { it > 0 })
            .put("createdAt", now).put("updatedAt", now).put("note", note.trim().take(4000).ifBlank { null })
            .put("seats", JSONArray(seats.map { seat ->
                JSONObject().put("pid", seat.pid.ifBlank { null }).put("name", seat.name).put("color", seat.color)
                    .put("score", seat.score?.takeIf(Double::isFinite)).put("win", seat.win)
            }))
        write("plays", read("plays") + json)
        return id
    }
    fun erase(id: String) {
        val now = System.currentTimeMillis()
        write("plays", read("plays").map { if (it.optString("id") == id) it.put("deletedAt", now).put("updatedAt", now) else it })
    }
    private fun write(key: String, records: List<JSONObject>) =
        prefs.edit().putString(key, JSONArray(records).toString()).apply()
}
private fun JSONObject.optionalText(key: String): String? = optString(key, "").takeIf(String::isNotBlank)
