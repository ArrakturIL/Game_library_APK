package app.nastolki.prototype.data.lookup

import app.nastolki.prototype.data.catalog.BggLinks
import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.data.catalog.GameFields
import app.nastolki.prototype.data.catalog.normalizeTitle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runInterruptible
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import javax.net.ssl.HttpsURLConnection

internal enum class LookupMode { BARCODE, SEARCH, COLLECTION }

internal class LookupFailure(message: String, val serviceOff: Boolean = false) : IOException(message)
internal data class LookupResponse(val status: Int, val body: JSONObject)
internal fun interface LookupTransport {
    suspend fun get(path: String): LookupResponse
    suspend fun post(path: String, body: JSONObject): LookupResponse = throw LookupFailure("Сервис временно недоступен.")
}

private const val ORIGIN = "https://nastolki-6kv.pages.dev"
private const val MAX_RESPONSE_CHARS = 2 * 1024 * 1024
private val publicPaths = setOf("/api/barcode", "/api/bgg/search", "/api/bgg/thing", "/api/bgg/collection", "/api/gameinfo", "/api/cover")
private object HttpLookupTransport : LookupTransport {
    override suspend fun get(path: String): LookupResponse = request(path, null)
    override suspend fun post(path: String, body: JSONObject): LookupResponse = request(path, body)
    private suspend fun request(path: String, body: JSONObject?): LookupResponse = runInterruptible(Dispatchers.IO) {
        require(if (body == null) path.substringBefore('?') in publicPaths else path == "/api/titles")
        val connection = URI.create(ORIGIN + path).toURL().openConnection() as HttpsURLConnection
        try {
            connection.requestMethod = if (body == null) "GET" else "POST"
            connection.connectTimeout = 8_000
            connection.readTimeout = 9_000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Accept", "application/json")
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                val chars = CharArray(4_096)
                val all = StringBuilder()
                while (true) {
                    val n = reader.read(chars)
                    if (n < 0) break
                    if (all.length + n > MAX_RESPONSE_CHARS) throw LookupFailure("Ответ сервера слишком большой.")
                    all.append(chars, 0, n)
                }
                all.toString()
            }.orEmpty()
            val parsed = runCatching { JSONObject(raw) }.getOrNull()
            if (parsed == null && status in 200..299) throw LookupFailure("Сервер прислал непонятный ответ.")
            LookupResponse(status, parsed ?: JSONObject())
        } catch (e: LookupFailure) {
            throw e
        } catch (_: IOException) {
            throw LookupFailure("Нет связи. Проверь интернет.")
        } finally { connection.disconnect() }
    }
}

internal data class LookupHit(val id: Int, val name: String, val year: Int?, val expansion: Boolean)
internal data class LookupDraft(
    val fields: GameFields,
    val bggId: Int? = null,
    val source: String = "manual",
    val alternateTitles: List<String> = emptyList(),
) {
    fun toImportObject(): JSONObject = JSONObject().put("title", fields.title).apply {
        fields.writeDetails(this)
        if (fields.note.isNotBlank()) put("note", fields.note)
        bggId?.let { put("bggId", it) }
    }
    fun toGameDocument(now: Long): GameDocument {
        val created = JSONObject(GameDocument.manual(fields, now).raw).put("source", source)
        bggId?.let { created.put("bggId", it) }
        return GameDocument.read(created.toString())
    }
}

internal sealed interface BarcodeResolution {
    data class Existing(val game: GameDocument, val barcode: String, val cover: String? = null) : BarcodeResolution
    data class Found(val draft: LookupDraft, val sure: Boolean) : BarcodeResolution
    data class Similar(val game: GameDocument, val draft: LookupDraft, val barcode: String) : BarcodeResolution
    data class Name(val title: String, val barcode: String) : BarcodeResolution
    data class Missing(val barcode: String) : BarcodeResolution
}

internal fun canonicalLookupBarcode(raw: String): String? {
    if (raw.any { !it.isWhitespace() && it !in '0'..'9' }) return null
    val digits = raw.filter { it in '0'..'9' }
    if (digits.length !in 8..14) return null
    return if (digits.length == 12) "0$digits" else digits
}

