package app.nastolki.prototype.feature.room

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PwaLidProjectionTest {
    @Test fun landedLidUsesTheWebAngleAndPerspectiveOrigin() {
        val pts = pwaLidCorners()
        // CSS stage coordinates relative to #cube's (0,0): 140×140, 24px high, parent perspective 520px.
        assertEquals(-4.72f, pts[0], .1f)
        assertEquals(8.31f, pts[1], .1f)
        assertTrue(pts[3] < pts[1]) // the upper right is higher from rotateZ(-8deg)
        assertTrue(pts[4] - pts[6] > pts[2] - pts[0]) // end nearest the viewer is wider
    }
}
