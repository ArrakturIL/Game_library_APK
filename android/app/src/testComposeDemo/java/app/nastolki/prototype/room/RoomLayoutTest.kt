package app.nastolki.prototype.room

import org.junit.Assert.*
import org.junit.Test

class RoomLayoutTest {
    @Test fun fullHeightUsesOriginalStageCoordinatesAndFourRows() {
        val stage = RoomLayout(390f, 844f)
        assertEquals(1f, stage.unit, .001f)
        assertEquals(0, stage.cutRows)
        assertEquals(RoomRect(0f, 108f, 390f, 416.6f), stage.cabinet)
        assertEquals(RoomRect(-85f, 536f, 560f, 191.2f), stage.table)
        assertEquals(RoomRect(8f, 744f, 374f, 86f), stage.tools)
    }

    @Test fun shortHeightCutsOneRowInsteadOfSquashingTheBookcase() {
        val stage = RoomLayout(390f, 678f)
        assertEquals(1f, stage.unit, .001f)
        assertEquals(1, stage.cutRows)
        assertEquals(416.6f - 91.93f, stage.cabinet.height, .001f)
        assertEquals(353.4f - 91.93f, stage.window.height, .001f)
        assertEquals(664f, stage.tools.bottom, .001f)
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
