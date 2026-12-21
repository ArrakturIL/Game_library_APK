package app.nastolki.prototype.ui

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class TiltFollowerTest {
    @Test fun aHandHoldingThePhoneStillDoesNotMoveTheRoom() {
        val room = TiltFollower()
        room.point(Offset(.4f, -.6f))
        repeat(300) { room.step(1f / 60f) }
        val rest = room.at
        repeat(200) { i ->
            val tremor = if (i % 2 == 0) .008f else -.008f
            assertFalse(room.point(rest + Offset(tremor, -tremor)) && i > 1)
        }
    }

    @Test fun betweenReadingsTheRoomKeepsMovingEvenly() {
        val room = TiltFollower()
        room.point(Offset(1f, 0f))
        var before = 0f
        var step = 1f
        repeat(20) {
            assertTrue(room.step(1f / 60f))
            val moved = room.at.x - before
            assertTrue("no jerks: $moved after $step", moved > 0f && moved < step && moved < .06f)
            before = room.at.x
            step = moved
        }
    }

    @Test fun itArrivesAndStopsAskingForFrames() {
        val room = TiltFollower()
        room.point(Offset(-.5f, .5f))
        var frames = 0
        while (room.step(1f / 60f)) frames++
        assertTrue("$frames", frames in 30..180)
        assertTrue(abs(room.at.x + .5f) <= TiltFollower.PLAY + .001f)
        assertFalse(room.step(1f / 60f))
        room.reset()
        assertEquals(Offset.Zero, room.at)
    }
}
