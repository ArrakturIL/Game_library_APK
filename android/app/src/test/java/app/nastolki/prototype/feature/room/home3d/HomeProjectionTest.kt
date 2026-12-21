package app.nastolki.prototype.feature.room.home3d

import app.nastolki.prototype.ui.RoomRect
import app.nastolki.prototype.ui.RoomLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeProjectionTest {
    private val stage = HomeProjection(412f, 915f)
    private val box = RoomRect(102f, 168f, 31f, 67f)

    @Test fun neutralCameraAgreesWithTheLayoutAtAnyDepth() {
        for (depth in listOf(-.4f, 0f, .18f, .8f)) {
            val top = stage.project(stage.unproject(box.left, box.top, depth), HomeTilt())
            val end = stage.project(stage.unproject(box.right, box.bottom, depth), HomeTilt())
            assertEquals(box.left, top.x, .002f)
            assertEquals(box.top, top.y, .002f)
            assertEquals(box.right, end.x, .002f)
            assertEquals(box.bottom, end.y, .002f)
        }
    }

    @Test fun movingCameraChangesTheApparentGapBetweenDepths() {
        val near = stage.unproject(112f, 155f, .8f)
        val far = stage.unproject(112f, 155f, -.6f)
        val left = HomeTilt(-.9f, 0f)
        val right = HomeTilt(.9f, 0f)
        val leftGap = stage.project(near, left).x - stage.project(far, left).x
        val rightGap = stage.project(near, right).x - stage.project(far, right).x
        assertTrue(leftGap * rightGap < 0f)
    }

    @Test fun tapBoundsFollowTheCameraAtTheBoxFront() {
        val tilt = HomeTilt(.62f, -.41f)
        val front = stage.unproject(box.centerX, box.centerY, .2f)
        val center = stage.project(front, tilt)
        assertTrue(stage.pickable(box, .2f, tilt, center))
        assertTrue(!stage.pickable(box, .2f, tilt, HomePoint(center.x + 50f, center.y)))
    }

    @Test fun aTrimmedModelDoesNotStretchTheHourglassToItsHitArea() {
        val asset = homeArtBounds("Hourglass", RoomRect(25f, 10f, 47f, 40f))
        assertTrue(asset.width < 20f)
        assertTrue(asset.height in 36f..40f)
        assertEquals(48.5f, asset.centerX, 1f)
    }

    @Test fun theBottomRowFitsAndMeetsItsOwnLedgeAtBothSupportedHeights() {
        val sizes = listOf(RoomLayout(390f, 730f) to 3, RoomLayout(390f, 810f) to 4)
        for ((layout, rows) in sizes) {
            assertEquals(rows, layout.shelfRowsVisible)
            val window = homeShelfWindow(layout)
            val lastBoxBottom = window.top + (SHELF_ROW_UNIT * rows - SHELF_BOX_BOTTOM_MARGIN) * layout.unit
            val railTop = layout.cabinet.top + homeRailTop(rows - 1) * layout.unit
            assertTrue(lastBoxBottom < window.bottom)
            assertEquals(lastBoxBottom, railTop, .01f)
        }
    }

    @Test fun bothCentralCubbiesHaveTheSameInsetAndHeadroom() {
        val windowLeft = RoomLayout(390f, 915f).window.left
        for (column in 0..1) {
            assertEquals(HOME_CUBBY_GUTTER, windowLeft + homeSpineStart(column) - homeCubbyLeft(column + 1), .001f)
        }
        assertEquals(390f - (homeCubbyLeft(1) + HOME_CUBBY_WIDTH), homeCubbyLeft(2), .001f)
        assertTrue(HOME_SPINE_HEIGHT > 64f)
        assertTrue(89f - HOME_SPINE_HEIGHT >= 10f)
    }

    @Test fun fourSpinesFillTheirCubbyWithoutRoundingTheLastOneDown() {
        val weights = listOf(21, 24, 21, 24)
        for (row in listOf(137, 185, 257, 353)) {
            val gap = (row + 50) / 100
            val widths = homeFullRowWidths(weights, row, gap)
            assertEquals(row, widths.sum() + 3 * gap)
            assertEquals(widths[0].toFloat(), widths[2].toFloat(), 1f)
            assertEquals(widths[1].toFloat(), widths[3].toFloat(), 1f)
            assertTrue(widths.last() > widths.first())
        }
    }

    @Test fun tinySensorChangesDoNotScheduleFramesIndefinitely() {
        val previous = HomeTilt(.3f, -.6f)
        assertTrue(!HomeTilt(.301f, -.599f).significantFrom(previous))
        assertTrue(HomeTilt(.36f, -.6f).significantFrom(previous))
    }
}
