package app.nastolki.prototype.feature.room

import app.nastolki.prototype.ui.RoomRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class BoxFlightTest {
    private val source = RoomRect(184f, 320f, 22f, 64f)
    private val target = RoomRect(125f, 400f, 140f, 140f)

    private fun flight(aspect: Float = 1f) = BoxFlight(aspect, source.width / source.height, source, target)

    @Test fun onTheShelfOnlyTheSpineFacesTheViewerAndFillsTheSlot() {
        val f = flight()
        val pose = f.pose(0f, 1f)
        val spine = pose.q.rotate(P3(0f, 1f, 0f))
        assertTrue("spine looks at the viewer", spine.z > .99f)
        val c = f.corners(pose)
        assertEquals(source.height, c.maxOf { it.y } - c.minOf { it.y }, .5f)
        assertEquals(source.width, c.maxOf { it.x } - c.minOf { it.x }, .5f)
    }

    @Test fun onTheTableTheCoverIsUpAndTheSpineShowsBelowIt() {
        val pose = flight().pose(1f, 1f)
        val cover = pose.q.rotate(P3(0f, 0f, 1f))
        val spine = pose.q.rotate(P3(0f, 1f, 0f))
        assertTrue(cover.z > .7f)
        assertTrue("spine visible", spine.z > .5f)
        assertTrue("cover lies straight", abs(pose.q.rotate(P3(1f, 0f, 0f)).y) < 1e-4f)
    }

    @Test fun theRestingBoxFitsItsPlaceInItsOwnProportions() {
        for (aspect in listOf(.7f, 1f, 1.4f)) {
            val f = flight(aspect)
            val c = f.corners(f.pose(1f, 1f))
            assertTrue(c.maxOf { it.x } - c.minOf { it.x } <= target.width + .5f)
            assertTrue(c.maxOf { it.y } - c.minOf { it.y } <= target.height + .5f)
        }
    }

    @Test fun theLandingWobbleEndsStill() {
        val f = flight()
        val still = f.pose(1f, 1f)
        val wobble = f.pose(1f, .1f)
        assertTrue(wobble.y < still.y)
        assertEquals(still.y, f.pose(1f, 1f).y, 0f)
    }
}
