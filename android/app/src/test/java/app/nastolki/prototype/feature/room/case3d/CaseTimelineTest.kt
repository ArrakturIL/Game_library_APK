package app.nastolki.prototype.feature.room.case3d

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CaseTimelineTest {
    private val aspect = 412f / 915f

    @Test
    fun startsFacingTheShelves() {
        val p = CaseTimeline.pose(0f, aspect)
        assertEquals(Vec3(0f, CaseTimeline.EYE, 0f), p.eye)
        assertTrue(p.forward.z.near(-1f) && p.up.y.near(1f))
    }

    @Test
    fun afterTheTurnLooksAtTheSecondTable() {
        val p = CaseTimeline.pose(CaseTimeline.WALK_START, aspect)
        assertTrue("looks towards +X: ${p.forward}", p.forward.x > .95f && p.forward.y < 0f)
        assertTrue(p.eye.x.near(0f))
    }

    @Test
    fun endsRightAboveTheCaseLookingDown() {
        val p = CaseTimeline.pose(CaseTimeline.END, aspect)
        assertTrue("${p.forward}", p.forward.y.near(-1f))
        assertTrue("screen top is towards wall B: ${p.up}", p.up.x.near(1f))
        assertTrue(p.eye.x.near(CaseTimeline.TABLE_X, .02f) && p.eye.y > CaseTimeline.TABLE_TOP + .9f)
    }

    @Test
    fun caseHeightOnScreenMatchesTheToolboxLayout() {
        val frame = CaseTimeline.Frame(caseHeight = .5f, centerX = .5f, centerY = .5f)
        val eye = CaseTimeline.above(aspect, frame)
        val distance = eye.y - (CaseTimeline.TABLE_TOP + .001f + CaseTimeline.CASE_HEIGHT)
        val visible = 2f * distance * Math.tan(Math.toRadians(CaseTimeline.FOV / 2)).toFloat()
        assertEquals(.5f, CaseTimeline.CASE_LENGTH / visible, 1e-4f)
        assertEquals(CaseTimeline.TABLE_X, eye.x, 1e-5f)
    }

    @Test
    fun shelvesPictureFillsTheScreenAtTheStartAndLeavesToTheLeft() {
        val start = CaseTimeline.wall(0f, aspect)!!
        val expected = floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f)
        start.forEachIndexed { i, v -> assertEquals("corner value $i", expected[i], v, 1e-3f) }
        val mid = CaseTimeline.wall(CaseTimeline.TURN_START + .25f, aspect)!!
        assertTrue("turning right moves the wall left", mid[0] < 0f)
        assertEquals(null, CaseTimeline.wall(CaseTimeline.TURN_END, aspect))
    }

    @Test
    fun lidStaysShutUntilUnlatchedThenLiesOpenOnTheTable() {
        assertEquals(0f, CaseTimeline.lid(CaseTimeline.LID - .01f), 0f)
        assertEquals(CaseTimeline.LID_OPEN, CaseTimeline.lid(CaseTimeline.LID + 3f), .01f)
        val samples = (1..150).map { CaseTimeline.lid(CaseTimeline.LID + it / 100f) }
        assertTrue("never swings through the table", samples.all { it <= CaseTimeline.LID_OPEN + 1e-4f })
        assertTrue("bounces a little after landing", samples.any { it < CaseTimeline.LID_OPEN - .02f && it > CaseTimeline.LID_UPRIGHT + .5f })
        assertEquals("settled before the toolbox appears", CaseTimeline.LID_OPEN, CaseTimeline.lid(3.75f + .3f), .02f)
        assertEquals("no bounce on the way back", CaseTimeline.LID_OPEN, CaseTimeline.lid(CaseTimeline.LID_LANDS + .08f, closing = true), 0f)
    }

    @Test
    fun lidSwingsInOneSmoothMoveWithoutStoppingAtTheTop() {
        val dt = 1f / 120
        val span = CaseTimeline.LID_LANDS - CaseTimeline.LID
        val speeds = (0 until (span / dt).toInt()).map {
            val t = CaseTimeline.LID + it * dt
            (CaseTimeline.lid(t + dt) - CaseTimeline.lid(t)) / dt
        }
        val inner = speeds.drop(12)
        assertTrue("never stalls on the way over", inner.all { it > .8f })
        val jumps = inner.zipWithNext { a, b -> kotlin.math.abs(b - a) }
        assertTrue("no jerk between frames", jumps.all { it < .5f })
    }
}
