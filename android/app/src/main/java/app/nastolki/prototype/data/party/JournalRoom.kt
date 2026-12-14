package app.nastolki.prototype.data.party

import android.content.Context
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import app.nastolki.prototype.data.catalog.CatalogDatabase
import app.nastolki.prototype.data.cloud.CloudMember
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.combine
import org.json.JSONArray
import org.json.JSONObject

@Entity(tableName = "party_rows", primaryKeys = ["scope", "kind", "id"])
internal data class JournalRow(val scope: String, val kind: String, val id: String, val stamp: Long,
    val raw: String, val dirty: Boolean)

@Entity(tableName = "party_cursors", primaryKeys = ["scope"])
internal data class JournalCursorRow(val scope: String, val players: Long, val plays: Long)

@Dao
internal interface JournalDao {
    @Query("SELECT * FROM party_rows") fun observe(): Flow<List<JournalRow>>
    @Query("SELECT * FROM party_rows WHERE scope = :scope AND kind = :kind ORDER BY id")
    suspend fun rows(scope: String, kind: String): List<JournalRow>
    @Query("SELECT * FROM party_rows WHERE scope = :scope AND kind = :kind AND dirty = 1 ORDER BY id LIMIT 200")
    suspend fun dirty(scope: String, kind: String): List<JournalRow>
    @Query("SELECT EXISTS(SELECT 1 FROM party_rows WHERE scope = :scope AND dirty = 1)")
    suspend fun hasPending(scope: String): Boolean
    @Query("SELECT * FROM party_rows WHERE scope = :scope AND kind = :kind AND id = :id")
    suspend fun row(scope: String, kind: String, id: String): JournalRow?
    @Upsert suspend fun write(row: JournalRow)
    @Query("DELETE FROM party_rows WHERE scope = :scope") suspend fun clearRows(scope: String)
    @Query("SELECT * FROM party_cursors WHERE scope = :scope") suspend fun cursor(scope: String): JournalCursorRow?
    @Query("SELECT * FROM party_cursors WHERE substr(scope,1,length(:prefix)) = :prefix")
    suspend fun cursors(prefix: String): List<JournalCursorRow>
    @Upsert suspend fun writeCursor(row: JournalCursorRow)
    @Query("DELETE FROM party_cursors WHERE scope = :scope") suspend fun clearCursor(scope: String)
}

internal object CatalogMigration2To3 : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS party_rows (scope TEXT NOT NULL, kind TEXT NOT NULL, id TEXT NOT NULL, stamp INTEGER NOT NULL, raw TEXT NOT NULL, dirty INTEGER NOT NULL, PRIMARY KEY(scope,kind,id))")
        db.execSQL("CREATE TABLE IF NOT EXISTS party_cursors (scope TEXT NOT NULL, players INTEGER NOT NULL, plays INTEGER NOT NULL, PRIMARY KEY(scope))")
    }
}

internal data class JournalCursor(val players: Long, val plays: Long) {
    fun json() = JSONObject().put("players", players).put("plays", plays)
}
internal data class JournalPage(val players: List<JSONObject>, val plays: List<JSONObject>,
    val cursors: JournalCursor, val more: Boolean)
internal data class JournalPush(val players: List<JSONObject>, val plays: List<JSONObject>, val cursors: JournalCursor?) {
    val hasRows get() = players.isNotEmpty() || plays.isNotEmpty()
    fun json() = JSONObject().put("players", JSONArray(players)).put("plays", JSONArray(plays)).put("cursors", cursors?.json())
}
internal fun readJournalPage(json: JSONObject): JournalPage {
    fun rows(kind: String) = json.getJSONArray(kind).let { a -> List(a.length(), a::getJSONObject) }
    val c = json.getJSONObject("cursors")
    return JournalPage(rows("players"), rows("plays"), JournalCursor(c.getLong("players"), c.getLong("plays")), json.getBoolean("more"))
}

private const val LOCAL = "local"
private const val LEGACY = "legacy-imported"
private fun own(account: String?) = if (account == null) LOCAL else "account:$account"
private fun prefix(account: String, circle: String) = JSONArray(listOf(account, circle)).toString() + ":"
private fun shared(account: String, circle: String, owner: String) = prefix(account, circle) + owner
private val kinds = listOf("players", "plays")
private fun journalRow(scope: String, kind: String, json: JSONObject, dirty: Boolean) =
    JournalRow(scope, kind, json.getString("id"), json.getLong("updatedAt"), json.toString(), dirty)
private fun JournalRow.json() = JSONObject(raw)
private fun JournalCursorRow.wire() = JournalCursor(players, plays)

internal class JournalRoom(private val db: CatalogDatabase, private val context: Context?) {
    private val dao = db.journalDao()
    private val profile = db.catalogCloudDao()

