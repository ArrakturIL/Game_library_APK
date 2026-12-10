package app.nastolki.prototype.catalog

import android.content.Context
import android.icu.text.Collator
import android.icu.text.RuleBasedCollator
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.util.Locale

@Entity(tableName = "games", indices = [Index(value = ["libraryId", "deletedAt"])])
internal data class LocalGame(
    @PrimaryKey val id: String,
    val libraryId: String,
    val titleNorm: String,
    val updatedAt: Long,
    val deletedAt: Long?,
    val raw: String,
    val dirty: Boolean,
) {
    companion object {
        fun own(doc: GameDocument) = LocalGame(
            doc.id, PERSONAL_LIBRARY, normalizeTitle(doc.title), doc.updatedAt, doc.deletedAt, doc.raw, true,
        )
    }
}

private const val PERSONAL_LIBRARY = "mine"

@Dao
internal interface CatalogDao {
    @Query("SELECT * FROM games WHERE libraryId = :library AND deletedAt IS NULL AND instr(titleNorm, :query) > 0")
    fun observe(library: String, query: String): Flow<List<LocalGame>>

    @Query("SELECT * FROM games WHERE id = :id AND libraryId = :library AND deletedAt IS NULL")
    suspend fun find(library: String, id: String): LocalGame?

    @Insert suspend fun insert(row: LocalGame)
    @Update suspend fun update(row: LocalGame): Int
}

@Database(entities = [LocalGame::class], version = 1)
internal abstract class CatalogDatabase : RoomDatabase() {
    abstract fun catalogDao(): CatalogDao

    companion object {
        fun build(context: Context) =
            Room.databaseBuilder(context.applicationContext, CatalogDatabase::class.java, "nastolki-catalog.db")
                .build()
    }
}

internal class CatalogStore(private val db: CatalogDatabase, private val clock: () -> Long = System::currentTimeMillis) {
    private val dao = db.catalogDao()

    fun observe(query: String = ""): Flow<List<GameDocument>> =
        dao.observe(PERSONAL_LIBRARY, normalizeTitle(query)).map { rows ->
            val collator = Collator.getInstance(Locale.forLanguageTag("ru")).apply {
                strength = Collator.PRIMARY
                (this as? RuleBasedCollator)?.setNumericCollation(true)
            }
            rows.sortedWith(compareBy(collator) { row: LocalGame -> row.titleNorm }.thenBy { it.id })
                .map { GameDocument.read(it.raw) }
        }.flowOn(Dispatchers.Default)

    suspend fun save(id: String?, title: String, note: String): GameDocument = db.withTransaction {
        if (id == null) GameDocument.manual(title, note, clock()).also { dao.insert(LocalGame.own(it)) }
        else {
            val row = requireNotNull(dao.find(PERSONAL_LIBRARY, id)) { "Игра больше не в каталоге" }
            GameDocument.read(row.raw).edit(title, note, clock()).also { check(dao.update(LocalGame.own(it)) == 1) }
        }
    }

    suspend fun delete(id: String) = db.withTransaction {
        val row = dao.find(PERSONAL_LIBRARY, id) ?: return@withTransaction
        check(dao.update(LocalGame.own(GameDocument.read(row.raw).delete(clock()))) == 1)
    }
}
