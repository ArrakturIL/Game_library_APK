package app.nastolki.prototype.data.catalog

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

private val titleWhitespace = Regex("[\\s\\p{Z}\\uFEFF]+")

internal fun normalizeTitle(value: String): String =
    value.replace(titleWhitespace, " ").trim().lowercase(Locale.ROOT).replace('ё', 'е')

/** Keep the complete PWA document; editing known fields must not drop the rest. */
internal class GameDocument private constructor(private val json: JSONObject) {
    val raw get() = json.toString()
    val id get() = json.getString("id")
    val title get() = json.getString("title")
    val note get() = if (json.isNull("note")) "" else json.optString("note")
    val updatedAt get() = json.getLong("updatedAt")
    val deletedAt get() = if (json.isNull("deletedAt")) null else json.getLong("deletedAt")
    val bggId get() = json.optInt("bggId").takeIf { it > 0 }
    /** Серия (PWA `series`): игры одной серии лежат в картотеке одной стопкой. */
    val series get() = if (json.isNull("series")) null else json.optString("series").trim().takeIf(String::isNotEmpty)
    /** Дополнение (PWA `expansionOf`): id основной игры; своей коробки на полке нет. */
    val expansionOf get() = if (json.isNull("expansionOf")) null else json.optString("expansionOf").takeIf(String::isNotEmpty)

    /** Серия и «дополнение к»; null убирает поле, как undefined в PWA. */
    fun grouped(series: String?, expansionOf: String?, now: Long): GameDocument {
        require(deletedAt == null)
        val data = JSONObject(raw)
        if (series.isNullOrBlank()) data.remove("series") else data.put("series", series.trim().take(60))
        if (expansionOf.isNullOrBlank() || expansionOf == id) data.remove("expansionOf") else data.put("expansionOf", expansionOf)
        data.put("updatedAt", maxOf(now, updatedAt + 1))
        return GameDocument(data)
    }

    fun edit(title: String, note: String, now: Long): GameDocument {
        require(deletedAt == null)
        val data = JSONObject(raw)
        data.put("title", cleanTitle(title))
        if (note.isBlank()) data.remove("note") else data.put("note", note.trim())
        data.put("updatedAt", maxOf(now, updatedAt + 1))
        return GameDocument(data)
    }

    fun fields() = GameFields.from(json)

    fun edit(fields: GameFields, now: Long): GameDocument {
        val updated = edit(fields.title, fields.note, now)
        fields.writeDetails(updated.json)
        return updated
    }

    fun delete(now: Long): GameDocument {
        if (deletedAt != null) return this
        val time = maxOf(now, updatedAt + 1)
        return GameDocument(JSONObject(raw).put("deletedAt", time).put("updatedAt", time))
    }

    companion object {
        fun read(raw: String) = GameDocument(JSONObject(raw))

        fun manual(title: String, note: String, now: Long, id: String = UUID.randomUUID().toString()): GameDocument {
            val data = JSONObject()
                .put("id", id).put("title", cleanTitle(title)).put("source", "manual")
                .put("categories", JSONArray()).put("barcodes", JSONArray())
                .put("createdAt", now).put("updatedAt", now)
            if (note.isNotBlank()) data.put("note", note.trim())
            return GameDocument(data)
        }

        fun manual(fields: GameFields, now: Long): GameDocument {
            val created = manual(fields.title, fields.note, now)
            fields.writeDetails(created.json)
            return created
        }

        private fun cleanTitle(title: String): String =
            title.trim { it.isWhitespace() || it == '\uFEFF' }.also {
                require(it.length in 1..240) { "Название должно содержать от 1 до 240 символов" }
            }
    }
}
