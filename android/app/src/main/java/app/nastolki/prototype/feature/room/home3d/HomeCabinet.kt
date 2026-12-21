package app.nastolki.prototype.feature.room.home3d

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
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
internal const val HOME_SIDE_BOX_WIDTH = 47f
/** Deep enough for the uprights to shade the boxes, still in front of the wall when the cabinet steps back. */
internal const val HOME_CUBBY_DEPTH = .50f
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

/** 0–7: the side cubbies, which stand still. 8–17: two central columns of five rows, sliding with the boxes. */
internal const val HOME_CUBBIES = 18
private const val CENTER_LEFT = 72f
private const val CENTER_RIGHT = 318f
/** From the last shelf down to a line safely behind the plinth, which ends 18 units below it. */
private const val PLINTH_HIDES = 14f

/** A rectangle of the cabinet in its own units (390 wide, from the cabinet's top left corner). */
internal typealias CabinetRect = (x: Float, y: Float, w: Float, h: Float) -> RoomRect

/** The façade, uprights, side cubbies and masks: everything of the cabinet that never moves. */
internal fun homeCabinetFrame(rows: Int, rect: CabinetRect): List<HomeDraw> = buildList {
    val last = homeRailTop(rows - 1) + 1f
    for (row in 0 until rows) {
        val ledge = homeRailTop(row)
        for (side in 0..1) {
            add(HomeDraw("Cubby_${row * 2 + side}", rect(homeCubbyLeft(side * 3), ledge - 89f, HOME_SIDE_WIDTH, SHELF_ROW_UNIT), .12f, HOME_CUBBY_DEPTH, lit = true))
            add(HomeDraw("Beam_${7 + row * 2 + side}", rect(if (side == 0) 16f else 314f, ledge, 60f, 7f), .150f, .072f, lit = true))
        }
    }
    val uprights = listOf(8f to 10f, 72f to 8f, 192f to 6f, 310f to 8f, 372f to 10f)
    uprights.forEachIndexed { i, (x, w) ->
        add(HomeDraw("Beam_$i", rect(x, 27f, w, last - 23f), .17f, .12f, lit = true))
    }
    add(HomeDraw("Beam_5", rect(4f, 14f, 382f, 22f), .19f, .16f, lit = true))
    add(HomeDraw("Beam_6", rect(6f, last, 378f, 17f), .19f, .16f, lit = true))
    // Inside the thickness of the crown and the plinth, so their edges hide the masks' own at any tilt.
    val width = CENTER_RIGHT - CENTER_LEFT
    add(HomeDraw("Mask_0", rect(CENTER_LEFT, 25f - SHELF_ROW_UNIT - 12f, width, SHELF_ROW_UNIT + 12f), .172f, .01f))
    add(HomeDraw("Mask_1", rect(CENTER_LEFT, last + 9f, width, SHELF_ROW_UNIT + 12f), .172f, .01f))
}

/**
 * The central shelves [slide] units into the next row: like the drawn shelf, they travel with their boxes. The row
 * coming in from below ends behind the plinth: further down it is masked out, but it still darkened the table.
 */
internal fun homeSlidingShelves(rows: Int, slide: Float, rect: CabinetRect): List<HomeDraw> = buildList {
    val count = if (slide > .01f) rows + 1 else rows
    val foot = homeRailTop(rows - 1) + PLINTH_HIDES
    for (row in 0 until count) {
        val ledge = homeRailTop(row) - slide
        for (column in 0..1) add(HomeDraw("Cubby_${8 + row * 2 + column}",
            rect(homeCubbyLeft(column + 1), ledge - 89f, HOME_CUBBY_WIDTH, minOf(SHELF_ROW_UNIT, foot - ledge + 89f)),
            .12f, HOME_CUBBY_DEPTH, lit = true))
        if (ledge + 7f <= foot) add(HomeDraw("Beam_${15 + row}", rect(CENTER_LEFT, ledge, CENTER_RIGHT - CENTER_LEFT, 7f), .150f, .072f, lit = true))
    }
}

/** The façade, dividers and the free space in each recess are separate solids. */
@Composable
internal fun HomeCabinet(layout: RoomLayout, shelf: LazyListState) {
    val world = LocalHomeRoom.current ?: return
    val key = remember { Any() }
    val stage = LocalHomeStage.current
    val px = LocalDensity.current.density
    DisposableEffect(world, key) { onDispose { world.parts.remove(key); world.sliding = null } }
    Spacer(Modifier.fillMaxSize().onGloballyPositioned {
        val offset = world.placeOf(it, stage)
        val at = layout.cabinet
        val u = at.width / 390f
        val rect: CabinetRect = { x, y, w, h -> RoomRect(
            (at.left + x * u) * px + offset.x, (at.top + y * u) * px + offset.y, w * u * px, h * u * px,
        ) }
        world.put(key, homeCabinetFrame(layout.shelfRowsVisible, rect))
        // Read with the frame, not here: scrolling must not wait for a recomposition of the cabinet.
        world.sliding = { homeSlidingShelves(layout.shelfRowsVisible, shelf.firstVisibleItemScrollOffset / (u * px), rect) }
    })
}
