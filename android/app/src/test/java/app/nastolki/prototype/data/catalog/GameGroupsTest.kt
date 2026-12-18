package app.nastolki.prototype.data.catalog

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameGroupsTest {
    private fun g(id: String, title: String, bgg: Int? = null, series: String? = null, of: String? = null) = GameDocument.read(
        JSONObject().put("id", id).put("title", title).put("updatedAt", 1L).apply {
            bgg?.let { put("bggId", it) }; series?.let { put("series", it) }; of?.let { put("expansionOf", it) }
        }.toString())

    private val architects = g("a", "Архитекторы Западного королевства", 1, "Западное королевство")
    private val viscounts = g("v", "Виконты Западного королевства", 2, "Западное королевство")
    private val andor = g("n", "Андор", 10)
    private val hero = g("h", "Андор: Тёмный герой", 11, of = "n")

    @Test fun dlcHasNoBoxWhileItsBaseIsThere() {
        val orphan = g("o", "Каракас: дополнение", of = "gone")
        assertEquals(listOf("a", "n", "o"), withoutDlc(listOf(architects, andor, hero, orphan)).map { it.id })
        assertEquals(listOf("h"), dlcByBase(listOf(andor, hero))["n"]?.map { it.id })
    }

    @Test fun seriesIsOneStackUnderItsOwnLetter() {
        val items = catalogItems(listOf(architects, viscounts, andor, hero))
        assertEquals(listOf("Андор", "Западное королевство"), items.map { it.title })
        assertEquals(listOf("h"), (items[0] as CatalogItem.Single).entry.dlc.map { it.id })
        assertEquals(listOf("a", "v"), (items[1] as CatalogItem.Series).entries.map { it.game.id })
        assertTrue(catalogItems(listOf(architects, viscounts), setOf("v")).single() is CatalogItem.Single)
    }

    @Test fun commonPartOfTitles() {
        assertEquals("Западного королевства", commonTitle(listOf("Архитекторы Западного королевства", "Паладины Западного королевства")))
        assertEquals("Андор", commonTitle(listOf("Андор", "Андор: Последняя надежда")))
        assertNull(commonTitle(listOf("Каркассон", "Манчкин")))
    }

    @Test fun suggestsSeriesAndDlcFromBgg() {
        val wk = listOf("West Kingdom Trilogy (Garphill Games)")
        val links = mapOf(1 to BggLinks(wk, emptyList(), false), 2 to BggLinks(wk, emptyList(), false),
            10 to BggLinks(emptyList(), emptyList(), false), 11 to BggLinks(emptyList(), listOf(10), true))
        val fresh = listOf(g("a", "Архитекторы Западного королевства", 1), g("v", "Виконты Западного королевства", 2), andor, g("h", "Андор: Тёмный герой", 11))
        val s = suggestGroups(fresh, links, emptySet())
        assertEquals("n", (s[0] as GroupSuggestion.Dlc).base.id)
        assertEquals("Западного королевства", (s[1] as GroupSuggestion.Series).name)
        assertEquals(1, suggestGroups(fresh, links, setOf(s[0].key)).size)
        assertTrue(suggestGroups(listOf(architects, viscounts, andor, hero), links, emptySet()).isEmpty())
    }

    @Test fun groupingWritesOnlyOwnGamesAndUngroupFreesDlc() {
        val all = listOf(architects, andor, hero)
        assertEquals(mapOf("h" to (null to "n"), "n" to (null to null)),
            groupChanges(GroupAction.MakeDlc(listOf("n", "h"), "n"), all, setOf("n", "h")))
        assertEquals(setOf("n", "h"), groupChanges(GroupAction.Ungroup(listOf("n")), all, setOf("n", "h")).keys)
        assertEquals(emptyMap<String, Pair<String?, String?>>(), groupChanges(GroupAction.MakeSeries(listOf("a"), "X"), all, setOf("n")))
        val doc = andor.grouped("  Серия ", "n", 5)
        assertEquals("Серия", doc.series)
        assertNull(doc.expansionOf)
    }
}
