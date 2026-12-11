package app.nastolki.prototype.data.cloud

import app.nastolki.prototype.data.catalog.GameDocument
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.text.Normalizer
import java.util.Locale

internal const val CLOUD_CHUNK = 200
internal const val CLOUD_BYTES = 1_500_000
private const val CLOUD_CIRCLES = 20
private const val MAX_PAGES = 1000

internal data class CloudLocalProfile(
    val libraryId: String,
    val accountId: String? = null,
    val name: String? = null,
    val login: String? = null,
    val token: String? = null,
    val seq: Long = 0,
    val syncedAt: Long? = null,
) {
    override fun toString() = "CloudLocalProfile(seq=$seq, token=***)"
}

internal data class CloudLocalCircle(
    val id: String,
    val name: String,
    val code: String,
    val admin: String? = null,
    val members: List<CloudMember> = emptyList(),
    val cursors: Map<String, Long> = emptyMap(),
    val joined: Boolean = false,
    val gone: Boolean = false,
    val syncedAt: Long? = null,
) {
    override fun toString() = "CloudLocalCircle(id=$id, joined=$joined, gone=$gone)"
}

internal data class CloudLocalGame(
    val localId: String,
    val libraryId: String,
    val game: GameDocument,
    val dirty: Boolean,
    val ownerId: String? = null,
    val ownerName: String? = null,
) {
    /** Copy for a UI keyed by the existing GameDocument.id; do not send it over the network. */
    fun localDocument(): GameDocument = if (localId == game.id) game
        else GameDocument.read(JSONObject(game.raw).put("id", localId).toString())
}

/** Room should implement this with a suspend transaction; no network inside the transaction. */
internal interface CloudStore {
    suspend fun <T> transaction(block: suspend CloudTransaction.() -> T): T
}

internal interface CloudTransaction {
    suspend fun profile(): CloudLocalProfile
    suspend fun putProfile(profile: CloudLocalProfile)
    suspend fun circles(): List<CloudLocalCircle>
    suspend fun putCircle(circle: CloudLocalCircle)
    suspend fun deleteCircle(id: String)
    suspend fun game(libraryId: String, localId: String): CloudLocalGame?
    suspend fun games(libraryId: String, dirtyOnly: Boolean = false, limit: Int = Int.MAX_VALUE): List<CloudLocalGame>
    suspend fun putGame(row: CloudLocalGame)
    suspend fun deleteGame(libraryId: String, localId: String)
}

internal data class CloudSyncCount(val sent: Int = 0, val received: Int = 0)

internal fun normalizeCloudLogin(raw: String): String {
    val login = Normalizer.normalize(raw, Normalizer.Form.NFKC).trim().lowercase(Locale.ROOT)
    if (!Regex("^[\\p{L}\\p{N}][\\p{L}\\p{N}._-]{2,29}$").matches(login))
        throw CloudError(400, "Логин: 3–30 букв, цифр, точек, дефисов или подчёркиваний")
    return login
}

