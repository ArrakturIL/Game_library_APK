package app.nastolki.prototype.feature.room.home3d

import app.nastolki.prototype.ui.RoomLayout
import app.nastolki.prototype.ui.RoomRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeMoveTest {
    private val layout = RoomLayout(412f, 915f)
    private val screen = RoomRect(0f, 0f, 412f, 915f)
    private val move = HomeMove({ 1f }, 206f, layout.worldOriginY, layout.selectionShift, layout.focusedTable,
        layout.cabinet, HomeOpened(layout, 1f, HomePoint(0f, 0f)))
    private fun draw(node: String, rect: RoomRect, z: Float) = HomeDraw(node, rect, z, .1f)

    @Test fun theFeltKeepsItsLinesOfTheFlatRoomThoughItGoesDeep() {
        val table = move.at(draw("Table", layout.table, .48f).copy(depth = TABLE_DEPTH), 1f, screen)
        val lens = HomeProjection(screen.width, screen.height)
        fun line(share: Float, back: Float): Float {
            val y = lens.unproject(206f, table.rect.centerY + share * table.rect.height, table.z).y
            return lens.project(HomeVector(0f, y, table.z - back * table.depth), HomeTilt()).y
        }
        val flat = layout.focusedTable
        assertEquals(flat.centerY + FELT_NEAR * flat.height, line(FELT_NEAR, FELT_FRONT), 2f)
        assertEquals(flat.centerY - FELT_FAR * flat.height, line(-FELT_FAR, FELT_BACK), 2f)
    }

    @Test fun theCabinetGrowsTwiceAroundTheSamePointAsTheComposeLayer() {
        val box = move.at(draw("Spine_3", layout.cabinet, .075f), 1f, screen).rect
        assertEquals(layout.cabinet.width * 2f, box.width, .01f)
        assertEquals(layout.worldOriginY + (layout.cabinet.top - layout.worldOriginY) * 2f + layout.selectionShift, box.top, .01f)
    }

    @Test fun everythingNailedToTheCabinetGoesWithIt() {
        val at = RoomRect(20f, 180f, 57f, 17f)
        val shelf = move.at(draw("Beam_5", at, .19f), 1f, screen)
        for (node in listOf("Cubby_0", "Mask_0", "Spine_3", "Side_1", "Label_52", "Sign_0", "Sign_1")) {
            val part = move.at(draw(node, at, .19f), 1f, screen)
            assertEquals(node, shelf.rect, part.rect)
            assertEquals(node, shelf.z, part.z, 0f)
        }
    }

    @Test fun theEnlargedTablePassesInFrontOfTheWholeCabinet() {
        val crown = move.at(draw("Beam_5", layout.cabinet, .19f), 1f, screen)
        val table = move.at(draw("Table", layout.table, .48f).copy(depth = TABLE_DEPTH), 1f, screen)
        val tableBack = table.z - table.depth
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
