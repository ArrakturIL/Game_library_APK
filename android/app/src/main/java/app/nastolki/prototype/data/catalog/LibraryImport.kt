package app.nastolki.prototype.data.catalog

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.URI
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.time.Instant
import java.util.Base64
import java.util.UUID
import kotlin.math.roundToInt

private const val FORMAT = "nastolki-library"
private const val VERSION = 1
private const val MAX_IMPORT_BYTES = 32 * 1024 * 1024
private const val MAX_SERVER_RECORD_CHARS = 80_000 // Same limit as src/server/api.ts.
private const val MAX_DRAFT_CHARS = MAX_SERVER_RECORD_CHARS - 256 // Leave room for identifiers/timestamps.
private val privateFields = setOf("id", "libraryId", "createdAt", "updatedAt", "deletedAt", "source", "dirty", "ownerId", "ownerName")
private val fillable = listOf("year", "bggId", "coverUrl", "minPlayers", "maxPlayers", "minMinutes", "maxMinutes", "minAge", "complexity")
private val baseCategories = listOf(
    "Семейные", "Пати", "Стратегии", "Кооперативы", "Дуэльные", "Детские", "Карточные",
    "Абстрактные", "Приключения", "Детективы",
).associateBy(::normalizeTitle)
private val codePattern = Regex("[0-9]{8,14}")
private val photoPattern = Regex("data:image/(jpeg|webp|png);base64,([A-Za-z0-9+/]+={0,2})")
private val fenced = Regex("""```(?:json)?\s*([\s\S]*?)```""", RegexOption.IGNORE_CASE)
private val numberPrefix = Regex("""^[+-]?(?:\d+\.?\d*|\.\d+)(?:[eE][+-]?\d+)?""")

internal class LibraryImportError(message: String) : IllegalArgumentException(message)

internal data class LibraryImportItem(
    val title: String,
    val duplicate: Boolean,
    val matchTitle: String? = null,
    val fillsMissingFields: Boolean = false,
)

/** Read-only preview. Re-parse against the freshest owned games when confirming, then save [writes] atomically. */
internal class LibraryImportPlan internal constructor(
    val items: List<LibraryImportItem>,
    val skipped: Int,
    private val drafts: List<String>,
    private val updates: List<GameDocument>,
) {
    val added get() = drafts.size
    val supplemented get() = updates.size

    fun writes(now: Long): List<GameDocument> =
        updates.map {
            GameDocument.read(JSONObject(it.raw).put("updatedAt", maxOf(now, it.updatedAt + 1)).toString())
        } + drafts.map {
            GameDocument.read(
                JSONObject(it).put("id", UUID.randomUUID().toString()).put("source", "ai-import")
                    .put("createdAt", now).put("updatedAt", now).toString(),
            )
        }
}

/** Bound file reads before allocating untrusted text; invalid UTF-8 never becomes replacement characters. */
internal fun readLibraryImport(input: InputStream): String {
    val bytes = ByteArrayOutputStream()
    return try {
        val buffer = ByteArray(8_192)
        while (true) {
            val n = input.read(buffer)
            if (n == -1) break
            if (bytes.size() + n > MAX_IMPORT_BYTES) throw LibraryImportError("Файл больше 32 МБ.")
            bytes.write(buffer, 0, n)
        }
        Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes.toByteArray())).toString()
    } catch (_: CharacterCodingException) {
        throw LibraryImportError("Не получилось прочитать кодировку файла. Сохрани его в UTF-8.")
    } catch (_: IOException) {
        throw LibraryImportError("Не получилось открыть файл.")
    }
}

private fun extractJson(raw: String): Any {
    if (raw.length > MAX_IMPORT_BYTES) throw LibraryImportError("Ответ слишком большой. Разбей список на несколько файлов.")
    val text = raw.trim().removePrefix("\uFEFF").trim()
    val start = text.indexOfFirst { it == '{' || it == '[' }
    val end = maxOf(text.lastIndexOf('}'), text.lastIndexOf(']'))
    val attempts = sequence {
        yield(text)
        fenced.findAll(text).forEach { yield(it.groupValues[1]) }
        if (start >= 0 && end > start) yield(text.substring(start, end + 1))
    }
    for (candidate in attempts) {
        if (candidate.firstOrNull { !it.isWhitespace() } !in setOf('[', '{')) continue
        try {
            val reader = JSONTokener(candidate)
            val value = reader.nextValue()
            if (reader.nextClean() == '\u0000' && (value is JSONObject || value is JSONArray)) return value
        } catch (_: JSONException) {
            // Try the next framing used by the PWA.
        } catch (_: StackOverflowError) {
            throw LibraryImportError("Ответ слишком глубоко вложен.")
        }
    }
    throw LibraryImportError("Не получилось прочитать ответ. Скопируй его целиком, вместе со скобками { }.")
}

