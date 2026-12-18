package app.nastolki.prototype.data.catalog

import java.text.Collator
import java.util.Locale

/*
 * Серии и дополнения, как в PWA (src/data/groups.ts).
 * Серия — самостоятельные игры одной линейки: на полке каждая своей коробкой, в картотеке одной стопкой.
 * Дополнение без самостоятельной игры: своей коробки нет, в фильтрах и «во что сыграть» его нет, видно в основной игре.
 * Если основной игры в списке нет, дополнение показывается как обычная игра.
 */

private val ru: Collator = Collator.getInstance(Locale.forLanguageTag("ru")).apply { strength = Collator.PRIMARY }
private val byTitle = Comparator<GameDocument> { a, b -> ru.compare(a.title, b.title) }

internal fun seriesKey(name: String) = name.trim().lowercase(Locale.ROOT).replace('ё', 'е').replace(Regex("\\s+"), " ")

private fun isDlcIn(g: GameDocument, ids: Set<String>) = g.expansionOf.let { it != null && it != g.id && it in ids }

/** Дополнения по id основной игры (только те, у кого основная игра есть в списке). */
internal fun dlcByBase(list: List<GameDocument>): Map<String, List<GameDocument>> {
    val ids = list.mapTo(HashSet()) { it.id }
    return list.filter { isDlcIn(it, ids) }.groupBy { it.expansionOf!! }.mapValues { (_, v) -> v.sortedWith(byTitle) }
}

/** Игры со своей коробкой: всё, кроме дополнений, чья основная игра есть в списке. */
internal fun withoutDlc(list: List<GameDocument>): List<GameDocument> {
    val ids = list.mapTo(HashSet()) { it.id }
    return list.filterNot { isDlcIn(it, ids) }
}

internal data class CatalogEntry(val game: GameDocument, val dlc: List<GameDocument>)

internal sealed interface CatalogItem {
    val title: String
    data class Single(val entry: CatalogEntry) : CatalogItem { override val title get() = entry.game.title }
    data class Series(val key: String, override val title: String, val entries: List<CatalogEntry>) : CatalogItem
}

/** Карточки картотеки: игра (с её дополнениями) или стопка серии. shown = null — без фильтров. */
internal fun catalogItems(list: List<GameDocument>, shown: Set<String>? = null): List<CatalogItem> {
    val dlc = dlcByBase(list)
    val series = LinkedHashMap<String, Pair<String, MutableList<CatalogEntry>>>()
    val items = mutableListOf<CatalogItem>()
    for (g in withoutDlc(list)) {
        if (shown != null && g.id !in shown) continue
        val entry = CatalogEntry(g, dlc[g.id].orEmpty())
        val name = g.series
        if (name == null) { items += CatalogItem.Single(entry); continue }
        series.getOrPut(seriesKey(name)) { name to mutableListOf() }.second += entry
    }
    for ((key, value) in series) {
        val (name, entries) = value
        items += if (entries.size == 1) CatalogItem.Single(entries[0])
        else CatalogItem.Series(key, name, entries.sortedWith(compareBy(byTitle) { it.game }))
    }
    return items.sortedWith { a, b -> ru.compare(a.title, b.title) }
}

/* ---------- Подсказки по BGG ---------- */

internal data class BggLinks(val series: List<String>, val expands: List<Int>, val isExpansion: Boolean)

internal sealed interface GroupSuggestion {
    val key: String
    data class Series(override val key: String, val name: String, val games: List<GameDocument>) : GroupSuggestion
    data class Dlc(override val key: String, val base: GameDocument, val dlc: List<GameDocument>) : GroupSuggestion
}

private val edge = Regex("^[\\s:.,;—–-]+|[\\s:.,;—–-]+$")

