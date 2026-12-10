package app.nastolki.prototype

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CaseLayoutTest {
    @Test fun closedCaseShowsItsOwnHandleWithinTheGestureArea() {
        for ((width, height) in listOf(360f to 750f, 412f to 861f)) {
            val layout = CaseLayout(width, height, 1f)
            val left = layout.left(0f)
            assertTrue("closed body must be entirely offscreen", left >= width)
            assertTrue(layout.handleLeft(0f) in (width - 40f)..(width - 18f))
            val centerY = layout.handleCenterY
            val bodyTop = (height - layout.caseHeight) / 2f
            assertEquals(bodyTop + layout.caseHeight * .466f, centerY, .001f)
            assertTrue(layout.shelfLeft + layout.shelfWidth + 12f <= layout.handleLeft(0f) + .001f)
            assertTrue(layout.canGrab(0f, left - 16f, centerY))
            assertFalse(layout.canGrab(0f, left - 16f, centerY + 100f))
            assertFalse(layout.canGrab(0f, width / 2f, centerY))
        }
    }

    @Test fun handleAndCaseFollowExactlyTheSameTravel() {
        val layout = CaseLayout(412f, 861f, 1f)
        for (p in listOf(0f, .1f, .5f, .8f, 1f)) {
            assertEquals(layout.handleWidth - layout.mountOverlap, layout.left(p) - layout.handleLeft(p), .001f)
        }
        val p = CaseMotion.drag(0f, -120f, layout.travel)
        assertEquals(120f, layout.left(0f) - layout.left(p), .001f)
        assertEquals(120f, layout.handleLeft(0f) - layout.handleLeft(p), .001f)
        assertTrue(layout.handleLeft(1f) >= 0f)
        assertTrue(layout.left(1f) + layout.caseWidth <= 412f)
        assertTrue(layout.canGrab(1f, 206f, 430f))
    }
}
