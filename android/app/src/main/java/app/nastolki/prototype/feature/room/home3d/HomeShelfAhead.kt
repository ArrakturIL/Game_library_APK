package app.nastolki.prototype.feature.room.home3d

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.feature.shelves.spineWidth
import app.nastolki.prototype.ui.boxColors

/** How the boxes of one cubby stand: their widths and where the cubby's lamp hangs from each box's middle. */
internal class HomeCell(val runWidth: Float, val widths: List<Dp>, val lamps: List<Float>)

internal fun homeCell(ids: List<String>, unit: Float, scene: Boolean, density: Density): HomeCell = with(density) {
    val natural = ids.map(::spineWidth)
    val fill = scene && ids.size == 4
    val run = if (fill) HOME_CUBBY_WIDTH - 2f * HOME_CUBBY_GUTTER else 95f
    val widths = if (fill) homeFullRowWidths(natural, (unit * run).dp.roundToPx(), unit.dp.roundToPx()).map { it.toDp() }
        else natural.map { (unit * it).dp }
    val starts = widths.runningFold(0f) { x, width -> x + width.value / unit + 1f }
    val lamp = if (scene) HOME_CUBBY_WIDTH / 2f - HOME_CUBBY_GUTTER else 47.5f
    HomeCell(run, widths, widths.mapIndexed { i, width -> lamp - (starts[i] + width.value / unit / 2f) })
}

private const val ROWS_AHEAD = 4
private const val ROWS_BEHIND = 2

/** Bakes the boxes of the next rows before they come on screen, so a row never slides in with bare boxes. */
@Composable
internal fun HomeShelfAhead(games: Map<String, GameDocument>, rows: List<List<List<String>>>, shelf: LazyListState,
    visibleRows: Int, unit: Float) {
    val room = LocalHomeRoom.current ?: return
    if (!room.shown) return
    val first by remember(shelf) { derivedStateOf { shelf.firstVisibleItemIndex } }
    val density = LocalDensity.current
    val baker = rememberHomeChestBaker()
    val near = (first + visibleRows until first + visibleRows + ROWS_AHEAD) + (first - 1 downTo first - ROWS_BEHIND)
    val specs = near.mapNotNull(rows::getOrNull).flatten().flatMap { ids ->
        val cell = homeCell(ids, unit, true, density)
        ids.mapIndexedNotNull { i, id -> games[id]?.let { game ->
            val (body, _) = boxColors(game)
            with(density) {
                homeChestSpec(game, body.toArgb(), false, cell.widths[i].roundToPx(), (unit * HOME_SPINE_HEIGHT).dp.roundToPx(),
                    unit * density.density, cell.lamps[i])
            }
        } }
    }
    LaunchedEffect(specs) { for (spec in specs) baker.bake(spec) }
}