private fun encode(value: String) = URLEncoder.encode(value, "UTF-8")
private fun JSONObject.text(key: String) = (opt(key) as? String)?.trim()?.takeIf { it.isNotEmpty() }
private fun JSONObject.number(key: String, range: IntRange) = optInt(key, 0).takeIf { it in range }
private fun JSONObject.id() = number("id", 1..10_000_000)
private fun JSONObject.year() = number("year", 1800..2100)
private fun JSONObject.objects(key: String): List<JSONObject>? = optJSONArray(key)?.let { arr ->
    (0 until arr.length()).mapNotNull(arr::optJSONObject)
}
private fun JSONObject.words(key: String): List<String> = optJSONArray(key)?.let { arr ->
    (0 until arr.length()).mapNotNull { arr.opt(it) as? String }.filter { it.isNotBlank() }
}.orEmpty()

private fun String?.safeCover(): String? = this?.takeIf { s ->
    s.startsWith("https://") && s.length < 2000 && runCatching { URI(s).let { !it.host.isNullOrBlank() && it.rawUserInfo == null } }.getOrDefault(false)
}
private fun JSONObject.cover() = text("image").safeCover() ?: text("thumbnail").safeCover()
private val cyrillic = Regex("[а-яё]", RegexOption.IGNORE_CASE)
private val notRussian = Regex("[іїєґў]", RegexOption.IGNORE_CASE)
private val bySubdomain = mapOf(
    "familygames" to "Семейные", "partygames" to "Пати", "strategygames" to "Стратегии", "wargames" to "Стратегии",
    "childrensgames" to "Детские", "abstracts" to "Абстрактные", "cgs" to "Карточные",
)
private val byCategory = mapOf(
    "Party Game" to "Пати", "Children's Game" to "Детские", "Card Game" to "Карточные", "Abstract Strategy" to "Абстрактные",
    "Adventure" to "Приключения", "Exploration" to "Приключения", "Deduction" to "Детективы",
    "Murder/Mystery" to "Детективы", "Wargame" to "Стратегии",
)

private fun JSONObject.coreFields(title: String, code: String? = null): GameFields {
    fun range(lo: String, hi: String, limits: IntRange): Pair<String, String> {
        val low = number(lo, limits)
        val high = number(hi, limits)
        return if (low != null && high != null && low > high) high.toString() to low.toString()
            else low?.toString().orEmpty() to high?.toString().orEmpty()
    }
    val players = range("minPlayers", "maxPlayers", 1..100)
    val minutes = range("minMinutes", "maxMinutes", 1..6_000)
    return GameFields(
        title = title.take(240), year = year()?.toString().orEmpty(), coverUrl = cover().orEmpty(),
        minPlayers = players.first, maxPlayers = players.second, minMinutes = minutes.first, maxMinutes = minutes.second,
        minAge = number("minAge", 1..99)?.toString().orEmpty(),
        complexity = (if (has("weight")) optDouble("weight") else optDouble("complexity")).takeIf { it in 1.0..5.0 }?.toString().orEmpty(),
        barcodes = code.orEmpty(),
    )
}

private fun JSONObject.detailDraft(code: String?, source: String): LookupDraft? {
    val name = text("name") ?: return null
    val names = words("altNames")
    val title = if (cyrillic.containsMatchIn(name)) name else names.firstOrNull { cyrillic.containsMatchIn(it) && !notRussian.containsMatchIn(it) } ?: name
    val categories = buildSet {
        words("subdomains").mapNotNull(bySubdomain::get).forEach(::add)
        words("categories").mapNotNull(byCategory::get).forEach(::add)
        if ("Cooperative Game" in words("mechanics")) add("Кооперативы")
        if (optInt("maxPlayers") == 2) add("Дуэльные")
    }
    return LookupDraft(coreFields(title, code).copy(categories = categories.joinToString(", ")), id(), source, listOf(name) + names)
}

internal class LookupShelfIndex(games: List<GameDocument>) {
    private val active = games.filter { it.deletedAt == null }
    private val byTitle = active.groupBy { normalizeTitle(it.title) }
    private val byId = active.mapNotNull { game -> JSONObject(game.raw).idForGame()?.let { it to game } }
        .groupBy({ it.first }, { it.second })

