package app.nastolki.prototype.feature.shelves

import androidx.compose.runtime.staticCompositionLocalOf
import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.data.catalog.normalizeTitle
import org.json.JSONObject

/**
 * What a shared shelf adds to a box, as in App.tsx: «×N» on the spine when several members own the same game
 * (copies by normTitle) and who owns the box on the table (ownerLabel). On «Мои игры» both stay empty.
 */
internal class ShelfMarks(val copies: Map<String, Int> = emptyMap(), val owners: Map<String, String> = emptyMap())

internal val LocalShelfMarks = staticCompositionLocalOf { ShelfMarks() }

internal fun shelfMarks(pool: List<GameDocument>, shared: Boolean, accountId: String?, ownIds: Set<String>): ShelfMarks {
    if (!shared) return ShelfMarks()
    val counts = pool.groupingBy { normalizeTitle(it.title) }.eachCount()
    val copies = pool.mapNotNull { game -> counts[normalizeTitle(game.title)]?.takeIf { it > 1 }?.let { game.id to it } }.toMap()
    val owners = pool.associate { game ->
        val raw = JSONObject(game.raw)
        val owner = raw.optString("ownerId")
        game.id to if (game.id in ownIds || (accountId != null && owner == accountId)) "моя копия" else "владелец: ${raw.optString("ownerName").ifBlank { "?" }}"
    }
    return ShelfMarks(copies, owners)
}
