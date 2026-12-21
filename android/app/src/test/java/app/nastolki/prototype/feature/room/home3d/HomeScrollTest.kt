package app.nastolki.prototype.feature.room.home3d

import app.nastolki.prototype.ui.RoomRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeScrollTest {
    private val units: CabinetRect = ::RoomRect

    @Test fun atRestTheSlidingShelvesStandLevelWithTheSideOnes() {
        val still = homeCabinetFrame(4, units).associateBy(HomeDraw::node)
        val moving = homeSlidingShelves(4, 0f, units).associateBy(HomeDraw::node)
        assertEquals(12, moving.size)
        for (row in 0..3) {
            assertEquals(still.getValue("Cubby_${row * 2}").rect.top, moving.getValue("Cubby_${8 + row * 2}").rect.top, .001f)
            assertEquals(still.getValue("Beam_${7 + row * 2}").rect.top, moving.getValue("Beam_${15 + row}").rect.top, .001f)
        }
    }

    @Test fun aSlidShelfKeepsItsBoardUnderItsBoxesAndBringsTheNextRow() {
        val slide = 40f
        val moving = homeSlidingShelves(4, slide, units)
        val boards = moving.filter { it.node.startsWith("Beam_") }.map { it.rect.top }
        assertEquals(4, boards.size)
        assertTrue("the next row", moving.any { it.node == "Cubby_16" })
        // Row r of the list has its box floor at the row's bottom less the margin, moved by the same scroll.
        boards.forEachIndexed { row, top -> assertEquals(homeRailTop(row) - slide, top, .001f) }
    }

    @Test fun whateverSlidesPastTheCrownOrThePlinthIsBehindAMask() {
        for (rows in 3..4) {
            val frame = homeCabinetFrame(rows, units).associateBy(HomeDraw::node)
            val (top, bottom) = frame.getValue("Mask_0") to frame.getValue("Mask_1")
            val (crown, plinth) = frame.getValue("Beam_5") to frame.getValue("Beam_6")
            assertTrue(top.rect.bottom in crown.rect.top..crown.rect.bottom)
            assertTrue(bottom.rect.top in plinth.rect.top..plinth.rect.bottom)
            for (slide in listOf(0f, 1f, 45f, SHELF_ROW_UNIT - .5f)) for (part in homeSlidingShelves(rows, slide, units)) {
                assertTrue("${part.node} at $slide", part.rect.top >= top.rect.top && part.rect.bottom <= bottom.rect.bottom)
                assertTrue(part.z < top.z && top.z < crown.z)
            }
        }
    }

    @Test fun everyNodeTheShelvesUseIsUnique() {
        val nodes = (homeCabinetFrame(4, units) + homeSlidingShelves(4, 30f, units)).map(HomeDraw::node)
        assertEquals(nodes.size, nodes.toSet().size)
        assertEquals(HOME_CUBBIES, nodes.count { it.startsWith("Cubby_") })
    }

    @Test fun theRowComingInEndsBehindThePlinth() {
        val plinth = homeCabinetFrame(4, units).first { it.node == "Beam_6" }.rect
        for (slide in listOf(0f, .5f, 20f, 45f, 80f, SHELF_ROW_UNIT - .1f)) for (part in homeSlidingShelves(4, slide, units)) {
            assertTrue("${part.node} at $slide", part.rect.bottom < plinth.bottom && part.rect.height > 0f)
        }
        val last = homeSlidingShelves(4, SHELF_ROW_UNIT - .1f, units)
        assertTrue("its board is there before it stops", last.any { it.node == "Beam_19" })
    }
}
