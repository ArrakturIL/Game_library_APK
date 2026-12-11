package app.nastolki.prototype.data.lookup

import app.nastolki.prototype.data.catalog.GameDocument
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class NativeLookupTest {
    @Test fun canonicalBarcodeThrottlesEmptyAndPreservesLeadingZero() {
        assertEquals("0036000291452", canonicalLookupBarcode("036000 291452"))
        assertEquals("55123457", canonicalLookupBarcode("5512 3457"))
        assertNull(canonicalLookupBarcode("note 55123457"))
        assertNull(canonicalLookupBarcode("1234"))
        assertNull(canonicalLookupBarcode("123456789012345"))
    }

    @Test fun exactOwnBarcodeWithoutCoverStillWorksWithoutNetwork() = runBlocking {
        val document = GameDocument.read("""{"title":"Игра","id":"mine","updatedAt":1,"barcodes":["036000291452"]}""")
        val api = LookupClient(LookupTransport { throw LookupFailure("Нет связи") })
        val r = api.resolveBarcode("0036000291452", listOf(document)) as BarcodeResolution.Existing
        assertEquals(document.id, r.game.id)
        assertEquals("0036000291452", r.barcode)
        assertNull(r.cover)
    }

    @Test fun searchEncodesQueryLoadsDetailsAndMapsPwaCategories() = runBlocking {
        val calls = mutableListOf<String>()
        val api = LookupClient(LookupTransport {
            calls += it
            if (it.startsWith("/api/bgg/search")) response("""{"hits":[{"id":20,"name":"Карта & лес","year":2019},{"id":21,"name":"Expansion","isExpansion":true}]}""")
            else response("""{"things":[{"id":20,"name":"Forest","altNames":["Лес"],"year":2019,"minPlayers":2,"maxPlayers":2,"minMinutes":20,"maxMinutes":45,"minAge":10,"weight":2.4,"mechanics":["Cooperative Game"],"subdomains":["familygames"],"categories":["Adventure"],"image":"https://example.org/cover.jpg"}]}""")
        })
        val hit = api.search("Карта & лес").first()
        val data = api.searchDraft(hit, null).toImportObject()
        assertTrue(calls.first().contains("%26"))
        assertFalse(calls.first().contains("Карта"))
        assertEquals("/api/bgg/thing?ids=20", calls.last())
        assertEquals(20, data.getInt("bggId"))
        assertEquals("Лес", data.getString("title"))
        assertEquals(2.4, data.getDouble("complexity"), 0.001)
        assertEquals("[\"Семейные\",\"Приключения\",\"Кооперативы\",\"Дуэльные\"]", data.getJSONArray("categories").toString())
    }

    @Test fun confidenceAndFallbackNeverClaimAnUnverifiedGuess() = runBlocking {
        val low = LookupClient(LookupTransport { response("""{"candidates":[{"id":5,"name":"Catan Board Game 5th Edition by Catan Studio","confidence":28}],"verified":false}""") })
        val guessed = low.resolveBarcode("0036000291452", emptyList()) as BarcodeResolution.Name
        assertEquals("Catan", guessed.title)
        val calls = mutableListOf<String>()
        val high = LookupClient(LookupTransport { path ->
            calls += path
            when {
                path.startsWith("/api/barcode") -> response("""{"candidates":[{"id":5,"name":"Catan","confidence":78}],"verified":false}""")
                path.startsWith("/api/bgg/thing") -> response("""{"off":true}""", 503)
                else -> response("""{"info":{"ruTitle":"Колонизаторы","minAge":10,"complexity":2.1}}""")
            }
        })
        val r = high.resolveBarcode("0036000291452", emptyList()) as BarcodeResolution.Found
        assertFalse(r.sure)
        assertEquals(5, r.draft.bggId)
        assertEquals("Колонизаторы", r.draft.fields.title)
        assertEquals("10", r.draft.fields.minAge)
        assertEquals(3, calls.size)
    }

    @Test fun collectionPollsAndBatchesAtMostTwentyWithDraftFallback() = runBlocking {
        var userRequests = 0
        val thingRequests = mutableListOf<Int>()
        val stages = mutableListOf<String>()
        val api = LookupClient(LookupTransport { path ->
            if (path.startsWith("/api/bgg/collection")) {
                assertTrue(path.endsWith("My+Nick"))
                if (++userRequests < 3) response("""{"pending":true}""", 202)
                else response(JSONObject().put("games", org.json.JSONArray((1..21).map {
                    JSONObject().put("id",it).put("name","Game ${it}")
                })).toString())
            } else {
                thingRequests += path.substringAfter('=').split(',').size
                response("""{"things":[]}""")
            }
        }, pause = {})
        val games = api.collection("My Nick", stages::add)
        assertEquals(listOf(20,1), thingRequests)
        assertEquals(21, games.size)
        assertEquals(21, games.last().bggId)
        assertTrue(stages.any { it.startsWith("BGG собирает") })
    }

    @Test fun unavailableAndMalformedServiceAreDifferentFromZeroResults() {
        val off = LookupClient(LookupTransport { response("""{"error":"Токен не задан","off":true}""", 503) })
        val err = assertThrows(LookupFailure::class.java) { runBlocking { off.search("Азул") } }
        assertTrue(err.serviceOff)
        val malformed = LookupClient(LookupTransport { response("{}") })
        assertThrows(LookupFailure::class.java) { runBlocking { malformed.search("Азул") } }
    }

    private fun response(json: String, status: Int = 200) = LookupResponse(status, JSONObject(json))
}
