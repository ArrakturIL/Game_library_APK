package app.nastolki.prototype.data.cloud

import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.data.party.JournalCursor
import app.nastolki.prototype.data.party.JournalPage
import app.nastolki.prototype.data.party.JournalPush
import app.nastolki.prototype.data.party.readJournalPage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

internal const val RELOGIN_MESSAGE = "Вход устарел — войди в профиль ещё раз"
internal const val GONE_MESSAGE = "Код больше не действует: библиотеку удалили или сменили код"

internal class CloudError(val status: Int, message: String, val off: Boolean = false) : Exception(message)

internal data class CloudSession(val id: String, val name: String, val login: String, val token: String) {
    override fun toString() = "CloudSession(token=***)"
}

internal data class CloudProfileName(val id: String, val name: String)
internal data class CloudCircleCreated(val id: String, val name: String, val code: String, val admin: String?) {
    override fun toString() = "CloudCircleCreated(code=***, admin=***)"
}

internal data class CloudMember(val id: String, val name: String)
internal data class CloudProfilePage(val name: String, val seq: Long, val more: Boolean, val games: List<GameDocument>)
internal data class CloudCirclePage(
    val id: String,
    val name: String,
    val members: List<CloudMember>,
    val cursors: Map<String, Long>,
    val more: Boolean,
    val games: List<CloudOwnedGame>,
    val journal: Map<String, JournalPage> = emptyMap(),
)

internal data class CloudOwnedGame(val owner: String, val game: GameDocument)
internal data class CloudCircleQuery(val code: String, val cursors: Map<String, Long>, val journalCursors: Map<String, JournalCursor> = emptyMap())
internal sealed interface CloudCircleResult {
    val code: String
    data class Page(override val code: String, val page: CloudCirclePage) : CloudCircleResult
    data class Failure(override val code: String, val status: Int, val message: String) : CloudCircleResult
}
internal data class CloudMembership(val id: String, val name: String, val code: String)
internal data class CloudFullPage(
    val profile: CloudProfilePage, val circles: List<CloudCircleResult>, val journal: JournalPage? = null,
    val memberships: List<CloudMembership>? = null,
)

internal interface CloudApi {
    suspend fun register(login: String, password: String, name: String): CloudSession
    suspend fun login(login: String, password: String): CloudSession
    suspend fun logout(token: String)
    /** Sign-in help, /api/access*: see CloudAccess.kt. */
    suspend fun <T> access(path: String, body: JSONObject, decode: (JSONObject) -> T): T
    suspend fun rename(token: String, name: String): CloudProfileName
    suspend fun profileSync(token: String, since: Long, changes: List<GameDocument>): CloudProfilePage
    suspend fun sync(token: String, since: Long, changes: List<GameDocument>, circles: List<CloudCircleQuery>): CloudFullPage
    suspend fun syncWithJournal(token: String, since: Long, changes: List<GameDocument>,
        circles: List<CloudCircleQuery>, journal: JournalPush): CloudFullPage = sync(token, since, changes, circles)
    suspend fun discoverLibraries(token: String, since: Long, changes: List<GameDocument>,
        circles: List<CloudCircleQuery>, journal: JournalPush?): CloudFullPage =
        if (journal == null) sync(token, since, changes, circles) else syncWithJournal(token, since, changes, circles, journal)
    suspend fun createLibrary(token: String, name: String): CloudCircleCreated
    suspend fun join(token: String, code: String): CloudProfileName
    suspend fun leave(token: String, code: String)
    suspend fun circle(token: String, code: String, cursors: Map<String, Long>): CloudCirclePage
    suspend fun rekey(code: String, admin: String): String
    suspend fun delete(code: String, admin: String)
}

internal data class CloudResponse(val status: Int, val body: String) {
    override fun toString() = "CloudResponse(status=$status)"
}

/** Path is relative to the configured first-party HTTPS origin. Credentials are JSON body only. */
internal fun interface CloudTransport {
    suspend fun post(path: String, json: String): CloudResponse
}

