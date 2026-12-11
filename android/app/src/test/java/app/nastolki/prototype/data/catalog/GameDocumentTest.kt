package app.nastolki.prototype.data.catalog

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class GameDocumentTest {
    @Test fun nameSearchMatchesTheWebCatalog() {
        assertEquals("зелеварение 2", normalizeTitle("  ЗЁЛЕВАРЕНИЕ   2  "))
        assertEquals("акт 9", normalizeTitle("АКТ\u00a09"))
    }

    @Test fun manualGameHasAStableIdAndStartsWithoutUnknownOptionalFields() {
        val doc = GameDocument.manual("  Каркассон ", "", 42, "game-a")
        val json = JSONObject(doc.raw)
        assertEquals("game-a", doc.id)
        assertEquals("Каркассон", doc.title)
        assertEquals(42L, doc.updatedAt)
        assertEquals(42L, json.getLong("createdAt"))
        assertEquals("manual", json.getString("source"))
        assertEquals(0, json.getJSONArray("categories").length())
        assertEquals(0, json.getJSONArray("barcodes").length())
        assertFalse(json.has("note"))
        assertFalse(json.has("played"))
        assertFalse(json.has("libraryId"))
    }

    @Test fun editingDoesNotEraseFieldsFromTheOtherClient() {
        val original = GameDocument.read("""{"id":"game-a","title":"Старая","createdAt":10,"updatedAt":12,"note":"старое","bggId":123,"future":{"name":"Привет"}}""")
        val updated = original.edit("  Новая ", " ", 25)
        val json = JSONObject(updated.raw)
        assertEquals("game-a", updated.id)
        assertEquals("Новая", updated.title)
        assertEquals(10L, json.getLong("createdAt"))
        assertEquals(25L, json.getLong("updatedAt"))
        assertFalse(json.has("note"))
        assertEquals(123, json.getInt("bggId"))
        assertEquals("Привет", json.getJSONObject("future").getString("name"))
        assertEquals("Старая", original.title)
    }

    @Test fun deleteLeavesATombstoneAndDoesNotMoveTimeBackwards() {
        val original = GameDocument.manual("Игра", "", 100, "game-a")
        val deleted = original.delete(90)
        assertEquals(101L, deleted.deletedAt)
        assertEquals(101L, deleted.updatedAt)
        assertEquals(100L, JSONObject(deleted.raw).getLong("createdAt"))
        assertNull(original.deletedAt)
    }

    @Test fun anEmptyTitleIsRejectedInsteadOfStoringABrokenCard() {
        assertThrows(IllegalArgumentException::class.java) { GameDocument.manual("  ", "", 1, "game-a") }
    }
}
