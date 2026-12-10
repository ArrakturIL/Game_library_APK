package app.nastolki.prototype.room

import org.junit.Assert.*
import org.junit.Test

class RoomLayoutTest {
    @Test fun stageFitsTheSmallAndLargePhonesWithNoControlOverlap() {
        for ((w,h) in listOf(360f to 748f, 412f to 861f, 412f to 605f)) {
            val stage = RoomLayout(w,h)
            assertTrue(stage.cabinet.bottom <= stage.table.bottom)
            assertTrue(stage.cabinet.top >= stage.header.bottom - .001f)
            assertTrue(stage.tools.top >= stage.table.bottom - .001f)
            assertTrue(stage.tools.bottom <= h)
            assertTrue(stage.openBox.left > 0 && stage.openBox.right < w)
        }
    }

    @Test fun travelingObjectStartsAtItsRealSpineAndReturnsToIt() {
        val stage = RoomLayout(390f, 800f)
        val source = RoomRect(135f, 168f, 24f, 66f)
        assertEquals(source, stage.boxAt(source, 0f))
        assertEquals(stage.openBox, stage.boxAt(source, 1f))
        assertTrue(stage.boxAt(source,.5f).centerY < (source.centerY + stage.openBox.centerY) / 2f)
        assertEquals(source, stage.boxAt(source,-.1f))
    }

    @Test fun exampleNeverMasksOrMutatesOwnGames() {
        assertEquals(listOf("a"), roomSource(listOf("a"), listOf("sample"), false))
        assertEquals(listOf("sample"), roomSource(emptyList<String>(), listOf("sample"), true))
        assertEquals(emptyList<String>(), roomSource(emptyList<String>(), listOf("sample"), false))
    }
}
