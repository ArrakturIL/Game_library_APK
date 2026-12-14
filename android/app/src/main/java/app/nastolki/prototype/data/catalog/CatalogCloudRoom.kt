package app.nastolki.prototype.data.catalog

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import androidx.room.withTransaction
import app.nastolki.prototype.data.cloud.CloudLocalCircle
import app.nastolki.prototype.data.cloud.CloudLocalGame
import app.nastolki.prototype.data.cloud.CloudLocalProfile
import app.nastolki.prototype.data.cloud.CloudMember
import app.nastolki.prototype.data.cloud.CloudSecretCodec
import app.nastolki.prototype.data.cloud.CloudStore
import app.nastolki.prototype.data.cloud.CloudTransaction
import app.nastolki.prototype.data.party.JournalRoom
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

internal data class CatalogProfileState(
    val accountId: String? = null,
    val name: String? = null,
    val login: String? = null,
    val signedIn: Boolean = false,
    val syncedAt: Long? = null,
)

internal data class CatalogCircleState(
    val id: String,
    val name: String,
    val code: String,
    val canAdminister: Boolean,
    val joined: Boolean,
    val gone: Boolean,
    val members: List<CloudMember>,
    val syncedAt: Long?,
)

@Entity(tableName = "cloud_profile")
internal data class CatalogProfileRow(
    @PrimaryKey val id: Int = 1,
    val accountId: String? = null,
    val name: String? = null,
    val login: String? = null,
    val tokenCipher: String? = null,
    val seq: Long = 0,
    val syncedAt: Long? = null,
) {
    fun read(secrets: CloudSecretCodec) = CloudLocalProfile(PERSONAL_LIBRARY, accountId, name, login,
        secrets.open(PROFILE_PURPOSE, tokenCipher), seq, syncedAt)

    fun display(secrets: CloudSecretCodec): CatalogProfileState {
        val profile = read(secrets)
        return CatalogProfileState(profile.accountId, profile.name, profile.login,
            profile.accountId != null && profile.token != null, profile.syncedAt)
    }

    companion object {
        private const val PROFILE_PURPOSE = "profile-session"

        fun of(profile: CloudLocalProfile, secrets: CloudSecretCodec, previous: CatalogProfileRow?): CatalogProfileRow {
            val encrypted = profile.token?.let { value -> previous?.tokenCipher?.takeIf { secrets.open(PROFILE_PURPOSE, it) == value }
                ?: secrets.seal(PROFILE_PURPOSE, value) }
            return CatalogProfileRow(accountId = profile.accountId, name = profile.name, login = profile.login,
                tokenCipher = encrypted, seq = profile.seq, syncedAt = profile.syncedAt)
        }
    }
}

@Entity(tableName = "cloud_circles")
internal data class CatalogCircleRow(
    @PrimaryKey val id: String,
    val name: String,
    val code: String,
    val adminCipher: String?,
    val membersJson: String,
    val cursorsJson: String,
    val joined: Boolean,
    val gone: Boolean,
    val syncedAt: Long?,
) {
    fun read(secrets: CloudSecretCodec): CloudLocalCircle {
        val people = JSONArray(membersJson)
        val cursors = JSONObject(cursorsJson)
        return CloudLocalCircle(id, name, code, secrets.open("circle-admin:$id", adminCipher),
            List(people.length()) { i -> people.getJSONObject(i).let { CloudMember(it.getString("id"), it.getString("name")) } },
            cursors.keys().asSequence().associateWith(cursors::getLong), joined, gone, syncedAt)
    }

    fun display(secrets: CloudSecretCodec): CatalogCircleState {
        val c = read(secrets)
        return CatalogCircleState(id, name, code, c.admin != null, joined, gone, c.members, syncedAt)
    }

    companion object {
        fun of(circle: CloudLocalCircle, secrets: CloudSecretCodec, previous: CatalogCircleRow?): CatalogCircleRow {
            val purpose = "circle-admin:${circle.id}"
            val encrypted = circle.admin?.let { value -> previous?.adminCipher?.takeIf { secrets.open(purpose, it) == value }
                ?: secrets.seal(purpose, value) }
            val people = JSONArray(circle.members.map { JSONObject().put("id", it.id).put("name", it.name) })
            return CatalogCircleRow(circle.id, circle.name, circle.code, encrypted, people.toString(),
                JSONObject(circle.cursors).toString(), circle.joined, circle.gone, circle.syncedAt)
        }
    }
}

