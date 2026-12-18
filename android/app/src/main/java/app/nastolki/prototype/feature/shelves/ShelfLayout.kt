package app.nastolki.prototype.feature.shelves

import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.ui.pwaHash
import java.text.Collator
import java.util.Locale
import kotlin.math.roundToInt

internal const val LATIN_SECTION = "A–Z"

internal fun catalogLetter(title: String): String {
    val trimmed = title.trim()
    if (trimmed.isEmpty()) return "#"
    val point = trimmed.codePointAt(0)
    return when {
        Character.UnicodeScript.of(point) == Character.UnicodeScript.LATIN -> LATIN_SECTION
        Character.isLetter(point) -> String(Character.toChars(point)).uppercase(Locale.ROOT).replace('Ё', 'Е')
        else -> "#"
    }
}

internal fun catalogSections(games: List<GameDocument>): List<Pair<String, List<GameDocument>>> {
    fun rank(letter: String) = when (letter) { "#" -> 0; LATIN_SECTION -> 2; else -> 1 }
    val collator = Collator.getInstance(Locale.forLanguageTag("ru"))
    return games.groupBy { catalogLetter(it.title) }.toList()
        .sortedWith(compareBy<Pair<String, List<GameDocument>>> { rank(it.first) }.thenComparator { a, b ->
            collator.compare(a.first, b.first)
        })
}

/** Карточки картотеки по буквам: серия — под буквой своего названия. */
internal fun itemSections(items: List<app.nastolki.prototype.data.catalog.CatalogItem>): List<Pair<String, List<app.nastolki.prototype.data.catalog.CatalogItem>>> {
    fun rank(letter: String) = when (letter) { "#" -> 0; LATIN_SECTION -> 2; else -> 1 }
    val collator = Collator.getInstance(Locale.forLanguageTag("ru"))
    return items.groupBy { catalogLetter(it.title) }.toList()
        .sortedWith(compareBy<Pair<String, List<app.nastolki.prototype.data.catalog.CatalogItem>>> { rank(it.first) }
            .thenComparator { a, b -> collator.compare(a.first, b.first) })
}

internal fun spineHash(text: String): Long {
    return pwaHash(text)
}

internal fun spineWidth(id: String): Int = (21 + spineHash("w:$id") / 0xffffffffL.toDouble() * 6).roundToInt()

internal fun shelfRows(ids: List<String>): List<List<List<String>>> {
    val cubbies = mutableListOf<List<String>>()
    var cell = mutableListOf<String>()
    var used = 0
    for (id in ids) {
        val width = spineWidth(id)
        if (used + width > 95 && cell.isNotEmpty()) {
            cubbies.add(cell)
            cell = mutableListOf()
            used = 0
        }
        cell.add(id)
        used += width + 1
    }
    if (cell.isNotEmpty()) cubbies.add(cell)
    val rows = cubbies.chunked(2).toMutableList()
    while (rows.size < 4) rows.add(emptyList())
    return rows
}
