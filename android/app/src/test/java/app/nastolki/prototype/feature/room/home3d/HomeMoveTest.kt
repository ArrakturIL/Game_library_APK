package app.nastolki.prototype.feature.room.home3d

import app.nastolki.prototype.ui.RoomLayout
import app.nastolki.prototype.ui.RoomRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeMoveTest {
    private val layout = RoomLayout(412f, 915f)
    private val screen = RoomRect(0f, 0f, 412f, 915f)
    private val move = HomeMove({ 1f }, 206f, layout.worldOriginY, layout.selectionShift, layout.focusedTable)
    private fun draw(node: String, rect: RoomRect, z: Float) = HomeDraw(node, rect, z, .1f)

    @Test fun theTableEndsWhereTheFlatRoomPutsIt() {
        val table = move.at(draw("Table", layout.table, .48f), 1f, screen)
        assertEquals(layout.focusedTable.left, table.rect.left, .01f)
        assertEquals(layout.focusedTable.bottom, table.rect.bottom, .01f)
    }

    @Test fun theCabinetGrowsTwiceAroundTheSamePointAsTheComposeLayer() {
        val box = move.at(draw("Spine_3", layout.cabinet, .075f), 1f, screen).rect
        assertEquals(layout.cabinet.width * 2f, box.width, .01f)
        assertEquals(layout.worldOriginY + (layout.cabinet.top - layout.worldOriginY) * 2f + layout.selectionShift, box.top, .01f)
    }

    @Test fun theEnlargedTablePassesInFrontOfTheWholeCabinet() {
        val crown = move.at(draw("Beam_5", layout.cabinet, .19f), 1f, screen)
        val tableBack = .48f - .42f
        assertTrue(crown.z < tableBack)
    }

    @Test fun atTheStartNothingMoves() {
        val box = draw("Spine_3", layout.cabinet, .075f)
        val at = move.at(box, 0f, screen)
        assertEquals(box.rect.left, at.rect.left, .001f)
        assertEquals(box.rect.top, at.rect.top, .001f)
        assertEquals(box.rect.height, at.rect.height, .001f)
        assertEquals(box.z, at.z, 0f)
    }
}
