package app.nastolki.prototype.data.cloud

import app.nastolki.prototype.data.catalog.GameDocument
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class CloudSyncTest {
    private class MemoryStore(var mine: CloudLocalProfile) : CloudStore, CloudTransaction {
        val gameRows = linkedMapOf<Pair<String, String>, CloudLocalGame>()
        val circleRows = linkedMapOf<String, CloudLocalCircle>()
        override suspend fun <T> transaction(block: suspend CloudTransaction.() -> T): T {
            val old = mine
            val games = LinkedHashMap(gameRows)
            val circles = LinkedHashMap(circleRows)
            return try { block(this) } catch (e: Exception) {
                mine = old
                gameRows.clear()
                gameRows.putAll(games)
                circleRows.clear()
                circleRows.putAll(circles)
                throw e
            }
        }
        override suspend fun profile() = mine
        override suspend fun putProfile(profile: CloudLocalProfile) { mine = profile }
        override suspend fun circles() = circleRows.values.toList()
        override suspend fun putCircle(circle: CloudLocalCircle) { circleRows[circle.id] = circle }
        override suspend fun deleteCircle(id: String) { circleRows.remove(id) }
        override suspend fun game(libraryId: String, localId: String) = gameRows[libraryId to localId]
        override suspend fun games(libraryId: String, dirtyOnly: Boolean, limit: Int) =
            gameRows.values.filter { it.libraryId == libraryId && (!dirtyOnly || it.dirty) }.take(limit)
        override suspend fun putGame(row: CloudLocalGame) { gameRows[row.libraryId to row.localId] = row }
        override suspend fun deleteGame(libraryId: String, localId: String) { gameRows.remove(libraryId to localId) }
    }

    @Test fun noSessionWorksFullyOfflineAndMakesNoRequest() = runBlocking {
        val store = MemoryStore(CloudLocalProfile("mine"))
        val engine = engine(store) { _, _ -> throw AssertionError("network without a session") }
        assertEquals(CloudSyncCount(), engine.syncAll())
    }

    @Test fun loginRestoresExistingMembershipOnAnEmptyPhoneWithoutJoiningAgain() = runBlocking {
        val store = MemoryStore(CloudLocalProfile("mine"))
        val calls = mutableListOf<String>()
        val engine = engine(store) { path, body ->
            calls += path
            when (path) {
                "/api/login" -> reply("""{"id":"me","name":"Я","login":"tester","token":"fake-session"}""")
                "/api/sync" -> if (body.optBoolean("discoverLibraries")) {
                    assertEquals(0, body.getJSONArray("circles").length())
                    reply("""{"name":"Я","seq":0,"more":false,"games":[],"circles":[],"memberships":[{"id":"circle","name":"Семья","code":"ABCDEFGHJK"}]}""")
                } else {
                    assertEquals("ABCDEFGHJK", body.getJSONArray("circles").getJSONObject(0).getString("code"))
                    reply("""{"name":"Я","seq":0,"more":false,"games":[],"circles":[{"id":"circle","name":"Семья","code":"ABCDEFGHJK","members":[{"id":"friend","name":"Друг"}],"cursors":{"friend":1},"more":false,"games":[{"owner":"friend","game":${wire("copy", 1)}}]}]}""")
                }
                else -> error("Не нужно обращаться к $path")
            }
        }
        assertEquals(1, engine.login("tester", "secret1").received)
        assertEquals(listOf("/api/login", "/api/sync", "/api/sync"), calls)
        assertTrue(store.circleRows.getValue("circle").joined)
        assertNull(store.circleRows.getValue("circle").admin)
        assertEquals("Друг", store.gameRows.values.first { it.libraryId == "circle" }.ownerName)
    }

    @Test fun workerSyncDoesNotPollAndDoesNotFetchSharedCircles() = runBlocking {
        val store = signedIn()
        store.putCircle(CloudLocalCircle("circle", "Семья", "ABCDEFGHJK", joined = true))
        var calls = 0
        val engine = engine(store) { path, body ->
            assertEquals("/api/profile/sync", path)
            assertEquals(1, body.getJSONArray("changes").length())
            assertFalse(body.has("circles"))
            calls++
            reply("""{"name":"Я","seq":4,"more":false,"games":[]}""")
        }
        assertEquals(CloudSyncCount(), engine.syncPendingOwned())
        assertEquals(0, calls)
        store.putGame(row("local-edit", 1, dirty = true))
        assertEquals(CloudSyncCount(1, 0), engine.syncPendingOwned())
        assertEquals(1, calls)
        assertFalse(store.game("mine", "local-edit")!!.dirty)
    }

    @Test fun changeDuringNetworkIsNotAcknowledgedAndUnknownFieldsSurvive() = runBlocking {
        val store = signedIn()
        store.putGame(row("my", 1, dirty = true))
        var calls = 0
        val engine = engine(store) { path, body ->
            assertEquals("/api/sync", path)
            val change = body.getJSONArray("changes").getJSONObject(0)
            assertEquals(9, change.getJSONObject("future").getInt("edition"))
            assertFalse(change.has("dirty"))
            assertFalse(change.has("libraryId"))
            if (++calls == 1) {
                store.putGame(row("my", 2, dirty = true))
                reply("""{"name":"Имя","seq":4,"more":false,"games":[${wire("my", 1)}],"circles":[]}""")
            } else {
                assertEquals(4L, body.getLong("since"))
                assertEquals(2L, change.getLong("updatedAt"))
                reply("""{"name":"Имя","seq":5,"more":false,"games":[],"circles":[]}""")
            }
        }
        assertEquals(CloudSyncCount(2, 0), engine.syncAll())
        assertEquals(2L, store.game("mine", "my")!!.game.updatedAt)
        assertFalse(store.game("mine", "my")!!.dirty)
        assertEquals(5L, store.mine.seq)
        assertEquals(99L, store.mine.syncedAt)
    }

    @Test fun sharedCopiesAreNamespacedOwnedElsewhereAndDeparturesDisappear() = runBlocking {
        val store = signedIn()
        val old = CloudLocalCircle("circle", "Семья", "ABCDEFGHJK", joined = true, cursors = mapOf("friend" to 1))
        store.putCircle(old)
        store.putGame(row("circle/departed/same", 1, library = "circle", owner = "departed"))
        store.putGame(row("circle/friend/older", 8, library = "circle", owner = "friend"))
        store.putGame(row("same", 9))
        var calls = 0
        val engine = engine(store) { _, body ->
            val cursors = body.getJSONArray("circles").getJSONObject(0).getJSONObject("cursors")
            val expected = if (++calls == 1) 1 else 2
            assertEquals(expected.toLong(), cursors.getLong("friend"))
            reply("""{
              "name":"Новый я","seq":5,"more":false,
              "games":[${wire("arrived", 4, deleted = true)}],
              "circles":[{"code":"ABCDEFGHJK","id":"circle","name":"Друзья",
                "members":[{"id":"friend","name":"Новый друг"},{"id":"me","name":"Новый я"}],
                "cursors":{"friend":${expected + 1}},"more":${calls == 1},
                "games":[{"owner":"friend","game":${wire("same", 3)}},{"owner":"me","game":${wire("same", 10)}}]
              }]
            }""")
        }
        assertEquals(CloudSyncCount(0, 2), engine.syncAll())
        assertEquals(2, calls)
        assertEquals(9L, store.game("mine", "same")!!.game.updatedAt)
        assertEquals(4L, store.game("mine", "arrived")!!.game.deletedAt)
        assertNull(store.game("circle", "circle/departed/same"))
        assertEquals("Новый друг", store.game("circle", "circle/friend/older")!!.ownerName)
        val theirs = store.game("circle", "circle/friend/same")!!
        assertEquals("same", theirs.game.id)
        assertEquals("circle/friend/same", theirs.localDocument().id)
        assertFalse(theirs.dirty)
        assertEquals(3L, store.circleRows["circle"]!!.cursors["friend"])
    }

    @Test fun expiredOrOfflineDoesNotDropDirtyGamesAndOnly401ClearsToken() = runBlocking {
        val store = signedIn()
        store.putGame(row("my", 1, dirty = true))
        val offline = engine(store) { _, _ -> throw IOException("no network") }
        try { offline.syncAll(); fail("Expected offline") } catch (e: CloudError) { assertEquals(0, e.status) }
        assertTrue(store.game("mine", "my")!!.dirty)
        assertEquals("fake-session", store.mine.token)

        val unauthorized = engine(store) { _, _ -> reply("""{"error":"Профиль не найден"}""", 401) }
        try { unauthorized.syncAll(); fail("Expected reauth") } catch (e: CloudError) {
            assertEquals(401, e.status)
            assertEquals(RELOGIN_MESSAGE, e.message)
        }
        assertNull(store.mine.token)
        assertEquals("me", store.mine.accountId)
        assertTrue(store.game("mine", "my")!!.dirty)
    }

    @Test fun libraryFailureIsIsolatedAndRateLimitDoesNotRetry() = runBlocking {
        val store = signedIn()
        store.putCircle(CloudLocalCircle("gone", "Gone", "ABCDEFGHJK", joined = true))
        store.putCircle(CloudLocalCircle("rate", "Rate", "ABCDEFGHJM", joined = true))
        store.putCircle(CloudLocalCircle("unasked", "Unasked", "ABCDEFGHJN", joined = true))
        var calls = 0
        val engine = engine(store) { _, _ ->
            calls++
            reply("""{"name":"Я","seq":3,"more":true,"games":[${wire("new", 2)}],"circles":[
               {"code":"ABCDEFGHJK","status":404,"error":"Нет"},
               {"code":"ABCDEFGHJM","status":429,"error":"Лимит"}
            ]}""")
        }
        try { engine.syncAll(); fail("Expected limit") } catch (e: CloudError) {
            assertEquals(429, e.status)
        }
        assertTrue(store.circleRows["gone"]!!.gone)
        assertFalse(store.circleRows["rate"]!!.gone)
        assertFalse(store.circleRows["unasked"]!!.gone)
        assertNotNull(store.game("mine", "new"))
        assertEquals(1, calls)
    }

    @Test fun loginAndSafeLogoutUseActualRoutesAndPreserveUnsentOnFailure() = runBlocking {
        val store = MemoryStore(CloudLocalProfile("mine"))
        store.putGame(row("my", 1))
        val calls = mutableListOf<String>()
        val engine = engine(store) { path, body ->
            calls += path
            when (path) {
                "/api/login" -> {
                    assertEquals("саша", body.getString("login"))
                    assertEquals(" unchanged ", body.getString("password"))
                    reply("""{"id":"me","name":"Саша","login":"саша","token":"fake-session"}""")
                }
                "/api/sync" -> {
                    val first = body.getJSONArray("changes").getJSONObject(0)
                    assertEquals("me", first.getString("ownerId"))
                    assertEquals("Саша", first.getString("ownerName"))
                    reply("""{"name":"Саша","seq":4,"more":false,"games":[],"circles":[]}""")
                }
                "/api/profile/sync" -> throw IOException("offline")
                else -> throw AssertionError(path)
            }
        }
        engine.login(" САША ", " unchanged ")
        assertFalse(store.game("mine", "my")!!.dirty)
        store.putGame(row("my", 2, dirty = true))
        try { engine.logout(); fail("Expected refused logout") } catch (e: CloudError) { assertEquals(0, e.status) }
        assertTrue(store.game("mine", "my")!!.dirty)
        assertNotNull(store.mine.token)
        assertEquals(listOf("/api/login", "/api/sync", "/api/profile/sync"), calls)
    }

    @Test fun logoutKeepsOwnCatalogueAndPreventsMixingAnotherAccount() = runBlocking {
        val store = signedIn()
        store.putGame(row("my", 1))
        store.putCircle(CloudLocalCircle("circle", "Семья", "ABCDEFGHJK", joined = true))
        store.putGame(row("circle/member/game", 1, library = "circle", owner = "member"))
        val engine = engine(store) { path, _ ->
            when (path) {
                "/api/profile/sync" -> reply("""{"name":"Я","seq":1,"more":false,"games":[]}""")
                "/api/logout" -> reply("""{"ok":true}""")
                else -> throw AssertionError("No request before account switch approval: $path")
            }
        }
        engine.logout()
        assertNotNull(store.game("mine", "my"))
        assertTrue(store.circles().isEmpty())
        assertNull(store.game("circle", "circle/member/game"))
        assertNull(store.mine.token)
        assertEquals("me", store.mine.accountId)
        try { engine.login("саша", "different"); fail("Expected refused account switch") }
        catch (e: CloudError) { assertEquals(409, e.status) }
        try { engine.register("new-account", "different", "Саша"); fail("Expected refused new account") }
        catch (e: CloudError) { assertEquals(409, e.status) }
        assertNotNull(store.game("mine", "my"))
    }

    @Test fun moreWithoutCursorProgressFailsOnceAndKeepsDirtyRows() = runBlocking {
        val store = signedIn()
        store.putGame(row("my", 1, dirty = true))
        var calls = 0
        val engine = engine(store) { _, _ ->
            calls++
            reply("""{"name":"Имя","seq":0,"more":true,"games":[],"circles":[]}""")
        }
        try { engine.syncAll(); fail("Expected invalid pagination") } catch (e: CloudError) {
            assertEquals(502, e.status)
        }
        assertTrue(store.game("mine", "my")!!.dirty)
        assertEquals(1, calls)
    }

    @Test fun byteBatchAccountsForUtf8AndDoesNotStarveOversizedFirstItem() {
        val rows = List(220) { row("id-$it", 1) }
        assertEquals(200, cloudBatch(rows).size)
        val sample = row("тест", 1)
        val bytesWithoutCommas = wireJson(sample.game).toString().toByteArray(Charsets.UTF_8).size * 2
        assertEquals(1, cloudBatch(listOf(sample, sample), bytesWithoutCommas).size)
        assertEquals(2, cloudBatch(listOf(sample, sample), bytesWithoutCommas + 3).size)
        assertEquals(listOf(sample), cloudBatch(listOf(sample), 1))
    }

    @Test fun inviteCodeAndCyrillicLoginAcceptedWithoutChangingPassword() {
        assertEquals("ABCDEFGHJK", normalizeCircleCode("FJNWSXZPEF: https://example.test/#join=abcde-fghjk"))
        assertEquals("FJNWSXZPEF", normalizeCircleCode("Family code: fjnws xzpef"))
        assertEquals("саша-7", normalizeCloudLogin(" САША-7 "))
    }

    private fun signedIn() = MemoryStore(CloudLocalProfile("mine", "me", "Я", "my-login", "fake-session"))
    private fun row(id: String, time: Long, dirty: Boolean = false, library: String = "mine", owner: String? = null) =
        CloudLocalGame(id, library, GameDocument.read(wire(id.substringAfterLast('/'), time)), dirty, owner)
    private fun wire(id: String, time: Long, deleted: Boolean = false): String = JSONObject()
        .put("id", id).put("title", "Настольная игра").put("updatedAt", time).put("createdAt", 1)
        .put("categories", JSONArray()).put("barcodes", JSONArray()).put("source", "manual")
        .put("libraryId", "local").put("dirty", 1).put("future", JSONObject().put("edition", 9))
        .apply { if (deleted) put("deletedAt", time) }.toString()
    private fun reply(body: String, status: Int = 200) = CloudResponse(status, body)
    private fun engine(store: MemoryStore, server: suspend (String, JSONObject) -> CloudResponse) =
        CloudSyncEngine(JsonCloudApi(CloudTransport { path, body -> server(path, JSONObject(body)) }), store) { 99 }
}
