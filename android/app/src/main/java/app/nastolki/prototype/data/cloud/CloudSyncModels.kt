package app.nastolki.prototype.data.cloud

import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.data.party.JournalRoom
import org.json.JSONObject
import java.text.Normalizer
import java.util.Locale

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
    val journal: JournalRoom? get() = null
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


/** Restore device-local links only: no re-join, no transfer of creator credentials. */
internal suspend fun CloudTransaction.restoreMemberships(localLibraryId: String, links: Collection<CloudMembership>): List<String> {
    if (links.isEmpty()) return emptyList()
    val existing = circles().associateBy(CloudLocalCircle::id)
    return links.mapNotNull { link ->
        if (link.id == localLibraryId) return@mapNotNull null
        val old = existing[link.id]
        if (old?.code == link.code && old.name == link.name && old.joined && !old.gone) return@mapNotNull null
        putCircle(old?.copy(name = link.name, code = link.code, joined = true, gone = false)
            ?: CloudLocalCircle(link.id, link.name, link.code, joined = true))
        link.id
    }
}
