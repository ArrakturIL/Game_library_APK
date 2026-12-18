package app.nastolki.prototype.data.catalog

import android.content.Context
import android.icu.text.Collator
import android.icu.text.RuleBasedCollator
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import app.nastolki.prototype.data.cloud.AndroidCloudSecrets
import app.nastolki.prototype.data.cloud.CloudLocalGame
import app.nastolki.prototype.data.cloud.CloudSyncEngine
import app.nastolki.prototype.data.cloud.CloudTransport
import app.nastolki.prototype.data.cloud.HttpsCloudTransport
import app.nastolki.prototype.data.cloud.JsonCloudApi
import app.nastolki.prototype.data.lookup.EnrichmentOffer
import app.nastolki.prototype.data.lookup.applyEnrichment
import app.nastolki.prototype.data.lookup.AutomaticCover
import app.nastolki.prototype.data.lookup.applyAutomaticCover
import app.nastolki.prototype.data.party.CatalogMigration2To3
import app.nastolki.prototype.data.party.JournalCursorRow
import app.nastolki.prototype.data.party.JournalDao
import app.nastolki.prototype.data.party.JournalRoom
import app.nastolki.prototype.data.party.JournalRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

@Entity(tableName = "games", primaryKeys = ["libraryId", "id"],
    indices = [Index(value = ["libraryId", "deletedAt"]), Index(value = ["libraryId", "dirty", "id"])])
internal data class LocalGame(
    val id: String,
    val libraryId: String,
    val titleNorm: String,
    val updatedAt: Long,
    val deletedAt: Long?,
    val raw: String,
    val dirty: Boolean,
    val ownerId: String? = null,
    val ownerName: String? = null,
) {
    fun cloud() = CloudLocalGame(id, libraryId, GameDocument.read(raw), dirty, ownerId, ownerName)

    /** UI-visible id is scoped, and stale raw owner metadata does not override the current membership name. */
    fun visible(): GameDocument {
        if (libraryId == PERSONAL_LIBRARY) return GameDocument.read(raw)
        val json = JSONObject(raw).put("id", id)
        if (ownerId == null) json.remove("ownerId") else json.put("ownerId", ownerId)
        if (ownerName == null) json.remove("ownerName") else json.put("ownerName", ownerName)
        return GameDocument.read(json.toString())
    }

    companion object {
        fun own(doc: GameDocument, profile: CatalogProfileRow? = null): LocalGame {
            val json = JSONObject(doc.raw)
            val owner = profile?.accountId
            val ownerName = profile?.name
            if (owner != null) json.put("ownerId", owner) else json.remove("ownerId")
            if (ownerName != null) json.put("ownerName", ownerName) else json.remove("ownerName")
            return LocalGame(doc.id, PERSONAL_LIBRARY, normalizeTitle(doc.title), doc.updatedAt, doc.deletedAt,
                json.toString(), true, owner, ownerName)
        }
    }
}

internal const val PERSONAL_LIBRARY = "mine"
internal const val NASTOLKI_CLOUD_ORIGIN = "https://nastolki-6kv.pages.dev"

@Dao
internal interface CatalogDao {
    @Query("""SELECT * FROM games
        WHERE deletedAt IS NULL AND instr(titleNorm, :query) > 0
          AND (libraryId = 'mine' OR (libraryId = :library AND EXISTS (
            SELECT 1 FROM cloud_circles WHERE id = :library AND joined = 1 AND gone = 0
          )))""")
    fun observe(library: String, query: String): Flow<List<LocalGame>>

    @Query("SELECT * FROM games WHERE id = :id AND libraryId = :library AND deletedAt IS NULL")
    suspend fun find(library: String, id: String): LocalGame?

    @Query("SELECT * FROM games WHERE libraryId = :library AND deletedAt IS NULL")
    suspend fun active(library: String): List<LocalGame>

    @Insert suspend fun insert(row: LocalGame)
    @Update suspend fun update(row: LocalGame): Int
}

@Database(entities = [LocalGame::class, CatalogProfileRow::class, CatalogCircleRow::class, JournalRow::class, JournalCursorRow::class], version = 3)
internal abstract class CatalogDatabase : RoomDatabase() {
    abstract fun catalogDao(): CatalogDao
    abstract fun catalogCloudDao(): CatalogCloudDao
    abstract fun journalDao(): JournalDao

    companion object {
        fun build(context: Context) =
            Room.databaseBuilder(context.applicationContext, CatalogDatabase::class.java, "nastolki-catalog.db")
                .addMigrations(CatalogMigration1To2, CatalogMigration2To3)
                .build()
    }
}