    fun find(title: String, bggId: Int?, alternate: List<String> = emptyList()): GameDocument? {
        bggId?.let { byId[it]?.firstOrNull() }?.let { return it }
        if (alternate.isEmpty()) return byTitle[normalizeTitle(title)]?.firstOrNull()
        val names = (alternate + title).map(::normalizeTitle).toSet()
        return active.firstOrNull { normalizeTitle(it.title) in names }
    }
}

private fun JSONObject.idForGame() = number("bggId", 1..10_000_000)

private fun cleanName(raw: String) = raw
    .replace(Regex("""\(.*?\)|\[.*?\]"""), " ")
    .replace(Regex("""\b(board|card|dice|strategy|family|party)\s+games?\b""", RegexOption.IGNORE_CASE), " ")
    .replace(Regex("""\b(\d+(st|nd|rd|th)\s+)?edition\b""", RegexOption.IGNORE_CASE), " ")
    .replace(Regex("""\bby\s+.*$""", RegexOption.IGNORE_CASE), " ")
    .replace(Regex("""(настольная|карточная)\s+игра""", RegexOption.IGNORE_CASE), " ")
    .replace(Regex("""[-–—:,]+\s*$"""), "").replace(Regex("""\s+"""), " ").trim().ifBlank { raw }

internal fun lookupEditDistance(a: String, b: String): Int {
    val row = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        var diagonal = row[0]
        row[0] = i
        for (j in 1..b.length) {
            val above = row[j]
            row[j] = minOf(above + 1, row[j - 1] + 1, diagonal + if (a[i - 1] == b[j - 1]) 0 else 1)
            diagonal = above
        }
    }
    return row[b.length]
}

private fun nearby(games: List<GameDocument>, draft: LookupDraft): GameDocument? {
    val names = (listOf(draft.fields.title) + draft.alternateTitles).map(::normalizeTitle).filter { it.length in 4..240 }
    return games.filter { it.deletedAt == null }.mapNotNull { game ->
        val id = JSONObject(game.raw).idForGame()
        val title = normalizeTitle(game.title)
        if (title.length < 4 || (draft.bggId != null && id != null && draft.bggId != id)) return@mapNotNull null
        val best = names.mapNotNull { name ->
            val limit = (maxOf(title.length, name.length) / 4).coerceIn(2, 4)
            if (kotlin.math.abs(title.length - name.length) > limit) null else lookupEditDistance(title, name).takeIf { it <= limit }
        }.minOrNull()
        best?.let { game to it }
    }.minByOrNull { it.second }?.first
}

