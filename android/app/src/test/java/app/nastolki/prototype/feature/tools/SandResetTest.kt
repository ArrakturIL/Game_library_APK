package app.nastolki.prototype.feature.tools

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Owner, 22.12: two minutes run, ten seconds later «3 мин» is tapped, and some sand stays where it should not be. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class SandResetTest {
    private val sand = SandRenderer(ApplicationProvider.getApplicationContext<android.content.Context>().resources)
    private val dt = 1f / 60

    /** The frames of the tool: while the time runs, the glass turns, or the sand has not come to rest. */
    private fun rest(frame: SandFrame): Int {
        var frames = 0
        while (sand.busy && frames < 2000) { sand.step(dt, frame); frames++ }
        return frames
    }

    /** Starts [seconds] in the top bulb and lets them run for [ran]; the glass stands as [reversed] says. */
    private fun run(seconds: Float, ran: Float, reversed: Boolean) {
        val angle = if (reversed) 180f else 0f
        var t = 0f
        while (t < ran) { sand.step(dt, SandFrame(1f - t / seconds, reversed, true, angle, 1f)); t += dt }
    }

    private fun turn(top: Float, reversed: Boolean) {
        val from = if (reversed) 180f else 0f
        for (k in 1..30) sand.step(dt, SandFrame(top, reversed, false, from + 180f * k / 30, 1f))
    }

    private val all by lazy { sand.step(dt, SandFrame(0f, false, false, 0f, 1f)); sand.grains }

    private fun nothingLeftBehind(seconds: Float, ran: Float) {
        check(all > 0)
        turn(0f, false)
        run(seconds, ran, true)
        sand.wake()
        val frames = rest(SandFrame(0f, true, false, 180f, 1f))
        assertEquals("all the sand has run down", all, sand.inTop)
        assertTrue("within two seconds, took $frames frames", frames in 1..120)
        turn(0f, true)
        sand.step(dt, SandFrame(1f, false, true, 360f, 1f))
        assertEquals("all the sand is up after the turn", all, sand.inTop)
    }

    @Test fun anotherTimeTenSecondsIntoTwoMinutes() = nothingLeftBehind(120f, 10f)

    /** On a long timer the sand stands still between two grains: the time may be changed in just such a frame. */
    @Test fun anotherTimeWhileNoGrainMoves() = nothingLeftBehind(3600f, 5f)

    @Test fun anotherTimeJustBeforeTheEnd() = nothingLeftBehind(30f, 29.5f)

    /** The sand keeps pace with the clock: the last grain falls with the last second. */
    @Test fun theSandRunsOutWithTheTime() {
        check(all > 0)
        for (seconds in listOf(10f, 60f)) {
            turn(0f, false)
            for (part in 1..10) {
                val from = seconds * (part - 1) / 10
                var t = from
                while (t < seconds * part / 10) { sand.step(dt, SandFrame(1f - t / seconds, true, true, 180f, 1f)); t += dt }
                assertEquals("after $part tenths of $seconds s", sand.grains * part / 10f, sand.inTop.toFloat(), sand.grains * .03f)
            }
            turn(0f, true)
            sand.wake(); rest(SandFrame(0f, false, false, 360f, 1f))
        }
    }

    @Test fun aTurnBeforeTheSandHasRunDown() {
        check(all > 0)
        turn(0f, false)
        run(120f, 10f, true)
        sand.wake()
        repeat(6) { sand.step(dt, SandFrame(0f, true, false, 180f, 1f)) }
        turn(0f, true)
        repeat(60) { sand.step(dt, SandFrame(1f, false, true, 360f, 1f)) }
        assertEquals(all, sand.inTop)
    }

    @Test fun aTurnMidRunKeepsWhatHasRunThrough() {
        check(all > 0)
        turn(0f, false)
        run(30f, 10f, true)
        val before = sand.inTop
        turn(1f - 10f / 30f, true)
        assertTrue("${sand.inTop} after, $before before the turn", kotlin.math.abs(sand.inTop - before) < all / 100)
    }
}