/** Общая часть названий (по словам, с начала или с конца): «Западного королевства», «Андор». */
internal fun commonTitle(titles: List<String>): String? {
    if (titles.size < 2) return null
    val words = titles.map { t -> t.split(Regex("\\s+")).filter(String::isNotEmpty) }
    fun same(a: String, b: String) = a.replace(edge, "").lowercase(Locale.ROOT) == b.replace(edge, "").lowercase(Locale.ROOT)
    fun run(fromEnd: Boolean): String {
        val out = mutableListOf<String>()
        var i = 0
        while (true) {
            val w = words.map { ws -> ws.getOrNull(if (fromEnd) ws.size - 1 - i else i) }
            if (w.any { it == null } || !w.all { same(it!!, w[0]!!) }) break
            out += w[0]!!
            i++
        }
        return (if (fromEnd) out.reversed() else out).joinToString(" ").replace(edge, "")
    }
    val best = listOf(run(false), run(true)).maxByOrNull { it.length }.orEmpty()
    if (best.length < 3) return null
    return best.replaceFirstChar { it.uppercase(Locale.ROOT) }
}

private fun bggSeriesName(s: String) = s.replace(Regex("\\s*\\([^)]*\\)\\s*$"), "").trim()

/** Что предложить собрать: только свои игры. dismissed — ключи подсказок, от которых отказались. */
internal fun suggestGroups(mine: List<GameDocument>, links: Map<Int, BggLinks>, dismissed: Set<String>): List<GroupSuggestion> {
    val out = mutableListOf<GroupSuggestion>()
    val byBgg = LinkedHashMap<Int, GameDocument>()
    for (g in mine) { val b = g.bggId; if (b != null && links[b]?.isExpansion != true && b !in byBgg) byBgg[b] = g }

    val dlc = LinkedHashMap<String, Pair<GameDocument, MutableList<GameDocument>>>()
    for (g in mine) {
        val l = g.bggId?.let(links::get) ?: continue
        if (!l.isExpansion || g.expansionOf != null) continue
        val base = l.expands.mapNotNull(byBgg::get).firstOrNull { it.id != g.id } ?: continue
        dlc.getOrPut(base.id) { base to mutableListOf() }.second += g
    }
    for ((base, list) in dlc.values) {
        val sorted = list.sortedWith(byTitle)
        out += GroupSuggestion.Dlc("dlc:${base.id}:${sorted.map { it.id }.sorted().joinToString(",")}", base, sorted)
    }

    val series = LinkedHashMap<String, MutableList<GameDocument>>()
    for (g in byBgg.values) {
        if (g.expansionOf != null) continue
        for (s in links[g.bggId!!]?.series.orEmpty()) series.getOrPut(s) { mutableListOf() } += g
    }
    for ((bggName, games) in series) {
        if (games.size < 2) continue
        val names = games.mapTo(HashSet()) { it.series?.let(::seriesKey).orEmpty() }
        if (names.size == 1 && "" !in names) continue
        val sorted = games.sortedWith(byTitle)
        val name = sorted.firstNotNullOfOrNull { it.series } ?: commonTitle(sorted.map { it.title }) ?: bggSeriesName(bggName)
        out += GroupSuggestion.Series("series:$bggName:${sorted.map { it.id }.sorted().joinToString(",")}", name, sorted)
    }
    return out.filterNot { it.key in dismissed }
}

/* ---------- Сборка вручную ---------- */

internal sealed interface GroupAction {
    val ids: List<String>
    data class MakeSeries(override val ids: List<String>, val name: String) : GroupAction
    data class MakeDlc(override val ids: List<String>, val base: String) : GroupAction
    data class Ungroup(override val ids: List<String>) : GroupAction
}

/** Что записать в игры: id → (series, expansionOf). Только свои игры (mine). */
internal fun groupChanges(action: GroupAction, all: List<GameDocument>, mine: Set<String>): Map<String, Pair<String?, String?>> {
    val byId = all.associateBy { it.id }
    val ids = action.ids.filter { it in mine && it in byId }
    return when (action) {
        is GroupAction.MakeSeries -> ids.associateWith { action.name.trim() to null }
        is GroupAction.MakeDlc -> ids.associateWith { id ->
            if (id == action.base) byId.getValue(id).series to null else null to action.base
        } + (if (action.base in mine) mapOf(action.base to (byId[action.base]?.series to null)) else emptyMap())
        // Разгруппировать основную игру — значит вернуть коробки и её дополнениям.
        is GroupAction.Ungroup -> (ids + all.filter { it.expansionOf in ids && it.id in mine }.map { it.id })
            .associateWith { null to null }
    }
}
