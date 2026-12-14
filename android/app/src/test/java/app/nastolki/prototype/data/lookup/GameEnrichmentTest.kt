package app.nastolki.prototype.data.lookup

import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.data.catalog.GameFields
import org.json.JSONObject
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class GameEnrichmentTest {
    private fun game(raw: String) = GameDocument.read(raw)

    @Test fun applyOnlyFillsMissingAndPreservesRawData() {
        val current = game("""{"id":"one","title":"Каркасон","updatedAt":10,"maxPlayers":4,"minAge":12,"coverUrl":"data:image/png;base64,old","extra":{"stars":2},"categories":["Семейные"]}""")
        val result = applyEnrichment(current, EnrichmentOffer("one", "Каркасон", "Каркассон",
            GameFields(minPlayers = "2", maxPlayers = "8", minAge = "7", coverUrl = "https://example.org/box.png",
                categories = "Абстрактные")), 5)!!
        assertEquals("Каркассон", result.title)
        assertEquals("2", result.fields().minPlayers)
        assertEquals("4", result.fields().maxPlayers)
        assertEquals("12", result.fields().minAge)
        assertEquals("Семейные", result.fields().categories)
        assertEquals("data:image/png;base64,old", result.fields().coverUrl)
        assertEquals(2, JSONObject(result.raw).getJSONObject("extra").getInt("stars"))
        assertEquals(11L, result.updatedAt)
    }

    @Test fun staleOfferAndInvalidRangeCannotOverwriteCurrentGame() {
        val current = game("""{"id":"one","title":"Новое имя","updatedAt":10,"minPlayers":5}""")
        assertNull(applyEnrichment(current, EnrichmentOffer("one", "Старое имя", "Автозамена"), 11))
        val result = applyEnrichment(current, EnrichmentOffer("one", "Новое имя",
            fill = GameFields(maxPlayers = "4", minAge = "8")), 11)!!
        assertEquals("", result.fields().maxPlayers)
        assertEquals("8", result.fields().minAge)
    }

    @Test fun coversSkipOwnedImagesAndRespectRetryAndBatchLimit() {
        val covered = game("""{"id":"covered","title":"A","updatedAt":0,"coverUrl":"https://example.org/a.png"}""")
        val games = listOf(covered) + (1..45).map { game("""{"id":"g$it","title":"B","updatedAt":0}""") }
        val now = 8 * ENRICHMENT_DAY
        val candidates = coverWork(games, mapOf("g1|B" to now - 6 * ENRICHMENT_DAY, "g2|B" to now - 7 * ENRICHMENT_DAY), now)
        assertEquals(40, candidates.size)
        assertEquals("g2", candidates.first().id)
        assertTrue(candidates.none { it.id == "covered" || it.id == "g1" })
    }

    @Test fun titlesDeduplicateSortAndNeverSendKnownOrDismissedGames() {
        val games = listOf(
            game("""{"id":"old","title":"Odds","updatedAt":1}"""),
            game("""{"id":"known","title":"Known","bggId":78,"updatedAt":7}"""),
            game("""{"id":"skip","title":"Exact","updatedAt":8}"""),
            game("""{"id":"dupe","title":"Odds","updatedAt":10}"""),
            game("""{"id":"middle","title":"Dice","updatedAt":5}"""),
        )
        assertEquals(listOf("Odds", "Dice"), titleWork(games, setOf("skip|Exact")))
    }
    @Test fun lookupUsesExistingEndpointsAndSendsNoProfileData() = runBlocking {
        val g = game("""{"id":"secret-id","title":"A & B","updatedAt":0,"bggId":42,"barcodes":["12345678"],"altTitles":["Игры & друзья"],"ownerName":"do not send"}""")
        val api = LookupClient(object : LookupTransport {
            override suspend fun get(path: String): LookupResponse {
                if (path.startsWith("/api/cover")) {
                    assertTrue(path.startsWith("/api/cover?title=A+%26+B&alt="))
                    assertTrue(path.endsWith("&bggId=42&code=12345678"))
                    return LookupResponse(200, JSONObject("""{"url":"https://cf.geekdo-images.com/box.png"}"""))
                }
                assertEquals("/api/gameinfo?title=A+%26+B&year=2021&bggId=42", path)
                return LookupResponse(200, JSONObject("""{"info":{"ruTitle":"Название","minAge":8}}"""))
            }

            override suspend fun post(path: String, body: JSONObject): LookupResponse {
                assertEquals("/api/titles", path)
                assertEquals(setOf("titles"), body.keys().asSequence().toSet())
                assertEquals("Каркасон", body.getJSONArray("titles").getString(0))
                return LookupResponse(200, JSONObject("""{"fixes":[{"i":0,"to":"Каркассон"},{"i":-1,"to":"Не игра"}]}"""))
            }
        })
        assertEquals("https://cf.geekdo-images.com/box.png", api.coverFor(g))
        assertEquals(mapOf("Каркасон" to "Каркассон"), api.titleSuggestions(listOf("Каркасон")))
        assertEquals("8", api.gameInfo(g.title, 2021, 42)?.minAge)
    }
}
