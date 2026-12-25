package app.nastolki.prototype.feature.room.home3d

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import app.nastolki.prototype.feature.room.BoxFlight
import app.nastolki.prototype.ui.RoomLayout
import app.nastolki.prototype.ui.RoomRect
import kotlin.math.tan

/** The cabinet steps back by this much while a game is open, so the enlarged table passes in front of all of it. */
private const val CABINET_BACK = 1.9f
/** The slope of the felt under an opened game: the box, tipped by [BoxFlight.TILT] to show its spine, lies flat on it. */
private val OPEN_SLOPE = tan(BoxFlight.TILT)
/** How deep the table goes into the room on the main screen. */
internal const val TABLE_DEPTH = .42f
private const val DUSK = .62f
private val CABINET = listOf("Cubby_", "Beam_", "Mask_", "Spine_", "Side_", "Label_", "Sign_")

/**
 * Opening a game, in pixels of the surface: the same move the Compose room makes ([RoomLayout.selectionShift] and
 * [RoomLayout.focusedTable]), so the 3D room stays on screen instead of giving way to the flat one.
 */
internal class HomeMove(
    val progress: () -> Float, private val pivotX: Float, private val pivotY: Float,
    private val shift: Float, private val table: RoomRect, private val cabinet: RoomRect, val opened: HomeOpened,
    /** Where the room's stage begins on the surface. */
    val origin: HomePoint = HomePoint(0f, 0f),
) {
    fun at(draw: HomeDraw, p: Float, surface: RoomRect): HomeDraw = when {
        draw.node == "Wall" -> draw.copy(rect = scaled(draw.rect, surface.width / 2f, surface.height / 2f, 1f + .08f * p, 0f),
            z = draw.z - CABINET_BACK * p)
        draw.node == "Table" -> laid(draw, p, surface)
        // The medals come in their own way; what is written on them shows once they are there.
        draw.arrives && !draw.on.isNullOrEmpty() -> draw.copy(light = draw.light * ((arrived(p) - .85f) / .15f).coerceIn(0f, 1f))
        draw.arrives -> arriving(draw, p, surface)
        draw.staged || CABINET.any(draw.node::startsWith) ->
            draw.copy(rect = scaled(draw.rect, pivotX, pivotY, 1f + p, shift * p), z = draw.z - CABINET_BACK * p)
        else -> draw
    }

    /**
     * The table comes closer and turns its felt to the player. The far edge goes deep into the room and would look lower;
     * the table grows just enough to keep it on its line of the screen.
     */
    private fun laid(draw: HomeDraw, p: Float, surface: RoomRect): HomeDraw {
        val lens = HomeProjection(surface.width, surface.height)
        val to = draw.rect.to(table, p)
        val mid = surface.height / 2f
        val near = to.centerY + FELT_NEAR * to.height
        val far = to.centerY - FELT_FAR * to.height
        var depth = draw.depth
        var height = to.height
        repeat(6) {
            val back = draw.z - FELT_BACK * depth
            height = (near - mid + (mid - far) / lens.shrink(draw.z, back)) / (FELT_NEAR + FELT_FAR)
            val slope = (FELT_NEAR + FELT_FAR) * height * lens.perPixel(draw.z) / (FELT_BACK - FELT_FRONT) * OPEN_SLOPE
            depth = draw.depth + (slope - draw.depth) * p
        }
        // At rest nothing may change, not even by a rounding.
        if (p <= 0f) return draw
        val grown = to.height + (height - to.height) * p
        return draw.copy(rect = to.copy(top = near - (.5f + FELT_NEAR) * grown, height = grown), depth = depth)
    }

    /** Plates and buttons of the opened game slide in from the nearer end of the screen. */
    private fun arriving(draw: HomeDraw, p: Float, surface: RoomRect): HomeDraw {
        val up = draw.rect.centerY < surface.height * .6f
        val away = (1f - arrived(p)) * surface.height * if (up) -.36f else .2f
        return draw.copy(rect = draw.rect.copy(top = draw.rect.top + away))
    }

    /** The dark over the shelves behind an opened game. */
    fun dusk(p: Float): HomeDraw = scaled(cabinet, pivotX, pivotY, 1f + p, shift * p).let {
        HomeDraw("Veil", it.copy(left = it.left - it.width * .1f, width = it.width * 1.2f), .26f - CABINET_BACK * p, .01f, light = DUSK * p)
    }

    companion object {
        const val ARRIVES_AT = .93f
        fun arrived(p: Float) = ((p - ARRIVES_AT) / (1f - ARRIVES_AT)).coerceIn(0f, 1f).let { 1f - (1f - it) * (1f - it) }
    }

    private fun scaled(r: RoomRect, x: Float, y: Float, k: Float, dy: Float) =
        RoomRect(x + (r.left - x) * k, y + (r.top - y) * k + dy, r.width * k, r.height * k)
}

/** Hands the scene the move of this room; [origin] is where the room's stage stands on the screen. */
@Composable
internal fun HomeOpening(layout: RoomLayout, origin: Offset, progress: () -> Float) {
    val room = LocalHomeRoom.current ?: return
    val px = LocalDensity.current.density
    val at = origin - room.origin
    val move = remember(layout, px, at) {
        fun place(r: RoomRect) = RoomRect(at.x + r.left * px, at.y + r.top * px, r.width * px, r.height * px)
        val table = layout.focusedTable
        HomeMove(progress, at.x + (layout.cabinet.centerX) * px, at.y + layout.worldOriginY * px, layout.selectionShift * px,
            place(table), place(layout.cabinet), HomeOpened(layout, px, HomePoint(at.x, at.y)), HomePoint(at.x, at.y))
    }
    SideEffect { room.move = move }
}
