package app.nastolki.prototype.feature.room.home3d

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import app.nastolki.prototype.ui.RoomLayout
import app.nastolki.prototype.ui.RoomRect
import kotlin.math.roundToInt

internal const val SHELF_ROW_UNIT = 91.93f
internal const val SHELF_BOX_BOTTOM_MARGIN = 10.5f
private const val WINDOW_TOP_IN_CABINET = 41.65f
internal const val HOME_SPINE_HEIGHT = 76f
internal const val HOME_CUBBY_WIDTH = 112f
internal const val HOME_CUBBY_GUTTER = 6f
internal const val HOME_SIDE_WIDTH = 54f
internal const val HOME_SIDE_BOX_WIDTH = 51f
internal const val HOME_SIDE_BOX_HEIGHT = 62f

internal fun homeCubbyLeft(column: Int) = when (column) {
    0 -> 18f
    1 -> 80f
    2 -> 198f
    else -> 318f
}
internal fun homeSpineStart(column: Int) =
    homeCubbyLeft(column + 1) + HOME_CUBBY_GUTTER - 79.7f

/** Convert cumulative edges to pixels so four rounded child widths never steal space from the last one. */
internal fun homeFullRowWidths(weights: List<Int>, rowPx: Int, gapPx: Int): List<Int> {
    if (weights.isEmpty()) return emptyList()
    val available = (rowPx - gapPx * (weights.size - 1)).coerceAtLeast(0)
    val total = weights.sum()
    var cumulative = 0f
    var edge = 0
    return weights.mapIndexed { index, weight ->
        cumulative += weight
        val next = if (index == weights.lastIndex) available else (cumulative / total * available).roundToInt()
        (next - edge).also { edge = next }
    }
}

internal fun homeRailTop(row: Int) = WINDOW_TOP_IN_CABINET + SHELF_ROW_UNIT * (row + 1) - SHELF_BOX_BOTTOM_MARGIN

internal fun homeShelfWindow(layout: RoomLayout): RoomRect {
    // The PWA bitmap hides the last few pixels at the wooden edge. A clipped
    // Compose child, however, would remove its entire Filament chest.
    val minimum = (SHELF_ROW_UNIT * layout.shelfRowsVisible - SHELF_BOX_BOTTOM_MARGIN + 1f) * layout.unit
    return layout.window.copy(height = maxOf(layout.window.height, minimum))
}

/** The façade, dividers and the free space in each recess are separate solids. */
@Composable
internal fun HomeCabinet(layout: RoomLayout) {
    val world = LocalHomeRoom.current ?: return
    val key = remember { Any() }
    val px = LocalDensity.current.density
    DisposableEffect(world, key) { onDispose { world.parts.remove(key) } }
    Spacer(Modifier.fillMaxSize().onGloballyPositioned {
        val offset = it.positionInRoot() - world.origin
        val at = layout.cabinet
        val u = at.width / 390f
        fun rect(x: Float, y: Float, w: Float, h: Float) = RoomRect(
            (at.left + x * u) * px + offset.x, (at.top + y * u) * px + offset.y, w * u * px, h * u * px,
        )
        val columns = (0..3).map { homeCubbyLeft(it) to if (it in 1..2) HOME_CUBBY_WIDTH else HOME_SIDE_WIDTH }
        val count = layout.shelfRowsVisible
        val last = homeRailTop(count - 1) + 1f
        world.put(key, buildList {
            for (row in 0 until count) {
                val ledge = homeRailTop(row)
                columns.forEachIndexed { col, (x, w) ->
                    add(HomeDraw("Cubby_${row * 4 + col}", rect(x, ledge - 89f, w, SHELF_ROW_UNIT), .12f, .26f, lit = true))
                }
                add(HomeDraw("Beam_${row + 8}", rect(16f, ledge, 360f, 7f), .150f, .072f, lit = true))
            }
            val uprights = listOf(8f to 10f, 72f to 8f, 192f to 6f, 310f to 8f, 372f to 10f)
            uprights.forEachIndexed { i, (x, w) ->
                add(HomeDraw("Beam_$i", rect(x, 27f, w, last - 23f), .17f, .12f, lit = true))
            }
            add(HomeDraw("Beam_5", rect(4f, 14f, 382f, 22f), .19f, .16f, lit = true))
            add(HomeDraw("Beam_6", rect(6f, last, 378f, 17f), .19f, .16f, lit = true))
        })
    })
}
