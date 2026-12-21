package app.nastolki.prototype.feature.room.home3d

import app.nastolki.prototype.ui.RoomRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeSideRevealTest {
    @Test
    fun theVisibleBackEdgePointsIntoEachSideBay() {
        val left = homeSideReveal("Side_0", .32f, .46f)
        val right = homeSideReveal("Side_7", .32f, .46f)
        assertTrue(left.first > .01f)
        assertEquals(-left.first, right.first, .0001f)
        assertTrue(left.second in .02f..0.04f)
        assertEquals(left.second, right.second, .0001f)
        assertEquals(0f to 0f, homeSideReveal("Spine_0", .32f, .46f))
        assertEquals(0f to 0f, homeSideReveal("Label_52", .32f, .46f))
    }

    @Test
    fun ageArtworkDoesNotFloatAboveTheSharedRow() {
        val art = homeArtBounds("Age", RoomRect(0f, 0f, 36f, 34f))
        assertTrue(art.bottom in 30f..34f)
        assertTrue(art.top >= 3f && art.height > 27f)
    }
}