@Dao
internal interface CatalogCloudDao {
    @Query("SELECT * FROM cloud_profile WHERE id = 1")
    suspend fun profile(): CatalogProfileRow?

    @Query("SELECT * FROM cloud_profile WHERE id = 1")
    fun observeProfile(): Flow<CatalogProfileRow?>

    @Query("SELECT * FROM cloud_circles ORDER BY name, id")
    suspend fun circles(): List<CatalogCircleRow>

    @Query("SELECT * FROM cloud_circles ORDER BY name, id")
    fun observeCircles(): Flow<List<CatalogCircleRow>>

    @Query("SELECT * FROM cloud_circles WHERE id = :id")
    suspend fun circle(id: String): CatalogCircleRow?

    @Upsert suspend fun putProfile(row: CatalogProfileRow)
    @Upsert suspend fun putCircle(row: CatalogCircleRow)

    @Query("DELETE FROM cloud_circles WHERE id = :id")
    suspend fun deleteCircle(id: String)

    @Query("SELECT * FROM games WHERE libraryId = :libraryId AND id = :id")
    suspend fun game(libraryId: String, id: String): LocalGame?

    @Query("SELECT * FROM games WHERE libraryId = :libraryId ORDER BY id LIMIT :limit")
    suspend fun games(libraryId: String, limit: Int): List<LocalGame>

    @Query("SELECT * FROM games WHERE libraryId = :libraryId AND dirty = 1 ORDER BY id LIMIT :limit")
    suspend fun dirty(libraryId: String, limit: Int): List<LocalGame>

    @Upsert suspend fun putGame(row: LocalGame)

    @Query("DELETE FROM games WHERE libraryId = :libraryId AND id = :id")
    suspend fun deleteGame(libraryId: String, id: String)
}

internal class CatalogCloudRoom(
    private val db: CatalogDatabase,
    private val secrets: CloudSecretCodec,
    private val journal: JournalRoom? = null,
) : CloudStore {
    private val dao = db.catalogCloudDao()

    override suspend fun <T> transaction(block: suspend CloudTransaction.() -> T) = db.withTransaction {
        block(Adapter(dao, secrets, journal))
    }

    private class Adapter(private val dao: CatalogCloudDao, private val secrets: CloudSecretCodec,
        override val journal: JournalRoom?) : CloudTransaction {
        override suspend fun profile() = (dao.profile() ?: CatalogProfileRow()).read(secrets)
        override suspend fun putProfile(profile: CloudLocalProfile) =
            dao.putProfile(CatalogProfileRow.of(profile, secrets, dao.profile()))

        override suspend fun circles() = dao.circles().map { it.read(secrets) }
        override suspend fun putCircle(circle: CloudLocalCircle) =
            dao.putCircle(CatalogCircleRow.of(circle, secrets, dao.circle(circle.id)))
        override suspend fun deleteCircle(id: String) = dao.deleteCircle(id)

        override suspend fun game(libraryId: String, localId: String) = dao.game(libraryId, localId)?.cloud()
        override suspend fun games(libraryId: String, dirtyOnly: Boolean, limit: Int) =
            (if (dirtyOnly) dao.dirty(libraryId, limit) else dao.games(libraryId, limit)).map(LocalGame::cloud)

        override suspend fun putGame(row: CloudLocalGame) {
            check(row.libraryId == PERSONAL_LIBRARY || !row.dirty)
            val g = row.game
            dao.putGame(LocalGame(row.localId, row.libraryId, normalizeTitle(g.title), g.updatedAt,
                g.deletedAt, g.raw, row.dirty, row.ownerId, row.ownerName))
        }

        override suspend fun deleteGame(libraryId: String, localId: String) = dao.deleteGame(libraryId, localId)
    }
}
