package app.nastolki.prototype.feature.profile

import app.nastolki.prototype.data.catalog.CatalogCircleState
import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.feature.shelves.shelfMarks
import app.nastolki.prototype.inviteCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParityRulesTest {
    private fun circle(id: String, joined: Boolean = true, gone: Boolean = false) =
        CatalogCircleState(id, "Семья", "ABCDEFGHJK", false, joined, gone, emptyList(), null)

    @Test fun lastShelfComesBackOnlyForTheSameProfileAndALiveLibrary() {
        val saved = rememberShelf("acc-1", "fam")
        assertEquals("fam", restoreShelf(saved, "acc-1", listOf(circle("fam"))))
        assertNull("another profile", restoreShelf(saved, "acc-2", listOf(circle("fam"))))
        assertNull("library deleted", restoreShelf(saved, "acc-1", listOf(circle("fam", gone = true))))
        assertNull("left the library", restoreShelf(saved, "acc-1", listOf(circle("fam", joined = false))))
        assertNull("no such library", restoreShelf(saved, "acc-1", emptyList()))
        assertNull("my games", restoreShelf(rememberShelf("acc-1", "mine"), "acc-1", listOf(circle("fam"))))
        assertNull("nothing saved", restoreShelf(null, "acc-1", listOf(circle("fam"))))
        assertNull("signed out", restoreShelf(saved, null, listOf(circle("fam"))))
    }

    @Test fun invitationLinkGivesTheCode() {
        assertEquals("ABCDEFGHJK", inviteCode("https://nastolki-6kv.pages.dev/#join=ABCDE-FGHJK"))
        assertEquals("ABCDEFGHJK", inviteCode("https://nastolki-6kv.pages.dev/#join=abcdefghjk"))
        assertNull(inviteCode("https://nastolki-6kv.pages.dev/"))
        assertNull(inviteCode("https://nastolki-6kv.pages.dev/#join=ABC"))
        assertTrue(sameCode("ABCDE-FGHJK", "abcdefghjk"))
    }

    @Test fun sharedShelfCountsCopiesAndNamesOwners() {
        fun game(id: String, title: String, owner: String, name: String) =
            GameDocument.read("""{"id":"$id","title":"$title","updatedAt":1,"ownerId":"$owner","ownerName":"$name"}""")
        val pool = listOf(game("1", "Азул", "me", "Я"), game("2", "азул ", "ann", "Аня"), game("3", "Брюгге", "ann", "Аня"))
        val marks = shelfMarks(pool, shared = true, accountId = "me", ownIds = emptySet())
        assertEquals(mapOf("1" to 2, "2" to 2), marks.copies)
        assertEquals("моя копия", marks.owners["1"])
        assertEquals("владелец: Аня", marks.owners["2"])
        val mine = shelfMarks(pool, shared = false, accountId = "me", ownIds = emptySet())
        assertTrue(mine.copies.isEmpty() && mine.owners.isEmpty())
    }
}
