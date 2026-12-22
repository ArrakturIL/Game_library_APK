package app.nastolki.prototype.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.data.covers.persistedCoverColors
import app.nastolki.prototype.data.covers.cachedOrComputeCoverColor
import app.nastolki.prototype.data.covers.coverInk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val palette = listOf(
    0xFF9B1D20 to 0xFFF7E6C4, 0xFF173A5E to 0xFFF2D27A, 0xFFEDE4CF to 0xFF2B2118,
    0xFF1F5A40 to 0xFFF3E6C4, 0xFFE0922A to 0xFF2A1608, 0xFF26262B to 0xFFEBC765,
    0xFF5E2D73 to 0xFFF6E7C8, 0xFFB8461C to 0xFFFFF1D6, 0xFF0F5F68 to 0xFFF8E7B8,
    0xFFF0C232 to 0xFF3A1D0A, 0xFF6E1A33 to 0xFFF3D9A4, 0xFFC8D2D9 to 0xFF1B2833,
)
private val LocalBoxColors = staticCompositionLocalOf<Map<String, Int?>> { emptyMap() }

@Composable
internal fun BoxColorProvider(games: List<GameDocument>, content: @Composable () -> Unit) {
    val context = LocalContext.current.applicationContext
    val colors = remember { mutableStateMapOf<String, Int?>() }
    val urls = remember(games) { games.map { it.fields().coverUrl }.filter(String::isNotBlank).distinct() }
    // Known colours are there before the first box: painted in the palette first, every box was baked twice.
    remember(context, urls) { persistedCoverColors(context, urls.filterNot(colors::containsKey)).also(colors::putAll) }
    LaunchedEffect(context, urls) {
        val desired = urls.toHashSet()
        colors.keys.filterNot(desired::contains).forEach { colors.remove(it) }
        for (url in urls) if (!colors.containsKey(url)) {
            colors[url] = withContext(Dispatchers.IO) { cachedOrComputeCoverColor(context, url) }
        }
    }
    CompositionLocalProvider(LocalBoxColors provides colors, content = content)
}

@Composable
internal fun boxColors(game: GameDocument): Pair<Color, Color> {
    val url = remember(game) { game.fields().coverUrl }
    LocalBoxColors.current[url]?.let { return Color(it) to Color(coverInk(it)) }
    val (face, ink) = palette[(pwaHash(game.id) % palette.size).toInt()]
    return Color(face) to Color(ink)
}

/** FNV-1a over the same UTF-16 code units as the PWA. */
internal fun pwaHash(text: String): Long {
    var hash = 0x811c9dc5.toInt()
    for (ch in text) hash = (hash xor ch.code) * 0x01000193
    return hash.toLong() and 0xffffffffL
}