private fun numeric(value: Any?, comma: Boolean = false): Double? = when (value) {
    is Number -> value.toDouble()
    is String -> numberPrefix.find((if (comma) value.replaceFirst(',', '.') else value).trimStart())?.value?.toDoubleOrNull()
    else -> null
}?.takeIf(Double::isFinite)

private fun count(value: Any?, max: Int, min: Int = 1): Int? =
    numeric(value)?.takeIf { it > 0 && it <= max }?.roundToInt()?.takeIf { it >= min }

private fun matchingBytes(bytes: ByteArray, offset: Int, vararg parts: Int): Boolean =
    bytes.size >= offset + parts.size && parts.indices.all { (bytes[offset + it].toInt() and 255) == parts[it] }

private fun validCover(value: Any?): String? {
    val cover = value as? String ?: return null
    if (cover.startsWith("https://")) {
        if (cover.length >= 2_000) return null
        val uri = runCatching { URI(cover) }.getOrNull() ?: return null
        return cover.takeIf { !uri.host.isNullOrBlank() && uri.rawUserInfo == null }
    }
    if (cover.length > 60_000) return null
    val fields = photoPattern.matchEntire(cover) ?: return null
    val bytes = runCatching { Base64.getDecoder().decode(fields.groupValues[2]) }.getOrNull() ?: return null
    val valid = when (fields.groupValues[1]) {
        "jpeg" -> matchingBytes(bytes, 0, 0xFF, 0xD8, 0xFF)
        "png" -> matchingBytes(bytes, 0, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        "webp" -> matchingBytes(bytes, 0, 0x52, 0x49, 0x46, 0x46) && matchingBytes(bytes, 8, 0x57, 0x45, 0x42, 0x50)
        else -> false
    }
    return cover.takeIf { valid }
}

private fun strings(array: JSONArray?): List<String> =
    if (array == null) emptyList() else (0 until array.length()).mapNotNull { array.opt(it) as? String }

private fun copyJson(source: JSONObject): JSONObject =
    JSONObject().also { copy -> source.keys().forEach { key -> copy.put(key, source.get(key)) } }

private fun ingest(raw: JSONObject): JSONObject? {
    val title = ((raw.opt("title") as? String) ?: (raw.opt("name") as? String))
        ?.trim { it.isWhitespace() || it == '\uFEFF' }?.takeIf { it.length in 1..240 } ?: return null
    val g = copyJson(raw)
    privateFields.forEach(g::remove)
    g.remove("name")
    g.put("title", title)
    // JSONObject.put(name, null) removes the key, sanitizing a malformed optional known field.
    g.put("year", count(raw.opt("year"), 2100, 1800))
    g.put("bggId", count(raw.opt("bggId"), 10_000_000))
    g.put("minAge", count(raw.opt("minAge"), 99))
    g.put("complexity", numeric(raw.opt("complexity"), comma = true)?.takeIf { it in 1.0..5.0 }?.let { (it * 10).roundToInt() / 10.0 })
    g.put("coverUrl", validCover(raw.opt("coverUrl")))
    g.put("played", raw.opt("played") as? Boolean)
    g.put("note", (raw.opt("note") as? String)?.trim()?.takeIf(String::isNotBlank))
    fun range(min: String, max: String, cap: Int) {
        val a = count(raw.opt(min), cap)
        val b = count(raw.opt(max), cap)
        if (a != null && b != null && a > b) { g.put(min, b); g.put(max, a) }
        else { g.put(min, a); g.put(max, b) }
    }
    range("minPlayers", "maxPlayers", 100)
    range("minMinutes", "maxMinutes", 6_000)
    g.put("categories", JSONArray(strings(raw.optJSONArray("categories")).map(String::trim)
        .filter(String::isNotEmpty).map { baseCategories[normalizeTitle(it)] ?: it }.distinct()))
    g.put("barcodes", JSONArray(strings(raw.optJSONArray("barcodes")).filter(codePattern::matches)))
    return g.takeIf { it.toString().length <= MAX_DRAFT_CHARS }
}

private fun bgg(game: JSONObject): Int? = count(game.opt("bggId"), 10_000_000)

private fun isTypo(a: String, b: String): Boolean {
    if (a == b) return true
    if (minOf(a.length, b.length) < 4) return false
    val limit = (maxOf(a.length, b.length) / 4).coerceIn(2, 4)
    if (kotlin.math.abs(a.length - b.length) > limit) return false
    val lengths = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        var diagonal = lengths[0]
        lengths[0] = i
        var best = i
        for (j in 1..b.length) {
            val above = lengths[j]
            lengths[j] = minOf(above + 1, lengths[j - 1] + 1, diagonal + if (a[i - 1] == b[j - 1]) 0 else 1)
            diagonal = above
            best = minOf(best, lengths[j])
        }
        if (best > limit) return false
    }
    return lengths[b.length] <= limit
}