internal class LookupClient(
    private val transport: LookupTransport = HttpLookupTransport,
    private val pause: suspend (Long) -> Unit = { delay(it) },
) {
    private suspend fun get(path: String): LookupResponse = checked(transport.get(path))

    private fun checked(response: LookupResponse): LookupResponse {
        if (response.status !in 200..299) throw LookupFailure(
            response.body.text("error")?.take(160) ?: "Сервис поиска временно недоступен.",
            response.body.optBoolean("off", false),
        )
        return response
    }

    suspend fun search(query: String): List<LookupHit> {
        if (query.trim().length < 2) return emptyList()
        val list = get("/api/bgg/search?q=${encode(query.trim().take(240))}").body.objects("hits")
            ?: throw LookupFailure("Сервер не прислал результаты поиска.")
        return list.mapNotNull { item ->
            val id = item.id() ?: return@mapNotNull null
            val name = item.text("name") ?: return@mapNotNull null
            LookupHit(id, name.take(240), item.year(), item.optBoolean("isExpansion"))
        }.distinctBy { it.id }.sortedBy { it.expansion }.take(40)
    }

    private suspend fun things(ids: List<Int>, progress: (Int) -> Unit = {}): List<JSONObject> {
        val out = mutableListOf<JSONObject>()
        var done = 0
        for (batch in ids.distinct().chunked(20)) {
            val result = get("/api/bgg/thing?ids=${batch.joinToString(",")}").body.objects("things")
                ?: throw LookupFailure("BGG не прислал подробности игр.")
            out += result.filter { it.id() in batch }
            done += batch.size
            progress(done)
        }
        return out
    }

    suspend fun searchDraft(hit: LookupHit, code: String?): LookupDraft =
        things(listOf(hit.id)).firstOrNull()?.detailDraft(code, if (code == null) "bgg" else "barcode")
            ?: throw LookupFailure("BGG не отдал эту игру.")

    suspend fun fillByTitle(query: String, code: String?): LookupDraft {
        val title = query.trim().take(240)
        val data = gameInfo(title)
        return if (data != null) LookupDraft(data.copy(barcodes = code.orEmpty()), source = if (code == null) "manual" else "barcode")
            else throw LookupFailure("По названию не удалось заполнить карточку. Можно ввести вручную.")
    }

    suspend fun coverFor(game: GameDocument): AutomaticCover? {
        val data = JSONObject(game.raw)
        val path = buildString {
            append("/api/cover?title=").append(encode(game.title.take(240)))
            for (name in data.words("altTitles").take(3)) append("&alt=").append(encode(name.take(240)))
            game.bggNumber()?.let { append("&bggId=").append(it) }
            data.words("barcodes").firstOrNull()?.let { append("&code=").append(encode(it)) }
            game.coverUrlForRecheck()?.let { append("&currentCover=").append(encode(it)) }
        }
        val body = get(path).body
        val url = body.text("url").safeCover() ?: return null
        return AutomaticCover(url, body.text("presentation")?.takeIf { it in setOf("flat", "box-photo") })
    }

    suspend fun titleSuggestions(titles: List<String>): Map<String, String> {
        if (titles.isEmpty()) return emptyMap()
        val games = titles.take(150)
        val out = checked(transport.post("/api/titles", JSONObject().put("titles", JSONArray(games)))).body
        return out.objects("fixes").orEmpty().mapNotNull { row ->
            val from = games.getOrNull(row.optInt("i", -1)) ?: return@mapNotNull null
            val to = row.text("to")?.takeIf { it.length <= 120 && it != from } ?: return@mapNotNull null
            from to to
        }.toMap()
    }

    /** Серии и «дополнение к» по BGG — для подсказок «собрать серию» в картотеке. */
    suspend fun bggLinks(ids: List<Int>): Map<Int, BggLinks> = things(ids).mapNotNull { row ->
        val id = row.id() ?: return@mapNotNull null
        fun list(key: String) = row.optJSONArray(key)?.let { a -> (0 until a.length()).map { a.opt(it) } }.orEmpty()
        id to BggLinks(list("series").filterIsInstance<String>(), list("expands").mapNotNull { (it as? Number)?.toInt() },
            row.optBoolean("isExpansion"))
    }.toMap()

    suspend fun enrichmentFromBgg(ids: List<Int>): Map<Int, LookupDraft> =
        things(ids).mapNotNull { row -> row.id()?.let { id -> row.detailDraft(null, "bgg")?.let { id to it } } }.toMap()

    suspend fun gameInfo(title: String, year: Int? = null, id: Int? = null): GameFields? {
        val path = buildString {
            append("/api/gameinfo?title=").append(encode(title.take(240)))
            year?.let { append("&year=").append(it) }
            id?.let { append("&bggId=").append(it) }
        }
        val info = get(path).body.optJSONObject("info") ?: return null
        return info.coreFields(info.text("ruTitle") ?: title).copy(categories = info.words("categories").joinToString(", "))
    }

    suspend fun collection(username: String, stage: (String) -> Unit = {}): List<LookupDraft> {
        val nick = username.trim()
        if (nick.isEmpty() || nick.length > 120) throw LookupFailure("Проверь ник на BGG.")
        var owned: List<JSONObject>? = null
        for (attempt in 0 until 25) {
            val r = get("/api/bgg/collection?user=${encode(nick)}")
            if (r.status == 202) {
                stage("BGG собирает коллекцию, это бывает до минуты…")
                if (attempt < 24) pause(if (attempt < 3) 2_000L else 5_000L)
                continue
            }
            if (r.status == 200) {
                owned = r.body.objects("games") ?: throw LookupFailure("BGG не прислал список игр.")
                break
            }
            throw LookupFailure("BGG не прислал коллекцию.")
        }
        val items = (owned ?: throw LookupFailure("BGG так и не собрал коллекцию. Попробуй позже."))
            .filter { it.id() != null && it.text("name") != null }.distinctBy { it.id() }
        if (items.isEmpty()) return emptyList()
        stage("Загружаю подробности: 0 из ${items.size}")
        val details = things(items.mapNotNull { it.id() }) { stage("Загружаю подробности: $it из ${items.size}") }.associateBy { it.id() }
        return items.map { item ->
            val name = requireNotNull(item.text("name"))
            val detail = details[item.id()]?.detailDraft(null, "bgg-collection")
            if (detail == null) LookupDraft(item.coreFields(name), item.id(), "bgg-collection")
            else detail.copy(fields = detail.fields.copy(coverUrl = detail.fields.coverUrl.ifEmpty { item.cover().orEmpty() }), alternateTitles = detail.alternateTitles + name)
        }
    }

    suspend fun resolveBarcode(raw: String, games: List<GameDocument>): BarcodeResolution {
        val code = canonicalLookupBarcode(raw) ?: throw LookupFailure("Введи от 8 до 14 цифр штрихкода.")
        val own = games.firstOrNull {
            it.deletedAt == null && it.fields().barcodes.split(Regex("[,;\\s]+")).any { c -> canonicalLookupBarcode(c) == code }
        }
        if (own != null && own.fields().coverUrl.isNotBlank()) return BarcodeResolution.Existing(own, code)
        val barcode = try { get("/api/barcode?code=${encode(code)}").body }
            catch (e: LookupFailure) { if (own != null) return BarcodeResolution.Existing(own, code) else throw e }
        val list = barcode.objects("candidates") ?: throw LookupFailure("Сервис штрихкодов прислал непонятный ответ.")
        val first = list.firstOrNull()
        val verified = barcode.optBoolean("verified")
        val trusted = first?.takeIf { it.id() != null && it.text("name") != null && (verified || it.optInt("confidence") >= 50) }
        if (own != null) return BarcodeResolution.Existing(own, code, trusted?.cover())
        if (trusted != null) {
            val id = requireNotNull(trusted.id())
            val name = requireNotNull(trusted.text("name"))
            val fromBgg = optional { things(listOf(id)).firstOrNull()?.detailDraft(code, "barcode") }
            val fromBase = trusted.coreFields(name, code)
            val draft = (fromBgg ?: run {
                val info = optional { gameInfo(name, trusted.year(), id) }
                LookupDraft(if (info == null) fromBase else info.copy(
                    year = info.year.ifEmpty { fromBase.year },
                    coverUrl = info.coverUrl.ifEmpty { fromBase.coverUrl },
                    barcodes = code,
                ), id, "barcode")
            }).let { it.copy(alternateTitles = it.alternateTitles + name) }
            LookupShelfIndex(games).find(draft.fields.title, id, draft.alternateTitles)?.let { found ->
                return BarcodeResolution.Existing(found, code, draft.fields.coverUrl.takeIf { found.fields().coverUrl.isEmpty() && it.isNotEmpty() })
            }
            nearby(games, draft)?.let { return BarcodeResolution.Similar(it, draft, code) }
            return BarcodeResolution.Found(draft, verified || (list.size == 1 && trusted.optInt("confidence") >= 80))
        }
        val name = (barcode.text("name") ?: first?.text("name"))?.let(::cleanName)
            ?: return BarcodeResolution.Missing(code)
        val info = optional { gameInfo(name) }
        if (info != null) {
            val draft = LookupDraft(info.copy(barcodes = code), source = "barcode", alternateTitles = listOf(name))
            LookupShelfIndex(games).find(info.title, null, listOf(name))?.let { return BarcodeResolution.Existing(it, code) }
            nearby(games, draft)?.let { return BarcodeResolution.Similar(it, draft, code) }
            return BarcodeResolution.Found(draft, sure = false)
        }
        return BarcodeResolution.Name(name, code)
    }
}

private suspend fun <T> optional(call: suspend () -> T): T? = try {
    call()
} catch (e: CancellationException) {
    throw e
} catch (_: LookupFailure) {
    null
}