/**
 * No redirects, implicit retries, cookies, request logging, or long-lived credential caches.
 * A build which wires this transport must opt in to INTERNET and exclude secrets from backup.
 */
internal class HttpsCloudTransport(
    baseUrl: String,
    private val connect: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
) : CloudTransport {
    private val origin = URI(baseUrl).also {
        require(it.scheme == "https" && it.host != null && it.userInfo == null &&
            it.query == null && it.fragment == null && it.path in listOf("", "/"))
    }

    override suspend fun post(path: String, json: String): CloudResponse = withContext(Dispatchers.IO) {
        require(path.startsWith("/api/") && !path.contains("..") && !path.contains('#') && !path.contains('?'))
        val bytes = json.toByteArray(Charsets.UTF_8)
        val http = connect(origin.resolve(path).toURL())
        try {
            http.requestMethod = "POST"
            http.instanceFollowRedirects = false
            http.useCaches = false
            http.connectTimeout = 10_000
            http.readTimeout = 20_000
            http.doOutput = true
            http.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            http.setRequestProperty("Accept", "application/json")
            http.setFixedLengthStreamingMode(bytes.size)
            http.outputStream.use { it.write(bytes) }
            val status = http.responseCode
            val stream = if (status in 200..299) http.inputStream else http.errorStream
            val body = stream?.use {
                val out = java.io.ByteArrayOutputStream()
                val chunk = ByteArray(8192)
                while (true) {
                    val read = it.read(chunk)
                    if (read < 0) break
                    if (out.size() + read > 12_000_000) throw CloudError(status, "Слишком большой ответ облака")
                    out.write(chunk, 0, read)
                }
                out.toString(Charsets.UTF_8.name())
            }.orEmpty()
            CloudResponse(status, body)
        } finally {
            http.disconnect()
        }
    }
}

internal class JsonCloudApi(private val transport: CloudTransport) : CloudApi {
    private suspend fun <T> post(path: String, body: JSONObject, decode: (JSONObject) -> T): T {
        val result = try {
            transport.post(path, body.toString())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: IOException) {
            throw CloudError(0, "Нет связи с облаком")
        }
        if (result.status !in 200..299) {
            val details = try { JSONObject(result.body) } catch (_: JSONException) { JSONObject() }
            throw CloudError(result.status, details.optString("error").ifBlank { "Ошибка облака (${result.status})" },
                details.optBoolean("off"))
        }
        return try {
            decode(JSONObject(result.body))
        } catch (_: JSONException) {
            throw CloudError(502, "Некорректный ответ облака")
        }
    }

    override suspend fun register(login: String, password: String, name: String) =
        post("/api/register", obj("login" to login, "password" to password, "name" to name), ::readSession)

    override suspend fun login(login: String, password: String) =
        post("/api/login", obj("login" to login, "password" to password), ::readSession)

    override suspend fun <T> access(path: String, body: JSONObject, decode: (JSONObject) -> T) = post("/api/access$path", body, decode)

    override suspend fun logout(token: String) = post("/api/logout", obj("token" to token), ::ok)

    override suspend fun rename(token: String, name: String) =
        post("/api/profile", obj("token" to token, "name" to name), ::profileName)

    override suspend fun profileSync(token: String, since: Long, changes: List<GameDocument>) =
        post("/api/profile/sync", request(token, since, changes), ::profilePage)

    override suspend fun sync(token: String, since: Long, changes: List<GameDocument>, circles: List<CloudCircleQuery>) =
        full(token, since, changes, circles, null)

    override suspend fun syncWithJournal(token: String, since: Long, changes: List<GameDocument>,
        circles: List<CloudCircleQuery>, journal: JournalPush) = full(token, since, changes, circles, journal)

    override suspend fun discoverLibraries(token: String, since: Long, changes: List<GameDocument>,
        circles: List<CloudCircleQuery>, journal: JournalPush?) = full(token, since, changes, circles, journal, true)