/** Mirrors PWA matching priority: BGG, exact title, then typo (only if known BGG IDs agree). */
internal fun parseLibraryImport(text: String, existing: List<GameDocument>): LibraryImportPlan {
    val root = extractJson(text)
    val list = (root as? JSONArray) ?: (root as? JSONObject)?.optJSONArray("games")
        ?: throw LibraryImportError("В ответе нет списка игр («games»).")
    val originals = existing.filter { it.deletedAt == null }.map { JSONObject(it.raw) }
    val byTitle = originals.groupBy { normalizeTitle(it.getString("title")) }
    val byBgg = originals.mapNotNull { g -> bgg(g)?.let { it to g } }.groupBy({ it.first }, { it.second }).toMutableMap()
    val normalized = originals.map { g -> normalizeTitle(g.getString("title")) to g }
    val items = mutableListOf<LibraryImportItem>()
    val drafts = mutableListOf<String>()
    val updates = linkedMapOf<String, GameDocument>()
    val seenTitle = mutableSetOf<String>()
    val seenBgg = mutableSetOf<Int>()
    var skipped = 0
    for (i in 0 until list.length()) {
        val incoming = list.optJSONObject(i)?.let(::ingest)
        if (incoming == null) { skipped++; continue }
        val title = incoming.getString("title")
        val key = normalizeTitle(title)
        val id = bgg(incoming)
        val match = id?.let { byBgg[it]?.firstOrNull() } ?: byTitle[key]?.firstOrNull()
            ?: normalized.firstOrNull { (name, g) ->
                val bgg = bgg(g)
                !(id != null && bgg != null && id != bgg) && isTypo(key, name)
            }?.second
        if (match == null) {
            val duplicate = !seenTitle.add(key) || id?.let { it in seenBgg } == true
            if (id != null) seenBgg.add(id)
            items.add(LibraryImportItem(title, duplicate))
            if (!duplicate) drafts.add(incoming.toString())
            continue
        }
        val chosen = copyJson(match)
        val patched = mutableListOf<String>()
        for (field in fillable) {
            val candidate = incoming.opt(field)
            val current = match.opt(field)
            if ((match.isNull(field) || current == "") && candidate != null && candidate != JSONObject.NULL) {
                chosen.put(field, candidate)
                patched.add(field)
            }
        }
        for ((a, b) in listOf("minPlayers" to "maxPlayers", "minMinutes" to "maxMinutes")) {
            val min = numeric(chosen.opt(a))
            val max = numeric(chosen.opt(b))
            if (min != null && max != null && min > max) {
                // Never swap the owner's recorded endpoint to make imported data fit.
                for (field in listOf(a, b)) if (patched.remove(field)) {
                    if (match.has(field)) chosen.put(field, match.opt(field)) else chosen.remove(field)
                }
            }
        }
        val cats = incoming.optJSONArray("categories")
        if ((match.optJSONArray("categories")?.length() ?: 0) == 0 && cats != null && cats.length() > 0) {
            chosen.put("categories", cats)
            patched.add("categories")
        }
        val applied = patched.isNotEmpty() && chosen.toString().length <= MAX_DRAFT_CHARS
        if (applied) {
            for (field in patched) match.put(field, chosen.get(field))
            val keyId = match.getString("id")
            updates[keyId] = GameDocument.read(match.toString())
            if ("bggId" in patched) bgg(match)?.let { byBgg[it] = byBgg[it].orEmpty() + match }
        }
        items.add(LibraryImportItem(title, true, match.getString("title"), applied))
    }
    if (items.isEmpty()) throw LibraryImportError("Не нашёл ни одной игры с названием.")
    return LibraryImportPlan(items, skipped, drafts, updates.values.toList())
}

internal fun exportLibrary(games: List<GameDocument>, libraryName: String, exportedAtMillis: Long = System.currentTimeMillis()): String {
    val records = JSONArray()
    for (game in games) {
        if (game.deletedAt != null) continue
        val source = JSONObject(game.raw)
        val entry = JSONObject()
        source.keys().forEach { key ->
            val v = source.get(key)
            if (key !in privateFields && !(v is JSONArray && v.length() == 0)) entry.put(key, v)
        }
        records.put(entry)
    }
    return JSONObject().put("format", FORMAT).put("version", VERSION).put("library", libraryName)
        .put("exportedAt", Instant.ofEpochMilli(exportedAtMillis).toString()).put("games", records).toString(2)
}
