package app.nastolki.prototype.feature.room.home3d

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeSideCoverTest {
    @Test fun theApprovedPortraitCoverUsesAlmostTheWholeLid() {
        val bounds = sideCoverBounds(102, 124, 400, 488)
        assertEquals(124f, bounds.height, .01f)
        assertTrue(bounds.width > 101f)
        assertEquals(51f, bounds.centerX, .01f)
    }

    @Test fun landscapeArtworkIsNotClippedAndItsAspectRatioIsPreserved() {
        val bounds = sideCoverBounds(102, 124, 640, 400)
        assertEquals(102f, bounds.width, .01f)
        assertEquals(63.75f, bounds.height, .01f)
        assertEquals(62f, bounds.centerY, .01f)
    }

    @Test fun boxFitsInTheRecessWithoutHittingThePostsOrUpperBeam() {
        // Not the small boxes of 42 the owner rejected, but with the lit walls of the cubby visible on both sides.
        assertTrue(HOME_SIDE_BOX_WIDTH > 46f)
        assertTrue(HOME_SIDE_WIDTH - HOME_SIDE_BOX_WIDTH >= 3f)
        assertTrue(HOME_SIDE_BOX_HEIGHT > 50f)
        assertTrue(HOME_SIDE_BOX_HEIGHT + 15f < SHELF_ROW_UNIT)
    }
}