    private suspend fun full(token: String, since: Long, changes: List<GameDocument>,
        circles: List<CloudCircleQuery>, journal: JournalPush?, discover: Boolean = false) =
        post("/api/sync", request(token, since, changes).apply { if (discover) put("discoverLibraries", true) }
            .put("journal", journal?.json()).put("circles", JSONArray(circles.map {
            obj("code" to it.code, "cursors" to JSONObject(it.cursors)).apply {
                if (journal != null) put("journalCursors", JSONObject(it.journalCursors.mapValues { entry -> entry.value.json() }))
            }
        }))) { json ->
            CloudFullPage(profilePage(json), json.getJSONArray("circles").objects().map {
                val code = it.getString("code")
                if (it.has("error")) CloudCircleResult.Failure(code, it.getInt("status"), it.getString("error"))
                else CloudCircleResult.Page(code, circlePage(it))
            }, json.optJSONObject("journal")?.let(::readJournalPage), json.optJSONArray("memberships")?.objects()?.mapNotNull {
                val id = it.optString("id")
                val code = it.optString("code")
                if (id.isBlank() || !Regex("[A-Z2-9]{10}").matches(code)) null else CloudMembership(id, it.getString("name"), code)
            })
        }

    override suspend fun createLibrary(token: String, name: String) =
        post("/api/libraries", obj("token" to token, "name" to name)) {
            CloudCircleCreated(it.getString("id"), it.getString("name"), it.getString("code"),
                if (it.isNull("admin")) null else it.getString("admin"))
        }

    override suspend fun join(token: String, code: String) = post("/api/join", obj("token" to token, "code" to code), ::profileName)
    override suspend fun leave(token: String, code: String) = post("/api/leave", obj("token" to token, "code" to code), ::ok)
    override suspend fun circle(token: String, code: String, cursors: Map<String, Long>) =
        post("/api/circle", obj("token" to token, "code" to code, "cursors" to JSONObject(cursors)), ::circlePage)
    override suspend fun rekey(code: String, admin: String) =
        post("/api/rekey", obj("code" to code, "admin" to admin)) { it.getString("code") }
    override suspend fun delete(code: String, admin: String) =
        post("/api/delete", obj("code" to code, "admin" to admin), ::ok)

    private fun request(token: String, since: Long, changes: List<GameDocument>) =
        obj("token" to token, "since" to since, "changes" to JSONArray(changes.map(::wireJson)))
}

private fun obj(vararg pairs: Pair<String, Any>) = JSONObject().apply { for ((k, v) in pairs) put(k, v) }
private fun JSONArray.objects() = (0 until length()).map(::getJSONObject)
internal fun readSession(j: JSONObject) = CloudSession(j.getString("id"), j.getString("name"), j.getString("login"), j.getString("token"))
private fun profileName(j: JSONObject) = CloudProfileName(j.getString("id"), j.getString("name"))
private fun ok(j: JSONObject) { if (!j.getBoolean("ok")) throw JSONException("Expected ok") }
private fun game(j: JSONObject) = GameDocument.read(j.toString()).also { it.id; it.title; it.updatedAt; it.deletedAt }

internal fun wireJson(game: GameDocument) = JSONObject(game.raw).apply {
    remove("libraryId")
    remove("dirty")
}

private fun profilePage(j: JSONObject) = CloudProfilePage(j.getString("name"), j.getLong("seq"),
    j.getBoolean("more"), j.getJSONArray("games").objects().map(::game))

private fun circlePage(j: JSONObject): CloudCirclePage {
    val cursors = j.getJSONObject("cursors")
    return CloudCirclePage(j.getString("id"), j.getString("name"),
        j.getJSONArray("members").objects().map { CloudMember(it.getString("id"), it.getString("name")) },
        cursors.keys().asSequence().associateWith(cursors::getLong), j.getBoolean("more"),
        j.getJSONArray("games").objects().map { CloudOwnedGame(it.getString("owner"), game(it.getJSONObject("game"))) },
        j.optJSONObject("journal")?.let { all -> all.keys().asSequence().associateWith { readJournalPage(all.getJSONObject(it)) } }.orEmpty())
}
