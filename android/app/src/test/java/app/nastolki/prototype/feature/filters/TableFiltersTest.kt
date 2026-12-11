package app.nastolki.prototype.feature.filters

import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.data.catalog.GameFields
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class TableFiltersTest {
    @Test fun playedFilterHasAnOrdinaryRussianLabel() {
        assertEquals("Играли?", FilterKind.PLAYED.short)
    }
    @Test fun tableKeepsUnknownFieldsAndRespectsAllSelectedTags() {
        assertTrue(TableFilters(players=2, minutes=45, age=8, level=0).accepts(GameFields(title="Игра")))
        assertFalse(TableFilters(players=5).accepts(GameFields(title="Вдвоём", maxPlayers="2")))
        assertTrue(TableFilters(players=5).accepts(GameFields(title="Вшестером", minPlayers="6", maxPlayers="6")))
        assertFalse(TableFilters(categories=listOf("Пати","Карточные")).accepts(GameFields(title="Игра", categories="Пати")))
        assertTrue(TableFilters(categories=listOf("Пати","Карточные")).accepts(GameFields(title="Игра", categories="пати, карточные")))
        assertTrue(TableFilters(played=false).accepts(GameFields(title="Игра",played="unset")))
    }

    @Test fun ownerFilterMatchesOnlyTheSelectedLibraryMember() {
        val filter = TableFilters(owner = "first")
        val fields = GameFields(title = "Игра")
        assertTrue(filter.accepts(fields, "first"))
        assertFalse(filter.accepts(fields, "second"))
        assertFalse(filter.accepts(fields))
    }

    @Test fun pickerCannotRepeatWhenAnAlternativeExists() {
        val a = GameDocument.manual("Первая", "", 0, "a")
        val b = GameDocument.manual("Вторая", "", 0, "b")
        repeat(5) { assertEquals("b", chooseRoomGame(listOf(a,b),"a",Random(it))?.id) }
        assertEquals("a", chooseRoomGame(listOf(a),"a")?.id)
        assertNull(chooseRoomGame(emptyList(),null))
    }
}
