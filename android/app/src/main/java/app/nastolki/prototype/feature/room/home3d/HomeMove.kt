package app.nastolki.prototype.feature.room.home3d

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import app.nastolki.prototype.ui.RoomLayout
import app.nastolki.prototype.ui.RoomRect

/** The cabinet steps back by this much while a game is open, so the enlarged table passes in front of all of it. */
private const val CABINET_BACK = .26f
private val CABINET = listOf("Cubby_", "Beam_", "Mask_", "Spine_", "Side_", "Label_")

/**
 * Opening a game, in pixels of the surface: the same move the Compose room makes ([RoomLayout.selectionShift] and
 * [RoomLayout.focusedTable]), so the 3D room stays on screen instead of giving way to the flat one.
 */
internal class HomeMove(
    val progress: () -> Float, private val pivotX: Float, private val pivotY: Float,
    private val shift: Float, private val table: RoomRect,
) {
    fun at(draw: HomeDraw, p: Float, surface: RoomRect): HomeDraw = when {
        draw.node == "Wall" -> draw.copy(rect = scaled(draw.rect, surface.width / 2f, surface.height / 2f, 1f + .08f * p, 0f))
        draw.node == "Table" -> draw.copy(rect = draw.rect.to(table, p))
        CABINET.any(draw.node::startsWith) ->
            draw.copy(rect = scaled(draw.rect, pivotX, pivotY, 1f + p, shift * p), z = draw.z - CABINET_BACK * p)
        else -> draw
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
        val table = layout.focusedTable
        HomeMove(progress, at.x + (layout.cabinet.centerX) * px, at.y + layout.worldOriginY * px, layout.selectionShift * px,
            RoomRect(at.x + table.left * px, at.y + table.top * px, table.width * px, table.height * px))
    }
    SideEffect { room.move = move }
}
