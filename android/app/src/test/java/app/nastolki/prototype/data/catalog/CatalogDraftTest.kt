package app.nastolki.prototype.data.catalog

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class CatalogDraftTest {
    @Test fun lookupSourceBggAndFutureFieldsSurviveWhileIdIsFresh() {
        val original = GameDocument.read("""{"id":"lookup","source":"barcode","title":"Игра",
            "createdAt":5,"updatedAt":6,"bggId":822,"future":{"release":3},"barcodes":["12345678"]}""")
        val draft = draftForInsert(original, original.fields().copy(title = "Игра: уточнение"), 9, "fresh")
        val wire = JSONObject(draft.raw)
        assertEquals("fresh", draft.id)
        assertEquals("lookup", original.id)
        assertEquals("Игра: уточнение", draft.title)
        assertEquals(9L, draft.updatedAt)
        assertEquals(5L, wire.getLong("createdAt"))
        assertEquals(822, wire.getInt("bggId"))
        assertEquals("barcode", wire.getString("source"))
        assertEquals(3, wire.getJSONObject("future").getInt("release"))
        assertEquals("12345678", wire.getJSONArray("barcodes").getString(0))
    }
}
