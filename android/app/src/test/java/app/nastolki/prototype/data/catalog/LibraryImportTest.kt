package app.nastolki.prototype.data.catalog

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream

class LibraryImportTest {
    @Test fun extractsFencedOrSurroundedLibraryAndCleansPwaFields() {
        val text = """
            Вот файл:
            ```json
            {"games":[{"title":" Каркассон ","minPlayers":5,"maxPlayers":2,
                "minMinutes":"35", "year":30,"minAge":7,"complexity":"1,9",
                "categories":["семейные","Тайлы","Семейные"],"bggId":822,
                "played":false,"barcodes":["01234567","123456789012345","wrong"]},{"name":"  "}]}
            ```
        """.trimIndent()
        val plan = parseLibraryImport(text, emptyList())
        assertEquals(1, plan.skipped)
        val g = JSONObject(plan.writes(1).single().raw)
        assertEquals("Каркассон", g.getString("title"))
        assertEquals("ai-import", g.getString("source"))
        assertEquals(2, g.getInt("minPlayers"))
        assertEquals(5, g.getInt("maxPlayers"))
        assertEquals(35, g.getInt("minMinutes"))
        assertEquals(1.9, g.getDouble("complexity"), 0.001)
        assertFalse(g.has("year"))
        assertFalse(g.getBoolean("played"))
        assertEquals("[\"Семейные\",\"Тайлы\"]", g.getJSONArray("categories").toString())
        assertEquals("01234567", g.getJSONArray("barcodes").getString(0))
        assertEquals(1, g.getJSONArray("barcodes").length())
        assertEquals(1, parseLibraryImport("""Готово [{"title":"Азул"}] Конец.""", emptyList()).added)
    }

    @Test fun supplementsOnlyBlankFieldsAndSkipsDuplicateTitlesAndBggInSameFile() {
        val existing = GameDocument.read("""{"id":"old","title":"Каркассон","minPlayers":2,"updatedAt":10,"note":"Моё","custom":{"preserve":true}}""")
        val plan = parseLibraryImport("""
            [{"title":"Каркасон","bggId":822,"minPlayers":3,"maxPlayers":5,"categories":["Детские"],"note":"Чужое"},
            {"title":"Каркассон","year":2000,"maxPlayers":4},
            {"title":"Диксит","bggId":123},
            {"title":"дИКСИТ"},
            {"title":"Dixit","bggId":123}]
        """.trimIndent(), listOf(existing))
        assertEquals(listOf(true,true,false,true,true), plan.items.map { it.duplicate })
        assertEquals(1, plan.supplemented)
        assertEquals("Каркассон", plan.items.first().matchTitle)
        val changed = plan.writes(5).single { it.id == "old" }
        val json = JSONObject(changed.raw)
        assertEquals(11L, changed.updatedAt)
        assertEquals(822, json.getInt("bggId"))
        assertEquals(2, json.getInt("minPlayers"))
        assertEquals(5, json.getInt("maxPlayers"))
        assertEquals(2000, json.getInt("year"))
        assertEquals("Моё", changed.note)
        assertTrue(json.getJSONObject("custom").getBoolean("preserve"))
        assertFalse(JSONObject(existing.raw).has("year"))
    }

    @Test fun contradictoryEditionIdsDoNotFuzzyMatchAndSupplementDoesNotBreakRanges() {
        val existing = GameDocument.read("""{"id":"old","title":"Каркассон","bggId":822,"minPlayers":6,"updatedAt":10}""")
        val plan = parseLibraryImport("""[{"title":"Каркасон","bggId":895,"maxPlayers":5},{"title":"Каркассон","maxPlayers":4}]""", listOf(existing))
        assertFalse(plan.items[0].duplicate)
        assertTrue(plan.items[1].duplicate)
        assertEquals(0, plan.supplemented)
        assertEquals(1, plan.writes(11).size)
    }

    @Test fun exportIsCompatibleAndDoesNotCopyOwnershipOrTombstones() {
        val existing = GameDocument.read("""{"id":"keep","title":"Серп","bggId":42,"createdAt":3,"updatedAt":10,
            "libraryId":"lib","ownerId":"id","ownerName":"name","source":"manual","dirty":1,
            "barcodes":[],"categories":["Стратегии"],"custom":{"id":"untouched"}}""")
        val export = exportLibrary(listOf(existing, existing.delete(20)), "Клуб", 1000)
        val root = JSONObject(export)
        assertEquals("nastolki-library", root.getString("format"))
        assertEquals(1, root.getInt("version"))
        assertEquals("1970-01-01T00:00:01Z", root.getString("exportedAt"))
        val doc = root.getJSONArray("games").getJSONObject(0)
        for (key in listOf("id","libraryId","ownerId","ownerName","source","dirty","createdAt","updatedAt","barcodes")) assertFalse(key, doc.has(key))
        assertEquals(1, root.getJSONArray("games").length())
        val read = parseLibraryImport(export, emptyList()).writes(99).single()
        assertEquals("untouched", JSONObject(read.raw).getJSONObject("custom").getString("id"))
    }

    @Test fun rejectsInvalidInputAndKeepsOnlySuitableImageReferences() {
        for (bad in listOf("просто текст", """{"foo":1}""", """{"games":[{}]}""")) {
            assertThrows(LibraryImportError::class.java) { parseLibraryImport(bad, emptyList()) }
        }
        val plan = parseLibraryImport("""[
            {"title":"A","coverUrl":"http://example.org"},
            {"title":"B","coverUrl":"https://example.org/cover.jpg"},
            {"title":"C","coverUrl":"data:image/png;base64,AAAA"},
            {"title":"D","coverUrl":"data:image/jpeg;base64,/9j/2Q=="}
        ]""", emptyList())
        assertEquals(listOf("", "https://example.org/cover.jpg", "", "data:image/jpeg;base64,/9j/2Q=="), plan.writes(0).map { it.fields().coverUrl })
        assertThrows(LibraryImportError::class.java) { readLibraryImport(ByteArrayInputStream(byteArrayOf(0xc0.toByte()))) }
    }
}