internal fun normalizeCircleCode(raw: String): String {
    val alphabet = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
    fun normalize(value: String) = value.replace(Regex("[^A-Za-z0-9]"), "").uppercase(Locale.ROOT)
    fun valid(value: String) = value.length == 10 && value.all { it in alphabet }
    val invite = Regex("[#&?]join=([A-Za-z0-9-]+)").find(raw)?.groupValues?.get(1)?.let(::normalize)
    if (invite != null && valid(invite)) return invite
    val pattern = Regex("(?<![A-Za-z0-9])([$alphabet]{5})[\\s-]?([$alphabet]{5})(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
    val found = pattern.find(raw)?.let { it.groupValues[1] + it.groupValues[2] }?.let(::normalize) ?: normalize(raw)
    if (!valid(found)) throw CloudError(400, "Проверь код общей библиотеки")
    return found
}

internal fun cloudForeignId(circleId: String, owner: String, originalId: String) = "$circleId/$owner/$originalId"

internal fun cloudBatch(rows: List<CloudLocalGame>, maxBytes: Int = CLOUD_BYTES): List<CloudLocalGame> {
    val out = mutableListOf<CloudLocalGame>()
    var bytes = 2 // []
    for (row in rows.take(CLOUD_CHUNK)) {
        val need = wireJson(row.game).toString().toByteArray(Charsets.UTF_8).size + if (out.isEmpty()) 0 else 1
        if (out.isNotEmpty() && bytes + need > maxBytes) break
        out += row
        bytes += need
    }
    return out
}

/** Calls queue behind a single mutex. The UI scheduler can coalesce timer/connectivity requests. */
internal class CloudSyncEngine(
    private val api: CloudApi,
    private val store: CloudStore,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val lock = Mutex()

    suspend fun syncAll(): CloudSyncCount = lock.withLock { syncAllLocked() }
    suspend fun syncProfile(): CloudSyncCount = lock.withLock {
        val profile = store.transaction { profile() }
        if (profile.token == null || profile.accountId == null) CloudSyncCount()
        else authenticated(profile) { profilePages(profile) }
    }

    /** Worker path: no requests without a session or pending owned edits, never pull a circle. */
    suspend fun syncPendingOwned(): CloudSyncCount = lock.withLock {
        val mine = store.transaction {
            val current = profile()
            current.takeIf { it.token != null && it.accountId != null && games(it.libraryId, true, 1).isNotEmpty() }
        } ?: return@withLock CloudSyncCount()
        authenticated(mine) { profilePages(mine) }
    }

    suspend fun register(login: String, password: String, name: String): CloudSyncCount = lock.withLock {
        val local = attachAllowed()
        if (local.accountId != null) differentAccount()
        if (password.length < 6) throw CloudError(400, "Пароль должен содержать хотя бы 6 символов")
        attach(api.register(normalizeCloudLogin(login), password, profileName(name)))
        syncAllLocked()
    }

    suspend fun login(login: String, password: String): CloudSyncCount = lock.withLock {
        val local = attachAllowed()
        val normalized = normalizeCloudLogin(login)
        if (local.accountId != null && local.login != null && local.login != normalized) differentAccount()
        attach(api.login(normalized, password))
        syncAllLocked()
    }

    private suspend fun attachAllowed(): CloudLocalProfile = store.transaction { profile() }.also {
        if (it.token != null) throw CloudError(409, "Сначала выйди из текущего профиля")
    }

    private suspend fun attach(session: CloudSession) = store.transaction {
        val local = profile()
        // Reauth of a stale profile never silently copies one person's collection to another account.
        if (local.accountId != null && local.accountId != session.id) differentAccount()
        val isNewOwner = local.accountId == null
        if (isNewOwner) for (row in games(local.libraryId)) {
            putGame(row.asOwned(session.id, session.name, dirty = true))
        }
        putProfile(local.copy(accountId = session.id, name = session.name, login = session.login, token = session.token,
            seq = if (isNewOwner) 0 else local.seq))
    }

    suspend fun rename(name: String): Unit = lock.withLock {
        val profile = needProfile()
        authenticated(profile) {
            val updated = api.rename(profile.token!!, profileName(name))
            if (updated.id != profile.accountId) badPage()
            store.transaction {
                ensureCurrent(profile)
                for (row in games(profile.libraryId)) putGame(row.asOwned(updated.id, updated.name, row.dirty))
                putProfile(profile().copy(name = updated.name))
            }
        }
    }

    suspend fun logout(): Unit = lock.withLock {
        val profile = needProfile()
        authenticated(profile) {
            profilePages(profile)
            store.transaction {
                ensureCurrent(profile)
                if (games(profile.libraryId, true, 1).isNotEmpty()) unsent()
            }
            api.logout(profile.token!!)
            val removed = store.transaction {
                ensureCurrent(profile)
                if (games(profile.libraryId, true, 1).isNotEmpty()) {
                    putProfile(profile().copy(token = null))
                    false // An edit during logout stays on the device and requires reauthentication.
                } else {
                    for (circle in circles()) forget(circle.id)
                    // Sign-out does not erase the owner's offline catalogue. Keep account binding so
                    // another account cannot accidentally import it; hide credentials immediately.
                    putProfile(profile().copy(token = null, syncedAt = null))
                    true
                }
            }
            if (!removed) unsent()
        }
    }

    suspend fun joinCircle(input: String): CloudLocalCircle = lock.withLock {
        val mine = needProfile()
        val code = normalizeCircleCode(input)
        authenticated(mine) {
            profilePages(mine)
            val joined = api.join(mine.token!!, code)
            val circle = store.transaction {
                ensureCurrent(mine)
                val old = circles().find { it.id == joined.id }
                (old?.copy(code = code, name = joined.name, joined = true, gone = false)
                    ?: CloudLocalCircle(joined.id, joined.name, code, joined = true)).also { putCircle(it) }
            }
            circlePages(mine, circle)
            store.transaction { circles().first { it.id == circle.id } }
        }
    }

    suspend fun createCircle(name: String): CloudLocalCircle = lock.withLock {
        val mine = needProfile()
        authenticated(mine) {
            profilePages(mine)
            val created = api.createLibrary(mine.token!!, name.trim().take(40).ifBlank { "Общая библиотека" })
            val circle = CloudLocalCircle(created.id, created.name, created.code, created.admin, joined = true)
            store.transaction { ensureCurrent(mine); putCircle(circle) }
            circlePages(mine, circle)
            store.transaction { circles().first { it.id == circle.id } }
        }
    }

    suspend fun leaveCircle(id: String): Unit = lock.withLock {
        val (mine, circle) = store.transaction { profile() to circles().firstOrNull { it.id == id } }
        if (circle == null) return@withLock
        if (!circle.gone && mine.token != null) try {
            api.leave(mine.token, circle.code)
        } catch (e: CloudError) {
            if (e.status != 401 && e.status != 404) throw e
        }
        store.transaction { ensureCurrent(mine); forget(circle.id) }
    }

    suspend fun rekeyCircle(id: String): String = lock.withLock {
        val circle = needCircle(id)
        val code = api.rekey(circle.code, needAdmin(circle))
        store.transaction { ensureCircle(circle); putCircle(circle.copy(code = code, gone = false)) }
        code
    }

    /** Destructive server endpoint; call only after the UI explicitly confirms the shared deletion. */
    suspend fun deleteCircle(id: String, confirmed: Boolean): Unit = lock.withLock {
        require(confirmed)
        val circle = needCircle(id)
        api.delete(circle.code, needAdmin(circle))
        store.transaction { ensureCircle(circle); forget(circle.id) }
    }

    private suspend fun syncAllLocked(): CloudSyncCount {
        val mine = store.transaction { profile() }
        if (mine.token == null || mine.accountId == null) return CloudSyncCount()
        return authenticated(mine) {
            var firstError: CloudError? = null
            var received = 0
            var sent = 0
            val fresh = store.transaction { circles().filter { !it.joined && !it.gone } }
            for (circle in fresh) try {
                received += circlePages(mine, circle)
            } catch (e: CloudError) {
                if (e.status == 401 || e.status == 429) throw e
                if (firstError == null) firstError = e
            }
            val queue = ArrayDeque(store.transaction { circles().filter { it.joined && !it.gone }.map { it.id } })
            var profileMore: Boolean
            var left: Boolean
            var pages = 0
            do {
                if (++pages > MAX_PAGES) badPage()
                val ids = List(minOf(CLOUD_CIRCLES, queue.size)) { queue.removeFirst() }.toSet()
                val request = store.transaction {
                    ensureCurrent(mine)
                    Request(profile(), cloudBatch(games(mine.libraryId, true, CLOUD_CHUNK)), circles().filter { it.id in ids })
                }
                val page = api.sync(mine.token, request.mine.seq, request.batch.map { it.game },
                    request.circles.map { CloudCircleQuery(it.code, it.cursors) })
                if (page.profile.more && page.profile.seq <= request.mine.seq) badPage()
                val expected = request.circles.associateBy { it.code }
                if (page.circles.map { it.code }.distinct().size != page.circles.size ||
                    page.circles.any { it.code !in expected }) badPage()
                val throttled = page.circles.filterIsInstance<CloudCircleResult.Failure>().firstOrNull { it.status == 429 }
                if (throttled == null && page.circles.size != expected.size) badPage()
                val stalled = page.circles.filterIsInstance<CloudCircleResult.Page>().filter { it.page.more }
                if (stalled.isNotEmpty() && page.profile.seq == request.mine.seq && page.profile.games.isEmpty() &&
                    page.circles.none { it is CloudCircleResult.Page && it.page.games.isNotEmpty() } &&
                    stalled.all { r -> r.page.cursors == expected.getValue(r.code).cursors }) badPage()
                sent += request.batch.size
                var count = 0
                val more = mutableListOf<String>()
                left = store.transaction {
                    ensureCurrent(mine)
                    count += applyProfile(request.mine, request.batch, page.profile)
                    for (res in page.circles) {
                        val old = expected.getValue(res.code)
                        ensureCircle(old)
                        when (res) {
                            is CloudCircleResult.Page -> {
                                count += applyCircle(mine, old, res.page)
                                if (res.page.more) more += old.id
                            }
                            is CloudCircleResult.Failure -> {
                                if (res.status == 403 || res.status == 404) putCircle(old.copy(gone = true))
                                if (firstError == null) firstError = circleError(res.status, res.message)
                            }
                        }
                    }
                    request.batch.isNotEmpty() && games(mine.libraryId, true, 1).isNotEmpty()
                }
                received += count
                queue.addAll(more)
                if (throttled != null) throw circleError(throttled.status, throttled.message)
                profileMore = page.profile.more
            } while (queue.isNotEmpty() || profileMore || left)
            firstError?.let { throw it }
            CloudSyncCount(sent, received)
        }
    }

    private data class Request(val mine: CloudLocalProfile, val batch: List<CloudLocalGame>, val circles: List<CloudLocalCircle>)

    private suspend fun profilePages(mine: CloudLocalProfile): CloudSyncCount {
        var sent = 0
        var received = 0
        repeat(MAX_PAGES) {
            val request = store.transaction {
                ensureCurrent(mine)
                Request(profile(), cloudBatch(games(mine.libraryId, true, CLOUD_CHUNK)), emptyList())
            }
            val page = api.profileSync(mine.token!!, request.mine.seq, request.batch.map { it.game })
            if (page.more && page.seq <= request.mine.seq) badPage()
            sent += request.batch.size
            val left = store.transaction {
                ensureCurrent(mine)
                received += applyProfile(request.mine, request.batch, page)
                request.batch.isNotEmpty() && games(mine.libraryId, true, 1).isNotEmpty()
            }
            if (!page.more && !left) return CloudSyncCount(sent, received)
        }
        badPage()
    }

    private suspend fun circlePages(mine: CloudLocalProfile, start: CloudLocalCircle): Int {
        var circle = start
        var count = 0
        try {
            if (!circle.joined) {
                val joined = api.join(mine.token!!, circle.code)
                if (joined.id != circle.id) badPage() // Never graft a reused code onto a different library's cached data.
                circle = circle.copy(joined = true)
                store.transaction { ensureCurrent(mine); ensureCircle(start); putCircle(circle) }
            }
            repeat(MAX_PAGES) {
                val page = api.circle(mine.token!!, circle.code, circle.cursors)
                if (page.more && page.cursors == circle.cursors) badPage()
                count += store.transaction { ensureCurrent(mine); ensureCircle(circle); applyCircle(mine, circle, page) }
                if (!page.more) return count
                circle = circle.copy(cursors = page.cursors)
            }
            badPage()
        } catch (e: CloudError) {
            if (e.status != 403 && e.status != 404) throw e
            store.transaction { ensureCurrent(mine); ensureCircle(circle); putCircle(circle.copy(gone = true)) }
            throw circleError(e.status, e.message.orEmpty())
        }
    }

    private suspend fun CloudTransaction.applyProfile(
        mine: CloudLocalProfile, batch: List<CloudLocalGame>, page: CloudProfilePage,
    ): Int {
        if (page.seq < mine.seq) badPage()
        var count = 0
        for (sent in batch) {
            val current = game(mine.libraryId, sent.localId)
            if (current?.game?.updatedAt == sent.game.updatedAt) putGame(current.copy(dirty = false))
        }
        for (remote in page.games) {
            val local = game(mine.libraryId, remote.id)
            if (local != null && local.game.updatedAt >= remote.updatedAt) continue
            putGame(CloudLocalGame(remote.id, mine.libraryId, remote, false).asOwned(mine.accountId!!, page.name, false))
            count++
        }
        putProfile(profile().copy(seq = page.seq, name = page.name, syncedAt = now()))
        return count
    }

    private suspend fun CloudTransaction.applyCircle(mine: CloudLocalProfile, circle: CloudLocalCircle, page: CloudCirclePage): Int {
        if (circle.id != page.id || page.cursors.any { (member, cursor) -> cursor < (circle.cursors[member] ?: 0L) }) badPage()
        val owners = page.members.associate { it.id to it.name }
        var count = 0
        for ((owner, remote) in page.games) {
            if (owner == mine.accountId || owner !in owners) continue
            val id = cloudForeignId(circle.id, owner, remote.id)
            val local = game(circle.id, id)
            if (local != null && local.game.updatedAt >= remote.updatedAt) continue
            putGame(CloudLocalGame(id, circle.id, remote, false, owner, owners[owner]))
            count++
        }
        for (row in games(circle.id)) {
            val name = owners[row.ownerId]
            if (name == null) deleteGame(circle.id, row.localId)
            else if (name != row.ownerName) putGame(row.copy(ownerName = name))
        }
        putCircle(circle.copy(name = page.name, members = page.members, cursors = page.cursors, syncedAt = now()))
        return count
    }

    private suspend fun <T> authenticated(mine: CloudLocalProfile, block: suspend () -> T): T {
        try {
            return block()
        } catch (e: CloudError) {
            if (e.status != 401) throw e
            store.transaction {
                val current = profile()
                if (current.accountId == mine.accountId && current.token == mine.token) putProfile(current.copy(token = null))
            }
            throw CloudError(401, RELOGIN_MESSAGE)
        }
    }

    private suspend fun needProfile() = store.transaction { profile() }.also {
        if (it.accountId == null || it.token == null) throw CloudError(400, "Сначала войди в профиль")
    }
    private suspend fun needCircle(id: String) = store.transaction { circles().find { it.id == id } }
        ?: throw CloudError(400, "Общая библиотека не найдена")

    private suspend fun CloudTransaction.ensureCircle(old: CloudLocalCircle) {
        if (circles().none { it.id == old.id && it.code == old.code }) throw CloudError(409, "Общая библиотека изменилась")
    }

    private suspend fun CloudTransaction.ensureCurrent(expected: CloudLocalProfile) {
        val actual = profile()
        if (expected.libraryId != actual.libraryId || expected.accountId != actual.accountId || expected.token != actual.token)
            throw CloudError(409, "Профиль изменился во время синхронизации")
    }

    private suspend fun CloudTransaction.forget(id: String) {
        for (row in games(id)) deleteGame(id, row.localId)
        deleteCircle(id)
    }

    private fun CloudLocalGame.asOwned(id: String, name: String, dirty: Boolean) = copy(
        game = GameDocument.read(JSONObject(game.raw).put("ownerId", id).put("ownerName", name).toString()),
        ownerId = id, ownerName = name, dirty = dirty,
    )

    private fun profileName(name: String) = name.trim().take(30).ifBlank { throw CloudError(400, "Напиши, как тебя подписать") }
    private fun needAdmin(circle: CloudLocalCircle) = circle.admin ?: throw CloudError(403, "Только создатель может изменить эту библиотеку")
    private fun badPage(): Nothing = throw CloudError(502, "Некорректная страница синхронизации")
    private fun differentAccount(): Nothing = throw CloudError(409, "Войди в прежний профиль, чтобы не смешать коллекции")
    private fun unsent(): Nothing = throw CloudError(409, "Не все изменения ушли в облако. Проверь интернет и попробуй ещё раз.")
    private fun circleError(status: Int, message: String) = CloudError(status, if (status == 404) GONE_MESSAGE else message)
}