    // Called inside Room transactions. The marker and all imported records commit together.
    private suspend fun migrateLegacy(scope: String) {
        if (dao.cursor(LEGACY) != null || context == null) return
        val prefs = context.getSharedPreferences("nastolki-party-journal-v1", Context.MODE_PRIVATE)
        for (kind in kinds) {
            val a = JSONArray(prefs.getString(kind, "[]"))
            for (i in 0 until a.length()) {
                val old = journalRow(scope, kind, a.getJSONObject(i), true)
                val saved = dao.row(scope, kind, old.id)
                if (saved == null || old.stamp > saved.stamp) dao.write(old)
            }
        }
        dao.writeCursor(JournalCursorRow(LEGACY, 0, 0))
    }

    suspend fun ensureLocal() = db.withTransaction { migrateLegacy(own(profile.profile()?.accountId)) }

    suspend fun claim(account: String) {
        migrateLegacy(own(account))
        for (kind in kinds) for (row in dao.rows(LOCAL, kind)) {
            val target = own(account)
            val prev = dao.row(target, kind, row.id)
            if (prev == null || row.stamp > prev.stamp) dao.write(row.copy(scope = target, dirty = true))
        }
        dao.clearRows(LOCAL)
    }

    suspend fun pending(account: String): Boolean {
        claim(account)
        return dao.hasPending(own(account))
    }

    suspend fun batch(account: String): JournalPush {
        claim(account)
        val scope = own(account)
        var remaining = 500_000
        suspend fun next(kind: String): List<JSONObject> = dao.dirty(scope, kind).takeWhile {
            remaining -= it.raw.toByteArray(Charsets.UTF_8).size
            remaining > 0
        }.map(JournalRow::json)
        return JournalPush(next("players"), next("plays"), dao.cursor(scope)?.wire())
    }

    suspend fun circleCursors(account: String, circle: String): Map<String, JournalCursor> {
        val start = prefix(account, circle)
        return dao.cursors(start).associate { it.scope.removePrefix(start) to it.wire() }
    }

    private suspend fun apply(scope: String, page: JournalPage, sent: JournalPush? = null) {
        suspend fun merge(kind: String, incoming: List<JSONObject>, uploaded: List<JSONObject>) {
            for (j in uploaded) {
                val row = dao.row(scope, kind, j.getString("id"))
                if (row != null && row.stamp == j.getLong("updatedAt")) dao.write(row.copy(dirty = false))
            }
            for (j in incoming) {
                val row = journalRow(scope, kind, j, false)
                val prev = dao.row(scope, kind, row.id)
                if (prev == null || row.stamp > prev.stamp) dao.write(row)
            }
        }
        merge("players", page.players, sent?.players.orEmpty())
        merge("plays", page.plays, sent?.plays.orEmpty())
        dao.writeCursor(JournalCursorRow(scope, page.cursors.players, page.cursors.plays))
    }

    suspend fun applyOwn(account: String, page: JournalPage, sent: JournalPush) = apply(own(account), page, sent)

    suspend fun applyCircle(account: String, circle: String, members: Set<String>, pages: Map<String, JournalPage>) {
        val start = prefix(account, circle)
        for (row in dao.cursors(start)) if (row.scope.removePrefix(start) !in members) {
            dao.clearRows(row.scope)
            dao.clearCursor(row.scope)
        }
        for ((owner, page) in pages) if (owner != account && owner in members) apply(shared(account, circle, owner), page)
    }

    fun visible(circleId: String?): Flow<JournalVisible> =
        combine(dao.observe(), profile.observeProfile(), profile.observeCircles().map { all ->
            all.firstOrNull { it.id == circleId && it.joined && !it.gone }?.let { row ->
                val a = JSONArray(row.membersJson)
                List(a.length()) { i -> a.getJSONObject(i).let { CloudMember(it.getString("id"), it.getString("name")) } }
            }
        }) { rows, user, active ->
            val account = user?.accountId
            val scope = own(account)
            val members = if (account != null && active != null && circleId != null && user?.tokenCipher != null) {
                active.filter { it.id != account }.associateBy { shared(account, circleId, it.id) }
            } else emptyMap()
            val players = rows.filter { it.scope == scope && it.kind == "players" }.mapNotNull { playerFrom(it.json()) }
            val plays = rows.filter { it.kind == "plays" && (it.scope == scope || it.scope in members) }
                .mapNotNull { row ->
                    val member = members[row.scope]
                    playFrom(row.json())?.let { p ->
                        if (member == null) p else p.copy(id = "${member.id}/${p.id}", ownerName = member.name)
                    }
                }.sortedByDescending(PartyPlay::at)
            JournalVisible(players.sortedBy(PartyPlayer::createdAt), plays)
        }

    suspend fun <T> edit(operation: suspend (scope: String, dao: JournalDao) -> T): T = db.withTransaction {
        val scope = own(profile.profile()?.accountId)
        migrateLegacy(scope)
        operation(scope, dao)
    }
}

internal data class JournalVisible(val players: List<PartyPlayer> = emptyList(), val plays: List<PartyPlay> = emptyList())