internal val catalogMigration1To2Statements = listOf(
    """CREATE TABLE IF NOT EXISTS games_v2 (
        id TEXT NOT NULL, libraryId TEXT NOT NULL, titleNorm TEXT NOT NULL, updatedAt INTEGER NOT NULL,
        deletedAt INTEGER, raw TEXT NOT NULL, dirty INTEGER NOT NULL, ownerId TEXT, ownerName TEXT,
        PRIMARY KEY(libraryId, id))""",
    """INSERT INTO games_v2(id,libraryId,titleNorm,updatedAt,deletedAt,raw,dirty)
        SELECT id,libraryId,titleNorm,updatedAt,deletedAt,raw,dirty FROM games""",
    """DROP TABLE games""",
    """ALTER TABLE games_v2 RENAME TO games""",
    """CREATE INDEX IF NOT EXISTS index_games_libraryId_deletedAt ON games (libraryId, deletedAt)""",
    """CREATE INDEX IF NOT EXISTS index_games_libraryId_dirty_id ON games (libraryId, dirty, id)""",
    """CREATE TABLE IF NOT EXISTS cloud_profile (
        id INTEGER NOT NULL, accountId TEXT, name TEXT, login TEXT, tokenCipher TEXT, seq INTEGER NOT NULL,
        syncedAt INTEGER, PRIMARY KEY(id))""",
    """CREATE TABLE IF NOT EXISTS cloud_circles (
        id TEXT NOT NULL, name TEXT NOT NULL, code TEXT NOT NULL, adminCipher TEXT, membersJson TEXT NOT NULL,
        cursorsJson TEXT NOT NULL, joined INTEGER NOT NULL, gone INTEGER NOT NULL, syncedAt INTEGER, PRIMARY KEY(id))""",
)

internal object CatalogMigration1To2 : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        catalogMigration1To2Statements.forEach { db.execSQL(it) }
    }
}

