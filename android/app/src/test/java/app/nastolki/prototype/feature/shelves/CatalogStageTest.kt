package app.nastolki.prototype.feature.shelves

import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.data.catalog.GameFields
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class CatalogStageTest {
    @Test fun detailsRoundTripAndOptionalClearsDoNotLoseUnknownFields() {
        val original = GameDocument.read("""{"id":"a","title":"Игра","updatedAt":1,"future":{"x":1},"year":1999,"played":false,"bggId":123}""")
        val updated = original.edit(
            GameFields(title = "Дюна", year = "2021", minPlayers = "2", maxPlayers = "4",
                minMinutes = "60", maxMinutes = "120", minAge = "14", complexity = "2.8",
                categories = "Стратегии, Своя, стратегии", played = "yes", barcodes = "01234567, 9781234567890", note = "Дома"),
            20,
        )
        val fields = updated.fields()
        assertEquals("Дюна", fields.title)
        assertEquals("Стратегии, Своя", fields.categories)
        assertEquals("2", fields.minPlayers)
        assertEquals("120", fields.maxMinutes)
        assertEquals("yes", fields.played)
        assertTrue(JSONObject(updated.raw).getBoolean("played"))
        assertEquals("01234567, 9781234567890", fields.barcodes)
        val cleared = JSONObject(updated.edit(fields.copy(year = "", played = "unset"), 21).raw)
        assertFalse(cleared.has("year"))
        assertFalse(cleared.has("played"))
        assertEquals(123, cleared.getInt("bggId"))
        assertEquals(1, cleared.getJSONObject("future").getInt("x"))
    }

    @Test fun invalidRangesAreNotSilentlySaved() {
        val valid = GameFields(title = "Игра")
        for (draft in listOf(
            valid.copy(minPlayers = "4", maxPlayers = "2"),
            valid.copy(minMinutes = "120", maxMinutes = "30"),
            valid.copy(year = "1500"),
            valid.copy(barcodes = "13abc"),
            valid.copy(complexity = "NaN"),
        )) assertThrows(IllegalArgumentException::class.java) { GameDocument.manual(draft, 1) }
    }

    @Test fun stableSpinesAndEveryGameReachableInLargeCollection() {
        assertEquals(0x4f9f2cabL, spineHash("hello"))
        val ids = (1..400).map { "game-$it" }
        val rows = shelfRows(ids)
        assertEquals(ids, rows.flatten().flatten())
        assertTrue(rows.all { it.size in 1..2 })
        assertTrue(rows.flatten().all { cell -> cell.sumOf(::spineWidth) + (cell.size - 1).coerceAtLeast(0) <= 95 })
        assertEquals(4, shelfRows(emptyList()).size)
    }

    @Test fun fileTabsTreatLatinCyrillicAndNumbersSeparately() {
        assertEquals("A–Z", catalogLetter("Azul"))
        assertEquals("А", catalogLetter("Аркхэм"))
        assertEquals("Е", catalogLetter("Ёрш"))
        assertEquals("#", catalogLetter("7 чудес"))
    }
}
