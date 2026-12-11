package app.nastolki.prototype.data.party

import java.security.SecureRandom
import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.data.catalog.GameFields
import org.junit.Assert.*
import org.junit.Test

class PartyToolsTest {
    @Test fun tiesMissingAndLowestScore() {
        assertEquals(setOf(0, 2), winningSeats(listOf(7.0, null, 7.0, -2.0), false))
        assertEquals(setOf(3), winningSeats(listOf(7.0, null, 7.0, -2.0), true))
        assertTrue(winningSeats(listOf(null, Double.NaN), false).isEmpty())
        assertEquals(setOf(0), winningSeats(listOf(0.0, null), false))
    }

    @Test fun randomOrderNeverDuplicatesAndTeamsAreBalanced() {
        val random = SecureRandom()
        repeat(100) {
            val order = randomOrder(10, random)
            assertEquals((0..9).toList(), order.sorted())
            val teams = assignTeams(10, 3, random).groupingBy { it }.eachCount()
            assertEquals(setOf(0,1,2), teams.keys)
            assertEquals(listOf(3,3,4), teams.values.sorted())
        }
    }

    @Test fun dustRequiresJournalAndUsesTitleForRecordsWithoutGameId() {
        val now = 500 * DAY_MS
        val recent = GameDocument.manual(GameFields("Каркассон"), now - 240 * DAY_MS)
        val old = GameDocument.manual(GameFields("Азул"), now - 240 * DAY_MS)
        val play = PartyPlay("p", null, "КАРКАССОН", now - 5 * DAY_MS, 8, emptyList(), null)
        assertTrue(dustyGameIds(listOf(old,recent), emptyList(), now).isEmpty())
        assertEquals(setOf(old.id), dustyGameIds(listOf(old,recent), listOf(play), now))
    }

    @Test fun flipRunsOnlyTheAlreadyFallenSandAndTimeNeverGoesNegative() {
        assertEquals(60_000L, flipSand(60_000L, 0L))
        assertEquals(12_250L, flipSand(60_000L, 47_750L))
        assertEquals(0L, remainingSand(100L, 101L))
        assertEquals("1:00", sandClock(59_999L))
        assertEquals("0:01", sandClock(1L))
        assertEquals("0:00", sandClock(0L))
    }
}
