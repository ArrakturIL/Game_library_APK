package app.nastolki.prototype.feature.room.home3d

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeLampSwayTest {
    private fun HomeLampSway.run(at: HomeTilt, seconds: Float, fps: Int): Int {
        var frames = 0
        while (frames < seconds * fps && step(at, 1f / fps)) frames++
        return frames
    }

    @Test fun theLampFollowsTheHandWithoutSwingingPastAndThenRests() {
        val lamp = HomeLampSway()
        val tilt = HomeTilt(.5f, 0f)
        var peak = 0f
        lamp.step(tilt, 1f / 60f)
        assertTrue("it starts gently: ${lamp.x}", lamp.x < .01f)
        repeat(120) { lamp.step(tilt, 1f / 60f); peak = maxOf(peak, lamp.x) }
        assertTrue("the shadows must not jerk back: $peak", peak < .515f)
        assertTrue(lamp.run(tilt, 10f, 60) < 480)
        assertEquals(.5f, lamp.x, 0f)
        assertFalse(lamp.step(tilt, 1f / 60f))
    }

    @Test fun slowFramesDoNotBlowTheSwingUp() {
        val lamp = HomeLampSway()
        lamp.push(1.1f)
        repeat(40) { lamp.step(HomeTilt(-1f, 1f), 2f); assertTrue(lamp.x in -2f..1f && lamp.y in -1f..2f) }
        assertEquals(-1f, lamp.x, 0f)
    }

    @Test fun onlyAPhoneThatIsSlowMostOfTheTimeLosesTheDarkCorners() {
        fun run(gapMs: (Int) -> Long): Int {
            val pace = HomePace()
            var now = 1L
            return (0 until 400).count { now += gapMs(it) * 1_000_000; pace.late(now, moving = true) }
        }
        assertEquals(0, run { if (it % 5 == 0) 60 else 9 })
        assertEquals(1, run { 34 })
    }

    @Test fun theStillRoomIsNotTakenForSlowFrames() {
        val pace = HomePace()
        repeat(300) { assertFalse(pace.late(1L + it * 1_000_000_000L, moving = false)) }
    }
}