internal class CatalogStore(
    private val db: CatalogDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
    val context: Context? = null,
    transport: CloudTransport? = null,
) {
    private val dao = db.catalogDao()
    private val cloudDao = db.catalogCloudDao()
    private val secrets = AndroidCloudSecrets.codec()

    val journalRoom by lazy { JournalRoom(db, context) }

    val cloud: CloudSyncEngine by lazy {
        CloudSyncEngine(JsonCloudApi(transport ?: HttpsCloudTransport(NASTOLKI_CLOUD_ORIGIN)), CatalogCloudRoom(db, secrets, journalRoom), clock)
    }

    companion object {
        @Volatile private var applicationStore: CatalogStore? = null

        /** Foreground and WorkManager share one Room and one sync mutex per application process. */
        fun open(context: Context): CatalogStore {
            applicationStore?.let { return it }
            return synchronized(this) {
                applicationStore ?: context.applicationContext.let { app ->
                    CatalogStore(CatalogDatabase.build(app), context = app).also { applicationStore = it }
                }
            }
        }
    }

    fun profileFlow(): Flow<CatalogProfileState> =
        cloudDao.observeProfile().map { it?.display(secrets) ?: CatalogProfileState() }
            .distinctUntilChanged().flowOn(Dispatchers.IO)

    fun circlesFlow(): Flow<List<CatalogCircleState>> =
        cloudDao.observeCircles().map { rows -> rows.map { it.display(secrets) } }
            .distinctUntilChanged().flowOn(Dispatchers.IO)

    fun observe(query: String = ""): Flow<List<GameDocument>> = observeLibrary(PERSONAL_LIBRARY, query)

    /** Personal games plus that library's participant cache, matching the PWA. Never reads another library's cache. */
    fun observeLibrary(id: String, query: String = ""): Flow<List<GameDocument>> =
        dao.observe(id, normalizeTitle(query)).map { rows ->
            val collator = Collator.getInstance(Locale.forLanguageTag("ru")).apply {
                strength = Collator.PRIMARY
                (this as? RuleBasedCollator)?.setNumericCollation(true)
            }
            rows.sortedWith(compareBy(collator) { row: LocalGame -> row.titleNorm }.thenBy { it.id }).map(LocalGame::visible)
        }.flowOn(Dispatchers.Default)

    suspend fun ownSnapshot(): List<GameDocument> = dao.active(PERSONAL_LIBRARY).map(LocalGame::visible)

    suspend fun save(id: String?, fields: GameFields): GameDocument = db.withTransaction {
        val profile = cloudDao.profile()
        if (id == null) LocalGame.own(GameDocument.manual(fields, clock()), profile).also { dao.insert(it) }.visible()
        else {
            val row = requireNotNull(dao.find(PERSONAL_LIBRARY, id)) { "Игра больше не в каталоге" }
            val updated = LocalGame.own(GameDocument.read(row.raw).edit(fields, clock()), profile)
            check(dao.update(updated) == 1)
            updated.visible()
        }
    }

    suspend fun enrichmentSnapshot(accountId: String?): List<GameDocument> = db.withTransaction {
        if (cloudDao.profile()?.accountId != accountId) emptyList() else ownSnapshot()
    }

    suspend fun acceptEnrichment(accountId: String?, offer: EnrichmentOffer): Boolean = db.withTransaction {
        val profile = cloudDao.profile()
        if (profile?.accountId != accountId) return@withTransaction false
        val row = dao.find(PERSONAL_LIBRARY, offer.id) ?: return@withTransaction false
        val current = applyEnrichment(row.visible(), offer, clock()) ?: return@withTransaction false
        check(dao.update(LocalGame.own(current, profile)) == 1)
        true
    }

    suspend fun acceptAutomaticCover(accountId: String?, expected: GameDocument, cover: AutomaticCover): Boolean =
        db.withTransaction {
            val profile = cloudDao.profile()
            if (profile?.accountId != accountId) return@withTransaction false
            val row = dao.find(PERSONAL_LIBRARY, expected.id) ?: return@withTransaction false
            val updated = applyAutomaticCover(row.visible(), expected, cover, clock()) ?: return@withTransaction false
            check(dao.update(LocalGame.own(updated, profile)) == 1)
            true
        }

    suspend fun saveDraft(original: GameDocument, fields: GameFields): GameDocument = db.withTransaction {
        var newId: String
        do { newId = UUID.randomUUID().toString() } while (cloudDao.game(PERSONAL_LIBRARY, newId) != null)
        val row = LocalGame.own(draftForInsert(original, fields, clock(), newId), cloudDao.profile())
        dao.insert(row)
        row.visible()
    }

    suspend fun acceptScanned(original: GameDocument): GameDocument = db.withTransaction {
        val fields = original.fields()
        val codes = fields.barcodes.split(',').map(String::trim).filter(String::isNotEmpty).toSet()
        val bgg = JSONObject(original.raw).optInt("bggId")
        val profile = cloudDao.profile()
        val matching = dao.active(PERSONAL_LIBRARY).firstOrNull {
            val old = it.visible()
            val raw = JSONObject(old.raw)
            old.fields().barcodes.split(',').map(String::trim).any(codes::contains) ||
                (bgg > 0 && raw.optInt("bggId") == bgg)
        }
        if (matching == null) {
            LocalGame.own(original, profile).also { dao.insert(it) }.visible()
        } else {
            val existing = matching.visible()
            val current = existing.fields()
            val merged = (current.barcodes.split(',').map(String::trim).filter(String::isNotEmpty) + codes).distinct().joinToString(", ")
            if (current.barcodes == merged && (current.coverUrl.isNotBlank() || fields.coverUrl.isBlank())) existing
            else LocalGame.own(existing.edit(current.copy(barcodes = merged,
                coverUrl = current.coverUrl.ifBlank { fields.coverUrl }), clock()), profile)
                .also { check(dao.update(it) == 1) }.visible()
        }
    }

    /** Серия и «дополнение к» для своих игр: id → (series, expansionOf). Чужие игры не трогаем. */
    suspend fun group(changes: Map<String, Pair<String?, String?>>) = db.withTransaction {
        val profile = cloudDao.profile()
        for ((id, value) in changes) {
            val row = dao.find(PERSONAL_LIBRARY, id) ?: continue
            val doc = GameDocument.read(row.raw)
            if (doc.series == value.first?.trim()?.takeIf(String::isNotEmpty) && doc.expansionOf == value.second) continue
            check(dao.update(LocalGame.own(doc.grouped(value.first, value.second, clock()), profile)) == 1)
        }
    }

    suspend fun delete(id: String) = db.withTransaction {
        val row = dao.find(PERSONAL_LIBRARY, id) ?: return@withTransaction
        check(dao.update(LocalGame.own(GameDocument.read(row.raw).delete(clock()), cloudDao.profile())) == 1)
    }

    suspend fun importLibrary(text: String): LibraryImportPlan = db.withTransaction {
        val snapshot = dao.active(PERSONAL_LIBRARY)
        val profile = cloudDao.profile()
        val plan = parseLibraryImport(text, snapshot.map(LocalGame::visible))
        val existingIds = snapshot.mapTo(mutableSetOf(), LocalGame::id)
        for (document in plan.writes(clock())) {
            val row = LocalGame.own(document, profile)
            if (row.id in existingIds) check(dao.update(row) == 1) else dao.insert(row)
        }
        plan
    }
}

/** Apply editable fields to the full lookup document, then give the new owned row a fresh key. */
internal fun draftForInsert(original: GameDocument, fields: GameFields, now: Long, id: String): GameDocument =
    GameDocument.read(JSONObject(original.edit(fields, now).raw).put("id", id).toString())
